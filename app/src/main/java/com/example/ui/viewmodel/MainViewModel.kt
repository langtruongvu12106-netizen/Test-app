package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ScreenTransApp
import com.example.data.model.AppSettings
import com.example.data.model.LanguageModelStatus
import com.example.data.model.OcrScript
import com.example.data.model.OverlaySessionSnapshot
import com.example.data.model.TranslatedBlock
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationMode
import com.example.service.ScreenTranslateService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionStatus(
    val canDrawOverlays: Boolean = false,
    val hasNotificationPermission: Boolean = true
)

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val session: OverlaySessionSnapshot = OverlaySessionSnapshot(),
    val recentBlocks: List<TranslatedBlock> = emptyList(),
    val languageModels: List<LanguageModelStatus> = emptyList(),
    val permissions: PermissionStatus = PermissionStatus(),
    val isGoogleApiConfigured: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as ScreenTransApp).container
    private val settingsRepo = container.settingsRepository
    private val modelManager = container.mlKitModelManager
    private val stateHolder = container.serviceStateHolder
    private val googleFallback = container.googleFallbackClient

    private val _permissions = MutableStateFlow(checkPermissions(application))

    val uiState: StateFlow<MainUiState> = combine(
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
    }

    fun refreshPermissions(context: Context = getApplication()) {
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

    fun setSourceLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setSourceLanguage(code) }
    }

    fun setTargetLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setTargetLanguage(code) }
    }

    fun setOcrScript(script: OcrScript) {
        viewModelScope.launch { settingsRepo.setOcrScript(script) }
    }

    fun setEngineMode(mode: TranslationEngineMode) {
        viewModelScope.launch { settingsRepo.setEngineMode(mode) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepo.setOverlayOpacity(opacity) }
    }

    fun setAdaptiveContrast(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAdaptiveContrast(enabled) }
    }

    fun setContinuousIntervalMs(intervalMs: Long) {
        viewModelScope.launch { settingsRepo.setContinuousIntervalMs(intervalMs) }
    }

    fun setBatterySaverFrameDiff(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBatterySaverFrameDiff(enabled) }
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
        return PermissionStatus(
            canDrawOverlays = canOverlay,
            hasNotificationPermission = hasNotif
        )
    }
}
