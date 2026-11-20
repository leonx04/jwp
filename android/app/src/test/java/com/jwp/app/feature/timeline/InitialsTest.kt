package com.jwp.app.feature.timeline

import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test
    fun `lay chu dau cua tu dau va tu cuoi`() {
        assertEquals("ĂU", initialsOf("Ăn uống"))
        assertEquals("CS", initialsOf("Cà phê sáng"))
    }

    @Test
    fun `mot tu thi mot chu`() {
        assertEquals("L", initialsOf("lương"))
    }

    @Test
    fun `rong thi tra ve dau cham`() {
        assertEquals("·", initialsOf("   "))
    }
}
