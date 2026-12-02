package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.AppLanguage
import com.example.data.model.BubbleDefaultPosition
import com.example.data.model.BubbleSizeOption
import com.example.data.model.OcrScript
import com.example.data.model.OverlayColorPreset
import com.example.data.model.OverlayFontOption
import com.example.data.model.SupportedLanguages
import com.example.data.model.ThemeMode
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationMode
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.viewmodel.MainUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onAppLanguageChange: (AppLanguage) -> Unit,
    onSourceLanguageChange: (String) -> Unit,
    onTargetLanguageChange: (String) -> Unit,
    onOcrScriptChange: (OcrScript) -> Unit,
    onDownloadPack: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onRefreshPacks: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onOverlayFontSizeScaleChange: (Float) -> Unit,
    onOverlayFontChange: (OverlayFontOption) -> Unit,
    onOverlayColorPresetChange: (OverlayColorPreset) -> Unit,
    onAdaptiveContrastChange: (Boolean) -> Unit,
    onBubbleSizeChange: (BubbleSizeOption) -> Unit,
    onBubbleOpacityChange: (Float) -> Unit,
    onBubbleDefaultPosChange: (BubbleDefaultPosition) -> Unit,
    onBubbleAutoHideChange: (Boolean) -> Unit,
    onBubbleSnapEdgeChange: (Boolean) -> Unit,
    onTranslationModeChange: (TranslationMode) -> Unit,
    onContinuousIntervalChange: (Long) -> Unit,
    onBatterySaverDiffChange: (Boolean) -> Unit,
    onMinTextLengthChange: (Int) -> Unit,
    onEngineModeChange: (TranslationEngineMode) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onNavigateToHistory: () -> Unit,
    onToggleExcludedPackage: (String) -> Unit,
    onNavigateToGuide: () -> Unit,
    onExportLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val settings = uiState.settings
    val isEn = strings.isEnglish

    var showOfflineSheet by remember { mutableStateOf(false) }
    var showExcludedAppsSheet by remember { mutableStateOf(false) }

    if (showOfflineSheet) {
        OfflinePacksBottomSheet(
            models = uiState.languageModels,
            isEnglish = isEn,
            onDownload = onDownloadPack,
            onDelete = onDeletePack,
            onRefresh = onRefreshPacks,
            onDismiss = { showOfflineSheet = false }
        )
    }

    if (showExcludedAppsSheet) {
        ExcludedAppsBottomSheet(
            installedApps = uiState.installedApps,
            excludedPackages = settings.excludedPackages,
            hasUsageAccess = uiState.permissions.hasUsageStatsAccess,
            isEnglish = isEn,
            onTogglePackage = onToggleExcludedPackage,
            onDismiss = { showExcludedAppsSheet = false }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. NGÔN NGỮ
            item {
                SettingsGroupCard(title = strings.groupLanguage, icon = Icons.Filled.Language) {
                    Text(strings.settingAppLanguage, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.appLanguage == lang,
                                onClick = { onAppLanguageChange(lang) },
                                label = {
                                    Text(
                                        when (lang) {
                                            AppLanguage.SYSTEM -> if (isEn) "System" else "Hệ thống"
                                            AppLanguage.VI -> "Tiếng Việt"
                                            AppLanguage.EN -> "English"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("app_lang_${lang.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Text(
                        text = "${strings.settingSourceLanguage}: ${SupportedLanguages.displayNameFor(settings.sourceLanguageCode, isEn)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto", "en", "ja", "ko", "zh", "fr").forEach { code ->
                            FilterChip(
                                selected = settings.sourceLanguageCode == code,
                                onClick = { onSourceLanguageChange(code) },
                                label = { Text(SupportedLanguages.displayNameFor(code, isEn)) }
                            )
                        }
                    }

                    Text(
                        text = "${strings.settingTargetLanguage}: ${SupportedLanguages.displayNameFor(settings.targetLanguageCode, isEn)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("vi", "en", "ja", "ko", "zh").forEach { code ->
                            FilterChip(
                                selected = settings.targetLanguageCode == code,
                                onClick = { onTargetLanguageChange(code) },
                                label = { Text(SupportedLanguages.displayNameFor(code, isEn)) }
                            )
                        }
                    }

                    Text(strings.settingOcrScript, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OcrScript.entries.forEach { script ->
                            FilterChip(
                                selected = settings.ocrScript == script,
                                onClick = { onOcrScriptChange(script) },
                                label = { Text(script.badge) }
                            )
                        }
                    }

                    val downloadedCount = uiState.languageModels.count { it.isDownloaded }
                    SettingsNavigationRow(
                        title = strings.settingOfflinePacks,
                        subtitle = if (isEn) {
                            "$downloadedCount packs downloaded"
                        } else {
                            "Đã tải $downloadedCount gói ngoại tuyến"
                        },
                        onClick = { showOfflineSheet = true }
                    )
                }
            }

            // 2. GIAO DIỆN
            item {
                SettingsGroupCard(title = strings.groupAppearance, icon = Icons.Filled.Palette) {
                    OverlayLivePreview(
                        opacity = settings.overlayOpacity,
                        fontScale = settings.overlayFontSizeScale,
                        preset = settings.overlayColorPreset
                    )

                    Text(strings.settingThemeMode, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> if (isEn) "System" else "Hệ thống"
                                            ThemeMode.LIGHT -> if (isEn) "Light" else "Sáng"
                                            ThemeMode.DARK -> if (isEn) "Dark" else "Tối"
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = strings.settingDynamicColor,
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        testTag = "dynamic_color_switch"
                    )

                    SettingsSwitchRow(
                        title = strings.settingAmoledBlack,
                        checked = settings.amoledBlack,
                        onCheckedChange = onAmoledBlackChange,
                        testTag = "amoled_black_switch"
                    )

                    SliderRow(
                        title = strings.settingOverlayOpacity,
                        valueText = "${(settings.overlayOpacity * 100).roundToInt()}%",
                        value = settings.overlayOpacity,
                        range = 0.35f..0.98f,
                        onValueChange = onOpacityChange
                    )

                    SliderRow(
                        title = strings.settingOverlayFontSize,
                        valueText = "${(settings.overlayFontSizeScale * 100).roundToInt()}%",
                        value = settings.overlayFontSizeScale,
                        range = 0.75f..1.45f,
                        onValueChange = onOverlayFontSizeScaleChange
                    )

                    Text(strings.settingOverlayFont, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayFontOption.entries.forEach { font ->
                            FilterChip(
                                selected = settings.overlayFont == font,
                                onClick = { onOverlayFontChange(font) },
                                label = {
                                    Text(
                                        when (font) {
                                            OverlayFontOption.GOOGLE_SANS -> "Google Sans"
                                            OverlayFontOption.ROBOTO -> "Roboto"
                                            OverlayFontOption.JETBRAINS_MONO -> "Mono"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    Text(strings.settingOverlayColors, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverlayColorPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.overlayColorPreset == preset,
                                onClick = { onOverlayColorPresetChange(preset) },
                                label = {
                                    Text(
                                        when (preset) {
                                            OverlayColorPreset.AUTO_THEME -> if (isEn) "Auto" else "Tự động"
                                            OverlayColorPreset.DARK_SLATE -> if (isEn) "Slate" else "Tối Slate"
                                            OverlayColorPreset.WARM_CREAM -> if (isEn) "Cream" else "Kem sáng"
                                            OverlayColorPreset.GOOGLE_BLUE -> "Google Blue"
                                            OverlayColorPreset.AMBER_PAPER -> if (isEn) "Amber" else "Giấy vàng"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = strings.settingAdaptiveContrast,
                        checked = settings.adaptiveContrast,
                        onCheckedChange = onAdaptiveContrastChange,
                        testTag = "adaptive_contrast_switch"
                    )
                }
            }

            // 3. NÚT NỔI
            item {
                SettingsGroupCard(title = strings.groupBubble, icon = Icons.Filled.RadioButtonChecked) {
                    Text(strings.settingBubbleSize, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BubbleSizeOption.entries.forEach { size ->
                            FilterChip(
                                selected = settings.bubbleSize == size,
                                onClick = { onBubbleSizeChange(size) },
                                label = {
                                    Text(
                                        when (size) {
                                            BubbleSizeOption.SMALL -> if (isEn) "Small" else "Nhỏ"
                                            BubbleSizeOption.MEDIUM -> if (isEn) "Medium" else "Vừa"
                                            BubbleSizeOption.LARGE -> if (isEn) "Large" else "Lớn"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    SliderRow(
                        title = strings.settingBubbleOpacity,
                        valueText = "${(settings.bubbleOpacity * 100).roundToInt()}%",
                        value = settings.bubbleOpacity,
                        range = 0.40f..1.0f,
                        onValueChange = onBubbleOpacityChange
                    )

                    Text(strings.settingBubbleDefaultPos, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BubbleDefaultPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = settings.bubbleDefaultPosition == pos,
                                onClick = { onBubbleDefaultPosChange(pos) },
                                label = {
                                    Text(
                                        when (pos) {
                                            BubbleDefaultPosition.RIGHT_MIDDLE -> if (isEn) "Right-Mid" else "Phải-Giữa"
                                            BubbleDefaultPosition.LEFT_MIDDLE -> if (isEn) "Left-Mid" else "Trái-Giữa"
                                            BubbleDefaultPosition.RIGHT_TOP -> if (isEn) "Right-Top" else "Phải-Trên"
                                            BubbleDefaultPosition.RIGHT_BOTTOM -> if (isEn) "Right-Bot" else "Phải-Dưới"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = strings.settingBubbleAutoHide,
                        checked = settings.bubbleAutoHide,
                        onCheckedChange = onBubbleAutoHideChange,
                        testTag = "bubble_autohide_switch"
                    )

                    SettingsSwitchRow(
                        title = strings.settingBubbleSnapEdge,
                        checked = settings.bubbleSnapToEdge,
                        onCheckedChange = onBubbleSnapEdgeChange,
                        testTag = "bubble_snap_switch"
                    )
                }
            }

            // 4. DỊCH
            item {
                SettingsGroupCard(title = strings.groupTranslation, icon = Icons.Filled.Translate) {
                    SettingsSwitchRow(
                        title = strings.settingContinuousMode,
                        checked = settings.translationMode == TranslationMode.CONTINUOUS,
                        onCheckedChange = { enabled ->
                            onTranslationModeChange(if (enabled) TranslationMode.CONTINUOUS else TranslationMode.ONCE)
                        },
                        testTag = "continuous_mode_switch"
                    )

                    SliderRow(
                        title = strings.settingContinuousInterval,
                        valueText = "${String.format("%.1f", settings.continuousIntervalMs / 1000f)}s",
                        value = settings.continuousIntervalMs.toFloat(),
                        range = 1200f..8000f,
                        onValueChange = { onContinuousIntervalChange(it.roundToInt().toLong()) }
                    )

                    SettingsSwitchRow(
                        title = strings.settingBatteryDiff,
                        checked = settings.batterySaverFrameDiff,
                        onCheckedChange = onBatterySaverDiffChange,
                        testTag = "battery_diff_switch"
                    )

                    SliderRow(
                        title = strings.settingMinTextLength,
                        valueText = "${settings.minTextLength} ${if (isEn) "chars" else "ký tự"}",
                        value = settings.minTextLength.toFloat(),
                        range = 1f..12f,
                        onValueChange = { onMinTextLengthChange(it.roundToInt()) }
                    )

                    Text(strings.settingEngineSource, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TranslationEngineMode.entries.forEach { eng ->
                            FilterChip(
                                selected = settings.engineMode == eng,
                                onClick = { onEngineModeChange(eng) },
                                label = {
                                    Text(
                                        when (eng) {
                                            TranslationEngineMode.ON_DEVICE_FIRST -> if (isEn) "Offline + API" else "Ngoại tuyến + API"
                                            TranslationEngineMode.ON_DEVICE_ONLY -> if (isEn) "Offline Only" else "Chỉ ngoại tuyến"
                                            TranslationEngineMode.ONLINE_ONLY -> "Google API"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (uiState.isGoogleApiConfigured) {
                                if (isEn) "Google Translate API key is configured via Secrets."
                                else "Google Translate API đã sẵn sàng qua bảng Secrets."
                            } else {
                                if (isEn) "Google Translate API key not set in AI Studio Secrets (offline ML Kit remains active)."
                                else "Chưa cấu hình GOOGLE_TRANSLATE_API_KEY trong AI Studio Secrets (ML Kit ngoại tuyến vẫn hoạt động)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // 5. LỊCH SỬ
            item {
                SettingsGroupCard(title = strings.groupHistory, icon = Icons.Filled.History) {
                    SettingsSwitchRow(
                        title = strings.settingSaveHistory,
                        checked = settings.saveHistoryEnabled,
                        onCheckedChange = onSaveHistoryChange,
                        testTag = "save_history_switch"
                    )
                    SettingsNavigationRow(
                        title = strings.settingOpenHistory,
                        subtitle = if (isEn) "Search, copy, or delete entries" else "Tìm kiếm, sao chép hoặc xóa",
                        onClick = onNavigateToHistory
                    )
                }
            }

            // 6. QUYỀN RIÊNG TƯ
            item {
                SettingsGroupCard(title = strings.groupPrivacy, icon = Icons.Filled.PrivacyTip) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = strings.settingNoScreenshotsTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = strings.settingNoScreenshotsDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    SettingsNavigationRow(
                        title = strings.settingExcludedApps,
                        subtitle = if (isEn) {
                            "${settings.excludedPackages.size} apps excluded"
                        } else {
                            "Đang loại trừ ${settings.excludedPackages.size} ứng dụng"
                        },
                        onClick = { showExcludedAppsSheet = true }
                    )
                }
            }

            // 7. GIỚI THIỆU
            item {
                SettingsGroupCard(title = strings.groupAbout, icon = Icons.Filled.Info) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.settingVersion, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    SettingsNavigationRow(
                        title = strings.settingPermGuide,
                        subtitle = if (isEn) "MediaProjection, Overlay, edge cases" else "MediaProjection, Overlay & các lỗi thường gặp",
                        onClick = onNavigateToGuide
                    )

                    Surface(
                        onClick = onExportLogs,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_error_logs_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.BugReport,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.settingExportLogs, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "${uiState.errorLogs.size} ${if (isEn) "recorded events" else "sự kiện đã ghi"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun OverlayLivePreview(
    opacity: Float,
    fontScale: Float,
    preset: OverlayColorPreset
) {
    val bgColor = preset.fixedBgArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.surface
    val fgColor = preset.fixedFgArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1A73E8),
                        Color(0xFF00897B),
                        Color(0xFF1F2937)
                    )
                )
            )
            .padding(14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .rotate(-1.5f)
                .background(
                    color = bgColor.copy(alpha = opacity),
                    shape = RoundedCornerShape(10.dp)
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = opacity * 0.6f),
                    shape = RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "ScreenTrans • Material You Overlay",
                color = fgColor,
                fontSize = (14f * fontScale).sp
            )
        }
    }
}
