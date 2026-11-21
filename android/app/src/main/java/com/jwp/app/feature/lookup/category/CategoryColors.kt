package com.jwp.app.feature.lookup.category

import androidx.compose.ui.graphics.Color
import com.jwp.app.ui.theme.palette.parseHexColor
import uniffi.jwp_core.Category

/** Màu mặc định của từng danh mục có sẵn (theo `key` trong DB) để mỗi danh mục dễ phân biệt. */
private val DEFAULT_CATEGORY_COLORS: Map<String, Color> = mapOf(
    "food" to Color(0xFFF97316),
    "transport" to Color(0xFF3B82F6),
    "shopping" to Color(0xFFEC4899),
    "bills" to Color(0xFFD9A406),
    "housing" to Color(0xFF14B8A6),
    "health" to Color(0xFFEF4444),
    "entertainment" to Color(0xFF8B5CF6),
    "education" to Color(0xFF6366F1),
    "other_expense" to Color(0xFF64748B),
    "salary" to Color(0xFF22A55E),
    "bonus" to Color(0xFFF59E0B),
    "gift" to Color(0xFFF43F5E),
    "other_income" to Color(0xFF10B981),
)

/** Màu hiển thị: người dùng đã chọn thì dùng, không thì màu mặc định theo khoá; `null` nếu không có cả hai. */
fun Category.displayColorOrNull(): Color? = parseHexColor(color) ?: key?.let(DEFAULT_CATEGORY_COLORS::get)
