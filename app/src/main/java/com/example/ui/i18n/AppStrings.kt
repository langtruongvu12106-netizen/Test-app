package com.example.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.model.AppLanguage
import java.util.Locale

data class AppStrings(
    val isEnglish: Boolean,
    val appName: String,
    val navTranslate: String,
    val navHistory: String,
    val navSettings: String,
    val navGuide: String,

    // Home
    val heroBadge: String,
    val heroTitle: String,
    val heroSubtitle: String,
    val enableBubble: String,
    val disableBubble: String,
    val grantOverlay: String,
    val quickCapture: String,
    val hideOverlay: String,
    val modeSectionTitle: String,
    val modeOnceTitle: String,
    val modeOnceDesc: String,
    val modeRegionTitle: String,
    val modeRegionDesc: String,
    val modeContinuousTitle: String,
    val modeContinuousDesc: String,
    val permSectionTitle: String,
    val permOverlayTitle: String,
    val permOverlayDesc: String,
    val permNotifTitle: String,
    val permNotifDesc: String,
    val permProjectionTitle: String,
    val permProjectionDesc: String,
    val granted: String,
    val missing: String,
    val grantBtn: String,
    val askPerSession: String,
    val latencyLabel: String,
    val blocksLabel: String,
    val engineLabel: String,
    val recentBlocksTitle: String,
    val swapLanguages: String,

    // History
    val historyTitle: String,
    val historySearchHint: String,
    val historyClearAll: String,
    val historyEmptyTitle: String,
    val historyEmptyDesc: String,
    val historyDisabledBanner: String,
    val copiedToast: String,

    // Settings Groups
    val settingsTitle: String,
    val groupLanguage: String,
    val groupAppearance: String,
    val groupBubble: String,
    val groupTranslation: String,
    val groupHistory: String,
    val groupPrivacy: String,
    val groupAbout: String,

    val settingAppLanguage: String,
    val settingSourceLanguage: String,
    val settingTargetLanguage: String,
    val settingOcrScript: String,
    val settingOfflinePacks: String,

    val settingThemeMode: String,
    val settingDynamicColor: String,
    val settingAmoledBlack: String,
    val settingOverlayOpacity: String,
    val settingOverlayFontSize: String,
    val settingOverlayFont: String,
    val settingOverlayColors: String,
    val settingAdaptiveContrast: String,

    val settingBubbleSize: String,
    val settingBubbleOpacity: String,
    val settingBubbleDefaultPos: String,
    val settingBubbleAutoHide: String,
    val settingBubbleSnapEdge: String,

    val settingContinuousMode: String,
    val settingContinuousInterval: String,
    val settingBatteryDiff: String,
    val settingMinTextLength: String,
    val settingEngineSource: String,

    val settingSaveHistory: String,
    val settingOpenHistory: String,

    val settingNoScreenshotsTitle: String,
    val settingNoScreenshotsDesc: String,
    val settingExcludedApps: String,
    val settingUsageAccessNeeded: String,

    val settingVersion: String,
    val settingPermGuide: String,
    val settingExportLogs: String,

    // Guide
    val guideHeader: String
)

