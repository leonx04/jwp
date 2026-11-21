package com.jwp.app.ui.components.chart.donut

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Một phần của biểu đồ tròn. */
@Immutable
data class DonutSlice(val value: Long, val color: Color)

private val RING_WIDTH = 22.dp

/** Khoảng hở giữa các phần, độ. */
private const val GAP_DEGREES = 2f

/** Biểu đồ tròn rỗng ruột. Tổng bằng 0 thì chỉ vẽ vòng nền. */
@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    trackColor: Color,
    modifier: Modifier = Modifier,
    diameter: Dp = 160.dp,
) {
    Canvas(modifier.size(diameter)) {
        val stroke = RING_WIDTH.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke),
        )
        val total = slices.sumOf { it.value }.toFloat()
        if (total <= 0f) return@Canvas
        var start = -90f
        slices.forEach { slice ->
            val sweep = slice.value / total * 360f
            // Phần quá nhỏ thì bỏ khoảng hở để vẫn thấy được
            val gap = if (slices.size > 1 && sweep > GAP_DEGREES * 2) GAP_DEGREES else 0f
            drawArc(
                color = slice.color,
                startAngle = start + gap / 2f,
                sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
            start += sweep
        }
    }
}
