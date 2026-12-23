package com.jwp.app.feature.debts.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DebtRecordType
import uniffi.jwp_core.InstallmentState

private fun DebtRecordType.labelRes(): Int = when (this) {
    DebtRecordType.REPAY -> R.string.debt_repay
    DebtRecordType.INCREASE -> R.string.debt_increase
    DebtRecordType.INTEREST -> R.string.debt_interest
}

/** Bảng chi tiết một khoản nợ: số còn nợ, lịch sử, ghi trả bớt / vay thêm / lãi, xoá. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtDetailSheet(debtId: Long, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "debt-detail-$debtId") { DebtDetailViewModel(it.gateway, it.changes, debtId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) { if (state.deleted) onClose() }

    val colors = JwpTheme.colors
    val detail = state.detail
    JwpSheet(title = detail?.view?.debt?.personName ?: stringResource(R.string.debt_detail_title), onClose = onClose) {
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        if (detail == null) return@JwpSheet
        val view = detail.view
        val lent = view.debt.direction == DebtDirection.LENT

        JwpText(
            text = stringResource(R.string.debt_outstanding, moneyString(view.outstanding)),
            style = JwpTheme.type.title,
            color = if (lent) colors.income else colors.expense,
        )
        JwpText(
            text = stringResource(if (lent) R.string.debt_collected else R.string.debt_paid, moneyString(view.repaid)),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        if (view.debt.closedAt != null) {
            JwpText(text = stringResource(R.string.debt_closed), color = colors.textMuted)
        }

        if (view.debt.closedAt == null || state.composing) {
            RecordSection(state, viewModel, lent, view.outstanding)
        }

        if (view.debt.closedAt == null) {
            PlanSection(state, viewModel)
        }

        JwpText(text = stringResource(R.string.debt_records), style = JwpTheme.type.heading)
        if (detail.records.isEmpty()) {
            JwpText(text = stringResource(R.string.debt_no_records), color = colors.textMuted)
        }
        detail.records.forEach { record ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    JwpText(text = stringResource(record.kind.labelRes()), style = JwpTheme.type.bodyMedium)
                    JwpText(
                        text = LocalDateFormatter.current.dateTime(record.occurredAt),
                        style = JwpTheme.type.caption,
                        color = colors.textMuted,
                    )
                }
                MoneyText(amount = record.amount, style = JwpTheme.type.bodyStrong, color = colors.text)
                JwpTextButton(
                    text = stringResource(if (state.confirmingRecordId == record.id) R.string.debt_tap_again_delete else R.string.action_delete),
                    onClick = { viewModel.deleteRecord(record.id) },
                )
            }
        }

        JwpText(text = stringResource(R.string.debt_delete_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        JwpButton(
            text = stringResource(if (state.confirmingDelete) R.string.action_confirm_delete else R.string.action_delete),
            onClick = viewModel::deleteDebt,
            kind = ButtonKind.DANGER,
            enabled = !state.working,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Trả góp: danh sách kỳ (đã trả / sắp tới / quá hạn) hoặc ô lập kế hoạch. */
