package com.jwp.app.feature.accounts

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
import com.jwp.app.ui.components.JwpButton
import com.jwp.app.ui.components.JwpChip
import com.jwp.app.ui.components.JwpSheet
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.components.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountFormSheet(onClose: () -> Unit) {
    val viewModel = appViewModel { AccountFormViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    JwpSheet(title = stringResource(R.string.accounts_new), onClose = onClose) {
        JwpTextField(
            label = stringResource(R.string.field_name),
            value = state.name,
            onValueChange = viewModel::setName,
        )
        JwpText(
            text = stringResource(R.string.accounts_kind),
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ACCOUNT_KINDS.forEach { kind ->
                JwpChip(
                    text = stringResource(kind.labelRes()),
                    selected = state.kind == kind,
                    onClick = { viewModel.setKind(kind) },
                )
            }
        }
        JwpTextField(
            label = stringResource(R.string.accounts_initial_balance),
            value = state.balanceText,
            onValueChange = viewModel::setBalance,
            placeholder = stringResource(R.string.tx_amount_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpChip(
            text = stringResource(R.string.accounts_include_in_total),
            selected = state.includeInTotal,
            onClick = { viewModel.setIncludeInTotal(!state.includeInTotal) },
        )
        state.errorRes?.let {
            JwpText(text = stringResource(it), color = JwpTheme.colors.expense)
        }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
