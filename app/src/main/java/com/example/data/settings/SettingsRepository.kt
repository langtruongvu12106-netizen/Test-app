package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.OcrScript
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "screentrans_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SOURCE_LANG = stringPreferencesKey("source_language_code")
        val TARGET_LANG = stringPreferencesKey("target_language_code")
        val OCR_SCRIPT = stringPreferencesKey("ocr_script")
        val TRANSLATION_MODE = stringPreferencesKey("translation_mode")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val ADAPTIVE_CONTRAST = booleanPreferencesKey("adaptive_contrast")
        val CONTINUOUS_INTERVAL_MS = longPreferencesKey("continuous_interval_ms")
        val BATTERY_SAVER_DIFF = booleanPreferencesKey("battery_saver_frame_diff")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            sourceLanguageCode = prefs[Keys.SOURCE_LANG] ?: "auto",
            targetLanguageCode = prefs[Keys.TARGET_LANG] ?: "vi",
            ocrScript = prefs[Keys.OCR_SCRIPT]?.let { raw ->
                OcrScript.entries.firstOrNull { it.name == raw }
            } ?: OcrScript.LATIN,
            translationMode = prefs[Keys.TRANSLATION_MODE]?.let { raw ->
                TranslationMode.entries.firstOrNull { it.name == raw }
            } ?: TranslationMode.ONCE,
            engineMode = prefs[Keys.ENGINE_MODE]?.let { raw ->
                TranslationEngineMode.entries.firstOrNull { it.name == raw }
            } ?: TranslationEngineMode.ON_DEVICE_FIRST,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.88f).coerceIn(0.35f, 0.98f),
            adaptiveContrast = prefs[Keys.ADAPTIVE_CONTRAST] ?: true,
            continuousIntervalMs = (prefs[Keys.CONTINUOUS_INTERVAL_MS] ?: 2500L).coerceIn(1200L, 8000L),
            batterySaverFrameDiff = prefs[Keys.BATTERY_SAVER_DIFF] ?: true
        )
    }

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun setSourceLanguage(code: String) {
        context.settingsDataStore.edit { it[Keys.SOURCE_LANG] = code }
    }

    suspend fun setTargetLanguage(code: String) {
        context.settingsDataStore.edit { it[Keys.TARGET_LANG] = code }
    }

    suspend fun setOcrScript(script: OcrScript) {
        context.settingsDataStore.edit { it[Keys.OCR_SCRIPT] = script.name }
    }

    suspend fun setTranslationMode(mode: TranslationMode) {
        context.settingsDataStore.edit { it[Keys.TRANSLATION_MODE] = mode.name }
    }

    suspend fun setEngineMode(engineMode: TranslationEngineMode) {
        context.settingsDataStore.edit { it[Keys.ENGINE_MODE] = engineMode.name }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        context.settingsDataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 0.98f) }
    }

    suspend fun setAdaptiveContrast(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ADAPTIVE_CONTRAST] = enabled }
    }

    suspend fun setContinuousIntervalMs(intervalMs: Long) {
        context.settingsDataStore.edit {
            it[Keys.CONTINUOUS_INTERVAL_MS] = intervalMs.coerceIn(1200L, 8000L)
        }
    }

    suspend fun setBatterySaverFrameDiff(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BATTERY_SAVER_DIFF] = enabled }
    }
}
