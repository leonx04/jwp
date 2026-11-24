package com.jwp.app.feature.receipt

import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.receipt.scan.hasUsefulData
import com.jwp.app.feature.receipt.scan.toPrefill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Flow
import uniffi.jwp_core.ReceiptDraft

class ReceiptPrefillTest {
    private fun draft(
        amount: Long? = null,
        kind: Flow? = null,
        counterparty: String? = null,
        content: String? = null,
        ref: String? = null,
        at: Long? = null,
    ) = ReceiptDraft(
        amount = amount,
        kind = kind,
        counterparty = counterparty,
        content = content,
        occurredAt = at,
        transactionRef = ref,
        fee = null,
        sourceText = null,
        payLater = false,
        topUp = false,
        confidence = 80u,
    )

    @Test
    fun `chuyen khoan di dung ten nguoi nhan lam tieu de, noi dung va ma vao ghi chu`() {
        val prefill = draft(150_000, Flow.EXPENSE, "Nguyen Van An", "Tien com", "FT123456", 1_700_000_000_000L).toPrefill(7L)
        assertEquals(EntryKind.EXPENSE, prefill.kind)
        assertEquals(150_000L, prefill.amount)
        assertEquals("Nguyen Van An", prefill.title)
        assertEquals("Tien com · #FT123456", prefill.note)
        assertEquals(7L, prefill.accountId)
        assertEquals(1_700_000_000_000L, prefill.occurredAt)
    }

    @Test
    fun `khong co ten thi noi dung lam tieu de, khong lap lai trong ghi chu`() {
        val prefill = draft(40_000, null, null, "Mua banh mi").toPrefill(null)
        assertEquals("Mua banh mi", prefill.title)
        assertEquals("", prefill.note)
        assertEquals(EntryKind.EXPENSE, prefill.kind) // không đoán được chiều thì mặc định chi
    }

    @Test
    fun `khoan nhan duoc la thu`() {
        assertEquals(EntryKind.INCOME, draft(1_000_000, Flow.INCOME, "Tran Thi B").toPrefill(null).kind)
    }

    @Test
    fun `chi dung duoc khi doc ra so tien, ten hoac noi dung`() {
        assertTrue(draft(amount = 1_000).hasUsefulData)
        assertTrue(draft(counterparty = "A").hasUsefulData)
        assertTrue(draft(content = "x").hasUsefulData)
        assertFalse(draft().hasUsefulData)
    }
}