val VietnameseStrings = AppStrings(
    isEnglish = false,
    appName = "ScreenTrans",
    navTranslate = "Dịch",
    navHistory = "Lịch sử",
    navSettings = "Cài đặt",
    navGuide = "Hướng dẫn",

    heroBadge = "ANDROID 15 • MATERIAL YOU",
    heroTitle = "Dịch màn hình tức thì, giữ nguyên bố cục",
    heroSubtitle = "Chạm nút nổi để quét toàn màn hình hoặc chọn vùng. Bấm vào từng khối chữ dịch để xem bản gốc và sao chép.",
    enableBubble = "Bật nút nổi dịch màn hình",
    disableBubble = "Tắt nút nổi",
    grantOverlay = "Cấp quyền hiển thị trên ứng dụng khác",
    quickCapture = "Chụp & dịch ngay",
    hideOverlay = "Ẩn lớp dịch",
    modeSectionTitle = "Chế độ quét từ nút nổi",
    modeOnceTitle = "Dịch một lần",
    modeOnceDesc = "Chạm để chụp 1 khung hình, dịch và giải phóng MediaProjection ngay.",
    modeRegionTitle = "Chọn vùng",
    modeRegionDesc = "Kéo khung khoanh vùng văn bản cụ thể trên màn hình.",
    modeContinuousTitle = "Dịch liên tục",
    modeContinuousDesc = "Tự động dịch theo chu kỳ, bỏ qua khi nội dung không đổi để tiết kiệm pin.",
    permSectionTitle = "Quyền hệ thống Android 15",
    permOverlayTitle = "Hiển thị trên ứng dụng khác",
    permOverlayDesc = "Cho phép vẽ nút nổi và khung bản dịch chồng lên màn hình.",
    permNotifTitle = "Thông báo Foreground Service",
    permNotifDesc = "Bắt buộc khi dịch vụ MediaProjection đang chạy.",
    permProjectionTitle = "Quyền chụp màn hình (MediaProjection)",
    permProjectionDesc = "Android 15 hỏi xác nhận mỗi phiên chụp để bảo vệ riêng tư.",
    granted = "Đã cấp",
    missing = "Chưa cấp",
    grantBtn = "Cấp",
    askPerSession = "Hỏi mỗi phiên",
    latencyLabel = "Độ trễ",
    blocksLabel = "Khối chữ",
    engineLabel = "Bộ dịch",
    recentBlocksTitle = "Khối chữ vừa dịch (chạm để sao chép)",
    swapLanguages = "Đổi ngôn ngữ nguồn và đích",

    historyTitle = "Lịch sử dịch",
    historySearchHint = "Tìm theo bản gốc hoặc bản dịch…",
    historyClearAll = "Xóa tất cả",
    historyEmptyTitle = "Chưa có lịch sử dịch",
    historyEmptyDesc = "Các khối văn bản bạn dịch từ màn hình sẽ hiển thị tại đây để tra cứu và sao chép lại.",
    historyDisabledBanner = "Lưu lịch sử đang tắt. Bật lại trong Cài đặt → Lịch sử để ghi lại bản dịch.",
    copiedToast = "Đã sao chép",

    settingsTitle = "Cài đặt",
    groupLanguage = "Ngôn ngữ",
    groupAppearance = "Giao diện",
    groupBubble = "Nút nổi",
    groupTranslation = "Dịch",
    groupHistory = "Lịch sử",
    groupPrivacy = "Quyền riêng tư",
    groupAbout = "Giới thiệu",

    settingAppLanguage = "Ngôn ngữ giao diện",
    settingSourceLanguage = "Ngôn ngữ nguồn",
    settingTargetLanguage = "Ngôn ngữ đích",
    settingOcrScript = "Bộ ký tự nhận diện OCR",
    settingOfflinePacks = "Quản lý & tải gói ngoại tuyến",

    settingThemeMode = "Chế độ Sáng / Tối",
    settingDynamicColor = "Màu động Material You (theo hình nền)",
    settingAmoledBlack = "Chế độ AMOLED đen thuần",
    settingOverlayOpacity = "Độ trong suốt nền overlay",
    settingOverlayFontSize = "Tỷ lệ cỡ chữ overlay",
    settingOverlayFont = "Font chữ hiển thị",
    settingOverlayColors = "Màu nền & màu chữ bản dịch",
    settingAdaptiveContrast = "Tự cân bằng tương phản nền phức tạp",

    settingBubbleSize = "Kích thước nút nổi",
    settingBubbleOpacity = "Độ mờ nút nổi",
    settingBubbleDefaultPos = "Vị trí mặc định",
    settingBubbleAutoHide = "Tự làm mờ khi không dùng (5 giây)",
    settingBubbleSnapEdge = "Tự dính cạnh màn hình",

    settingContinuousMode = "Chế độ dịch liên tục",
    settingContinuousInterval = "Khoảng cách giữa các lần dịch",
    settingBatteryDiff = "Tiết kiệm pin (bỏ qua khung đứng yên)",
    settingMinTextLength = "Loại bỏ khối chữ quá ngắn",
    settingEngineSource = "Nguồn dịch",

    settingSaveHistory = "Lưu lịch sử dịch trên thiết bị",
    settingOpenHistory = "Xem & quản lý lịch sử",

    settingNoScreenshotsTitle = "Không lưu ảnh chụp màn hình",
    settingNoScreenshotsDesc = "Ảnh chụp chỉ xử lý trên RAM và gọi bitmap.recycle() ngay sau khi OCR xong, không ghi ra bộ nhớ.",
    settingExcludedApps = "Danh sách ứng dụng bị loại trừ",
    settingUsageAccessNeeded = "Cần cấp quyền Truy cập sử dụng (Usage Access) để tự tạm dừng khi mở app loại trừ.",

    settingVersion = "Phiên bản ứng dụng",
    settingPermGuide = "Hướng dẫn cấp quyền & xử lý lỗi",
    settingExportLogs = "Xuất nhật ký lỗi (.txt)",

    guideHeader = "Kiến trúc Android 15 & Các lỗi thường gặp"
)

