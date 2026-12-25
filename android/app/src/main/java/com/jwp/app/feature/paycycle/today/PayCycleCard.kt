package com.jwp.app.feature.paycycle.today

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
import com.jwp.app.feature.paycycle.format.isoRangeLabel
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.CycleOverview
import uniffi.jwp_core.ObligationSource

/** Lương coi như đã về khi thu đã ghi đạt từng này phần trăm lương dự kiến. */
private const val SALARY_ARRIVED_PERCENT = 60

/** Nên mời chia phong bì: lương của kỳ này đã về mà chưa có phong bì nào. */
fun shouldPromptAllocation(overview: CycleOverview): Boolean =
    overview.expectedIncome > 0 &&
        overview.daysLeft > 0u &&
        overview.receivedIncome >= overview.expectedIncome / 100 * SALARY_ARRIVED_PERCENT &&
        overview.obligations.none { it.source == ObligationSource.ENVELOPE }

/** Thẻ kỳ lương ở Hôm nay: còn tự do bao nhiêu theo lương, khoản bắt buộc chiếm bao nhiêu. */
@Composable
fun PayCycleCard(overview: CycleOverview, onOpen: () -> Unit, plain: Boolean = false) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (plain) Modifier else Modifier.background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge)))
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                JwpText(text = stringResource(R.string.cycle_card_title), style = JwpTheme.type.bodyStrong)
                val range = isoRangeLabel(overview.cycle.startDate, overview.cycle.lastDate)
                JwpText(
                    text = if (overview.daysLeft > 0u) stringResource(R.string.cycle_card_range_days, range, overview.daysLeft.toInt()) else range,
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(
                    amount = overview.freeLeft,
                    style = JwpTheme.type.bodyStrong,
                    color = if (overview.freeLeft < 0) colors.expense else colors.income,
                )
                JwpText(text = stringResource(R.string.cycle_free_short), style = JwpTheme.type.caption, color = colors.textMuted)
            }
        }
        overview.committedPercent?.let { percent ->
            JwpText(
                text = stringResource(
                    if (overview.overLimit) R.string.cycle_over_limit else R.string.cycle_committed_percent,
                    percent.toInt(),
                    overview.limitPercent.toInt(),
                ),
                style = JwpTheme.type.caption,
                color = if (overview.overLimit) colors.expense else colors.textMuted,
            )
        }
        if (shouldPromptAllocation(overview)) {
            JwpText(text = stringResource(R.string.cycle_allocate_prompt), style = JwpTheme.type.bodyMedium, color = colors.accent)
        }
    }
}
