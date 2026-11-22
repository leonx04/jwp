package com.jwp.app.feature.transactions.list

import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelinePeriodTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val latest = YearMonth.of(2026, 11)

    @Test
    fun `tat ca thoi gian khong gioi han`() {
        assertNull(TimelinePeriod.All.range(zone))
    }

    @Test
    fun `thang co khoang dau thang den dau thang sau`() {
        val range = TimelinePeriod.Month(YearMonth.of(2026, 11)).range(zone)!!
        assertEquals(30L * 24 * 60 * 60 * 1000, range.toMs - range.fromMs)
        val december = TimelinePeriod.Month(YearMonth.of(2026, 12)).range(zone)!!
        assertEquals(range.toMs, december.fromMs)
    }

    @Test
    fun `thang hai nam nhuan co 29 ngay`() {
        val range = TimelinePeriod.Month(YearMonth.of(2028, 2)).range(zone)!!
        assertEquals(29L * 24 * 60 * 60 * 1000, range.toMs - range.fromMs)
    }

    @Test
    fun `lui va tien thang, khong vuot thang moi nhat`() {
        val nov = TimelinePeriod.Month(latest)
        assertFalse(nov.canGoNext(latest))
        assertEquals(nov, nov.next(latest))
        val oct = nov.previous()
        assertEquals(TimelinePeriod.Month(YearMonth.of(2026, 10)), oct)
        assertTrue(oct.canGoNext(latest))
        assertEquals(nov, oct.next(latest))
    }

    @Test
    fun `lui qua nam`() {
        val jan = TimelinePeriod.Month(YearMonth.of(2026, 1))
        assertEquals(TimelinePeriod.Month(YearMonth.of(2025, 12)), jan.previous())
    }

    @Test
    fun `tat ca thi lui tien deu giu nguyen`() {
        assertEquals(TimelinePeriod.All, TimelinePeriod.All.previous())
        assertEquals(TimelinePeriod.All, TimelinePeriod.All.next(latest))
        assertFalse(TimelinePeriod.All.canGoNext(latest))
    }
}
