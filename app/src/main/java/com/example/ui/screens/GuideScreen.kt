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

@Composable
fun GuideScreen(modifier: Modifier = Modifier) {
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
                    text = "Kiến trúc Android 15 & Xử lý tình huống",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.Architecture,
                    title = "1. Quy trình chụp MediaProjection trên Android 15",
                    body = "Mỗi lần bắt đầu phiên chụp mới, Android 15 yêu cầu hộp thoại cấp quyền MediaProjection. Service chỉ gọi startForeground với loại mediaProjection sau khi người dùng đồng ý, chụp vào ImageReader trên RAM, chạy OCR + dịch song song dưới 2 giây rồi gọi bitmap.recycle() và giải phóng token ở chế độ 1 lần."
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.RotateRight,
                    title = "2. Chữ nghiêng / xoay góc (Skewed Text)",
                    body = "Khi đọc truyện tranh, biển hiệu hoặc ảnh chụp xiên góc, ML Kit trả về 4 đỉnh cornerPoints. ScreenTrans tính góc nghiêng atan2(dy, dx) để xoay Canvas khung dịch trùng góc chữ gốc và tự co kích thước chữ bằng StaticLayout để không tràn khung."
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.Contrast,
                    title = "3. Nền phức tạp nhiều màu sắc",
                    body = "Nếu chỉ vẽ chữ trần trên ảnh nền rối, bản dịch sẽ rất khó đọc. Ứng dụng lấy mẫu độ sáng 9 điểm quanh boundingBox để tự chọn nền tối/sáng có độ tương phản cao, kết hợp thanh điều chỉnh độ mờ Overlay trong phần Cài đặt."
                )
            }

            item {
                GuideTopicCard(
                    icon = Icons.Filled.Lock,
                    title = "4. Ứng dụng chặn chụp màn hình (FLAG_SECURE)",
                    body = "Các ứng dụng ngân hàng, ví điện tử hoặc phim bản quyền gắn cờ WindowManager.LayoutParams.FLAG_SECURE khiến MediaProjection nhận về khung hình đen hoàn toàn. ScreenTrans tự phát hiện khung hình đen toàn phần và thông báo rõ thay vì hiển thị kết quả rỗng."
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
        shape = RoundedCornerShape(18.dp),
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
