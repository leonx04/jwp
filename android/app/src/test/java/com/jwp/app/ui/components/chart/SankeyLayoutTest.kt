package com.jwp.app.ui.components.chart

import com.jwp.app.ui.components.chart.sankey.layoutSankey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Sankey
import uniffi.jwp_core.SankeyLink
import uniffi.jwp_core.SankeyNode
import uniffi.jwp_core.SankeyNodeKind

class SankeyLayoutTest {
    private fun node(kind: SankeyNodeKind, amount: Long) = SankeyNode(kind = kind, categoryId = null, amount = amount)

    /** 1 nguồn 1000 → tổng → chi 600 + chi 100 + còn lại 300. */
    private val sample = Sankey(
        nodes = listOf(
            node(SankeyNodeKind.INCOME, 1_000),
            node(SankeyNodeKind.TOTAL, 1_000),
            node(SankeyNodeKind.EXPENSE, 600),
            node(SankeyNodeKind.EXPENSE, 100),
            node(SankeyNodeKind.SAVINGS, 300),
        ),
        links = listOf(
            SankeyLink(0u, 1u, 1_000),
            SankeyLink(1u, 2u, 600),
            SankeyLink(1u, 3u, 100),
            SankeyLink(1u, 4u, 300),
        ),
        total = 1_000,
    )

    @Test
    fun `dat nut vao dung cot`() {
        val layout = layoutSankey(sample, height = 400f, gap = 10f, minNode = 4f)
        assertEquals(listOf(0, 1, 2, 2, 2), layout.nodes.map { it.column })
    }

    @Test
    fun `chieu cao nut ti le voi so tien va xep ke nhau co khoang cach`() {
        val layout = layoutSankey(sample, height = 410f, gap = 10f, minNode = 4f)
        // 3 nút ở cột phải: usable = 410 - 2*10 = 390 → 0,39 px mỗi đồng
        val right = layout.nodes.filter { it.column == 2 }
        assertEquals(234f, right[0].height, 0.01f)
        assertEquals(39f, right[1].height, 0.01f)
        assertEquals(right[0].y + right[0].height + 10f, right[1].y, 0.01f)
        assertEquals(390f, layout.nodes[0].height, 0.01f)
    }

    @Test
    fun `dai noi khong day hon nut va xep tu tren xuong trong nut tong`() {
        val layout = layoutSankey(sample, height = 410f, gap = 10f, minNode = 4f)
        val out = layout.links.filter { it.from == 1 }
        // Các dải đi ra nút tổng nối tiếp nhau: tâm dải sau = tâm dải trước + nửa dày hai dải
        val gapBetween = out[1].fromY - out[0].fromY
        assertEquals(out[0].thickness / 2 + out[1].thickness / 2, gapBetween, 0.01f)
        layout.links.forEach { link ->
            val from = layout.nodes[link.from]
            val to = layout.nodes[link.to]
            assertTrue(link.thickness <= minOf(from.height, to.height) + 0.001f)
        }
    }

    @Test
    fun `nut qua nho duoc nang len muc toi thieu`() {
        val tiny = sample.copy(
            nodes = sample.nodes.mapIndexed { i, n -> if (i == 3) n.copy(amount = 1) else n },
        )
        val layout = layoutSankey(tiny, height = 400f, gap = 10f, minNode = 6f)
        assertEquals(6f, layout.nodes[3].height, 0.001f)
        assertTrue(layout.contentHeight > 0f)
    }

    @Test
    fun `khong co du lieu thi bo cuc rong`() {
        assertTrue(layoutSankey(Sankey(emptyList(), emptyList(), 0), 400f, 10f, 4f).nodes.isEmpty())
        assertTrue(layoutSankey(sample, 0f, 10f, 4f).nodes.isEmpty())
    }
}
