package com.jwp.app.core.format

import android.icu.text.CompactDecimalFormat
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Che số tiền khi người dùng bật "Ẩn số dư". */
const val HIDDEN_AMOUNT = "••••"

private const val CURRENCY_CODE = "VND"

/** Ký hiệu tiền mặc định (₫). */
const val DEFAULT_SYMBOL = "\u20AB"

/**
 * Hiển thị tiền theo ngôn ngữ đang dùng, bằng bộ định dạng của hệ thống (ICU):
 * `1.500.000 ₫` / `1,5 Tr` (vi), `₫1,500,000` / `1.5M` (en).
 * Tiền luôn là số đồng nguyên; không tự ghép dấu phân cách.
 */
class MoneyFormatter(locale: Locale, private val symbol: String = DEFAULT_SYMBOL) {
    private val full: NumberFormat = NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(CURRENCY_CODE)
        maximumFractionDigits = 0
        // Ký hiệu do người dùng chọn thay cho ký hiệu mặc định của ngôn ngữ
        (this as? DecimalFormat)?.let { format ->
            format.decimalFormatSymbols = format.decimalFormatSymbols.apply { currencySymbol = symbol }
        }
    }

    private val compact: android.icu.text.NumberFormat =
        CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT).apply {
            maximumFractionDigits = 1
        }

    /** Đầy đủ, ví dụ `1.500.000 ₫`. */
    fun full(amount: Long): String = full.format(amount)

    private val isVietnamese = locale.language == "vi"

    private val decimal: NumberFormat = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 1
    }

    /** Rút gọn, ví dụ `1,5tr` (vi) hoặc `1.5M` (en). */
    fun compact(amount: Long): String = if (isVietnamese) compactVietnamese(amount) else compact.format(amount)

    /** ICU viết "1,5 Tr" / "50 N" khó đọc; người Việt quen `50k`, `1,5tr`, `2 tỷ`. */
    private fun compactVietnamese(amount: Long): String {
        val abs = kotlin.math.abs(amount)
        val (divisor, unit) = when {
            abs >= BILLION -> BILLION to " tỷ"
            abs >= MILLION -> MILLION to "tr"
            abs >= THOUSAND -> THOUSAND to "k"
            else -> return full.format(amount)
        }
        return decimal.format(amount.toDouble() / divisor) + unit
    }

    private companion object {
        const val THOUSAND = 1_000L
        const val MILLION = 1_000_000L
        const val BILLION = 1_000_000_000L
    }
}
