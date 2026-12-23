package com.jwp.app.feature.today.upcoming

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DueInstallment
import uniffi.jwp_core.Flow
import uniffi.jwp_core.ItemState
import uniffi.jwp_core.ScheduledItem

class UpcomingExpensesTest {
    private val today = LocalDate.of(2026, 11, 21)

    private fun item(
        title: String,
        date: String,
        amount: Long = 100,
        flow: Flow = Flow.EXPENSE,
        state: ItemState = ItemState.PENDING,
    ) = ScheduledItem(
        scheduleId = 1L,
        flow = flow,
        title = title,
        amount = amount,
        isEstimate = false,
        accountId = 1L,
        categoryId = null,
        dueDate = date,
        date = date,
        state = state,
        transactionId = null,
        autoPost = false,
        remindDaysBefore = 1u,
        remindTime = "09:00",
    )

    @Test
    fun `chi giu khoan chi chua tra den moc luong`() {
        val result = buildUpcoming(
            scheduled = listOf(
                item("Tiền nhà", "2026-11-25", 3_000_000),
                item("Lương", "2026-12-01", 20_000_000, flow = Flow.INCOME),
                item("Đã trả", "2026-11-23", state = ItemState.PAID),
                item("Quá mốc", "2026-12-05"),
                item("Điện", "2026-11-30", 500_000),
            ),
            installments = emptyList(),
            credits = emptyList(),
            untilDate = "2026-12-01",
            today = today,
        )
        assertEquals(listOf("Tiền nhà", "Điện"), result.items.map { it.title })
        assertEquals(3_500_000L, result.total)
    }

    @Test
    fun `khoan qua han dem rieng va xep truoc`() {
        val result = buildUpcoming(
            scheduled = listOf(item("Sắp tới", "2026-11-25"), item("Trễ", "2026-11-10")),
            installments = emptyList(),
            credits = emptyList(),
            untilDate = "2026-12-01",
            today = today,
        )
        assertEquals("Trễ", result.items.first().title)
        assertEquals(1, result.overdueCount)
    }

    @Test
    fun `khong co khoan nao thi rong`() {
        val result = buildUpcoming(emptyList(), emptyList(), emptyList(), "2026-12-01", today)
        assertTrue(result.isEmpty)
        assertEquals(0L, result.total)
    }

    private fun due(person: String, date: String, amount: Long, direction: DebtDirection) = DueInstallment(
        debtId = 1L,
        personName = person,
        direction = direction,
        number = 1u,
        dueDate = date,
        amount = amount,
        overdue = false,
    )

    @Test
    fun `ky tra gop chi tinh khi minh la nguoi tra va gop chung voi lich`() {
        val result = buildUpcoming(
            scheduled = listOf(item("Điện", "2026-11-30", 500_000)),
            installments = listOf(
                due("Phương", "2026-11-25", 1_000_000, DebtDirection.BORROWED),
                due("Hùng", "2026-11-26", 700_000, DebtDirection.LENT), // người khác trả mình: không phải khoản chi
                due("Mẹ", "2026-12-10", 300_000, DebtDirection.BORROWED), // quá mốc
            ),
            credits = emptyList(),
            untilDate = "2026-12-01",
            today = today,
        )
        assertEquals(listOf("Phương", "Điện"), result.items.map { it.title })
        assertEquals(1_500_000L, result.total)
    }

    private fun credit(name: String, due: String?, remaining: Long) = CreditStatus(
        accountId = 1L,
        accountName = name,
        owed = remaining,
        creditLimit = null,
        available = null,
        utilizationPercent = null,
        highUtilization = false,
        statementCloseDate = null,
        statementAmount = remaining,
        statementIsCustom = false,
        paidSinceClose = 0L,
        remainingDue = remaining,
        dueDate = due,
        daysToDue = null,
    )

    @Test
    fun `ky thanh toan the chi tinh khi con phai tra va co han den moc luong`() {
        val result = buildUpcoming(
            scheduled = emptyList(),
            installments = emptyList(),
            credits = listOf(
                credit("SPayLater", "2026-11-28", 800_000),
                credit("Thẻ A", "2026-12-15", 500_000), // quá mốc
                credit("Thẻ B", null, 300_000), // chưa đặt hạn
                credit("Thẻ C", "2026-11-26", 0), // đã trả đủ
            ),
            untilDate = "2026-12-01",
            today = today,
        )
        assertEquals(listOf("SPayLater"), result.items.map { it.title })
        assertEquals(800_000L, result.total)
    }
}
