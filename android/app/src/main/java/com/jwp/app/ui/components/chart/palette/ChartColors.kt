package com.jwp.app.ui.components.chart.palette

import androidx.compose.ui.graphics.Color

/** Màu luân phiên cho các phần của biểu đồ khi danh mục không có màu riêng. */
val CHART_COLORS: List<Color> = listOf(
    Color(0xFF4F7CFF),
    Color(0xFFFF8A4C),
    Color(0xFF2FBF8F),
    Color(0xFFB36BFF),
    Color(0xFFFF5D73),
    Color(0xFF39B8E6),
    Color(0xFFE6B422),
    Color(0xFF8A94A6),
)

/** Màu thứ `index` trong bảng màu, quay vòng. */
fun chartColor(index: Int): Color = CHART_COLORS[index.mod(CHART_COLORS.size)]
