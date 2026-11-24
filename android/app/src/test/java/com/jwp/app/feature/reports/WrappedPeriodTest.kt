package com.jwp.app.feature.reports

import com.jwp.app.feature.reports.wrapped.WrappedPeriod
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class WrappedPeriodTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = LocalDate.of(2026, 11, 21).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun date(ms: Long): LocalDate = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    @Test
    fun `thang nay va thang truoc`() {
        val thisMonth = WrappedPeriod.THIS_MONTH.range(now, zone)
        assertEquals(LocalDate.of(2026, 11, 1), date(thisMonth.fromMs))
        assertEquals(LocalDate.of(2026, 12, 1), date(thisMonth.toMs))
        val last = WrappedPeriod.LAST_MONTH.range(now, zone)
        assertEquals(LocalDate.of(2026, 10, 1), date(last.fromMs))
        assertEquals(LocalDate.of(2026, 11, 1), date(last.toMs))
    }

    @Test
    fun `ba thang gan day ket thuc o thang nay`() {
        val r = WrappedPeriod.LAST_3_MONTHS.range(now, zone)
        assertEquals(LocalDate.of(2026, 9, 1), date(r.fromMs))
        assertEquals(LocalDate.of(2026, 12, 1), date(r.toMs))
    }

    @Test
    fun `nam nay tu 1 thang 1 den 1 thang 1 nam sau`() {
        val r = WrappedPeriod.THIS_YEAR.range(now, zone)
        assertEquals(LocalDate.of(2026, 1, 1), date(r.fromMs))
        assertEquals(LocalDate.of(2027, 1, 1), date(r.toMs))
    }

    @Test
    fun `thang truoc di qua dau nam`() {
        val january = LocalDate.of(2026, 1, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val r = WrappedPeriod.LAST_MONTH.range(january, zone)
        assertEquals(LocalDate.of(2025, 12, 1), date(r.fromMs))
    }
}
