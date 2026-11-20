package com.jwp.app.feature.budgets.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.chart.progress.ProgressBar
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.BudgetProgress
import uniffi.jwp_core.BudgetState

/** Màu thể hiện mức dùng: bình thường, sắp hết, vượt. */
@Composable
fun BudgetState.color(): Color = when (this) {
    BudgetState.OK -> JwpTheme.colors.income
    BudgetState.WARNING -> Color(0xFFE6A100)
    BudgetState.OVER -> JwpTheme.colors.expense
}

/** Thẻ một ngân sách: tên, thanh tiến độ, đã chi / hạn mức và lời nhắn. */
@Composable
fun BudgetProgressCard(progress: BudgetProgress, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = JwpTheme.colors
    val tone = progress.state.color()
    val base = modifier
        .fillMaxWidth()
        .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
    Column(
        modifier = (if (onClick != null) base.clickable(role = Role.Button, onClick = onClick) else base).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            JwpText(
                text = progress.budget.name,
                style = JwpTheme.type.bodyStrong,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            JwpText(
                text = stringResource(R.string.budgets_days_left, progress.daysLeft.toInt()),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        ProgressBar(
            fraction = progress.ratio.toFloat(),
            color = tone,
            trackColor = colors.surfaceAlt,
        )
        JwpText(
            text = stringResource(
                R.string.budgets_spent_of,
                moneyString(progress.spent),
                moneyString(progress.budget.amount),
            ),
            style = JwpTheme.type.body,
        )
        val note = when {
            progress.state == BudgetState.OVER -> stringResource(R.string.budgets_over, moneyString(-progress.remaining))
            progress.willExceed -> stringResource(R.string.budgets_will_exceed)
            else -> stringResource(R.string.budgets_per_day, moneyString(progress.perDay))
        }
        JwpText(
            text = note,
            style = JwpTheme.type.caption,
            color = if (progress.state == BudgetState.OK && !progress.willExceed) colors.textMuted else tone,
        )
    }
}
