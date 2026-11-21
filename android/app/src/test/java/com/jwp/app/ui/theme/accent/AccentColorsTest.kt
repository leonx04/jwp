package com.jwp.app.ui.theme.accent

import androidx.compose.ui.graphics.Color
import com.jwp.app.ui.theme.color.DarkColors
import com.jwp.app.ui.theme.color.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AccentColorsTest {
    @Test
    fun `khong chon mau thi giu nguyen bo mau`() {
        assertSame(LightColors, LightColors.withAccent(null))
    }

    @Test
    fun `chon mau thi doi accent va chu tren nen`() {
        val yellow = Color(0xFFFACC15)
        val light = LightColors.withAccent(yellow)
        assertEquals(yellow, light.accent)
        assertEquals(Color(0xFF0B0D2A), light.onAccent) // nền vàng sáng → chữ tối
        val indigo = LightColors.withAccent(Color(0xFF4F46E5))
        assertEquals(Color(0xFFFFFFFF), indigo.onAccent) // nền chàm tối → chữ trắng
    }

    @Test
    fun `giao dien toi pha trang de mau noi hon`() {
        val base = Color(0xFF4F46E5)
        val dark = DarkColors.withAccent(base)
        assertNotEquals(base, dark.accent)
        assert(dark.accent.red >= base.red && dark.accent.blue >= base.blue)
    }

    @Test
    fun `cac mau khac cua bo mau khong bi doi`() {
        val changed = DarkColors.withAccent(Color(0xFFE11D48))
        assertEquals(DarkColors.background, changed.background)
        assertEquals(DarkColors.expense, changed.expense)
    }
}
