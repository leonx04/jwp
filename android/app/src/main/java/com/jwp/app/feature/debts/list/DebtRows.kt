package com.jwp.app.feature.debts.list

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.time.parseIso
import com.jwp.app.feature.debts.list.row.DebtProgress
import com.jwp.app.feature.debts.list.row.DebtRowModel
import com.jwp.app.feature.debts.list.row.toRowModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.chart.progress.ProgressBar
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DebtSuggestion
import uniffi.jwp_core.DebtSummary
import uniffi.jwp_core.DebtView

@Composable
internal fun GroupHeading(title: String, caption: String? = null, tone: Color = JwpTheme.colors.text) {
    Column(Modifier.padding(start = 4.dp, top = 8.dp)) {
        JwpText(text = title, style = JwpTheme.type.heading, color = tone)
        caption?.let { JwpText(text = it, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted) }
    }
}

@Composable
internal fun SummaryCard(summary: DebtSummary) {
    val colors = JwpTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(text = stringResource(R.string.debts_lent), style = JwpTheme.type.caption, color = colors.textMuted)
            MoneyText(amount = summary.lentOutstanding, style = JwpTheme.type.bodyStrong, color = colors.income)
        }
        Column(Modifier.weight(1f)) {
            JwpText(text = stringResource(R.string.debts_borrowed), style = JwpTheme.type.caption, color = colors.textMuted)
            MoneyText(amount = summary.borrowedOutstanding, style = JwpTheme.type.bodyStrong, color = colors.expense)
        }
    }
}

@Composable
internal fun DebtRow(view: DebtView, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val debt = view.debt
    val lent = debt.direction == DebtDirection.LENT
    val dueText = debt.dueDate?.let(::parseIso)?.let { stringResource(R.string.debt_due_on, LocalDateFormatter.current.day(it)) }
    val status = when {
        debt.closedAt != null -> stringResource(R.string.debt_closed)
        view.overdue -> stringResource(R.string.debt_overdue)
        else -> null
    }
    val model = view.toRowModel()
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                JwpText(text = debt.personName, style = JwpTheme.type.bodyMedium, maxLines = 1)
                JwpText(
                    text = listOfNotNull(dueText, status).joinToString(" · ").ifEmpty { stringResource(R.string.debt_due_none) },
                    style = JwpTheme.type.caption,
                    color = if (view.overdue) colors.expense else colors.textMuted,
                    maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val settled = model.progress == DebtProgress.SETTLED
                // Khoản đã xong hiện số tiền gốc (mờ), không hiện "0 đ" gây hiểu nhầm là chưa có gì
                MoneyText(
                    amount = if (settled) model.total else model.outstanding,
                    style = JwpTheme.type.bodyStrong,
                    color = if (settled) colors.textMuted else if (lent) colors.income else colors.expense,
                )
                JwpText(
                    text = model.detailText(),
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
            }
        }
        if (model.progress == DebtProgress.PARTIAL) {
            ProgressBar(
                fraction = model.fraction,
                color = if (lent) colors.income else colors.expense,
                trackColor = colors.surfaceAlt,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
            )
        }
    }
}

/** Dòng chữ nhỏ dưới số tiền: dùng "thu" khi cho vay, "trả" khi đi vay. */
@Composable
internal fun DebtRowModel.detailText(): String = when (progress) {
    DebtProgress.UNTOUCHED -> stringResource(if (lent) R.string.debt_none_collected else R.string.debt_none_repaid)
    DebtProgress.PARTIAL -> stringResource(
        if (lent) R.string.debt_collected_of else R.string.debt_repaid_of,
        moneyString(repaid),
        moneyString(total),
    )
    DebtProgress.SETTLED -> stringResource(if (lent) R.string.debt_settled_lent else R.string.debt_settled_borrowed)
}

@Composable
internal fun SuggestionRow(suggestion: DebtSuggestion, onAdd: () -> Unit, onDismiss: () -> Unit) {
    val colors = JwpTheme.colors
    val lent = suggestion.direction == DebtDirection.LENT
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(
            text = stringResource(
                if (lent) R.string.debts_suggestion_lent else R.string.debts_suggestion_borrowed,
                suggestion.personName,
                moneyString(suggestion.amount),
            ),
            style = JwpTheme.type.bodyMedium,
        )
        JwpText(
            text = LocalDateFormatter.current.dateTime(suggestion.occurredAt) + " · " + suggestion.title,
            style = JwpTheme.type.caption,
            color = colors.textMuted,
            maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(text = stringResource(R.string.debts_suggestion_add), onClick = onAdd, kind = ButtonKind.TONAL)
            JwpButton(text = stringResource(R.string.debts_suggestion_dismiss), onClick = onDismiss, kind = ButtonKind.TONAL)
        }
    }
}
