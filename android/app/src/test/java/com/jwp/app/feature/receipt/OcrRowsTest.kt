package com.jwp.app.feature.receipt

import com.jwp.app.feature.receipt.ocr.OcrLine
import com.jwp.app.feature.receipt.ocr.mergeRows
import org.junit.Assert.assertEquals
import org.junit.Test

class OcrRowsTest {
    private fun line(text: String, left: Int, top: Int, bottom: Int = top + 20, right: Int = left + 100) =
        OcrLine(text, left, top, right, bottom)

    @Test
    fun `ghep nhan va gia tri cung hang`() {
        val merged = mergeRows(
            listOf(
                line("150.000 VND", left = 300, top = 102),
                line("Số tiền", left = 10, top = 100),
                line("Người nhận", left = 10, top = 140),
                line("NGUYEN VAN AN", left = 300, top = 141),
            ),
        )
        assertEquals("Số tiền   150.000 VND\nNgười nhận   NGUYEN VAN AN", merged)
    }

    @Test
    fun `cac hang xep tu tren xuong du dau vao lon xon`() {
        val merged = mergeRows(listOf(line("C", 0, 200), line("A", 0, 0), line("B", 0, 100)))
        assertEquals("A\nB\nC", merged)
    }

    @Test
    fun `hai dong lech nhau qua nhieu khong gop`() {
        // dòng 2 chỉ chồng 5/20 = 25% < 50%
        val merged = mergeRows(listOf(line("Trên", 0, 0), line("Dưới", 200, 15)))
        assertEquals("Trên\nDưới", merged)
    }

    @Test
    fun `bo dong rong va dong khong co chieu cao`() {
        val merged = mergeRows(listOf(line("  ", 0, 0), line("x", 0, 50, bottom = 50), line("Thật", 0, 100)))
        assertEquals("Thật", merged)
        assertEquals("", mergeRows(emptyList()))
    }
}
