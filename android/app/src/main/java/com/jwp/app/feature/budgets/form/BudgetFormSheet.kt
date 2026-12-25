package com.jwp.app.feature.budgets.form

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
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.WeekendRule

/** Chữ hiển thị của quy tắc cuối tuần. */
private fun WeekendRule.labelRes(): Int = when (this) {
    WeekendRule.NONE -> R.string.budgets_weekend_none
    WeekendRule.BEFORE -> R.string.budgets_weekend_before
    WeekendRule.AFTER -> R.string.budgets_weekend_after
}

/** Form tạo / sửa / xoá ngân sách. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetFormSheet(budgetId: Long?, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "budget-form-${budgetId ?: 0}") { BudgetFormViewModel(it.gateway, budgetId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(if (state.editing) R.string.budgets_edit else R.string.budgets_new),
        onClose = onClose,
        bottomBar = {
            state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
            JwpButton(
                text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
                onClick = viewModel::save,
                enabled = !state.saving && state.name.isNotBlank() && state.amountText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        JwpTextField(
            label = stringResource(R.string.field_name),
            value = state.name,
            onValueChange = viewModel::setName,
        )
        JwpTextField(
            label = stringResource(R.string.budgets_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpTextField(
            label = stringResource(R.string.budgets_start_day),
            value = state.startDayText,
            onValueChange = viewModel::setStartDay,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        JwpText(text = stringResource(R.string.budgets_weekend), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WeekendRule.entries.forEach { rule ->
                JwpChip(
                    text = stringResource(rule.labelRes()),
                    selected = state.weekendRule == rule,
                    onClick = { viewModel.setWeekendRule(rule) },
                )
            }
        }

        JwpText(text = stringResource(R.string.budgets_categories), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.categories.forEach { category ->
                JwpChip(
                    text = category.displayName(),
                    selected = category.id in state.categoryIds,
                    onClick = { viewModel.toggleCategory(category.id) },
                )
            }
        }

        JwpText(text = stringResource(R.string.budgets_accounts), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.accounts.forEach { account ->
                JwpChip(
                    text = account.name,
                    selected = account.id in state.accountIds,
                    onClick = { viewModel.toggleAccount(account.id) },
                )
            }
        }

        if (state.editing) {
            JwpText(
                text = stringResource(R.string.budgets_delete_hint),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
            JwpButton(
                text = stringResource(
                    if (state.confirmingDelete) R.string.action_confirm_delete else R.string.action_delete,
                ),
                onClick = viewModel::delete,
                kind = ButtonKind.DANGER,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
