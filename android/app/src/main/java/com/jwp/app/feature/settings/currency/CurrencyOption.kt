package com.jwp.app.feature.settings.currency

import androidx.annotation.StringRes
import com.jwp.app.R

/**
 * Cách hiển thị tiền. Chỉ đổi ký hiệu và định dạng: số tiền luôn lưu là số nguyên của đơn vị nhỏ nhất
 * (đồng) và không quy đổi tỉ giá. `storage` là chữ lưu trong DB, không đổi sau khi phát hành.
 */
enum class CurrencyOption(
    val storage: String,
    val symbol: String,
    @StringRes val labelRes: Int,
) {
    VND_SIGN("vnd_sign", "\u20AB", R.string.currency_vnd_sign),
    VND_SHORT("vnd_short", "\u0111", R.string.currency_vnd_short),
    VND_CODE("vnd_code", "VND", R.string.currency_vnd_code),
    USD("usd", "$", R.string.currency_usd),
    EUR("eur", "\u20AC", R.string.currency_eur),
    JPY("jpy", "\u00A5", R.string.currency_jpy),
    KRW("krw", "\u20A9", R.string.currency_krw),
    ;

    companion object {
        val Default = VND_SIGN

        /** Đọc giá trị đã lưu; thiếu hoặc lạ thì dùng mặc định. */
        fun fromStorage(value: String?): CurrencyOption = entries.firstOrNull { it.storage == value } ?: Default
    }
}
