package com.jwp.app.ui.components.formatters

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.jwp.app.core.format.DateFormatter
import com.jwp.app.core.format.MoneyFormatter
import java.text.DecimalFormatSymbols

val LocalMoneyFormatter = compositionLocalOf<MoneyFormatter> { error("Thiếu ProvideFormatters") }
val LocalDateFormatter = compositionLocalOf<DateFormatter> { error("Thiếu ProvideFormatters") }

/** `true` khi người dùng bật "Ẩn số dư". */
val LocalHideBalance = compositionLocalOf { false }

/** Dấu ngăn cách hàng nghìn của ngôn ngữ hiện tại (`.` ở vi, `,` ở en). */
val LocalGroupingSeparator = compositionLocalOf { '.' }

/** Cấp bộ định dạng theo ngôn ngữ hiện tại; đổi ngôn ngữ thì tạo lại. */
@Composable
fun ProvideFormatters(hideBalance: Boolean, currencySymbol: String, content: @Composable () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val money = remember(locale, currencySymbol) { MoneyFormatter(locale, currencySymbol) }
    val grouping = remember(locale) { DecimalFormatSymbols.getInstance(locale).groupingSeparator }
    val date = remember(locale) { DateFormatter(locale) }
    CompositionLocalProvider(
        LocalMoneyFormatter provides money,
        LocalDateFormatter provides date,
        LocalHideBalance provides hideBalance,
        LocalGroupingSeparator provides grouping,
        content = content,
    )
}
