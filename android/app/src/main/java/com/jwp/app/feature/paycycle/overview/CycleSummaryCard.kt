package com.jwp.app.feature.paycycle.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.ui.components.chart.progress.ProgressBar
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.CycleOverview

/** Phép trừ của kỳ: thu nhập − bắt buộc và phong bì − đã tiêu = còn tự do. */
@Composable
fun CycleSummaryCard(overview: CycleOverview) {
    val colors = JwpTheme.colors
    val percent = overview.committedPercent?.toInt()
    ReportCard {
        PaydayCountdown(overview)
        val incomeLabel = if (overview.receivedIncome >= overview.incomeBase) R.string.cycle_income_received else R.string.cycle_income_expected
        Line(stringResource(incomeLabel), overview.incomeBase, colors.income)
        Line(stringResource(R.string.cycle_committed), -overview.committed, colors.text)
        Line(stringResource(R.string.cycle_spent_free), -overview.spentFree, colors.text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            JwpText(text = stringResource(R.string.cycle_free_left), style = JwpTheme.type.bodyStrong)
            MoneyText(
                amount = overview.freeLeft,
                style = JwpTheme.type.title,
                color = if (overview.freeLeft < 0) colors.expense else colors.income,
            )
        }
        if (overview.daysLeft > 0u) {
            JwpText(
                text = stringResource(R.string.cycle_per_day, moneyString(overview.perDay), overview.daysLeft.toInt()),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        if (percent != null) {
            ProgressBar(
                fraction = percent / 100f,
                color = if (overview.overLimit) colors.expense else colors.accent,
                trackColor = colors.surfaceAlt,
            )
            JwpText(
                text = stringResource(
                    if (overview.overLimit) R.string.cycle_over_limit else R.string.cycle_committed_percent,
                    percent,
                    overview.limitPercent.toInt(),
                ),
                style = JwpTheme.type.caption,
                color = if (overview.overLimit) colors.expense else colors.textMuted,
            )
        }
    }
}

@Composable
private fun Line(label: String, amount: Long, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        JwpText(text = label, style = JwpTheme.type.body, color = JwpTheme.colors.textMuted, modifier = Modifier.weight(1f))
        MoneyText(amount = amount, style = JwpTheme.type.bodyMedium, color = color)
    }
}

/** Đầu thẻ: còn mấy ngày đến lương (kỳ đang chạy) hoặc bao lâu nữa kỳ này mới bắt đầu (kỳ sau). Kỳ đã qua thì không hiện. */
@Composable
private fun PaydayCountdown(overview: CycleOverview) {
    val colors = JwpTheme.colors
    val nextPay = runCatching { java.time.LocalDate.parse(overview.cycle.lastDate).plusDays(1) }.getOrNull()
    val dateText = nextPay?.let { stringResource(R.string.cycle_pay_on, com.jwp.app.feature.plan.overview.shortDayLabel(it)) }.orEmpty()
    val headline = when {
        overview.daysUntilStart > 0u -> stringResource(R.string.cycle_starts_in, overview.daysUntilStart.toInt())
        overview.daysLeft > 1u -> stringResource(R.string.cycle_days_to_pay, overview.daysLeft.toInt())
        overview.daysLeft == 1u -> stringResource(R.string.cycle_days_to_pay_last)
        else -> return
    }
    JwpText(text = headline, style = JwpTheme.type.heading, color = colors.accent)
    if (overview.daysUntilStart == 0u && dateText.isNotEmpty()) {
        JwpText(text = dateText, style = JwpTheme.type.caption, color = colors.textMuted)
    }
}
