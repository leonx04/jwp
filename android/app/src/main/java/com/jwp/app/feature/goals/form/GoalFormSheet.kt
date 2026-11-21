package com.jwp.app.feature.goals.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.colorpicker.ColorSwatches
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/** Form tạo / sửa / xoá mục tiêu tiết kiệm; mục tiêu góp tay có thêm phần góp / rút. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalFormSheet(goalId: Long?, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "goal-form-${goalId ?: 0}") { GoalFormViewModel(it.gateway, goalId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(if (state.editing) R.string.goals_edit else R.string.goals_new),
        onClose = onClose,
    ) {
        JwpTextField(label = stringResource(R.string.field_name), value = state.name, onValueChange = viewModel::setName)
        JwpTextField(
            label = stringResource(R.string.goal_target),
            value = state.targetText,
            onValueChange = viewModel::setTarget,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )

        JwpText(text = stringResource(R.string.goal_wallet), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpChip(
                text = stringResource(R.string.goal_no_wallet),
                selected = state.accountId == null,
                onClick = { viewModel.setAccount(null) },
            )
            state.accounts.forEach { account ->
                JwpChip(
                    text = account.name,
                    selected = state.accountId == account.id,
                    onClick = { viewModel.setAccount(account.id) },
                )
            }
        }

        if (state.accountId == null) {
            JwpTextField(
                label = stringResource(R.string.goal_saved),
                value = state.savedText,
                onValueChange = viewModel::setSaved,
                placeholder = stringResource(R.string.tx_amount_hint),
                isAmount = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
        }

        JwpChip(
            text = stringResource(if (state.hasDeadline) R.string.goal_deadline else R.string.goal_deadline_set),
            selected = state.hasDeadline,
            onClick = { viewModel.setHasDeadline(!state.hasDeadline) },
        )
        if (state.hasDeadline) {
            DateField(label = stringResource(R.string.goal_deadline), isoDate = state.deadline, onChange = viewModel::setDeadline)
        }

        JwpText(text = stringResource(R.string.accounts_color), style = JwpTheme.type.caption, color = colors.textMuted)
        ColorSwatches(selected = state.color, onSelect = viewModel::setColor)

        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.name.isNotBlank() && state.targetText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.editing && state.accountId == null) {
            JwpTextField(
                label = stringResource(R.string.goal_contribute_amount),
                value = state.contributeText,
                onValueChange = viewModel::setContribute,
                placeholder = stringResource(R.string.tx_amount_hint),
                isAmount = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                JwpButton(
                    text = stringResource(R.string.goal_contribute),
                    onClick = { viewModel.contribute(1) },
                    kind = ButtonKind.TONAL,
                    enabled = !state.saving && state.contributeText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
                JwpButton(
                    text = stringResource(R.string.goal_withdraw),
                    onClick = { viewModel.contribute(-1) },
                    kind = ButtonKind.TONAL,
                    enabled = !state.saving && state.contributeText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (state.editing) {
            JwpButton(
                text = stringResource(if (state.confirmingDelete) R.string.action_confirm_delete else R.string.action_delete),
                onClick = viewModel::delete,
                kind = ButtonKind.DANGER,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
