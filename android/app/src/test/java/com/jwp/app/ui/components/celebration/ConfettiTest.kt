package com.jwp.app.ui.components.celebration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfettiTest {
    @Test
    fun `cung seed cho cung ket qua`() {
        assertEquals(makeConfetti(7), makeConfetti(7))
        assertEquals(48, makeConfetti(7).size)
    }

    @Test
    fun `manh giay bat dau phia tren va roi xuong`() {
        makeConfetti(3).forEach { piece ->
            val start = confettiPosition(piece, 0f)
            val end = confettiPosition(piece, 1f)
            assertTrue("bắt đầu trên khung hình", start.y < 0f)
            assertTrue("kết thúc dưới khung hình", end.y > 1f)
            assertTrue("rơi xuống đều", confettiPosition(piece, 0.6f).y > confettiPosition(piece, 0.3f).y)
        }
    }

    @Test
    fun `manh giay khong troi xa khoi man hinh theo chieu ngang`() {
        makeConfetti(11).forEach { piece ->
            val x = confettiPosition(piece, 1f).x
            assertTrue(x > -0.2f && x < 1.2f)
        }
    }
}
