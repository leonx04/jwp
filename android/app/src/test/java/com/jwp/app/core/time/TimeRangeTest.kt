package com.jwp.app.core.time

import java.time.ZonedDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeRangeTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    private fun ms(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `thang chua thoi diem la tu dau thang nay den dau thang sau`() {
        val range = monthRange(ms(2026, 11, 20, 15, 30), zone)
        assertEquals(ms(2026, 11, 1), range.fromMs)
        assertEquals(ms(2026, 12, 1), range.toMs)
    }

    @Test
    fun `cuoi thang van thuoc thang do`() {
        val range = monthRange(ms(2026, 11, 30, 23, 59), zone)
        assertEquals(ms(2026, 11, 1), range.fromMs)
    }

    @Test
    fun `qua nam moi`() {
        val range = monthRange(ms(2026, 12, 31, 12), zone)
        assertEquals(ms(2027, 1, 1), range.toMs)
    }

    @Test
    fun `thang 2 nam nhuan co 29 ngay`() {
        val range = monthRange(ms(2028, 2, 10), zone)
        assertEquals(29L, (range.toMs - range.fromMs) / 86_400_000L)
    }

    @Test
    fun `thang truoc qua nam cu`() {
        val range = monthRangeBack(ms(2026, 1, 15), 1, zone)
        assertEquals(ms(2025, 12, 1), range.fromMs)
        assertEquals(ms(2026, 1, 1), range.toMs)
    }

    @Test
    fun `khong lui thi la thang nay`() {
        assertEquals(monthRange(ms(2026, 11, 20), zone), monthRangeBack(ms(2026, 11, 20), 0, zone))
    }

    @Test
    fun `nam thang cua mot moc thoi gian`() {
        assertEquals(2026 to 11, yearMonthOf(ms(2026, 11, 30, 23, 59), zone))
    }
}
