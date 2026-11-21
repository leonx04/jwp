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
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.ItemState

/** Bảng thao tác với một kỳ: đã trả / bỏ qua / dời ngày; kỳ đã xử lý thì hoàn tác. */
@Composable
fun ScheduledItemSheet(scheduleId: Long, dueDate: String, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "scheduled-item-$scheduleId-$dueDate") {
        ScheduledItemViewModel(it.gateway, scheduleId, dueDate)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    val item = state.item
    JwpSheet(title = item?.title?.ifBlank { null } ?: stringResource(R.string.plan_title), onClose = onClose) {
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        if (item == null) return@JwpSheet

        if (state.isPending) {
            JwpTextField(
                label = stringResource(R.string.item_pay_amount),
                value = state.amountText,
                onValueChange = viewModel::setAmount,
                placeholder = stringResource(R.string.tx_amount_hint),
                isAmount = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
            JwpButton(
                text = stringResource(R.string.item_pay),
                onClick = viewModel::pay,
                enabled = !state.working && state.amountText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            DateField(
                label = stringResource(R.string.item_move_to),
                isoDate = state.moveDate,
                onChange = viewModel::setMoveDate,
            )
            JwpButton(
                text = stringResource(R.string.item_move),
                onClick = viewModel::move,
                kind = ButtonKind.TONAL,
                enabled = !state.working && state.moveDate != item.date,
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
            JwpText(
                text = stringResource(
                    if (item.state == ItemState.PAID) R.string.item_state_paid else R.string.item_state_skipped,
                ),
                color = colors.textMuted,
            )
            JwpButton(
                text = stringResource(R.string.item_undo),
                onClick = viewModel::undo,
                kind = ButtonKind.DANGER,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
