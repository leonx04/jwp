package com.jwp.app.feature.debts.list.row

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.jwp_core.Debt
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DebtView

class DebtRowModelTest {
    private fun view(
        id: Long,
        direction: DebtDirection = DebtDirection.LENT,
        amount: Long = 200_000,
        repaid: Long = 0,
        increased: Long = 0,
        interest: Long = 0,
        due: String? = null,
        closedAt: Long? = null,
        overdue: Boolean = false,
    ) = DebtView(
        debt = Debt(
            id = id,
            personId = id,
            personName = "P$id",
            direction = direction,
            amount = amount,
            title = "",
            occurredAt = 0L,
            dueDate = due,
            note = null,
            accountId = null,
            closedAt = closedAt,
        ),
        repaid = repaid,
        increased = increased,
        interest = interest,
        outstanding = amount + increased + interest - repaid,
        overdue = overdue,
    )

    @Test
    fun `chua thu dong nao`() {
        val m = view(1).toRowModel()
        assertEquals(DebtProgress.UNTOUCHED, m.progress)
        assertEquals(0f, m.fraction, 0.001f)
        assertEquals(200_000, m.outstanding)
    }

    @Test
    fun `thu mot phan co ti le`() {
        val m = view(1, repaid = 50_000).toRowModel()
        assertEquals(DebtProgress.PARTIAL, m.progress)
        assertEquals(0.25f, m.fraction, 0.001f)
    }

    @Test
    fun `da thu du hien tong goc chu khong phai 0`() {
        val m = view(1, repaid = 200_000, closedAt = 5L).toRowModel()
        assertEquals(DebtProgress.SETTLED, m.progress)
        assertEquals(200_000, m.total)
        assertEquals(1f, m.fraction, 0.001f)
    }

    @Test
    fun `tong gom ca vay them va lai`() {
        val m = view(1, amount = 100_000, increased = 50_000, interest = 10_000, repaid = 80_000).toRowModel()
        assertEquals(160_000, m.total)
        assertEquals(80_000, m.outstanding)
    }

    @Test
    fun `di vay duoc nhan dien la khong phai cho vay`() {
        assertEquals(false, view(1, direction = DebtDirection.BORROWED).toRowModel().lent)
        assertEquals(true, view(1).toRowModel().lent)
    }

    @Test
    fun `sap xep qua han truoc roi han gan roi con nhieu roi da xong`() {
        val settled = view(1, repaid = 200_000, closedAt = 9L)
        val big = view(2, amount = 900_000)
        val small = view(3, amount = 100_000)
        val dueSoon = view(4, due = "2026-12-01")
        val late = view(5, due = "2026-11-01", overdue = true)
        val sorted = listOf(settled, big, small, dueSoon, late).sortedForDisplay().map { it.debt.id }
        assertEquals(listOf(5L, 4L, 2L, 3L, 1L), sorted)
    }
}
