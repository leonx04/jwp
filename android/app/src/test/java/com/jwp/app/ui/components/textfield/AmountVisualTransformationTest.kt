package com.jwp.app.ui.components.textfield

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountVisualTransformationTest {
    @Test
    fun `chen dau ngan cach hang nghin`() {
        assertEquals("1.500.000", groupDigits("1500000", '.'))
        assertEquals("1,500,000", groupDigits("1500000", ','))
        assertEquals("999", groupDigits("999", '.'))
        assertEquals("1.000", groupDigits("1000", '.'))
        assertEquals("-2.500", groupDigits("-2500", '.'))
    }

    @Test
    fun `noi dung co chu hoac dau thap phan duoc giu nguyen`() {
        for (raw in listOf("50k", "1,5tr", "2tr5", "1.2 tỷ", "12.5", "", "-", "abc")) {
            assertEquals(raw, groupDigits(raw, '.'))
        }
    }

    @Test
    fun `vi tri con tro duoc anh xa dung`() {
        val result = AmountVisualTransformation('.').filter(AnnotatedString("1500000"))
        assertEquals("1.500.000", result.text.text)
        val map = result.offsetMapping
        // cuối chuỗi gốc (7) ↔ cuối chuỗi hiển thị (9)
        assertEquals(9, map.originalToTransformed(7))
        assertEquals(7, map.transformedToOriginal(9))
        // đầu chuỗi
        assertEquals(0, map.originalToTransformed(0))
        assertEquals(0, map.transformedToOriginal(0))
        // sau chữ số đầu tiên: "1" → "1" (chưa có dấu), sau 2 chữ số: "1.5" = 3 ký tự
        assertEquals(1, map.originalToTransformed(1))
        assertEquals(3, map.originalToTransformed(2))
        assertEquals(2, map.transformedToOriginal(3))
    }

    @Test
    fun `chuoi khong doi thi dung anh xa dong nhat`() {
        val result = AmountVisualTransformation('.').filter(AnnotatedString("50k"))
        assertEquals("50k", result.text.text)
        assertEquals(2, result.offsetMapping.originalToTransformed(2))
    }
}
