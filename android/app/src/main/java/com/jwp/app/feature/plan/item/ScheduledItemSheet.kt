package com.jwp.app.feature.plan.item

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
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.ui.components.form.CollapsibleSection
import com.jwp.app.core.time.daysFromToday
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.ItemState

/**
 * Bảng thao tác với một kỳ. Một nút chính duy nhất ("Đã trả") dùng đúng số tiền đang hiện; "Bỏ qua" là nút phụ;
 * dời ngày và lưu riêng số tiền là thao tác hiếm nên nằm trong phần gập / chữ nhỏ. Kỳ đã xử lý thì hoàn tác.
 */
@Composable
fun ScheduledItemSheet(scheduleId: Long, dueDate: String, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "scheduled-item-$scheduleId-$dueDate") {
        ScheduledItemViewModel(it.gateway, scheduleId, dueDate)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    val item = state.item
    JwpSheet(
        title = item?.title?.ifBlank { null } ?: stringResource(R.string.plan_title),
        onClose = onClose,
        bottomBar = if (item == null) null else ({
            if (state.isPending) {
                JwpButton(
                    text = stringResource(R.string.item_pay),
                    onClick = viewModel::pay,
                    enabled = !state.working && state.amountText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                )
                JwpButton(
                    text = stringResource(R.string.item_skip),
                    onClick = viewModel::skip,
                    kind = ButtonKind.TONAL,
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                JwpButton(
                    text = stringResource(R.string.item_undo),
                    onClick = viewModel::undo,
                    kind = ButtonKind.DANGER,
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }),
    ) {
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        if (item == null) return@JwpSheet

        val date = parseIso(item.date)
        val dateText = date?.let { LocalDateFormatter.current.day(it) }.orEmpty()
        if (state.isPending) {
            val days = date?.let(::daysFromToday) ?: 0L
            val whenText = when {
                days == 0L -> stringResource(R.string.item_due_today)
                days > 0 -> stringResource(R.string.item_days_left, days.toInt())
                else -> stringResource(R.string.item_days_overdue, (-days).toInt())
            }
            JwpText(
                text = "$whenText · $dateText",
                style = JwpTheme.type.bodyMedium,
                color = if (days < 0) colors.expense else colors.textMuted,
            )
            JwpTextField(
                label = stringResource(R.string.item_pay_amount),
                value = state.amountText,
                onValueChange = viewModel::setAmount,
                placeholder = stringResource(R.string.tx_amount_hint),
                isAmount = true,
                textStyle = JwpTheme.type.amountInput,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
            if (state.amountText.isNotBlank() && state.amountText != item.amount.toString()) {
                JwpTextButton(
                    text = stringResource(R.string.item_save_amount),
                    onClick = { if (!state.working) viewModel.saveAmount() },
                )
            }
            CollapsibleSection(stringResource(R.string.item_move)) {
                DateField(
                    label = stringResource(R.string.item_move_to),
                    isoDate = state.moveDate,
                    onChange = viewModel::setMoveDate,
                )
                JwpButton(
                    text = stringResource(R.string.item_move_apply),
                    onClick = viewModel::move,
                    kind = ButtonKind.TONAL,
                    enabled = !state.working && state.moveDate != item.date,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            JwpText(
                text = stringResource(
                    if (item.state == ItemState.PAID) R.string.item_state_paid else R.string.item_state_skipped,
                ) + " · " + dateText,
                color = colors.textMuted,
            )
        }
    }
}
