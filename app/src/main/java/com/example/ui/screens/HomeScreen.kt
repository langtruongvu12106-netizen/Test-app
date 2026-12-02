package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SupportedLanguages
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationSessionState
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import com.example.ui.viewmodel.MainUiState

@Composable
fun HomeScreen(
    uiState: MainUiState,
    onToggleBubble: () -> Unit,
    onQuickCapture: () -> Unit,
    onClearOverlay: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSelectMode: (TranslationMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionsReady = uiState.permissions.canDrawOverlays

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroControlCard(
                    uiState = uiState,
                    permissionsReady = permissionsReady,
                    onToggleBubble = onToggleBubble,
                    onQuickCapture = onQuickCapture,
                    onClearOverlay = onClearOverlay,
                    onRequestOverlayPermission = onRequestOverlayPermission
                )
            }

            item {
                AnimatedVisibility(
                    visible = uiState.session.lastLatencyMs > 0L || uiState.session.errorMessage != null
                ) {
                    TelemetryStatusCard(uiState = uiState)
                }
            }

            item {
                Text(
                    text = stringResource(R.string.mode_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeOptionCard(
                        title = stringResource(R.string.mode_once_title),
                        description = stringResource(R.string.mode_once_desc),
                        icon = Icons.Outlined.TouchApp,
                        selected = uiState.settings.translationMode == TranslationMode.ONCE,
                        testTag = "mode_once_card",
                        onClick = { onSelectMode(TranslationMode.ONCE) }
                    )
                    ModeOptionCard(
                        title = stringResource(R.string.mode_region_title),
                        description = stringResource(R.string.mode_region_desc),
                        icon = Icons.Filled.CropFree,
                        selected = uiState.settings.translationMode == TranslationMode.REGION,
                        testTag = "mode_region_card",
                        onClick = { onSelectMode(TranslationMode.REGION) }
                    )
                    ModeOptionCard(
                        title = stringResource(R.string.mode_continuous_title),
                        description = stringResource(R.string.mode_continuous_desc),
                        icon = Icons.Outlined.Loop,
                        selected = uiState.settings.translationMode == TranslationMode.CONTINUOUS,
                        testTag = "mode_continuous_card",
                        onClick = { onSelectMode(TranslationMode.CONTINUOUS) }
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.perm_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            item {
                PermissionsChecklistCard(
                    canDrawOverlays = uiState.permissions.canDrawOverlays,
                    hasNotificationPermission = uiState.permissions.hasNotificationPermission,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission
                )
            }
        }
    }
}

@Composable
private fun HeroControlCard(
    uiState: MainUiState,
    permissionsReady: Boolean,
    onToggleBubble: () -> Unit,
    onQuickCapture: () -> Unit,
    onClearOverlay: () -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    val isBubbleRunning = uiState.session.isBubbleRunning

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Slate900),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_translate),
                contentDescription = "Hình minh họa dịch màn hình quang học",
                contentScale = ContentScale.Crop,
                alpha = 0.42f,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(24.dp))
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Slate950.copy(alpha = 0.65f),
                                Slate900.copy(alpha = 0.94f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = Cyan400.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = stringResource(R.string.hero_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = Cyan400,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    val pairLabel = "${
                        if (uiState.settings.sourceLanguageCode == SupportedLanguages.AUTO_CODE) "AUTO"
                        else uiState.settings.sourceLanguageCode.uppercase()
                    } → ${uiState.settings.targetLanguageCode.uppercase()}"

                    Surface(
                        color = Emerald400.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = pairLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Emerald400,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )

                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCBD5E1)
                )

                Spacer(modifier = Modifier.height(2.dp))

                if (!permissionsReady) {
                    Button(
                        onClick = onRequestOverlayPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Cyan400,
                            contentColor = Slate950
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("grant_overlay_button")
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_grant_overlay),
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onToggleBubble,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isBubbleRunning) Color(0xFFFB7185) else Cyan400,
                            contentColor = Slate950
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("toggle_bubble_button")
                    ) {
                        Icon(
                            imageVector = if (isBubbleRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isBubbleRunning) R.string.btn_disable_bubble
                                else R.string.btn_enable_bubble
                            ),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isBubbleRunning) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onQuickCapture,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("quick_capture_button")
                            ) {
                                Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dịch ngay", maxLines = 1)
                            }

                            if (uiState.session.blockCount > 0) {
                                OutlinedButton(
                                    onClick = onClearOverlay,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clear_overlay_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Xóa lớp dịch",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Ẩn chữ", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryStatusCard(uiState: MainUiState) {
    val session = uiState.session
    val isError = session.state == TranslationSessionState.ERROR && session.errorMessage != null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isError) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = "Cảnh báo",
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = session.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricPill(
                    icon = Icons.Filled.Bolt,
                    label = "Độ trễ",
                    value = "${session.lastLatencyMs} ms"
                )
                MetricPill(
                    icon = Icons.Filled.AutoAwesome,
                    label = "Khối chữ",
                    value = "${session.blockCount}"
                )
                MetricPill(
                    icon = Icons.Filled.Translate,
                    label = "Bộ dịch",
                    value = session.activeEngineLabel
                )
            }
        }
    }
}

@Composable
private fun MetricPill(
    icon: ImageVector,
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Đang chọn",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun PermissionsChecklistCard(
    canDrawOverlays: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PermissionRow(
                icon = Icons.Filled.Layers,
                title = stringResource(R.string.perm_overlay_title),
                subtitle = stringResource(R.string.perm_overlay_desc),
                badgeText = stringResource(if (canDrawOverlays) R.string.status_granted else R.string.status_missing),
                granted = canDrawOverlays,
                onClick = if (!canDrawOverlays) onRequestOverlayPermission else null
            )

            PermissionRow(
                icon = Icons.Filled.NotificationsActive,
                title = stringResource(R.string.perm_notif_title),
                subtitle = stringResource(R.string.perm_notif_desc),
                badgeText = stringResource(if (hasNotificationPermission) R.string.status_granted else R.string.status_missing),
                granted = hasNotificationPermission,
                onClick = if (!hasNotificationPermission) onRequestNotificationPermission else null
            )

            PermissionRow(
                icon = Icons.Filled.Security,
                title = stringResource(R.string.perm_projection_title),
                subtitle = stringResource(R.string.perm_projection_desc),
                badgeText = stringResource(R.string.status_per_session),
                granted = true,
                onClick = null
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    granted: Boolean,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onClick != null) {
            FilledTonalButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text("Cấp", style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Surface(
                color = if (granted) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
