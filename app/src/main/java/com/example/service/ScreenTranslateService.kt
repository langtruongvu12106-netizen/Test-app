package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.ScreenTransApp
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationSessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ScreenTranslateService : Service() {

    private val app by lazy { application as ScreenTransApp }
    private val settingsRepo by lazy { app.container.settingsRepository }
    private val pipeline by lazy { app.container.ocrAndTranslationPipeline }
    private val stateHolder by lazy { app.container.serviceStateHolder }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var continuousJob: Job? = null
    private var singleCaptureJob: Job? = null

    private lateinit var captureEngine: ScreenCaptureEngine
    private lateinit var overlayController: OverlayWindowController

    private var isForegroundMediaProjectionActive = false
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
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
                    stateHolder.setState(
                        TranslationSessionState.ERROR,
                        "Không nhận được token MediaProjection hợp lệ."
                    )
                }
            }

            ACTION_PROJECTION_DENIED -> {
                stateHolder.pendingCropRect = null
                stateHolder.setState(
                    TranslationSessionState.ERROR,
                    "Bạn đã hủy quyền chụp màn hình cho phiên này."
                )
                overlayController.updateBubbleState(
                    TranslationSessionState.ERROR,
                    stateHolder.snapshot.value.mode,
                    stateHolder.snapshot.value.blockCount
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun startBubbleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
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
            stateHolder.setMode(settings.translationMode)
            overlayController.updateBubbleState(
                stateHolder.snapshot.value.state,
                settings.translationMode,
                stateHolder.snapshot.value.blockCount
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
                        stopContinuousAndReleaseProjection()
                    } else {
                        stateHolder.pendingCropRect = null
                        startOrReuseProjectionForCapture(TranslationMode.CONTINUOUS)
                    }
                }
            }
        }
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
                stateHolder.snapshot.value.blockCount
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
            // Android 14/15 requires explicit per-session MediaProjection consent
            stateHolder.setState(TranslationSessionState.REQUESTING_PERMISSION)
            overlayController.updateBubbleState(
                TranslationSessionState.REQUESTING_PERMISSION,
                mode,
                stateHolder.snapshot.value.blockCount
            )
            val permIntent = Intent(this, ProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            startActivity(permIntent)
        }
    }

    private fun handleProjectionConsentGranted(resultCode: Int, data: Intent) {
        // Android 15 rule: call startForeground with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        // ONLY AFTER user consent is granted and BEFORE calling getMediaProjection().
        promoteToMediaProjectionForeground(stateHolder.snapshot.value.mode)

        val started = captureEngine.startProjection(resultCode, data)
        if (!started) {
            demoteForegroundProjection()
            stateHolder.setHasActiveProjection(false)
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
                stateHolder.setState(TranslationSessionState.CAPTURING)
                overlayController.updateBubbleState(
                    TranslationSessionState.CAPTURING,
                    settings.translationMode,
                    stateHolder.snapshot.value.blockCount
                )

                // Hide our own overlays briefly so OCR never reads our own UI
                overlayController.setTranslationOverlayTemporarilyHidden(true)
                overlayController.setBubbleTemporarilyHidden(true)
                delay(45L)

                val bitmap = captureEngine.captureSingleBitmap()
                overlayController.setBubbleTemporarilyHidden(false)

                if (bitmap == null) {
                    overlayController.setTranslationOverlayTemporarilyHidden(false)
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
                    stateHolder.setState(
                        TranslationSessionState.ERROR,
                        "Ứng dụng hiện tại bật FLAG_SECURE (chặn chụp màn hình)."
                    )
                    overlayController.updateBubbleState(
                        TranslationSessionState.ERROR,
                        settings.translationMode,
                        0
                    )
                    releaseSingleShotProjection()
                    return@launch
                }

                stateHolder.setState(TranslationSessionState.TRANSLATING)
                overlayController.updateBubbleState(
                    TranslationSessionState.TRANSLATING,
                    settings.translationMode,
                    stateHolder.snapshot.value.blockCount
                )

                val result = pipeline.processBitmap(bitmap, cropRect, settings)
                stateHolder.updateResult(
                    blocks = result.blocks,
                    latencyMs = result.latencyMs,
                    detectedSourceLang = result.detectedSourceLang,
                    engineLabel = result.engineLabel
                )
                overlayController.updateTranslations(result.blocks, settings.overlayOpacity)
                overlayController.updateBubbleState(
                    stateHolder.snapshot.value.state,
                    settings.translationMode,
                    result.blocks.size
                )

                // Release MediaProjection right after single-shot capture for Android 15 privacy & battery
                releaseSingleShotProjection()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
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

        continuousJob = serviceScope.launch {
            while (isActive && captureEngine.isProjectionActive) {
                val settings = settingsRepo.currentSettings()
                if (settings.translationMode != TranslationMode.CONTINUOUS) break

                try {
                    overlayController.setTranslationOverlayTemporarilyHidden(true)
                    overlayController.setBubbleTemporarilyHidden(true)
                    delay(40L)

                    val bitmap = captureEngine.captureSingleBitmap()
                    overlayController.setBubbleTemporarilyHidden(false)

                    if (bitmap != null) {
                        if (captureEngine.isLikelySecureBlackFrame(bitmap)) {
                            bitmap.recycle()
                            overlayController.removeTranslationOverlay()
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
                                stateHolder.snapshot.value.blockCount
                            )
                            val result = pipeline.processBitmap(bitmap, null, settings)
                            stateHolder.updateResult(
                                blocks = result.blocks,
                                latencyMs = result.latencyMs,
                                detectedSourceLang = result.detectedSourceLang,
                                engineLabel = result.engineLabel
                            )
                            overlayController.updateTranslations(result.blocks, settings.overlayOpacity)
                            overlayController.updateBubbleState(
                                stateHolder.snapshot.value.state,
                                TranslationMode.CONTINUOUS,
                                result.blocks.size
                            )
                        }
                    } else {
                        overlayController.setTranslationOverlayTemporarilyHidden(false)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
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
        demoteForegroundProjection()
        overlayController.updateBubbleState(
            TranslationSessionState.IDLE,
            stateHolder.snapshot.value.mode,
            stateHolder.snapshot.value.blockCount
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
            stateHolder.snapshot.value.blockCount
        )
    }

    private fun clearTranslationOverlay() {
        overlayController.removeTranslationOverlay()
        stateHolder.clearTranslations()
        overlayController.updateBubbleState(
            TranslationSessionState.IDLE,
            stateHolder.snapshot.value.mode,
            0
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
