package com.jwp.app.ui.components.chart.sankey

import uniffi.jwp_core.Sankey
import uniffi.jwp_core.SankeyNodeKind

/** Nút đã đặt vị trí: cột 0 = nguồn thu, 1 = tổng, 2 = nơi tiêu / còn lại. */
data class PlacedNode(val index: Int, val column: Int, val y: Float, val height: Float)

/** Dải nối từ nút `from` sang nút `to`: tâm của dải ở hai đầu và bề dày. */
data class PlacedLink(val from: Int, val to: Int, val fromY: Float, val toY: Float, val thickness: Float)

/** `contentHeight` là chiều cao thật cần để vẽ hết (có thể lớn hơn chiều cao yêu cầu khi có nút nhỏ được nâng lên). */
data class SankeyLayout(val nodes: List<PlacedNode>, val links: List<PlacedLink>, val contentHeight: Float) {
    companion object {
        val Empty = SankeyLayout(emptyList(), emptyList(), 0f)
    }
}

private const val COLUMN_SOURCE = 0
private const val COLUMN_TOTAL = 1
private const val COLUMN_SINK = 2
private const val COLUMNS = 3

/**
 * Đặt vị trí các nút và dải của biểu đồ dòng chảy theo chiều dọc. Thuần để test được.
 *
 * Cột 0 gồm các nút đứng trước nút `Total`, cột 2 gồm các nút sau nó (đúng thứ tự lõi Rust sinh ra).
 * Mọi cột dùng chung một tỉ lệ (px mỗi đồng) nên dải nối dày bằng nhau ở hai đầu. Nút quá nhỏ được
 * nâng lên `minNode` để còn thấy; dải không dày hơn nút ở hai đầu nó.
 */
fun layoutSankey(sankey: Sankey, height: Float, gap: Float, minNode: Float): SankeyLayout {
    val total = sankey.nodes.indexOfFirst { it.kind == SankeyNodeKind.TOTAL }
    if (total < 0 || sankey.total <= 0 || height <= 0f) return SankeyLayout.Empty

    fun columnOf(index: Int) = when {
        index < total -> COLUMN_SOURCE
        index == total -> COLUMN_TOTAL
        else -> COLUMN_SINK
    }

    val counts = IntArray(COLUMNS)
    sankey.nodes.indices.forEach { counts[columnOf(it)]++ }
    val usable = (height - gap * (counts.max() - 1)).coerceAtLeast(0f)
    val scale = usable / sankey.total.toFloat()

    val cursor = FloatArray(COLUMNS)
    val placed = sankey.nodes.mapIndexed { index, node ->
        val column = columnOf(index)
        val h = (node.amount * scale).coerceAtLeast(minNode)
        PlacedNode(index, column, cursor[column], h).also { cursor[column] += h + gap }
    }

    val outOffset = FloatArray(placed.size)
    val inOffset = FloatArray(placed.size)
    val links = sankey.links.map { link ->
        val from = placed[link.from.toInt()]
        val to = placed[link.to.toInt()]
        val thickness = (link.amount * scale).coerceIn(1f, minOf(from.height, to.height))
        val fromY = from.y + outOffset[from.index] + thickness / 2
        val toY = to.y + inOffset[to.index] + thickness / 2
        outOffset[from.index] += thickness
        inOffset[to.index] += thickness
        PlacedLink(from.index, to.index, fromY, toY, thickness)
    }
    val content = placed.maxOf { it.y + it.height }
    return SankeyLayout(placed, links, content)
}
