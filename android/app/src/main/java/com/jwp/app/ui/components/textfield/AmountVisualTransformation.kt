package com.jwp.app.ui.components.textfield

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Số chữ số mỗi nhóm khi ngăn cách hàng nghìn. */
private const val GROUP_SIZE = 3

/**
 * Hiển thị số tiền có dấu ngăn cách hàng nghìn ngay khi gõ (`1500000` → `1.500.000`).
 *
 * Chỉ định dạng khi nội dung là số thuần (có thể có dấu `-` đầu). Nội dung có chữ (`50k`, `1,5tr`)
 * hoặc dấu thập phân được giữ nguyên để lõi Rust đọc. Văn bản thật trong ô vẫn là chuỗi gốc,
 * nên không đổi cách lưu và đọc số tiền.
 */
class AmountVisualTransformation(private val separator: Char) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val formatted = groupDigits(text.text, separator)
        if (formatted == text.text) return TransformedText(text, OffsetMapping.Identity)
        return TransformedText(AnnotatedString(formatted), GroupedOffsets(text.text, formatted))
    }

    /** Ánh xạ vị trí con trỏ giữa chuỗi gốc và chuỗi đã chèn dấu ngăn cách. */
    private class GroupedOffsets(private val original: String, private val shown: String) : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            // Số dấu ngăn cách nằm trước vị trí `offset` của chuỗi gốc
            var seen = 0
            var shownIndex = 0
            while (seen < offset.coerceIn(0, original.length) && shownIndex < shown.length) {
                if (shown[shownIndex] == original.getOrNull(seen)) seen++
                shownIndex++
            }
            return shownIndex
        }

        override fun transformedToOriginal(offset: Int): Int {
            val clamped = offset.coerceIn(0, shown.length)
            var seen = 0
            for (i in 0 until clamped) {
                if (seen < original.length && shown[i] == original[seen]) seen++
            }
            return seen
        }
    }
}

/**
 * Chèn `separator` giữa các nhóm 3 chữ số tính từ bên phải; chuỗi không phải số thuần thì trả nguyên.
 * Ví dụ: `1500000` → `1.500.000`, `-2500` → `-2.500`, `50k` → `50k`.
 */
fun groupDigits(raw: String, separator: Char): String {
    val negative = raw.startsWith('-')
    val digits = if (negative) raw.drop(1) else raw
    if (digits.length <= GROUP_SIZE || digits.any { !it.isDigit() }) return raw
    val grouped = digits.reversed().chunked(GROUP_SIZE).joinToString(separator.toString()).reversed()
    return if (negative) "-$grouped" else grouped
}
