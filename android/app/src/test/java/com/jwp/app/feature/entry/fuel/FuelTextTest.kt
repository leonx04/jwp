package com.jwp.app.feature.entry.fuel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelTextTest {
    @Test
    fun `nhan ra tieu de do xang khong phan biet dau`() {
        listOf("Đổ xăng", "xăng xe", "Đổ Xăng 50k", "tiền xang", "Nhiên liệu tháng 11").forEach {
            assertTrue(it, isFuelText(it))
        }
    }

    @Test
    fun `khong nhan nham tieu de khac`() {
        listOf("Phở bò", "xangxe", "Dầu ăn", "", "nhiên").forEach {
            assertFalse(it, isFuelText(it))
        }
    }

    @Test
    fun `so lit uoc tinh lam tron hai chu so`() {
        assertEquals(2.81, estimatedLiters(60_000, 21_350), 0.0001)
        assertEquals(0.0, estimatedLiters(60_000, 0), 0.0)
    }

    @Test
    fun `so sanh gia voi lan truoc`() {
        assertEquals(PriceChange.UP, priceChange(22_000, 21_000))
        assertEquals(PriceChange.DOWN, priceChange(20_000, 21_000))
        assertEquals(PriceChange.SAME, priceChange(21_000, 21_000))
    }
}
