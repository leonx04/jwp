package com.jwp.app.feature.debts.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.datetime.DateTimeField
import com.jwp.app.ui.components.form.ChoiceField
import com.jwp.app.ui.components.form.CloseWhenDone
import com.jwp.app.ui.components.form.FieldLabel
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/**
 * Chia hoá đơn đều: mình đã trả cả hoá đơn, phần của mình ghi thành khoản chi, phần mỗi người khác ghi thành
 * khoản cho vay cùng ví (xem `split_bill` trong lõi).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitBillSheet(onClose: () -> Unit) {
    val viewModel = appViewModel(key = "split-bill") { SplitBillViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CloseWhenDone(state.done, onClose)

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(R.string.split_title),
        onClose = onClose,
        bottomBar = {
            state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
            JwpButton(
                text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
                onClick = viewModel::save,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        JwpText(text = stringResource(R.string.split_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        JwpTextField(
            label = stringResource(R.string.split_total),
            value = state.totalText,
            onValueChange = viewModel::setTotal,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpTextField(
            label = stringResource(R.string.field_title),
            value = state.title,
            onValueChange = viewModel::setTitle,
        )
        ChoiceField(
            label = stringResource(R.string.split_wallet),
            selectedText = state.accounts.firstOrNull { it.id == state.accountId }?.name.orEmpty(),
            options = state.accounts.map { it.id to it.name },
            selected = state.accountId,
            onSelect = viewModel::setAccount,
        )

        FieldLabel(stringResource(R.string.split_people))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            JwpTextField(
                label = stringResource(R.string.split_person_hint),
                value = state.nameDraft,
                onValueChange = viewModel::setNameDraft,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
            JwpButton(
                text = stringResource(R.string.split_add_person),
                onClick = { viewModel.addPerson() },
                enabled = state.canAddPerson,
                kind = ButtonKind.TONAL,
            )
        }
        val suggestions = state.knownPeople.filter { known -> state.people.none { it.equals(known.name, ignoreCase = true) } }.take(6)
        if (suggestions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { person ->
                    JwpChip(text = person.name, selected = false, onClick = { viewModel.addPerson(person.name) })
                }
            }
        }
        if (state.people.isNotEmpty()) {
            JwpText(text = stringResource(R.string.split_remove_hint), style = JwpTheme.type.caption, color = colors.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.people.forEach { name ->
                    JwpChip(text = name, selected = true, onClick = { viewModel.removePerson(name) })
                }
            }
        }
        state.preview?.let { preview ->
            JwpText(
                text = stringResource(
                    R.string.split_preview,
                    moneyString(preview.eachShare),
                    moneyString(preview.myShare),
                ),
                style = JwpTheme.type.bodyStrong,
            )
        }
        DateTimeField(
            label = stringResource(R.string.field_date),
            valueMs = state.whenMs,
            onChange = viewModel::setWhen,
        )
    }
}
