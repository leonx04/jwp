package com.jwp.app.ui.components.chart.sankey

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uniffi.jwp_core.Sankey

private val NODE_WIDTH = 10.dp
private val NODE_GAP = 8.dp
private val MIN_NODE = 4.dp
private const val LINK_ALPHA = 0.32f
private const val CURVE = 0.5f

/**
 * Biểu đồ dòng chảy đồng lương: nguồn thu → tổng → nơi tiêu. Không vẽ chữ trong biểu đồ (tên và số tiền
 * nằm ở chú giải bên dưới) nên đọc được cả khi nhiều nhóm; `colors[i]` là màu của nút `i`.
 */
@Composable
fun SankeyChart(
    sankey: Sankey,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 240.dp,
) {
    val density = LocalDensity.current
    val layout = remember(sankey, chartHeight, density) {
        with(density) {
            layoutSankey(sankey, chartHeight.toPx(), NODE_GAP.toPx(), MIN_NODE.toPx())
        }
    }
    val canvasHeight = with(density) { layout.contentHeight.toDp() }.coerceAtLeast(1.dp)

    Canvas(modifier.fillMaxWidth().height(canvasHeight)) {
        val nodeWidth = NODE_WIDTH.toPx()
        val columnX = floatArrayOf(0f, (size.width - nodeWidth) / 2, size.width - nodeWidth)

        // Dải trước, nút sau để nút nằm đè lên đầu dải
        layout.links.forEach { link ->
            val from = layout.nodes[link.from]
            val to = layout.nodes[link.to]
            val startX = columnX[from.column] + nodeWidth
            val endX = columnX[to.column]
            val mid = (endX - startX) * CURVE
            val half = link.thickness / 2
            val path = Path().apply {
                moveTo(startX, link.fromY - half)
                cubicTo(startX + mid, link.fromY - half, endX - mid, link.toY - half, endX, link.toY - half)
                lineTo(endX, link.toY + half)
                cubicTo(endX - mid, link.toY + half, startX + mid, link.fromY + half, startX, link.fromY + half)
                close()
            }
            // Màu dải theo nút đích khi đi ra từ nút tổng, theo nút nguồn khi đi vào nút tổng
            val tint = if (from.column == 0) colors.getOrElse(link.from) { Color.Gray } else colors.getOrElse(link.to) { Color.Gray }
            drawPath(path, tint.copy(alpha = LINK_ALPHA))
        }
        layout.nodes.forEach { node ->
            drawRect(
                color = colors.getOrElse(node.index) { Color.Gray },
                topLeft = Offset(columnX[node.column], node.y),
                size = Size(nodeWidth, node.height),
            )
        }
    }
}
