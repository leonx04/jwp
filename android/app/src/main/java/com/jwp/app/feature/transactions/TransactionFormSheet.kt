package com.jwp.app.feature.transactions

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
import com.jwp.app.core.appViewModel
import com.jwp.app.feature.lookup.displayName
import com.jwp.app.ui.components.JwpButton
import com.jwp.app.ui.components.JwpChip
import com.jwp.app.ui.components.JwpSheet
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.components.JwpTextField
import com.jwp.app.ui.components.SegmentOption
import com.jwp.app.ui.components.SegmentedControl
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Flow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionFormSheet(initialKind: Flow, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "tx-form-$initialKind") {
        TransactionFormViewModel(it.gateway, initialKind)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(title = stringResource(R.string.tx_title_new), onClose = onClose) {
        if (!state.loading && state.accounts.isEmpty()) {
            JwpText(text = stringResource(R.string.tx_need_account), color = colors.textMuted)
            return@JwpSheet
        }

        SegmentedControl(
            options = listOf(
                SegmentOption(Flow.EXPENSE, stringResource(R.string.flow_expense), colors.expense),
                SegmentOption(Flow.INCOME, stringResource(R.string.flow_income), colors.income),
            ),
            selected = state.kind,
            onSelect = viewModel::setKind,
        )
        JwpTextField(
            label = stringResource(R.string.field_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            textStyle = JwpTheme.type.amountInput,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            minHeight = 60.dp,
        )

        JwpText(
            text = stringResource(R.string.field_account),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.accounts.forEach { account ->
                JwpChip(
                    text = account.name,
                    selected = state.effectiveAccountId == account.id,
                    onClick = { viewModel.setAccount(account.id) },
                )
            }
        }

        JwpText(
            text = stringResource(R.string.field_category),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            JwpChip(
                text = stringResource(R.string.tx_no_category),
                selected = state.effectiveCategoryId == null,
                onClick = { viewModel.setCategory(null) },
            )
            state.categoriesForKind.forEach { category ->
                JwpChip(
                    text = category.displayName(),
                    selected = state.effectiveCategoryId == category.id,
                    onClick = { viewModel.setCategory(category.id) },
                )
            }
        }

        JwpTextField(
            label = stringResource(R.string.field_note),
            value = state.note,
            onValueChange = viewModel::setNote,
        )
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.amountText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
