package com.jwp.app.feature.today.safe

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.chart.spark.SpendSparkline
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.SafeToSpend

private const val SPARK_MUTED_ALPHA = 0.35f

/**
 * Thẻ "Hôm nay còn được chi": số còn lại của mức chi mỗi ngày, tính từ số dư trừ các khoản chi định kỳ
 * sắp tới, chia đều đến ngày nhận thu nhập kế tiếp. Chạm để mở màn Kế hoạch.
 */
@Composable
fun SafeToSpendCard(safe: SafeToSpend, recentSpend: List<Long>, onOpenPlan: () -> Unit) {
    val colors = JwpTheme.colors
    val over = safe.remainingToday < 0
    val negative = safe.available < 0
    val until = parseIso(safe.untilDate)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .clickable(role = Role.Button, onClick = onOpenPlan)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        JwpText(text = stringResource(R.string.safe_title), style = JwpTheme.type.caption, color = colors.textMuted)
        MoneyText(
            amount = safe.remainingToday,
            style = JwpTheme.type.title,
            color = if (over || negative) colors.expense else colors.text,
        )
        JwpText(
            text = stringResource(R.string.safe_per_day, moneyString(safe.perDay)),
            style = JwpTheme.type.caption,
        )
        JwpText(
            text = stringResource(R.string.safe_until, until, safe.days.toInt()),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        if (safe.reserved > 0) {
            JwpText(
                text = stringResource(R.string.safe_reserved, moneyString(safe.reserved)),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        if (recentSpend.any { it > 0 }) {
            SpendSparkline(
                values = recentSpend,
                color = colors.accent,
                mutedColor = colors.accent.copy(alpha = SPARK_MUTED_ALPHA),
                modifier = Modifier.padding(top = 8.dp),
            )
            JwpText(
                text = stringResource(R.string.safe_recent_days, recentSpend.size),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        when {
            negative -> JwpText(text = stringResource(R.string.safe_negative), style = JwpTheme.type.caption, color = colors.expense)
            over -> JwpText(text = stringResource(R.string.safe_over), style = JwpTheme.type.caption, color = colors.expense)
        }
    }
}
