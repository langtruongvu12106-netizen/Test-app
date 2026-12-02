package com.example.data.model

import android.graphics.Rect

enum class TranslationMode(val labelVi: String, val shortLabel: String) {
    ONCE("Dịch một lần", "1 lần"),
    REGION("Chọn vùng", "Vùng"),
    CONTINUOUS("Dịch liên tục", "Liên tục")
}

enum class OcrScript(val labelVi: String, val badge: String) {
    LATIN("Chữ Latin (Anh, Việt, Pháp, Đức…)", "LATIN"),
    JAPANESE("Tiếng Nhật (Kanji / Kana)", "JP"),
    KOREAN("Tiếng Hàn (Hangul)", "KR"),
    CHINESE("Tiếng Trung (Giản / Phồn thể)", "ZH")
}

enum class TranslationEngineMode(val labelVi: String, val descriptionVi: String) {
    ON_DEVICE_FIRST(
        "Ưu tiên ngoại tuyến (ML Kit → Google API)",
        "Dịch tức thì trên thiết bị bằng ML Kit, tự động chuyển sang Google Translate API nếu thiếu gói ngôn ngữ."
    ),
    ON_DEVICE_ONLY(
        "Chỉ ngoại tuyến (ML Kit On-Device)",
        "100% riêng tư, không cần mạng. Yêu cầu đã tải gói ngôn ngữ nguồn & đích."
    ),
    ONLINE_ONLY(
        "Google Translate API (Trực tuyến)",
        "Dùng Google Cloud Translation API khi cần độ chính xác cao với câu dài."
    )
}

enum class TranslationSessionState {
    IDLE,
    REQUESTING_PERMISSION,
    SELECTING_REGION,
    CAPTURING,
    TRANSLATING,
    SHOWING_OVERLAY,
    ERROR
}

data class LanguageOption(
    val code: String,
    val displayNameVi: String,
    val nativeLabel: String,
    val mlKitCode: String?
)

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
    val hasActiveProjection: Boolean = false,
    val lastLatencyMs: Long = 0L,
    val blockCount: Int = 0,
    val detectedSourceLang: String? = null,
    val activeEngineLabel: String = "ML Kit",
    val errorMessage: String? = null,
    val skippedUnchangedFrames: Int = 0
)

data class AppSettings(
    val sourceLanguageCode: String = "auto",
    val targetLanguageCode: String = "vi",
    val ocrScript: OcrScript = OcrScript.LATIN,
    val translationMode: TranslationMode = TranslationMode.ONCE,
    val engineMode: TranslationEngineMode = TranslationEngineMode.ON_DEVICE_FIRST,
    val overlayOpacity: Float = 0.88f,
    val adaptiveContrast: Boolean = true,
    val continuousIntervalMs: Long = 2500L,
    val batterySaverFrameDiff: Boolean = true
)

data class LanguageModelStatus(
    val languageCode: String,
    val displayNameVi: String,
    val nativeLabel: String,
    val isDownloaded: Boolean,
    val isDownloading: Boolean = false,
    val errorMessage: String? = null
)

object SupportedLanguages {
    const val AUTO_CODE = "auto"

    val all: List<LanguageOption> = listOf(
        LanguageOption("auto", "Tự phát hiện ngôn ngữ", "Auto Detect", null),
        LanguageOption("vi", "Tiếng Việt", "Tiếng Việt", "vi"),
        LanguageOption("en", "Tiếng Anh", "English", "en"),
        LanguageOption("ja", "Tiếng Nhật", "日本語", "ja"),
        LanguageOption("ko", "Tiếng Hàn", "한국어", "ko"),
        LanguageOption("zh", "Tiếng Trung", "中文", "zh"),
        LanguageOption("fr", "Tiếng Pháp", "Français", "fr"),
        LanguageOption("de", "Tiếng Đức", "Deutsch", "de"),
        LanguageOption("es", "Tiếng Tây Ban Nha", "Español", "es"),
        LanguageOption("th", "Tiếng Thái", "ไทย", "th"),
        LanguageOption("ru", "Tiếng Nga", "Русский", "ru"),
        LanguageOption("id", "Tiếng Indonesia", "Bahasa Indonesia", "id")
    )

    val targetOptions: List<LanguageOption> = all.filter { it.code != AUTO_CODE }

    val offlinePackOptions: List<LanguageOption> = all.filter { it.mlKitCode != null }

    fun displayNameFor(code: String): String {
        val normalized = code.lowercase().substringBefore("-")
        return all.firstOrNull { it.code == normalized }?.displayNameVi
            ?: normalized.uppercase()
    }
}
