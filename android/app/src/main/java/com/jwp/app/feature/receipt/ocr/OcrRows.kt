package com.jwp.app.feature.receipt.ocr

/** Một dòng chữ nhận dạng được kèm khung toạ độ (điểm ảnh). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
}

/** Hai dòng coi là cùng hàng khi phần chồng lên nhau theo chiều dọc đạt ngần này của dòng thấp hơn. */
private const val SAME_ROW_OVERLAP = 0.5f

/** Chỉ so với ngần này nhóm gần nhất khi tìm hàng (các dòng đã sắp từ trên xuống nên không cần xa hơn). */
private const val LOOKBACK_GROUPS = 3

/** Dải ngăn giữa hai ô của cùng một hàng ("Nhãn   Giá trị"). */
private const val CELL_SEPARATOR = "   "

/**
 * Ghép các dòng OCR cùng hàng ngang thành một hàng chữ. Biên lai hai cột "Nhãn ··· Giá trị" bị ML Kit tách
 * thành hai khối riêng; ghép lại theo toạ độ thì lõi Rust đọc được như một dòng. Thuần để test được.
 *
 * Trả về các hàng cách nhau bằng xuống dòng, từ trên xuống; các ô trong hàng từ trái sang phải.
 */
fun mergeRows(lines: List<OcrLine>): String {
    val usable = lines.filter { it.text.isNotBlank() && it.height > 0 }
    if (usable.isEmpty()) return ""
    val groups = mutableListOf<MutableList<OcrLine>>()
    for (line in usable.sortedWith(compareBy({ it.top }, { it.left }))) {
        val target = groups.takeLast(LOOKBACK_GROUPS).lastOrNull { group ->
            group.any { other ->
                val overlap = minOf(other.bottom, line.bottom) - maxOf(other.top, line.top)
                overlap >= SAME_ROW_OVERLAP * minOf(line.height, other.height)
            }
        }
        if (target != null) target += line else groups += mutableListOf(line)
    }
    return groups.joinToString("\n") { group ->
        group.sortedBy { it.left }.joinToString(CELL_SEPARATOR) { it.text.trim() }
    }
}
