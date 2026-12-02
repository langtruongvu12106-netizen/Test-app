package com.example.data.model

import android.graphics.Color
import android.graphics.Rect

enum class TranslationMode {
    ONCE,
    REGION,
    CONTINUOUS
}

enum class OcrScript(val badge: String) {
    LATIN("LATIN"),
    JAPANESE("JP"),
    KOREAN("KR"),
    CHINESE("ZH")
}

enum class TranslationEngineMode {
    ON_DEVICE_FIRST,
    ON_DEVICE_ONLY,
    ONLINE_ONLY
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppLanguage {
    SYSTEM,
    VI,
    EN
}

enum class OverlayFontOption {
    GOOGLE_SANS,
    ROBOTO,
    JETBRAINS_MONO
}

enum class OverlayColorPreset(
    val fixedBgArgb: Int?,
    val fixedFgArgb: Int?
) {
    AUTO_THEME(null, null),
    DARK_SLATE(Color.rgb(19, 24, 36), Color.rgb(241, 245, 249)),
    WARM_CREAM(Color.rgb(253, 248, 238), Color.rgb(30, 27, 24)),
    GOOGLE_BLUE(Color.rgb(26, 115, 232), Color.WHITE),
    AMBER_PAPER(Color.rgb(254, 243, 199), Color.rgb(69, 26, 3))
}

enum class BubbleSizeOption(val sizeDp: Int) {
    SMALL(46),
    MEDIUM(56),
    LARGE(66)
}

enum class BubbleDefaultPosition {
    RIGHT_MIDDLE,
    LEFT_MIDDLE,
    RIGHT_TOP,
    RIGHT_BOTTOM
}

enum class TranslationSessionState {
    IDLE,
    REQUESTING_PERMISSION,
    SELECTING_REGION,
    CAPTURING,
    TRANSLATING,
    SHOWING_OVERLAY,
    PAUSED,
    ERROR
}

data class LanguageOption(
    val code: String,
    val displayNameVi: String,
    val displayNameEn: String,
    val nativeLabel: String,
    val mlKitCode: String?
) {
    fun label(isEnglish: Boolean): String = if (isEnglish) displayNameEn else displayNameVi
}

data class TranslatedBlock(
    val id: String,
    val originalText: String,
    val translatedText: String,
    val boundingBox: Rect,
    val tiltDegrees: Float,
    val estimatedTextSizePx: Float,
    val backgroundColorArgb: Int,
    val textColorArgb: Int,
    val detectedLanguageCode: String,
    val engineUsed: String
)

data class OverlaySessionSnapshot(
    val state: TranslationSessionState = TranslationSessionState.IDLE,
    val mode: TranslationMode = TranslationMode.ONCE,
    val isBubbleRunning: Boolean = false,
    val isPaused: Boolean = false,
    val hasActiveProjection: Boolean = false,
    val lastLatencyMs: Long = 0L,
    val blockCount: Int = 0,
    val detectedSourceLang: String? = null,
    val activeEngineLabel: String = "ML Kit",
    val errorMessage: String? = null,
    val skippedUnchangedFrames: Int = 0
)

data class AppSettings(
    // Language
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val sourceLanguageCode: String = "auto",
    val targetLanguageCode: String = "vi",
    val ocrScript: OcrScript = OcrScript.LATIN,

    // Appearance (Material You + Theme)
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val amoledBlack: Boolean = false,
    val overlayOpacity: Float = 0.90f,
    val overlayFontSizeScale: Float = 1.0f,
    val overlayFont: OverlayFontOption = OverlayFontOption.GOOGLE_SANS,
    val overlayColorPreset: OverlayColorPreset = OverlayColorPreset.AUTO_THEME,
    val adaptiveContrast: Boolean = true,

    // Floating Bubble
    val bubbleSize: BubbleSizeOption = BubbleSizeOption.MEDIUM,
    val bubbleOpacity: Float = 0.94f,
    val bubbleDefaultPosition: BubbleDefaultPosition = BubbleDefaultPosition.RIGHT_MIDDLE,
    val bubbleAutoHide: Boolean = true,
    val bubbleSnapToEdge: Boolean = true,

    // Translation
    val translationMode: TranslationMode = TranslationMode.ONCE,
    val continuousIntervalMs: Long = 2500L,
    val batterySaverFrameDiff: Boolean = true,
    val minTextLength: Int = 2,
    val engineMode: TranslationEngineMode = TranslationEngineMode.ON_DEVICE_FIRST,

    // History & Privacy
    val saveHistoryEnabled: Boolean = true,
    val excludedPackages: Set<String> = emptySet()
)

data class LanguageModelStatus(
    val languageCode: String,
    val displayNameVi: String,
    val displayNameEn: String,
    val nativeLabel: String,
    val isDownloaded: Boolean,
    val isDownloading: Boolean = false,
    val errorMessage: String? = null
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String
)

object SupportedLanguages {
    const val AUTO_CODE = "auto"

    val all: List<LanguageOption> = listOf(
        LanguageOption("auto", "Tự phát hiện ngôn ngữ", "Detect language", "Auto", null),
        LanguageOption("vi", "Tiếng Việt", "Vietnamese", "Tiếng Việt", "vi"),
        LanguageOption("en", "Tiếng Anh", "English", "English", "en"),
        LanguageOption("ja", "Tiếng Nhật", "Japanese", "日本語", "ja"),
        LanguageOption("ko", "Tiếng Hàn", "Korean", "한국어", "ko"),
        LanguageOption("zh", "Tiếng Trung", "Chinese", "中文", "zh"),
        LanguageOption("fr", "Tiếng Pháp", "French", "Français", "fr"),
        LanguageOption("de", "Tiếng Đức", "German", "Deutsch", "de"),
        LanguageOption("es", "Tiếng Tây Ban Nha", "Spanish", "Español", "es"),
        LanguageOption("th", "Tiếng Thái", "Thai", "ไทย", "th"),
        LanguageOption("ru", "Tiếng Nga", "Russian", "Русский", "ru"),
        LanguageOption("id", "Tiếng Indonesia", "Indonesian", "Bahasa Indonesia", "id")
    )

    val targetOptions: List<LanguageOption> = all.filter { it.code != AUTO_CODE }

    val offlinePackOptions: List<LanguageOption> = all.filter { it.mlKitCode != null }

    fun displayNameFor(code: String, isEnglish: Boolean = false): String {
        val normalized = code.lowercase().substringBefore("-")
        val option = all.firstOrNull { it.code == normalized } ?: return normalized.uppercase()
        return option.label(isEnglish)
    }
}
