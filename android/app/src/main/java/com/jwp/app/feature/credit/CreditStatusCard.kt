package com.jwp.app.feature.credit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.chart.progress.ProgressBar
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.CreditStatus

/** Số phần trăm hạn mức hiển thị tối đa trên thanh (vượt vẫn hiện số thật ở chữ). */
private const val FULL_PERCENT = 100f

/** Thẻ tình trạng ví trả sau: nợ, hạn mức còn lại, sao kê gần nhất và hạn thanh toán. */
@Composable
fun CreditStatusCard(status: CreditStatus, modifier: Modifier = Modifier) {
    val colors = JwpTheme.colors
    val formatter = LocalDateFormatter.current
    val percent = status.utilizationPercent?.toInt()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        JwpText(
            text = stringResource(R.string.credit_owed, moneyString(status.owed)),
            style = JwpTheme.type.bodyStrong,
        )
        if (percent != null && status.available != null) {
            ProgressBar(
                fraction = percent / FULL_PERCENT,
                color = if (status.highUtilization) colors.expense else colors.income,
                trackColor = colors.surfaceAlt,
            )
            JwpText(
                text = stringResource(R.string.credit_limit_left, moneyString(status.available!!), percent),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
            if (status.highUtilization) {
                JwpText(text = stringResource(R.string.credit_high), style = JwpTheme.type.caption, color = colors.expense)
            }
        }
        val close = status.statementCloseDate?.let(::parseIso)
        if (close != null) {
            JwpText(
                text = stringResource(R.string.credit_statement, formatter.day(close), moneyString(status.statementAmount)),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        val due = status.dueDate?.let(::parseIso)
        if (due != null && status.statementAmount > 0) {
            if (status.remainingDue > 0) {
                JwpText(
                    text = stringResource(R.string.credit_due, formatter.day(due), moneyString(status.remainingDue)),
                    style = JwpTheme.type.caption,
                    color = if ((status.daysToDue ?: 0L) < 0) colors.expense else colors.text,
                )
            } else {
                JwpText(text = stringResource(R.string.credit_paid_up), style = JwpTheme.type.caption, color = colors.income)
            }
        }
    }
}
