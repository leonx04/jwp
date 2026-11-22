package com.jwp.app.feature.today.upcoming

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
            listOf(
                item("Tiền nhà", "2026-11-25", 3_000_000),
                item("Lương", "2026-12-01", 20_000_000, flow = Flow.INCOME),
                item("Đã trả", "2026-11-23", state = ItemState.PAID),
                item("Quá mốc", "2026-12-05"),
                item("Điện", "2026-11-30", 500_000),
            ),
            untilDate = "2026-12-01",
            today = today,
        )
        assertEquals(listOf("Tiền nhà", "Điện"), result.items.map { it.title })
        assertEquals(3_500_000L, result.total)
    }

    @Test
    fun `khoan qua han dem rieng va xep truoc`() {
        val result = buildUpcoming(
            listOf(item("Sắp tới", "2026-11-25"), item("Trễ", "2026-11-10")),
            untilDate = "2026-12-01",
            today = today,
        )
        assertEquals("Trễ", result.items.first().title)
        assertEquals(1, result.overdueCount)
    }

    @Test
    fun `khong co khoan nao thi rong`() {
        val result = buildUpcoming(emptyList(), "2026-12-01", today)
        assertTrue(result.isEmpty)
        assertEquals(0L, result.total)
    }
}
