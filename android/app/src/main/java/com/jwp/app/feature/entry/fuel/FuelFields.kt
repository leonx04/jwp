package com.jwp.app.feature.entry.fuel

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.jwp.app.R
import com.jwp.app.feature.entry.form.EntryFormState
import com.jwp.app.feature.entry.form.EntryFormViewModel
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/** Ô giá xăng mỗi lít và số km khi khoản chi là đổ xăng; gợi ý giá lần trước và số lít ước tính. */
@Composable
fun FuelFields(state: EntryFormState, viewModel: EntryFormViewModel) {
    val colors = JwpTheme.colors
    JwpTextField(
        label = stringResource(R.string.fuel_price),
        value = state.fuelPriceText,
        onValueChange = viewModel::setFuelPrice,
        placeholder = state.lastFuel?.pricePerLiter?.toString(),
        isAmount = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    // Giá gõ dở (chữ, rỗng) thì bỏ qua phần so sánh thay vì báo lỗi
    val price = state.fuelPriceText.trim().toLongOrNull()
    val last = state.lastFuel?.pricePerLiter
    if (last != null) {
        JwpText(
            text = stringResource(R.string.fuel_last_price, moneyString(last)),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        if (price != null && price > 0) {
            val diff = moneyString(kotlin.math.abs(price - last))
            val text = when (priceChange(price, last)) {
                PriceChange.UP -> stringResource(R.string.fuel_up, diff)
                PriceChange.DOWN -> stringResource(R.string.fuel_down, diff)
                PriceChange.SAME -> stringResource(R.string.fuel_same)
            }
            JwpText(text = text, style = JwpTheme.type.caption, color = colors.textMuted)
        }
    }
    // Chỉ ước tính khi số tiền là số thuần (gõ tắt 50k thì bỏ qua); không gọi lõi Rust trong lúc vẽ giao diện
    val amount = state.amountText.trim().replace(".", "").replace(",", "").toLongOrNull()
    if (price != null && price > 0 && amount != null) {
        JwpText(
            text = stringResource(R.string.fuel_liters, String.format(androidx.compose.ui.platform.LocalConfiguration.current.locales[0], "%.2f", estimatedLiters(amount, price))),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
    }
    JwpTextField(
        label = stringResource(R.string.fuel_odometer),
        value = state.fuelOdometerText,
        onValueChange = viewModel::setFuelOdometer,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
