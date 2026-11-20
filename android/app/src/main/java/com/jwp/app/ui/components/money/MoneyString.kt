package com.jwp.app.ui.components.money

import androidx.compose.runtime.Composable
import com.jwp.app.core.format.HIDDEN_AMOUNT
import com.jwp.app.ui.components.formatters.LocalHideBalance
import com.jwp.app.ui.components.formatters.LocalMoneyFormatter

/** Số tiền dạng chữ để ghép vào câu; che đi khi bật "Ẩn số dư". */
@Composable
fun moneyString(amount: Long): String {
    val hidden = LocalHideBalance.current
    val formatter = LocalMoneyFormatter.current
    return if (hidden) HIDDEN_AMOUNT else formatter.full(amount)
}