val EnglishStrings = AppStrings(
    isEnglish = true,
    appName = "ScreenTrans",
    navTranslate = "Translate",
    navHistory = "History",
    navSettings = "Settings",
    navGuide = "Guide",

    heroBadge = "ANDROID 15 • MATERIAL YOU",
    heroTitle = "Instant on-screen translation matching layout",
    heroSubtitle = "Tap the floating bubble to translate full screen or a selected region. Tap any translated block to inspect original text or copy.",
    enableBubble = "Enable floating bubble",
    disableBubble = "Stop floating bubble",
    grantOverlay = "Grant Display over other apps",
    quickCapture = "Capture & translate now",
    hideOverlay = "Hide overlay",
    modeSectionTitle = "Floating bubble capture mode",
    modeOnceTitle = "Single translate",
    modeOnceDesc = "Capture one frame, translate, and release MediaProjection immediately.",
    modeRegionTitle = "Region select",
    modeRegionDesc = "Drag a selection box over a specific area on screen.",
    modeContinuousTitle = "Continuous",
    modeContinuousDesc = "Auto-scan periodically and skip unchanged frames to save battery.",
    permSectionTitle = "Android 15 Permissions",
    permOverlayTitle = "Display over other apps",
    permOverlayDesc = "Required to draw the floating bubble and translated overlay blocks.",
    permNotifTitle = "Foreground service notifications",
    permNotifDesc = "Required while MediaProjection foreground service is active.",
    permProjectionTitle = "Screen capture (MediaProjection)",
    permProjectionDesc = "Android 15 asks confirmation per session to protect privacy.",
    granted = "Granted",
    missing = "Missing",
    grantBtn = "Grant",
    askPerSession = "Per session",
    latencyLabel = "Latency",
    blocksLabel = "Blocks",
    engineLabel = "Engine",
    recentBlocksTitle = "Latest translated blocks (tap to copy)",
    swapLanguages = "Swap source and target languages",

    historyTitle = "Translation history",
    historySearchHint = "Search original or translated text…",
    historyClearAll = "Clear all",
    historyEmptyTitle = "No history yet",
    historyEmptyDesc = "Translated screen blocks will appear here for quick search and copying.",
    historyDisabledBanner = "History saving is off. Enable it in Settings → History to record translations.",
    copiedToast = "Copied",

    settingsTitle = "Settings",
    groupLanguage = "Languages",
    groupAppearance = "Appearance",
    groupBubble = "Floating Bubble",
    groupTranslation = "Translation",
    groupHistory = "History",
    groupPrivacy = "Privacy",
    groupAbout = "About",

    settingAppLanguage = "App interface language",
    settingSourceLanguage = "Source language",
    settingTargetLanguage = "Target language",
    settingOcrScript = "OCR recognition script",
    settingOfflinePacks = "Manage & download offline packs",

    settingThemeMode = "Theme mode",
    settingDynamicColor = "Material You dynamic color",
    settingAmoledBlack = "Pure AMOLED black",
    settingOverlayOpacity = "Overlay background opacity",
    settingOverlayFontSize = "Overlay font size scale",
    settingOverlayFont = "Display font",
    settingOverlayColors = "Overlay background & text colors",
    settingAdaptiveContrast = "Adaptive contrast on busy backgrounds",

    settingBubbleSize = "Bubble size",
    settingBubbleOpacity = "Bubble opacity",
    settingBubbleDefaultPos = "Default position",
    settingBubbleAutoHide = "Auto-dim when idle (5s)",
    settingBubbleSnapEdge = "Snap to screen edge",

    settingContinuousMode = "Continuous translation mode",
    settingContinuousInterval = "Scan interval",
    settingBatteryDiff = "Battery saver (skip static frames)",
    settingMinTextLength = "Filter out short text blocks",
    settingEngineSource = "Translation engine",

    settingSaveHistory = "Save translation history locally",
    settingOpenHistory = "View & manage history",

    settingNoScreenshotsTitle = "Zero screenshot storage",
    settingNoScreenshotsDesc = "Captures stay in RAM only and bitmap.recycle() runs immediately after OCR; nothing is saved to disk.",
    settingExcludedApps = "Excluded apps list",
    settingUsageAccessNeeded = "Usage Access permission is required to auto-pause when excluded apps open.",

    settingVersion = "App version",
    settingPermGuide = "Permissions & troubleshooting guide",
    settingExportLogs = "Export diagnostic error logs (.txt)",

    guideHeader = "Android 15 Architecture & Common Issues"
)

fun resolveAppStrings(language: AppLanguage): AppStrings {
    return when (language) {
        AppLanguage.VI -> VietnameseStrings
        AppLanguage.EN -> EnglishStrings
        AppLanguage.SYSTEM -> {
            if (Locale.getDefault().language.equals("vi", ignoreCase = true)) {
                VietnameseStrings
            } else {
                EnglishStrings
            }
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf { VietnameseStrings }
