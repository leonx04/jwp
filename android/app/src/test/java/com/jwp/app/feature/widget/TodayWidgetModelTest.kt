package com.jwp.app.feature.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Budget
import uniffi.jwp_core.BudgetProgress
import uniffi.jwp_core.BudgetState
import uniffi.jwp_core.WeekendRule

class TodayWidgetModelTest {
    private fun progress(name: String, amount: Long, ratio: Double, state: BudgetState) = BudgetProgress(
        budget = Budget(
            id = 1L,
            name = name,
            amount = amount,
            startDay = null,
            weekendRule = WeekendRule.NONE,
            categoryIds = emptyList(),
            accountIds = emptyList(),
        ),
        periodStart = 0L,
        periodEnd = 1L,
        spent = (amount * ratio).toLong(),
        remaining = amount - (amount * ratio).toLong(),
        ratio = ratio,
        state = state,
        daysLeft = 10u,
        perDay = 0L,
        projected = 0L,
        willExceed = false,
    )

    @Test
    fun `khong co ngan sach thi khong hien`() {
        assertNull(pickWidgetBudget(emptyList()))
    }

    @Test
    fun `uu tien ngan sach da vuot roi den sap het`() {
        val picked = pickWidgetBudget(
            listOf(
                progress("Ăn uống", 1_000_000, 0.9, BudgetState.WARNING),
                progress("Đi lại", 500_000, 1.2, BudgetState.OVER),
                progress("Quà", 300_000, 0.3, BudgetState.OK),
            ),
        )
        assertEquals("Đi lại", picked?.name)
        assertEquals(120, picked?.percent)
        assertTrue(picked?.over == true)
    }

    @Test
    fun `cung muc thi lay ngan sach dung nhieu hon`() {
        val picked = pickWidgetBudget(
            listOf(progress("A", 100, 0.2, BudgetState.OK), progress("B", 100, 0.5, BudgetState.OK)),
        )
        assertEquals("B", picked?.name)
        assertEquals(50, picked?.percent)
    }

    @Test
    fun `bo qua han muc 0 va gioi han phan tram hien thi`() {
        assertNull(pickWidgetBudget(listOf(progress("Zero", 0, 5.0, BudgetState.OVER))))
        assertEquals(999, pickWidgetBudget(listOf(progress("Vượt xa", 10, 50.0, BudgetState.OVER)))?.percent)
    }
}
