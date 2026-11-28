package com.jwp.app.feature.paycycle.overview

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
import com.jwp.app.feature.paycycle.format.shortDate
import com.jwp.app.ui.components.chart.progress.ProgressBar
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.Obligation
import uniffi.jwp_core.ObligationSource

private fun ObligationSource.labelRes(): Int = when (this) {
    ObligationSource.SCHEDULE -> R.string.obligation_schedule
    ObligationSource.INSTALLMENT -> R.string.obligation_installment
    ObligationSource.DEBT_DUE -> R.string.obligation_debt
    ObligationSource.STATEMENT -> R.string.obligation_statement
    ObligationSource.ENVELOPE -> R.string.obligation_envelope
}

/** Một khoản bắt buộc: tên, loại, hạn, tiến độ trả và khi nào thì hết khoản này. */
@Composable
fun ObligationRow(item: Obligation, onClick: (() -> Unit)?) {
    val colors = JwpTheme.colors
    val paid = item.paidAmount >= item.amount
    val facts = buildList {
        add(stringResource(item.source.labelRes()))
        item.dueDate?.let { add(stringResource(R.string.obligation_due, shortDate(it))) }
        if (item.isEstimate && !paid) add(stringResource(R.string.obligation_estimate))
        // "Đến bao giờ thì hết": chỉ nói khi kỳ cuối khác hạn đang xem
        item.endsOn?.takeIf { it != item.dueDate }?.let { add(stringResource(R.string.obligation_ends, shortDate(it))) }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                JwpText(
                    text = item.title.ifBlank { stringResource(item.source.labelRes()) },
                    style = JwpTheme.type.bodyMedium,
                    maxLines = 1,
                )
                JwpText(text = facts.joinToString(" · "), style = JwpTheme.type.caption, color = colors.textMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(amount = item.amount, style = JwpTheme.type.bodyStrong, color = if (paid) colors.textMuted else colors.text)
                val note = when {
                    item.source == ObligationSource.ENVELOPE -> stringResource(R.string.obligation_used, moneyString(item.paidAmount))
                    paid -> stringResource(R.string.obligation_paid)
                    item.paidAmount > 0 -> stringResource(R.string.obligation_paid_part, moneyString(item.paidAmount))
                    else -> null
                }
                note?.let {
                    JwpText(
                        text = it,
                        style = JwpTheme.type.caption,
                        color = if (item.paidAmount > item.amount) colors.expense else colors.textMuted,
                    )
                }
            }
        }
        if (item.source == ObligationSource.ENVELOPE && item.amount > 0) {
            ProgressBar(
                fraction = item.paidAmount.toFloat() / item.amount,
                color = if (item.paidAmount > item.amount) colors.expense else colors.accent,
                trackColor = colors.surfaceAlt,
            )
        }
    }
}
