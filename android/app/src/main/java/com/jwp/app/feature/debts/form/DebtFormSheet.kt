package com.jwp.app.feature.debts.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.datetime.DateTimeField
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.segmented.SegmentedControl
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.DebtDirection

/** Form thêm khoản nợ (cho vay hoặc đi vay). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtFormSheet(onClose: () -> Unit) {
    val viewModel = appViewModel(key = "debt-form") { DebtFormViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(title = stringResource(R.string.debts_new), onClose = onClose) {
        SegmentedControl(
            options = listOf(
                SegmentOption(DebtDirection.LENT, stringResource(R.string.debt_direction_lent), colors.income),
                SegmentOption(DebtDirection.BORROWED, stringResource(R.string.debt_direction_borrowed), colors.expense),
            ),
            selected = state.direction,
            onSelect = viewModel::setDirection,
        )

        JwpTextField(
            label = stringResource(R.string.debt_person),
            value = state.personName,
            onValueChange = viewModel::setPerson,
        )
        // Gợi ý người đã có để chọn nhanh, lọc theo chữ đang gõ
        val typed = state.personName.trim()
        val suggestions = state.people.filter { typed.isEmpty() || it.name.contains(typed, ignoreCase = true) }.take(6)
        if (suggestions.isNotEmpty() && suggestions.none { it.name == typed }) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { person ->
                    JwpChip(text = person.name, selected = false, onClick = { viewModel.setPerson(person.name) })
                }
            }
        }

        JwpTextField(
            label = stringResource(R.string.schedule_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpTextField(
            label = stringResource(R.string.field_title),
            value = state.title,
            onValueChange = viewModel::setTitle,
        )
        DateTimeField(
            label = stringResource(R.string.field_date),
            valueMs = state.whenMs,
            onChange = viewModel::setWhen,
        )

        JwpChip(
            text = stringResource(if (state.hasDue) R.string.debt_due else R.string.debt_due_set),
            selected = state.hasDue,
            onClick = { viewModel.setHasDue(!state.hasDue) },
        )
        if (state.hasDue) {
            DateField(label = stringResource(R.string.debt_due), isoDate = state.dueDate, onChange = viewModel::setDueDate)
        }

        JwpText(text = stringResource(R.string.debt_wallet), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpChip(
                text = stringResource(R.string.debt_no_wallet),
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

        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.personName.isNotBlank() && state.amountText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