@Composable
private fun PlanSection(state: DebtDetailState, viewModel: DebtDetailViewModel) {
    val colors = JwpTheme.colors
    JwpText(text = stringResource(R.string.plan_installments_title), style = JwpTheme.type.heading)
    val form = state.planForm
    if (form != null) {
        JwpTextField(
            label = stringResource(R.string.plan_installments_count),
            value = form.installmentsText,
            onValueChange = viewModel::setPlanInstallments,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        DateField(
            label = stringResource(R.string.plan_installments_first_due),
            isoDate = form.firstDue,
            onChange = viewModel::setPlanFirstDue,
        )
        JwpTextField(
            label = stringResource(R.string.plan_installments_amount_each),
            value = form.amountEachText,
            onValueChange = viewModel::setPlanAmountEach,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpButton(
            text = stringResource(R.string.action_save),
            onClick = viewModel::savePlan,
            enabled = !state.working && form.installmentsText.isNotBlank() && form.amountEachText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        JwpButton(text = stringResource(R.string.action_cancel), onClick = viewModel::cancelPlan, kind = ButtonKind.TONAL, modifier = Modifier.fillMaxWidth())
        return
    }
    val plan = state.plan
    if (plan == null) {
        JwpText(text = stringResource(R.string.plan_installments_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        JwpButton(
            text = stringResource(R.string.plan_installments_create),
            onClick = viewModel::startPlan,
            kind = ButtonKind.TONAL,
            enabled = !state.working,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    JwpText(
        text = stringResource(R.string.plan_installments_progress, plan.paidCount.toInt(), plan.rows.size),
        style = JwpTheme.type.caption,
        color = if (plan.overdueCount > 0u) colors.expense else colors.textMuted,
    )
    plan.rows.forEach { row ->
        val date = parseIso(row.dueDate)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
        val (label, tone) = when (row.state) {
            InstallmentState.PAID -> stringResource(R.string.plan_installment_paid) to colors.income
            InstallmentState.OVERDUE -> stringResource(R.string.plan_installment_overdue) to colors.expense
            InstallmentState.PENDING -> stringResource(R.string.plan_installment_pending) to colors.textMuted
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                JwpText(text = stringResource(R.string.plan_installment_row, row.number.toInt(), date), style = JwpTheme.type.bodyMedium)
                JwpText(text = label, style = JwpTheme.type.caption, color = tone)
            }
            MoneyText(amount = row.amount, style = JwpTheme.type.bodyStrong, color = colors.text)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JwpButton(text = stringResource(R.string.plan_installments_edit), onClick = viewModel::startPlan, kind = ButtonKind.TONAL)
        JwpButton(text = stringResource(R.string.plan_installments_remove), onClick = viewModel::clearPlan, kind = ButtonKind.TONAL, enabled = !state.working)
    }
}

/**
 * Ghi một lần: ban đầu chỉ có các nút to chọn việc (Trả bớt / Vay thêm / Cộng lãi); chọn xong mới hiện ô nhập, số
 * còn lại sau khi ghi và nút Ghi / Huỷ. Số tiền luôn bắt đầu trống nên không ghi nhầm cả khoản chỉ bằng một chạm.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordSection(state: DebtDetailState, viewModel: DebtDetailViewModel, lent: Boolean, outstanding: Long) {
    val colors = JwpTheme.colors
    if (!state.composing) {
        JwpText(text = stringResource(R.string.debt_record_heading), style = JwpTheme.type.heading)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(
                text = stringResource(if (lent) R.string.debt_action_collect else R.string.debt_repay),
                onClick = { viewModel.startRecord(DebtRecordType.REPAY) },
                enabled = !state.working && outstanding > 0,
                modifier = Modifier.weight(1f),
            )
            JwpButton(
                text = stringResource(if (lent) R.string.debt_action_lend_more else R.string.debt_action_borrow_more),
                onClick = { viewModel.startRecord(DebtRecordType.INCREASE) },
                kind = ButtonKind.TONAL,
                enabled = !state.working,
                modifier = Modifier.weight(1f),
            )
        }
        JwpTextButton(text = stringResource(R.string.debt_interest), onClick = { viewModel.startRecord(DebtRecordType.INTEREST) })
        return
    }

    val kind = state.kind
    val title = when (kind) {
        DebtRecordType.REPAY -> stringResource(if (lent) R.string.debt_action_collect else R.string.debt_repay)
        DebtRecordType.INCREASE -> stringResource(if (lent) R.string.debt_action_lend_more else R.string.debt_action_borrow_more)
        DebtRecordType.INTEREST -> stringResource(R.string.debt_interest)
    }
    JwpText(text = title, style = JwpTheme.type.heading)
    JwpTextField(
        label = stringResource(R.string.debt_record_amount),
        value = state.amountText,
        onValueChange = viewModel::setAmount,
        placeholder = stringResource(R.string.tx_amount_hint),
        isAmount = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
    )
    if (kind == DebtRecordType.REPAY && outstanding > 0) {
        JwpChip(
            text = stringResource(if (lent) R.string.debt_collect_all else R.string.debt_pay_all, moneyString(outstanding)),
            selected = state.amountText == outstanding.toString(),
            onClick = { viewModel.setAmount(outstanding.toString()) },
        )
    }
    val amount = runCatching { uniffi.jwp_core.parseAmount(state.amountText) }.getOrNull()?.takeIf { it > 0 }
    // Không cho trả quá số còn nợ: thường là gõ thừa số 0
    val tooMuch = kind == DebtRecordType.REPAY && amount != null && amount > outstanding
    if (amount != null) {
        val after = if (kind == DebtRecordType.REPAY) (outstanding - amount).coerceAtLeast(0) else outstanding + amount
        JwpText(
            text = stringResource(if (tooMuch) R.string.debt_too_much else R.string.debt_after, moneyString(after)),
            style = JwpTheme.type.caption,
            color = if (tooMuch) colors.expense else colors.textMuted,
        )
    }
    if (kind != DebtRecordType.INTEREST) {
        JwpText(text = stringResource(R.string.debt_wallet), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpChip(
                text = stringResource(R.string.debt_no_wallet),
                selected = state.accountId == null,
                onClick = { viewModel.setAccount(null) },
            )
            state.accounts.forEach { account ->
                JwpChip(text = account.name, selected = state.accountId == account.id, onClick = { viewModel.setAccount(account.id) })
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JwpButton(
            text = stringResource(R.string.action_cancel),
            onClick = viewModel::cancelRecord,
            kind = ButtonKind.TONAL,
            enabled = !state.working,
            modifier = Modifier.weight(1f),
        )
        JwpButton(
            text = stringResource(R.string.debt_record_save),
            onClick = viewModel::addRecord,
            enabled = !state.working && amount != null && !tooMuch,
            modifier = Modifier.weight(1f),
        )
    }
}
