package com.jwp.app.core.format

import android.icu.text.CompactDecimalFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Che số tiền khi người dùng bật "Ẩn số dư". */
const val HIDDEN_AMOUNT = "••••"

private const val CURRENCY_CODE = "VND"

/**
 * Hiển thị tiền theo ngôn ngữ đang dùng, bằng bộ định dạng của hệ thống (ICU):
 * `1.500.000 ₫` / `1,5 Tr` (vi), `₫1,500,000` / `1.5M` (en).
 * Tiền luôn là số đồng nguyên; không tự ghép dấu phân cách.
 */
class MoneyFormatter(locale: Locale) {
    private val full: NumberFormat = NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(CURRENCY_CODE)
        maximumFractionDigits = 0
    }

    private val compact: android.icu.text.NumberFormat =
        CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).apply {
            maximumFractionDigits = 1
        }

    /** Đầy đủ, ví dụ `1.500.000 ₫`. */
    fun full(amount: Long): String = full.format(amount)

    /** Rút gọn, ví dụ `1,5 Tr`. */
    fun compact(amount: Long): String = compact.format(amount)
}
