package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.BubbleDefaultPosition
import com.example.data.model.BubbleSizeOption
import com.example.data.model.OcrScript
import com.example.data.model.OverlayColorPreset
import com.example.data.model.OverlayFontOption
import com.example.data.model.ThemeMode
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
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val SOURCE_LANG = stringPreferencesKey("source_language_code")
        val TARGET_LANG = stringPreferencesKey("target_language_code")
        val OCR_SCRIPT = stringPreferencesKey("ocr_script")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_FONT_SIZE_SCALE = floatPreferencesKey("overlay_font_size_scale")
        val OVERLAY_FONT = stringPreferencesKey("overlay_font")
        val OVERLAY_COLOR_PRESET = stringPreferencesKey("overlay_color_preset")
        val ADAPTIVE_CONTRAST = booleanPreferencesKey("adaptive_contrast")

        val BUBBLE_SIZE = stringPreferencesKey("bubble_size")
        val BUBBLE_OPACITY = floatPreferencesKey("bubble_opacity")
        val BUBBLE_DEFAULT_POS = stringPreferencesKey("bubble_default_pos")
        val BUBBLE_AUTO_HIDE = booleanPreferencesKey("bubble_auto_hide")
        val BUBBLE_SNAP_EDGE = booleanPreferencesKey("bubble_snap_edge")

        val TRANSLATION_MODE = stringPreferencesKey("translation_mode")
        val CONTINUOUS_INTERVAL_MS = longPreferencesKey("continuous_interval_ms")
        val BATTERY_SAVER_DIFF = booleanPreferencesKey("battery_saver_frame_diff")
        val MIN_TEXT_LENGTH = intPreferencesKey("min_text_length")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")

        val SAVE_HISTORY_ENABLED = booleanPreferencesKey("save_history_enabled")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            appLanguage = enumValueOrDefault(prefs[Keys.APP_LANGUAGE], AppLanguage.SYSTEM),
            sourceLanguageCode = prefs[Keys.SOURCE_LANG] ?: "auto",
            targetLanguageCode = prefs[Keys.TARGET_LANG] ?: "vi",
            ocrScript = enumValueOrDefault(prefs[Keys.OCR_SCRIPT], OcrScript.LATIN),
            themeMode = enumValueOrDefault(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.90f).coerceIn(0.35f, 0.98f),
            overlayFontSizeScale = (prefs[Keys.OVERLAY_FONT_SIZE_SCALE] ?: 1.0f).coerceIn(0.75f, 1.45f),
            overlayFont = enumValueOrDefault(prefs[Keys.OVERLAY_FONT], OverlayFontOption.GOOGLE_SANS),
            overlayColorPreset = enumValueOrDefault(
                prefs[Keys.OVERLAY_COLOR_PRESET],
                OverlayColorPreset.AUTO_THEME
            ),
            adaptiveContrast = prefs[Keys.ADAPTIVE_CONTRAST] ?: true,
            bubbleSize = enumValueOrDefault(prefs[Keys.BUBBLE_SIZE], BubbleSizeOption.MEDIUM),
            bubbleOpacity = (prefs[Keys.BUBBLE_OPACITY] ?: 0.94f).coerceIn(0.40f, 1.0f),
            bubbleDefaultPosition = enumValueOrDefault(
                prefs[Keys.BUBBLE_DEFAULT_POS],
                BubbleDefaultPosition.RIGHT_MIDDLE
            ),
            bubbleAutoHide = prefs[Keys.BUBBLE_AUTO_HIDE] ?: true,
            bubbleSnapToEdge = prefs[Keys.BUBBLE_SNAP_EDGE] ?: true,
            translationMode = enumValueOrDefault(prefs[Keys.TRANSLATION_MODE], TranslationMode.ONCE),
            continuousIntervalMs = (prefs[Keys.CONTINUOUS_INTERVAL_MS] ?: 2500L).coerceIn(1200L, 8000L),
            batterySaverFrameDiff = prefs[Keys.BATTERY_SAVER_DIFF] ?: true,
            minTextLength = (prefs[Keys.MIN_TEXT_LENGTH] ?: 2).coerceIn(1, 15),
            engineMode = enumValueOrDefault(prefs[Keys.ENGINE_MODE], TranslationEngineMode.ON_DEVICE_FIRST),
            saveHistoryEnabled = prefs[Keys.SAVE_HISTORY_ENABLED] ?: true,
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet()
        )
    }

    suspend fun currentSettings(): AppSettings = settingsFlow.first()

    suspend fun setAppLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setSourceLanguage(code: String) {
        context.settingsDataStore.edit { it[Keys.SOURCE_LANG] = code }
    }

    suspend fun setTargetLanguage(code: String) {
        context.settingsDataStore.edit { it[Keys.TARGET_LANG] = code }
    }

    suspend fun setOcrScript(script: OcrScript) {
        context.settingsDataStore.edit { it[Keys.OCR_SCRIPT] = script.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        context.settingsDataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 0.98f) }
    }

    suspend fun setOverlayFontSizeScale(scale: Float) {
        context.settingsDataStore.edit {
            it[Keys.OVERLAY_FONT_SIZE_SCALE] = scale.coerceIn(0.75f, 1.45f)
        }
    }

    suspend fun setOverlayFont(font: OverlayFontOption) {
        context.settingsDataStore.edit { it[Keys.OVERLAY_FONT] = font.name }
    }

    suspend fun setOverlayColorPreset(preset: OverlayColorPreset) {
        context.settingsDataStore.edit { it[Keys.OVERLAY_COLOR_PRESET] = preset.name }
    }

    suspend fun setAdaptiveContrast(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ADAPTIVE_CONTRAST] = enabled }
    }

    suspend fun setBubbleSize(size: BubbleSizeOption) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_SIZE] = size.name }
    }

    suspend fun setBubbleOpacity(opacity: Float) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_OPACITY] = opacity.coerceIn(0.40f, 1.0f) }
    }

    suspend fun setBubbleDefaultPosition(position: BubbleDefaultPosition) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_DEFAULT_POS] = position.name }
    }

    suspend fun setBubbleAutoHide(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_AUTO_HIDE] = enabled }
    }

    suspend fun setBubbleSnapToEdge(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BUBBLE_SNAP_EDGE] = enabled }
    }

    suspend fun setTranslationMode(mode: TranslationMode) {
        context.settingsDataStore.edit { it[Keys.TRANSLATION_MODE] = mode.name }
    }

    suspend fun setContinuousIntervalMs(intervalMs: Long) {
        context.settingsDataStore.edit {
            it[Keys.CONTINUOUS_INTERVAL_MS] = intervalMs.coerceIn(1200L, 8000L)
        }
    }

    suspend fun setBatterySaverFrameDiff(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BATTERY_SAVER_DIFF] = enabled }
    }

    suspend fun setMinTextLength(minLength: Int) {
        context.settingsDataStore.edit { it[Keys.MIN_TEXT_LENGTH] = minLength.coerceIn(1, 15) }
    }

    suspend fun setEngineMode(engineMode: TranslationEngineMode) {
        context.settingsDataStore.edit { it[Keys.ENGINE_MODE] = engineMode.name }
    }

    suspend fun setSaveHistoryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SAVE_HISTORY_ENABLED] = enabled }
    }

    suspend fun toggleExcludedPackage(packageName: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_PACKAGES]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(packageName)) {
                current.remove(packageName)
            }
            prefs[Keys.EXCLUDED_PACKAGES] = current
        }
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }
}
