package com.jwp.app.core.images

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomIconTest {
    @Test
    fun `khoa moi dung dang va du ngan cho loi Rust`() {
        val key = CustomIconKey.create(1_700_000_000_000L, Random(1))
        assertTrue(CustomIconKey.isCustom(key))
        assertTrue("khoá phải ≤ 40 ký tự: $key", key.length <= 40)
        assertTrue(key.all { it.isLowerCase() || it.isDigit() || it == ':' })
    }

    @Test
    fun `chi nhan khoa anh hop le`() {
        assertEquals("abc123", CustomIconKey.idOf("img:abc123"))
        assertNull(CustomIconKey.idOf(null))
        assertNull(CustomIconKey.idOf("bank"))
        assertNull(CustomIconKey.idOf("img:"))
        assertNull(CustomIconKey.idOf("img:AB"))
        assertNull(CustomIconKey.idOf("img:../../etc"))
        assertFalse(CustomIconKey.isCustom("restaurant"))
    }

    @Test
    fun `cat vuong o giua`() {
        assertEquals(SquareCrop(250, 0, 500), centerSquare(1000, 500).let { SquareCrop(it.x, it.y, it.side) })
        assertEquals(SquareCrop(0, 100, 300), centerSquare(300, 500))
        assertEquals(SquareCrop(0, 0, 64), centerSquare(64, 64))
    }

    @Test
    fun `he so thu nho giu anh khong nho hon dich`() {
        assertEquals(1, sampleSizeFor(300, 300, 192))
        assertEquals(2, sampleSizeFor(400, 800, 192))
        assertEquals(4, sampleSizeFor(4000, 3000, 700))
        assertEquals(1, sampleSizeFor(100, 100, 192))
    }
}
