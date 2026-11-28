package com.jwp.app.feature.items

import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.items.editor.ItemDraft
import com.jwp.app.feature.items.editor.formatQuantity
import com.jwp.app.feature.items.editor.hasInvalidLine
import com.jwp.app.feature.items.editor.parseQuantity
import com.jwp.app.feature.items.editor.toDrafts
import com.jwp.app.feature.items.editor.toLines
import com.jwp.app.feature.items.editor.total
import com.jwp.app.feature.items.list.ItemPeriod
import com.jwp.app.feature.items.list.periodRange
import com.jwp.app.feature.receipt.scan.withItems
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.LineItem

class ItemDraftTest {
    /** Thay cho hàm đọc số của lõi. */
    private val parse: (String) -> Long = { it.replace(".", "").toLong() }

    @Test
    fun `so luong doc va hien dung ke ca so le`() {
        assertEquals("2", formatQuantity(2000))
        assertEquals("0,5", formatQuantity(500))
        assertEquals("1,25", formatQuantity(1250))
        assertEquals(500L, parseQuantity("0,5"))
        assertEquals(1000L, parseQuantity(""))
        assertNull(parseQuantity("0"))
        assertNull(parseQuantity("-1"))
        assertNull(parseQuantity("abc"))
        assertNull(parseQuantity("100000"))
    }

    @Test
    fun `dong trong bi bo qua con dong do dang la khong hop le`() {
        val ok = ItemDraft(1, "Sữa", "2", "64.000")
        val blank = ItemDraft(2)
        val half = ItemDraft(3, "Mì", "1", "")
        assertEquals(listOf(LineItem("Sữa", 2000, 64_000)), listOf(ok, blank).toLines(parse))
        assertFalse(listOf(ok, blank).hasInvalidLine(parse))
        assertTrue(listOf(ok, half).hasInvalidLine(parse))
        assertEquals(64_000, listOf(ok, blank, half).total(parse))
        // hàng tặng kèm giá 0 vẫn hợp lệ
        assertEquals(0L, ItemDraft(4, "Quà tặng", "1", "0").toLine(parse)?.amount)
    }

    @Test
    fun `mon da luu chuyen thanh ban nhap va quay lai khong doi`() {
        val lines = listOf(LineItem("A", 500, 80_000), LineItem("B", 3000, 36_000))
        assertEquals(lines, lines.toDrafts().toLines(parse))
        assertEquals(listOf(0L, 1L), lines.toDrafts().map { it.key })
    }

    @Test
    fun `hoa don khong co ten noi ban thi lay dong dau va tong cac mon`() {
        val items = listOf(LineItem("A", 1000, 10_000), LineItem("B", 1000, 5_000))
        val empty = EntryPrefill(EntryKind.EXPENSE)
        val filled = empty.withItems(items, "12\nSIÊU THỊ WINMART\nA 10.000")
        assertEquals("SIÊU THỊ WINMART", filled.title)
        assertEquals(15_000L, filled.amount)
        val known = EntryPrefill(EntryKind.EXPENSE, amount = 14_000, title = "Co.op").withItems(items, "x")
        assertEquals("Co.op" to 14_000L, known.title to known.amount)
        assertEquals(empty, empty.withItems(emptyList(), "abc"))
    }

    @Test
    fun `khoang tong hop bat dau dung ngay`() {
        val today = LocalDate.of(2026, 11, 28)
        val day = 86_400_000L
        val (yearFrom, to) = periodRange(ItemPeriod.YEAR, today)
        val (monthFrom, _) = periodRange(ItemPeriod.MONTH, today)
        val (quarterFrom, _) = periodRange(ItemPeriod.QUARTER, today)
        assertEquals(332 * day, to - yearFrom)
        assertEquals(28 * day, to - monthFrom)
        assertEquals(89 * day, to - quarterFrom) // 1/9 đến hết 28/11
        assertEquals(0L, periodRange(ItemPeriod.ALL, today).first)
    }
}
