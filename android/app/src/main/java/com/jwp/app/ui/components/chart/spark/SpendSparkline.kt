package com.jwp.app.ui.components.chart.spark

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val MIN_BAR_FRACTION = 0.06f
private const val GAP_FRACTION = 0.35f

/**
 * Biểu đồ cột nhỏ cho chuỗi chi mỗi ngày (cũ nhất trước). Cột cuối (hôm nay) tô đậm, các cột trước nhạt hơn.
 * Ngày không chi vẫn có một vạch mảnh để thấy chuỗi liền. Chỉ để liếc nhanh nên ẩn khỏi trình đọc màn hình;
 * số liệu chính nằm ở chữ bên cạnh.
 */
@Composable
fun SpendSparkline(
    values: List<Long>,
    color: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
) {
    if (values.isEmpty()) return
    val peak = values.max().coerceAtLeast(1L)
    Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics {}) {
        val slot = size.width / values.size
        val barWidth = slot * (1f - GAP_FRACTION)
        val radius = CornerRadius(barWidth / 2f)
        values.forEachIndexed { index, value ->
            val fraction = (value.toFloat() / peak).coerceIn(MIN_BAR_FRACTION, 1f)
            val barHeight = size.height * fraction
            drawRoundRect(
                color = if (index == values.lastIndex) color else mutedColor,
                topLeft = Offset(index * slot + (slot - barWidth) / 2f, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}
