package com.jwp.app.ui.theme.palette

import androidx.compose.ui.graphics.Color

/**
 * Bảng màu để người dùng gán cho ví và danh mục (theo bộ màu của app cũ).
 * Lưu trong DB dạng `#rrggbb` viết thường.
 */
val ENTITY_COLORS: List<String> = listOf(
    "#4f46e5", // chàm
    "#1c6cff", // xanh dương
    "#7c3aed", // tím
    "#0369a1", // xanh trời
    "#0f766e", // xanh ngọc
    "#15803d", // xanh lá
    "#b45309", // vàng nghệ
    "#c2410c", // cam
    "#e11d48", // hồng đỏ
    "#db2777", // hồng
    "#475569", // xám than
)

/** Đọc `#rrggbb` thành [Color]; không hợp lệ thì `null`. */
fun parseHexColor(hex: String?): Color? {
    if (hex == null || hex.length != 7 || hex[0] != '#') return null
    val value = hex.substring(1).toLongOrNull(16) ?: return null
    return Color(0xFF000000 or value)
}
