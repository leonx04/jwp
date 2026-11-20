package com.jwp.app.ui.components.money

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import com.jwp.app.core.format.HIDDEN_AMOUNT
import com.jwp.app.ui.components.formatters.LocalHideBalance
import com.jwp.app.ui.components.formatters.LocalMoneyFormatter

/** Dấu hiển thị trước số tiền. */
enum class MoneySign(val prefix: String) {
    NONE(""),
    PLUS("+"),
    MINUS("−"),
}

/** Số tiền theo ngôn ngữ; che đi khi bật "Ẩn số dư". Số có độ rộng đều để các dòng thẳng hàng. */
@Composable
fun MoneyText(
    amount: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    sign: MoneySign = MoneySign.NONE,
    compact: Boolean = false,
) {
    val formatter = LocalMoneyFormatter.current
    val hidden = LocalHideBalance.current
    val text = when {
        hidden -> HIDDEN_AMOUNT
        compact -> sign.prefix + formatter.compact(amount)
        else -> sign.prefix + formatter.full(amount)
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, fontFeatureSettings = TABULAR_NUMBERS),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Đặc tính phông `tnum`: chữ số cùng độ rộng, để các số tiền trong danh sách thẳng hàng. */
private const val TABULAR_NUMBERS = "tnum"
