package com.jwp.app.feature.paycycle

import com.jwp.app.feature.paycycle.format.cycleMonthOf
import com.jwp.app.feature.paycycle.format.cycleRangeLabel
import com.jwp.app.feature.paycycle.format.isoRangeLabel
import com.jwp.app.feature.paycycle.format.shortDate
import com.jwp.app.feature.paycycle.overview.parsePayDay
import com.jwp.app.feature.paycycle.today.shouldPromptAllocation
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.CycleOverview
import uniffi.jwp_core.Obligation
import uniffi.jwp_core.ObligationSource
import uniffi.jwp_core.PayCycle

class PayCycleUiTest {
    @Test
    fun `thang cua ky dang chay doi vao ngay nhan luong`() {
        assertEquals(YearMonth.of(2026, 10), cycleMonthOf(LocalDate.of(2026, 11, 16), 17))
        assertEquals(YearMonth.of(2026, 11), cycleMonthOf(LocalDate.of(2026, 11, 17), 17))
        assertEquals(YearMonth.of(2027, 2), cycleMonthOf(LocalDate.of(2027, 2, 28), 31))
    }

    @Test
    fun `nhan khoang ngay ke ca thang thieu ngay`() {
        assertEquals("17/12 – 16/01", cycleRangeLabel(YearMonth.of(2026, 12), 17))
        assertEquals("31/01 – 27/02", cycleRangeLabel(YearMonth.of(2027, 1), 31))
        assertEquals("17/11 – 16/12", isoRangeLabel("2026-11-17", "2026-12-16"))
        assertEquals("05/12", shortDate("2026-12-05"))
        assertEquals("hỏng", shortDate("hỏng"))
    }

    @Test
    fun `ngay luong chi nhan 1 den 31`() {
        assertEquals(17, parsePayDay(" 17 "))
        assertNull(parsePayDay("0"))
        assertNull(parsePayDay("32"))
        assertNull(parsePayDay("abc"))
    }

    private fun overview(received: Long, envelopes: Int = 0, daysLeft: UInt = 20u, expected: Long = 8_000_000) = CycleOverview(
        cycle = PayCycle("2026-11-17", "2026-12-16", 0L, 1L),
        payDay = 17u,
        payDayInferred = true,
        expectedIncome = expected,
        receivedIncome = received,
        incomeBase = maxOf(received, expected),
        obligations = List(envelopes) {
            Obligation(ObligationSource.ENVELOPE, it.toLong(), "e", null, 1L, 0L, false, null)
        },
        committed = 0L,
        committedPaid = 0L,
        committedPercent = 0u,
        limitPercent = 50u,
        overLimit = false,
        spentFree = 0L,
        freeLeft = 0L,
        daysLeft = daysLeft,
        daysUntilStart = 0u,
        perDay = 0L,
    )

    @Test
    fun `moi chia phong bi khi luong da ve va chua co phong bi`() {
        assertTrue(shouldPromptAllocation(overview(received = 8_000_000)))
        assertTrue(shouldPromptAllocation(overview(received = 4_800_000)))
        assertFalse(shouldPromptAllocation(overview(received = 100_000)))
        assertFalse(shouldPromptAllocation(overview(received = 8_000_000, envelopes = 1)))
        assertFalse(shouldPromptAllocation(overview(received = 8_000_000, daysLeft = 0u)))
        assertFalse(shouldPromptAllocation(overview(received = 8_000_000, expected = 0)))
    }
}
