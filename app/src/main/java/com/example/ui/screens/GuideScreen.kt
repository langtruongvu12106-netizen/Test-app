package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.LocalAppStrings

@Composable
fun GuideScreen(modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    val isEn = strings.isEnglish

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = strings.guideHeader,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.Architecture,
                    title = if (isEn) {
                        "1. Android 15 MediaProjection & FGS Flow"
                    } else {
                        "1. Quy trình chụp MediaProjection trên Android 15"
                    },
                    body = if (isEn) {
                        "Each capture session prompts the Android 15 MediaProjection consent dialog via a translucent trampoline activity. Only after RESULT_OK does ScreenTranslateService enter startForeground(FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION), capture into an in-memory ImageReader, run on-device ML Kit OCR + translation under 2 seconds, recycle the Bitmap immediately, and release projection."
                    } else {
                        "Mỗi phiên chụp đều xin xác nhận MediaProjection qua trampoline activity trong suốt. Chỉ sau khi nhận RESULT_OK, ScreenTranslateService mới gọi startForeground(FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION), chụp vào ImageReader trên RAM, chạy OCR + dịch song song dưới 2 giây rồi hủy Bitmap ngay lập tức."
                    }
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.RotateRight,
                    title = if (isEn) {
                        "2. Tilted or Skewed Text"
                    } else {
                        "2. Chữ nghiêng / xoay góc (Skewed Text)"
                    },
                    body = if (isEn) {
                        "ML Kit returns 4 cornerPoints per text block. ScreenTrans computes the angle atan2(dy, dx), rotates the overlay Canvas around the block center, and shrinks StaticLayout font size automatically so Vietnamese text fits cleanly without clipping."
                    } else {
                        "ML Kit trả về 4 đỉnh cornerPoints cho mỗi khối chữ. ScreenTrans tính góc atan2(dy, dx) để xoay Canvas khung dịch trùng góc nghiêng gốc và tự co cỡ chữ bằng StaticLayout để không tràn khung."
                    }
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.Contrast,
                    title = if (isEn) {
                        "3. Busy / Colorful Backgrounds"
                    } else {
                        "3. Nền phức tạp nhiều màu sắc"
                    },
                    body = if (isEn) {
                        "Drawing raw text over busy images hurts legibility. ScreenTrans samples luminance across 9 points around each boundingBox to pick a high-contrast dark or light card, combined with customizable opacity and color presets in Settings."
                    } else {
                        "Vẽ chữ trực tiếp lên ảnh nền rối sẽ khó đọc. ScreenTrans lấy mẫu độ sáng 9 điểm quanh boundingBox để chọn nền tối/sáng tương phản cao, kết hợp độ mờ và bảng màu tùy chỉnh trong Cài đặt."
                    }
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.Lock,
                    title = if (isEn) {
                        "4. Screenshot-Blocked Apps (FLAG_SECURE)"
                    } else {
                        "4. Ứng dụng chặn chụp màn hình (FLAG_SECURE)"
                    },
                    body = if (isEn) {
                        "Banking, password managers, or DRM media apps set WindowManager.LayoutParams.FLAG_SECURE, causing MediaProjection to receive an all-black frame. ScreenTrans detects all-black frames and displays a clear notice instead of empty overlays."
                    } else {
                        "Các app ngân hàng, ví hoặc phim DRM bật FLAG_SECURE khiến MediaProjection nhận khung hình đen hoàn toàn. ScreenTrans tự phát hiện khung đen và thông báo rõ thay vì hiển thị overlay rỗng."
                    }
                )
            }
        }
    }
}

@Composable
private fun GuideTopicCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
