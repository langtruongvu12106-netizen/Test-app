package com.example.ui.viewmodel

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.HistoryRepository
import com.example.data.local.TranslationHistoryEntity
import com.example.data.log.ErrorLogEntry
import com.example.data.log.ErrorLogRepository
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BubbleDefaultPosition
import com.example.data.model.BubbleSizeOption
import com.example.data.model.InstalledAppInfo
import com.example.data.model.LanguageModelStatus
import com.example.data.model.OcrScript
import com.example.data.model.OverlayColorPreset
import com.example.data.model.OverlayFontOption
import com.example.data.model.OverlaySessionSnapshot
import com.example.data.model.SupportedLanguages
import com.example.data.model.ThemeMode
import com.example.data.model.TranslatedBlock
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationMode
import com.example.data.settings.SettingsRepository
import com.example.data.translate.GoogleTranslateFallbackClient
import com.example.data.translate.MlKitModelManager
import com.example.service.ScreenTranslateService
import com.example.service.ServiceStateHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PermissionStatus(
    val canDrawOverlays: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val hasUsageStatsAccess: Boolean = false
)

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val session: OverlaySessionSnapshot = OverlaySessionSnapshot(),
    val recentBlocks: List<TranslatedBlock> = emptyList(),
    val languageModels: List<LanguageModelStatus> = emptyList(),
    val permissions: PermissionStatus = PermissionStatus(),
    val isGoogleApiConfigured: Boolean = false,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val errorLogs: List<ErrorLogEntry> = emptyList()
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val app: Application,
    private val settingsRepo: SettingsRepository,
    private val modelManager: MlKitModelManager,
    private val historyRepo: HistoryRepository,
    private val errorLogRepo: ErrorLogRepository,
    private val stateHolder: ServiceStateHolder,
    private val googleFallback: GoogleTranslateFallbackClient
) : AndroidViewModel(app) {

    private val _permissions = MutableStateFlow(checkPermissions(app))
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _historySearchQuery = MutableStateFlow("")

    val historySearchQuery: StateFlow<String> = _historySearchQuery

    @OptIn(ExperimentalCoroutinesApi::class)
    val historyItems: StateFlow<List<TranslationHistoryEntity>> = _historySearchQuery
        .flatMapLatest { query -> historyRepo.observeHistory(query) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val baseState = combine(
        settingsRepo.settingsFlow,
        stateHolder.snapshot,
        stateHolder.translatedBlocks,
        modelManager.modelsState,
        _permissions
    ) { settings, session, blocks, models, perms ->
        MainUiState(
            settings = settings,
            session = session,
            recentBlocks = blocks,
            languageModels = models,
            permissions = perms,
            isGoogleApiConfigured = googleFallback.isConfigured()
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        baseState,
        _installedApps,
        errorLogRepo.logs
    ) { base, apps, logs ->
        base.copy(
            installedApps = apps,
            errorLogs = logs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainUiState(
            permissions = _permissions.value,
            isGoogleApiConfigured = googleFallback.isConfigured()
        )
    )

    init {
        viewModelScope.launch {
            modelManager.refreshDownloadedModels()
        }
        loadLaunchableApps()
    }

    fun refreshPermissions(context: Context = app) {
        _permissions.value = checkPermissions(context)
    }

    fun toggleFloatingBubble(context: Context) {
        refreshPermissions(context)
        if (!Settings.canDrawOverlays(context)) return

        val running = uiState.value.session.isBubbleRunning
        val intent = Intent(context, ScreenTranslateService::class.java).apply {
            action = if (running) {
                ScreenTranslateService.ACTION_STOP_SERVICE
            } else {
                ScreenTranslateService.ACTION_START_BUBBLE
            }
        }
        context.startService(intent)
    }

    fun triggerQuickCapture(context: Context) {
        if (!Settings.canDrawOverlays(context)) return
        val intent = Intent(context, ScreenTranslateService::class.java).apply {
            action = ScreenTranslateService.ACTION_TRIGGER_CAPTURE
        }
        context.startService(intent)
    }

    fun clearOverlay(context: Context) {
        val intent = Intent(context, ScreenTranslateService::class.java).apply {
            action = ScreenTranslateService.ACTION_CLEAR_OVERLAY
        }
        context.startService(intent)
    }

    fun selectTranslationMode(mode: TranslationMode) {
        viewModelScope.launch {
            settingsRepo.setTranslationMode(mode)
            stateHolder.setMode(mode)
        }
    }

    fun swapSourceAndTarget() {
        val current = uiState.value.settings
        if (current.sourceLanguageCode == SupportedLanguages.AUTO_CODE) return
        viewModelScope.launch {
            settingsRepo.setSourceLanguage(current.targetLanguageCode)
            settingsRepo.setTargetLanguage(current.sourceLanguageCode)
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.setAppLanguage(language) }
    }

    fun setSourceLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setSourceLanguage(code) }
    }

    fun setTargetLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setTargetLanguage(code) }
    }

    fun setOcrScript(script: OcrScript) {
        viewModelScope.launch { settingsRepo.setOcrScript(script) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAmoledBlack(enabled) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepo.setOverlayOpacity(opacity) }
    }

    fun setOverlayFontSizeScale(scale: Float) {
        viewModelScope.launch { settingsRepo.setOverlayFontSizeScale(scale) }
    }

    fun setOverlayFont(font: OverlayFontOption) {
        viewModelScope.launch { settingsRepo.setOverlayFont(font) }
    }

    fun setOverlayColorPreset(preset: OverlayColorPreset) {
        viewModelScope.launch { settingsRepo.setOverlayColorPreset(preset) }
    }

    fun setAdaptiveContrast(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAdaptiveContrast(enabled) }
    }

    fun setBubbleSize(size: BubbleSizeOption) {
        viewModelScope.launch { settingsRepo.setBubbleSize(size) }
    }

    fun setBubbleOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepo.setBubbleOpacity(opacity) }
    }

    fun setBubbleDefaultPosition(position: BubbleDefaultPosition) {
        viewModelScope.launch { settingsRepo.setBubbleDefaultPosition(position) }
    }

    fun setBubbleAutoHide(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBubbleAutoHide(enabled) }
    }

    fun setBubbleSnapToEdge(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBubbleSnapToEdge(enabled) }
    }

    fun setContinuousIntervalMs(intervalMs: Long) {
        viewModelScope.launch { settingsRepo.setContinuousIntervalMs(intervalMs) }
    }

    fun setBatterySaverFrameDiff(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBatterySaverFrameDiff(enabled) }
    }

    fun setMinTextLength(minLength: Int) {
        viewModelScope.launch { settingsRepo.setMinTextLength(minLength) }
    }

    fun setEngineMode(mode: TranslationEngineMode) {
        viewModelScope.launch { settingsRepo.setEngineMode(mode) }
    }

    fun setSaveHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setSaveHistoryEnabled(enabled) }
    }

    fun updateHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { historyRepo.deleteById(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { historyRepo.clearAll() }
    }

    fun toggleExcludedPackage(packageName: String) {
        viewModelScope.launch { settingsRepo.toggleExcludedPackage(packageName) }
    }

    fun downloadLanguagePack(code: String) {
        viewModelScope.launch { modelManager.downloadLanguagePack(code) }
    }

    fun deleteLanguagePack(code: String) {
        viewModelScope.launch { modelManager.deleteLanguagePack(code) }
    }

    fun refreshOfflineModels() {
        viewModelScope.launch { modelManager.refreshDownloadedModels() }
    }

    fun createExportLogsIntent(context: Context): Intent {
        val uri = errorLogRepo.exportToShareableUri(context)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ScreenTrans Diagnostic Logs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun loadLaunchableApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = app.packageManager
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            val apps = resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == app.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm).toString()
                    InstalledAppInfo(packageName = pkg, appName = label)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
            _installedApps.value = apps
        }
    }

    private fun checkPermissions(context: Context): PermissionStatus {
        val canOverlay = Settings.canDrawOverlays(context)
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val hasUsage = if (appOps != null) {
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } else {
            false
        }
        return PermissionStatus(
            canDrawOverlays = canOverlay,
            hasNotificationPermission = hasNotif,
            hasUsageStatsAccess = hasUsage
        )
    }
}
