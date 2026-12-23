package com.jwp.app.feature.credit.statement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.core.time.daysFromToday
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/**
 * Bảng của một kỳ sao kê trả sau, cùng khuôn với sheet một kỳ của lịch: tình trạng hạn, số tiền lớn sửa được,
 * nút chính "Trả sao kê" (mở form chuyển tiền điền sẵn số còn lại), "Lưu số" khi đã sửa số.
 */
@Composable
fun CreditStatementSheet(accountId: Long, onClose: () -> Unit, onPay: (EntryPrefill) -> Unit) {
    val viewModel = appViewModel(key = "credit-statement-$accountId") { CreditStatementViewModel(it.gateway, accountId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    val status = state.status
    val payTitle = stringResource(R.string.credit_pay_title, status?.accountName.orEmpty())
    JwpSheet(
        title = status?.accountName ?: stringResource(R.string.credit_statement_title),
        onClose = onClose,
        bottomBar = if (status == null) null else ({
            JwpButton(
                text = stringResource(R.string.credit_pay),
                onClick = {
                    onPay(
                        EntryPrefill(
                            kind = EntryKind.TRANSFER,
                            amount = status.remainingDue.takeIf { it > 0 },
                            toAccountId = status.accountId,
                            title = payTitle,
                        ),
                    )
                },
                enabled = status.remainingDue > 0,
                modifier = Modifier.fillMaxWidth(),
            )
            if (status.statementIsCustom) {
                JwpButton(
                    text = stringResource(R.string.credit_statement_reset),
                    onClick = viewModel::useComputed,
                    kind = ButtonKind.TONAL,
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }),
    ) {
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        if (status == null) return@JwpSheet

        val date = status.dueDate?.let(::parseIso)
        if (date != null) {
            val days = daysFromToday(date)
            val whenText = when {
                days == 0L -> stringResource(R.string.item_due_today)
                days > 0 -> stringResource(R.string.item_days_left, days.toInt())
                else -> stringResource(R.string.item_days_overdue, (-days).toInt())
            }
            JwpText(
                text = "$whenText · " + stringResource(R.string.credit_statement_due_on, LocalDateFormatter.current.day(date)),
                style = JwpTheme.type.bodyMedium,
                color = if (days < 0) colors.expense else colors.textMuted,
            )
        }
        JwpTextField(
            label = stringResource(R.string.credit_statement_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            textStyle = JwpTheme.type.amountInput,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        if (state.canSave) {
            JwpTextButton(text = stringResource(R.string.credit_statement_save), onClick = viewModel::save)
        }
        if (status.paidSinceClose > 0) {
            JwpText(
                text = stringResource(R.string.credit_statement_paid_hint, moneyString(status.paidSinceClose)),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        if (status.statementIsCustom) {
            JwpText(text = stringResource(R.string.credit_statement_custom), style = JwpTheme.type.caption, color = colors.textMuted)
        }
    }
}
