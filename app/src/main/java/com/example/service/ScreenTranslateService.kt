package com.example.service

import android.app.AppOpsManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.ScreenTransApp
import com.example.data.local.HistoryRepository
import com.example.data.log.ErrorLogRepository
import com.example.data.model.AppSettings
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationSessionState
import com.example.data.settings.SettingsRepository
import com.example.data.translate.OcrAndTranslationPipeline
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ScreenTranslateService : Service() {

    @Inject lateinit var settingsRepo: SettingsRepository
    @Inject lateinit var pipeline: OcrAndTranslationPipeline
    @Inject lateinit var historyRepo: HistoryRepository
    @Inject lateinit var errorLog: ErrorLogRepository
    @Inject lateinit var stateHolder: ServiceStateHolder

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var continuousJob: Job? = null
    private var singleCaptureJob: Job? = null
    private var settingsObserverJob: Job? = null

    private lateinit var captureEngine: ScreenCaptureEngine
    private lateinit var overlayController: OverlayWindowController

    private var isForegroundMediaProjectionActive = false
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                errorLog.info("Service", "Screen turned off -> releasing continuous projection")
                stopContinuousAndReleaseProjection()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        captureEngine = ScreenCaptureEngine(
            context = this,
            onProjectionStopped = {
                serviceScope.launch {
                    handleProjectionStoppedBySystem()
                }
            }
        )

        overlayController = OverlayWindowController(
            context = this,
            onBubblePrimaryTap = { handleBubblePrimaryTap() },
            onModeSelected = { selectedMode -> handleModeChangeFromBubble(selectedMode) },
            onTogglePause = { togglePauseOrContinuous() },
            onClearTranslations = { clearTranslationOverlay() },
            onOpenApp = { openMainApp() },
            onRegionConfirmed = { cropRect -> handleRegionSelected(cropRect) },
            onRegionCancelled = {
                stateHolder.pendingCropRect = null
                if (stateHolder.snapshot.value.blockCount == 0) {
                    stateHolder.setState(TranslationSessionState.IDLE)
                } else {
                    stateHolder.setState(TranslationSessionState.SHOWING_OVERLAY)
                }
            }
        )

        settingsObserverJob = serviceScope.launch {
            settingsRepo.settingsFlow.collectLatest { settings ->
                overlayController.applySettings(settings)
            }
        }

        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOffReceiver, filter)
        }
        screenOffReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_BUBBLE -> startBubbleOverlay()
            ACTION_STOP_SERVICE -> stopEverythingAndSelf()
            ACTION_TRIGGER_CAPTURE -> handleBubblePrimaryTap()
            ACTION_CLEAR_OVERLAY -> clearTranslationOverlay()
            ACTION_PROJECTION_GRANTED -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE)
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                if (resultCode != Int.MIN_VALUE && data != null) {
                    handleProjectionConsentGranted(resultCode, data)
                } else {
                    errorLog.error("Service", "Missing MediaProjection token from permission activity")
                    stateHolder.setState(
                        TranslationSessionState.ERROR,
                        "Không nhận được token MediaProjection hợp lệ."
                    )
                }
            }

            ACTION_PROJECTION_DENIED -> {
                stateHolder.pendingCropRect = null
                errorLog.warn("Service", "User denied per-session MediaProjection consent")
                stateHolder.setState(
                    TranslationSessionState.ERROR,
                    "Bạn đã hủy quyền chụp màn hình cho phiên này."
                )
                overlayController.updateBubbleState(
                    TranslationSessionState.ERROR,
                    stateHolder.snapshot.value.mode,
                    stateHolder.snapshot.value.blockCount,
                    false
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun startBubbleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            errorLog.warn("Service", "Overlay permission missing")
            stateHolder.setState(
                TranslationSessionState.ERROR,
                "Thiếu quyền hiển thị trên ứng dụng khác."
            )
            stopSelf()
            return
        }
        overlayController.showBubble()
        stateHolder.setBubbleRunning(true)
        serviceScope.launch {
            val settings = settingsRepo.currentSettings()
            overlayController.applySettings(settings)
            stateHolder.setMode(settings.translationMode)
            overlayController.updateBubbleState(
                stateHolder.snapshot.value.state,
                settings.translationMode,
                stateHolder.snapshot.value.blockCount,
                stateHolder.snapshot.value.isPaused
            )
        }
    }

    private fun handleBubblePrimaryTap() {
        serviceScope.launch {
            val settings = settingsRepo.currentSettings()
            val mode = settings.translationMode
            stateHolder.setMode(mode)

            when (mode) {
                TranslationMode.ONCE -> {
                    stateHolder.pendingCropRect = null
                    startOrReuseProjectionForCapture(TranslationMode.ONCE)
                }

                TranslationMode.REGION -> {
                    overlayController.removeTranslationOverlay()
                    stateHolder.setState(TranslationSessionState.SELECTING_REGION)
                    overlayController.showRegionSelector()
                }

                TranslationMode.CONTINUOUS -> {
                    if (continuousJob?.isActive == true) {
                        pauseContinuousSession()
                    } else {
                        stateHolder.pendingCropRect = null
                        startOrReuseProjectionForCapture(TranslationMode.CONTINUOUS)
                    }
                }
            }
        }
    }

    private fun togglePauseOrContinuous() {
        serviceScope.launch {
            val currentMode = settingsRepo.currentSettings().translationMode
            if (currentMode == TranslationMode.CONTINUOUS && continuousJob?.isActive == true) {
                pauseContinuousSession()
            } else {
                settingsRepo.setTranslationMode(TranslationMode.CONTINUOUS)
                stateHolder.setMode(TranslationMode.CONTINUOUS)
                startOrReuseProjectionForCapture(TranslationMode.CONTINUOUS)
            }
        }
    }

    private fun pauseContinuousSession() {
        continuousJob?.cancel()
        continuousJob = null
        stateHolder.setPaused(true)
        overlayController.updateBubbleState(
            TranslationSessionState.PAUSED,
            TranslationMode.CONTINUOUS,
            stateHolder.snapshot.value.blockCount,
            true
        )
    }

    private fun handleModeChangeFromBubble(mode: TranslationMode) {
        serviceScope.launch {
            if (mode != TranslationMode.CONTINUOUS && continuousJob?.isActive == true) {
                stopContinuousAndReleaseProjection()
            }
            settingsRepo.setTranslationMode(mode)
            stateHolder.setMode(mode)
            overlayController.updateBubbleState(
                stateHolder.snapshot.value.state,
                mode,
                stateHolder.snapshot.value.blockCount,
                false
            )
            handleBubblePrimaryTap()
        }
    }

    private fun handleRegionSelected(cropRect: Rect) {
        stateHolder.pendingCropRect = cropRect
        startOrReuseProjectionForCapture(TranslationMode.REGION)
    }

    private fun startOrReuseProjectionForCapture(mode: TranslationMode) {
        if (captureEngine.isProjectionActive) {
            if (mode == TranslationMode.CONTINUOUS) {
                launchContinuousLoop()
            } else {
                launchSingleCapture(stateHolder.pendingCropRect)
            }
        } else {
            stateHolder.setState(TranslationSessionState.REQUESTING_PERMISSION)
            overlayController.updateBubbleState(
                TranslationSessionState.REQUESTING_PERMISSION,
                mode,
                stateHolder.snapshot.value.blockCount,
                false
            )
            val permIntent = Intent(this, ProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            startActivity(permIntent)
        }
    }

    private fun handleProjectionConsentGranted(resultCode: Int, data: Intent) {
        promoteToMediaProjectionForeground(stateHolder.snapshot.value.mode)

        val started = captureEngine.startProjection(resultCode, data)
        if (!started) {
            demoteForegroundProjection()
            stateHolder.setHasActiveProjection(false)
            errorLog.error("Service", "getMediaProjection returned null")
            stateHolder.setState(
                TranslationSessionState.ERROR,
                "Không thể khởi tạo MediaProjection."
            )
            return
        }

        stateHolder.setHasActiveProjection(true)
        overlayController.showBubble()
        stateHolder.setBubbleRunning(true)

        serviceScope.launch {
            val mode = settingsRepo.currentSettings().translationMode
            stateHolder.setMode(mode)
            if (mode == TranslationMode.CONTINUOUS) {
                launchContinuousLoop()
            } else {
                val cropRect = stateHolder.pendingCropRect
                stateHolder.pendingCropRect = null
                launchSingleCapture(cropRect)
            }
        }
    }

    private fun launchSingleCapture(cropRect: Rect?) {
        singleCaptureJob?.cancel()
        singleCaptureJob = serviceScope.launch {
            try {
                val settings = settingsRepo.currentSettings()
                if (isForegroundAppExcluded(settings)) {
                    overlayController.removeTranslationOverlay()
                    stateHolder.setState(
                        TranslationSessionState.PAUSED,
                        "Ứng dụng hiện tại nằm trong danh sách loại trừ riêng tư."
                    )
                    releaseSingleShotProjection()
                    return@launch
                }

                stateHolder.setState(TranslationSessionState.CAPTURING)
                overlayController.updateBubbleState(
                    TranslationSessionState.CAPTURING,
                    settings.translationMode,
                    stateHolder.snapshot.value.blockCount,
                    false
                )

                overlayController.setTranslationOverlayTemporarilyHidden(true)
                overlayController.setBubbleTemporarilyHidden(true)
                delay(45L)

                val bitmap = captureEngine.captureSingleBitmap()
                overlayController.setBubbleTemporarilyHidden(false)

                if (bitmap == null) {
                    overlayController.setTranslationOverlayTemporarilyHidden(false)
                    errorLog.warn("Capture", "captureSingleBitmap timed out or returned null")
                    stateHolder.setState(
                        TranslationSessionState.ERROR,
                        "Không chụp được khung hình. Hãy thử lại."
                    )
                    releaseSingleShotProjection()
                    return@launch
                }

                if (captureEngine.isLikelySecureBlackFrame(bitmap)) {
                    bitmap.recycle()
                    overlayController.removeTranslationOverlay()
                    errorLog.warn("Capture", "Detected black frame (FLAG_SECURE protected app)")
                    stateHolder.setState(
                        TranslationSessionState.ERROR,
                        "Ứng dụng hiện tại bật FLAG_SECURE (chặn chụp màn hình)."
                    )
                    overlayController.updateBubbleState(
                        TranslationSessionState.ERROR,
                        settings.translationMode,
                        0,
                        false
                    )
                    releaseSingleShotProjection()
                    return@launch
                }

                stateHolder.setState(TranslationSessionState.TRANSLATING)
                overlayController.updateBubbleState(
                    TranslationSessionState.TRANSLATING,
                    settings.translationMode,
                    stateHolder.snapshot.value.blockCount,
                    false
                )

                val isDark = overlayController.isDarkThemeResolved(settings)
                val result = pipeline.processBitmap(bitmap, cropRect, settings, isDark)
                stateHolder.updateResult(
                    blocks = result.blocks,
                    latencyMs = result.latencyMs,
                    detectedSourceLang = result.detectedSourceLang,
                    engineLabel = result.engineLabel
                )
                overlayController.updateTranslations(result.blocks, settings)
                overlayController.updateBubbleState(
                    stateHolder.snapshot.value.state,
                    settings.translationMode,
                    result.blocks.size,
                    false
                )

                if (settings.saveHistoryEnabled && result.blocks.isNotEmpty()) {
                    historyRepo.saveBlocks(result.blocks, settings.targetLanguageCode)
                }

                releaseSingleShotProjection()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                errorLog.error("Service", "Single capture failed", t)
                overlayController.setBubbleTemporarilyHidden(false)
                overlayController.setTranslationOverlayTemporarilyHidden(false)
                stateHolder.setState(
                    TranslationSessionState.ERROR,
                    t.localizedMessage ?: "Lỗi trong quá trình nhận diện và dịch."
                )
                releaseSingleShotProjection()
            }
        }
    }

    private fun launchContinuousLoop() {
        continuousJob?.cancel()
        captureEngine.resetFrameDiffCache()
        stateHolder.setPaused(false)

        continuousJob = serviceScope.launch {
            while (isActive && captureEngine.isProjectionActive) {
                val settings = settingsRepo.currentSettings()
                if (settings.translationMode != TranslationMode.CONTINUOUS) break

                try {
                    if (isForegroundAppExcluded(settings)) {
                        overlayController.removeTranslationOverlay()
                        stateHolder.setState(TranslationSessionState.PAUSED)
                        overlayController.updateBubbleState(
                            TranslationSessionState.PAUSED,
                            TranslationMode.CONTINUOUS,
                            0,
                            true
                        )
                        delay(settings.continuousIntervalMs)
                        continue
                    }

                    overlayController.setTranslationOverlayTemporarilyHidden(true)
                    overlayController.setBubbleTemporarilyHidden(true)
                    delay(40L)

                    val bitmap = captureEngine.captureSingleBitmap()
                    overlayController.setBubbleTemporarilyHidden(false)

                    if (bitmap != null) {
                        if (captureEngine.isLikelySecureBlackFrame(bitmap)) {
                            bitmap.recycle()
                            overlayController.removeTranslationOverlay()
                            errorLog.warn("Capture", "Continuous frame black (FLAG_SECURE)")
                            stateHolder.setState(
                                TranslationSessionState.ERROR,
                                "App đang bật FLAG_SECURE chặn chụp màn hình."
                            )
                        } else if (settings.batterySaverFrameDiff &&
                            captureEngine.isFrameSimilarToPrevious(bitmap)
                        ) {
                            bitmap.recycle()
                            overlayController.setTranslationOverlayTemporarilyHidden(false)
                            stateHolder.incrementSkippedFrame()
                        } else {
                            stateHolder.setState(TranslationSessionState.TRANSLATING)
                            overlayController.updateBubbleState(
                                TranslationSessionState.TRANSLATING,
                                TranslationMode.CONTINUOUS,
                                stateHolder.snapshot.value.blockCount,
                                false
                            )
                            val isDark = overlayController.isDarkThemeResolved(settings)
                            val result = pipeline.processBitmap(bitmap, null, settings, isDark)
                            stateHolder.updateResult(
                                blocks = result.blocks,
                                latencyMs = result.latencyMs,
                                detectedSourceLang = result.detectedSourceLang,
                                engineLabel = result.engineLabel
                            )
                            overlayController.updateTranslations(result.blocks, settings)
                            overlayController.updateBubbleState(
                                stateHolder.snapshot.value.state,
                                TranslationMode.CONTINUOUS,
                                result.blocks.size,
                                false
                            )
                            if (settings.saveHistoryEnabled && result.blocks.isNotEmpty()) {
                                historyRepo.saveBlocks(result.blocks, settings.targetLanguageCode)
                            }
                        }
                    } else {
                        overlayController.setTranslationOverlayTemporarilyHidden(false)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    errorLog.error("Service", "Continuous capture error", t)
                    overlayController.setBubbleTemporarilyHidden(false)
                    overlayController.setTranslationOverlayTemporarilyHidden(false)
                    stateHolder.setState(
                        TranslationSessionState.ERROR,
                        t.localizedMessage ?: "Lỗi dịch liên tục"
                    )
                }

                delay(settings.continuousIntervalMs)
            }
        }
    }

    private fun isForegroundAppExcluded(settings: AppSettings): Boolean {
        val excluded = settings.excludedPackages
        if (excluded.isEmpty()) return false
        if (!hasUsageStatsPermission()) return false

        return runCatching {
            val usm = getSystemService(UsageStatsManager::class.java) ?: return false
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 10_000L, now)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    latestPkg = event.packageName
                }
            }
            latestPkg != null && excluded.contains(latestPkg)
        }.getOrDefault(false)
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun releaseSingleShotProjection() {
        captureEngine.stopProjection()
        stateHolder.setHasActiveProjection(false)
        demoteForegroundProjection()
    }

    private fun stopContinuousAndReleaseProjection() {
        continuousJob?.cancel()
        continuousJob = null
        singleCaptureJob?.cancel()
        singleCaptureJob = null
        captureEngine.stopProjection()
        stateHolder.setHasActiveProjection(false)
        stateHolder.setPaused(false)
        demoteForegroundProjection()
        overlayController.updateBubbleState(
            TranslationSessionState.IDLE,
            stateHolder.snapshot.value.mode,
            stateHolder.snapshot.value.blockCount,
            false
        )
    }

    private fun handleProjectionStoppedBySystem() {
        continuousJob?.cancel()
        continuousJob = null
        stateHolder.setHasActiveProjection(false)
        demoteForegroundProjection()
        if (stateHolder.snapshot.value.blockCount == 0) {
            stateHolder.setState(TranslationSessionState.IDLE)
        }
        overlayController.updateBubbleState(
            stateHolder.snapshot.value.state,
            stateHolder.snapshot.value.mode,
            stateHolder.snapshot.value.blockCount,
            false
        )
    }

    private fun clearTranslationOverlay() {
        overlayController.removeTranslationOverlay()
        stateHolder.clearTranslations()
        overlayController.updateBubbleState(
            TranslationSessionState.IDLE,
            stateHolder.snapshot.value.mode,
            0,
            stateHolder.snapshot.value.isPaused
        )
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun stopEverythingAndSelf() {
        continuousJob?.cancel()
        singleCaptureJob?.cancel()
        captureEngine.stopProjection()
        overlayController.destroyAll()
        stateHolder.setHasActiveProjection(false)
        stateHolder.setBubbleRunning(false)
        stateHolder.clearTranslations()
        demoteForegroundProjection()
        stopSelf()
    }

    private fun promoteToMediaProjectionForeground(mode: TranslationMode) {
        val notification = buildCaptureNotification(mode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForegroundMediaProjectionActive = true
    }

    private fun demoteForegroundProjection() {
        if (isForegroundMediaProjectionActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundMediaProjectionActive = false
        }
    }

    private fun buildCaptureNotification(mode: TranslationMode): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenTranslateService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val clearIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ScreenTranslateService::class.java).apply { action = ACTION_CLEAR_OVERLAY },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val contentText = if (mode == TranslationMode.CONTINUOUS) {
            getString(R.string.notification_capture_text_continuous)
        } else {
            getString(R.string.notification_capture_text_once)
        }

        return NotificationCompat.Builder(this, ScreenTransApp.CHANNEL_CAPTURE_SERVICE)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(getString(R.string.notification_capture_title))
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, getString(R.string.notification_action_clear), clearIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        settingsObserverJob?.cancel()
        continuousJob?.cancel()
        singleCaptureJob?.cancel()
        serviceScope.cancel()
        captureEngine.destroy()
        overlayController.destroyAll()
        stateHolder.setBubbleRunning(false)
        stateHolder.setHasActiveProjection(false)
        demoteForegroundProjection()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_BUBBLE = "com.example.action.START_BUBBLE"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val ACTION_TRIGGER_CAPTURE = "com.example.action.TRIGGER_CAPTURE"
        const val ACTION_CLEAR_OVERLAY = "com.example.action.CLEAR_OVERLAY"
        const val ACTION_PROJECTION_GRANTED = "com.example.action.PROJECTION_GRANTED"
        const val ACTION_PROJECTION_DENIED = "com.example.action.PROJECTION_DENIED"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        private const val NOTIFICATION_ID = 1502
    }
}
