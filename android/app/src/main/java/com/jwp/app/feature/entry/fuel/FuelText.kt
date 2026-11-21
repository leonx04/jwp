package com.jwp.app.feature.entry.fuel

import com.jwp.app.ui.components.iconcatalog.normalizeForSearch

/**
 * Tiêu đề có phải đổ xăng không: "Đổ xăng", "xăng xe", "nhiên liệu"... (không phân biệt dấu, hoa thường).
 * Khớp quy tắc `is_fuel_text` của lõi Rust.
 */
fun isFuelText(text: String): Boolean {
    val key = normalizeForSearch(text)
    val words = key.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    return "xang" in words || key.contains("nhien lieu")
}

/** Số lít ước tính (làm tròn 2 chữ số) từ số tiền và giá mỗi lít; 0 nếu giá không hợp lệ. */
fun estimatedLiters(amount: Long, pricePerLiter: Long): Double =
    if (pricePerLiter > 0) Math.round(amount.toDouble() / pricePerLiter * 100) / 100.0 else 0.0

/** Hướng thay đổi giá so với lần đổ trước. */
enum class PriceChange { UP, DOWN, SAME }

/** So giá hiện tại với giá lần trước. */
fun priceChange(price: Long, last: Long): PriceChange = when {
    price > last -> PriceChange.UP
    price < last -> PriceChange.DOWN
    else -> PriceChange.SAME
}
