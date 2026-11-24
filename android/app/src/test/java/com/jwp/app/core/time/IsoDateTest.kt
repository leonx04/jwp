package com.jwp.app.core.time

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IsoDateTest {
    private fun ms(y: Int, m: Int, d: Int, h: Int, min: Int) =
        LocalDateTime.of(y, m, d, h, min).atZone(VN_ZONE).toInstant().toEpochMilli()

    @Test
    fun `giu gio trong ngay, doi sang ngay da nhap`() {
        val now = ms(2026, 11, 21, 15, 42)
        assertEquals(ms(2026, 11, 20, 15, 42), isoDateAtTimeOf("2026-11-20", now))
    }

    @Test
    fun `sai dinh dang thi null`() {
        assertNull(isoDateAtTimeOf("20/11/2026", 0L))
        assertNull(isoDateAtTimeOf("", 0L))
    }
}
