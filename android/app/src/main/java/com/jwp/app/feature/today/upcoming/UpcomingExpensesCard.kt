package com.jwp.app.feature.today.upcoming

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.time.daysFromToday
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/** Số khoản hiện trên thẻ; còn lại xem ở màn Kế hoạch. */
private const val MAX_ROWS = 5

/**
 * Thẻ "Cần chi đến kỳ lương": các khoản chi định kỳ chưa trả từ giờ đến ngày nhận thu nhập kế tiếp,
 * kèm tổng. Chạm để mở màn Kế hoạch (nơi thanh toán, bỏ qua, dời ngày).
 */
@Composable
fun UpcomingExpensesCard(upcoming: UpcomingExpenses, onOpenPlan: () -> Unit, plain: Boolean = false) {
    val colors = JwpTheme.colors
    val until = parseIso(upcoming.untilDate)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (plain) Modifier else Modifier.background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge)))
            .clickable(role = Role.Button, onClick = onOpenPlan)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                JwpText(text = stringResource(R.string.upcoming_title), style = JwpTheme.type.bodyStrong)
                JwpText(
                    text = stringResource(R.string.upcoming_until, until),
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
            }
            MoneyText(amount = upcoming.total, style = JwpTheme.type.bodyStrong, color = colors.expense)
        }
        if (upcoming.isEmpty) {
            JwpText(
                text = stringResource(R.string.upcoming_empty),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        } else {
            upcoming.items.take(MAX_ROWS).forEach { UpcomingRow(it) }
            val more = upcoming.items.size - MAX_ROWS
            if (more > 0) {
                JwpText(
                    text = stringResource(R.string.upcoming_more, more),
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun UpcomingRow(item: UpcomingItem) {
    val colors = JwpTheme.colors
    val date = parseIso(item.date)
    val days = date?.let(::daysFromToday) ?: 0L
    val whenText = when {
        days == 0L -> stringResource(R.string.item_due_today)
        days > 0 -> stringResource(R.string.item_days_left, days.toInt())
        else -> stringResource(R.string.item_days_overdue, (-days).toInt())
    }
    val title = when (item.source) {
        UpcomingSource.INSTALLMENT -> stringResource(R.string.upcoming_installment, item.title)
        UpcomingSource.CREDIT -> stringResource(R.string.upcoming_credit, item.title)
        UpcomingSource.SCHEDULE -> item.title.ifBlank { stringResource(R.string.plan_title) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.body, maxLines = 1)
            JwpText(
                text = whenText,
                style = JwpTheme.type.caption,
                color = if (days < 0) colors.expense else colors.textMuted,
                maxLines = 1,
            )
        }
        MoneyText(amount = item.amount, style = JwpTheme.type.body, color = colors.text)
    }
}
