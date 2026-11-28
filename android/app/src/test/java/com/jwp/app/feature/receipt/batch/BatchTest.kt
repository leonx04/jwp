package com.jwp.app.feature.receipt.batch

import com.jwp.app.core.launch.MAX_BATCH_IMAGES
import com.jwp.app.core.launch.usableImageUris
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Flow

private const val OWN = "com.jwp.app"

class BatchTest {
    private val parse: (String) -> Long = { it.replace(".", "").toLong() }

    private fun row(index: Int, amount: Long? = 50_000, at: Long? = 1_000, ref: String? = null, kind: EntryKind = EntryKind.EXPENSE) =
        BatchRow(
            index = index,
            status = BatchStatus.READY,
            prefill = EntryPrefill(kind, amount = amount, occurredAt = at, note = " #x "),
            amountText = amount?.toString().orEmpty(),
            title = " Phở ",
            kind = kind,
            transactionRef = ref,
            selected = true,
        )

    @Test
    fun `chi nhan anh content cua app khac`() {
        val got = usableImageUris(
            listOf(
                "content://media/external/images/1",
                "content://media/external/images/1",
                "file:///data/data/com.jwp.app/databases/jwp.db",
                "content://com.jwp.app.fileprovider/share/x.png",
                "content://com.jwp.app/x",
                "content://0@com.jwp.app.fileprovider/share/x.png",
                "content://",
                "https://example.com/a.png",
                "content://com.jwp.apple.provider/ok",
            ),
            OWN,
        )
        assertEquals(listOf("content://media/external/images/1", "content://com.jwp.apple.provider/ok"), got)
    }

    @Test
    fun `toi da mot lo muoi anh`() {
        val many = (1..30).map { "content://media/$it" }
        assertEquals(MAX_BATCH_IMAGES, usableImageUris(many, OWN).size)
    }

    @Test
    fun `cung ma giao dich trong lo thi bo chon anh sau`() {
        val got = markDuplicates(listOf(row(0, ref = "A1"), row(1, ref = "A1"), row(2, ref = "B2")))
        assertEquals(listOf(true, false, true), got.map { it.selected })
        assertEquals(DuplicateReason.IN_BATCH, got[1].duplicate)
    }

    @Test
    fun `thieu ma thi so theo so tien thoi diem va chieu`() {
        val got = markDuplicates(listOf(row(0), row(1), row(2, kind = EntryKind.INCOME), row(3, at = 2_000), row(4, at = null)))
        assertEquals(listOf(true, false, true, true, true), got.map { it.selected })
    }

    @Test
    fun `hai ma khac nhau du cung so tien cung gio van la hai khoan`() {
        assertTrue(markDuplicates(listOf(row(0, ref = "A"), row(1, ref = "B"))).all { it.selected })
    }

    @Test
    fun `danh dau lai nhieu lan khong doi ket qua va giu lua chon cua nguoi dung`() {
        val once = markDuplicates(listOf(row(0, ref = "A"), row(1, ref = "A")))
        val chosen = once.map { if (it.index == 1) it.copy(selected = true) else it }
        assertTrue(markDuplicates(chosen)[1].selected)
    }

    @Test
    fun `dung vi mac dinh khi anh khong nhan ra vi va thoi diem hien tai khi thieu ngay`() {
        val input = row(0, at = null).toInput(fallbackAccount = 7, categoryId = 3, nowMs = 99, parse = parse)!!
        assertEquals(listOf(7L, 3L, 99L, 50_000L), listOf(input.accountId, input.categoryId, input.occurredAt, input.amount))
        assertEquals("Phở" to "#x", input.title to input.note)
        assertEquals(Flow.EXPENSE, input.kind)
        assertEquals(2L, row(0).copy(accountId = 2).toInput(7, null, 0, parse)!!.accountId)
    }

    @Test
    fun `thieu so tien hoac vi thi chua luu duoc`() {
        assertNull(row(0, amount = null).toInput(1, null, 0, parse))
        assertNull(row(0).copy(amountText = "0").toInput(1, null, 0, parse))
        assertNull(row(0).toInput(null, null, 0, parse))
        assertFalse(BatchRow(0).selected)
    }
}
