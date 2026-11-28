package com.jwp.app.feature.stats

import com.jwp.app.feature.stats.overview.percentChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PercentChangeTest {
    @Test
    fun `lam tron giong bao cao thang`() {
        // Số thật đã lệch 29% / 30% giữa hai màn
        assertEquals(-30, percentChange(11_590_000, 8_119_500))
        assertEquals(-33, percentChange(10_981_000, 7_328_500))
        assertEquals(50, percentChange(100, 150))
        assertEquals(1, percentChange(200, 201))
        assertEquals(-1, percentChange(200, 199))
        assertNull(percentChange(0, 5))
    }
}
