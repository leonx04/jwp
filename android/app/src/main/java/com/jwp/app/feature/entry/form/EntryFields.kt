package com.jwp.app.feature.entry.form

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.items.editor.ItemsSection
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.form.ChipRow
import com.jwp.app.ui.components.form.ChoiceField
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.parseAmount

private val SWAP_BUTTON_SIZE = 40.dp

@Composable
internal fun EntryItems(state: EntryFormState, viewModel: EntryFormViewModel) {
    ItemsSection(
        items = state.items,
        amount = runCatching { parseAmount(state.amountText) }.getOrNull(),
        onChange = viewModel::changeItem,
        onAdd = viewModel::addItem,
        onRemove = viewModel::removeItem,
        onUseTotal = { viewModel.setAmount(it.toString()) },
    )
}

@Composable
internal fun TransactionFields(state: EntryFormState, viewModel: EntryFormViewModel) {
    val colors = JwpTheme.colors
    ChoiceField(
        label = stringResource(R.string.field_account),
        selectedText = state.accounts.firstOrNull { it.id == state.effectiveAccountId }?.name.orEmpty(),
        options = state.accounts.map { it.id to it.name },
        selected = state.effectiveAccountId,
        onSelect = viewModel::setAccount,
    )

    val noCategory = stringResource(R.string.tx_no_category)
    val autoName = state.categoriesForKind.firstOrNull { state.autoCategory && it.id == state.effectiveCategoryId }?.displayName()
    ChoiceField(
        label = stringResource(R.string.field_category),
        selectedText = state.categoriesForKind.firstOrNull { it.id == state.effectiveCategoryId }?.displayName() ?: noCategory,
        options = listOf<Pair<Long?, String>>(null to noCategory) + state.categoriesForKind.map { it.id to it.displayName() },
        selected = state.effectiveCategoryId,
        onSelect = viewModel::setCategory,
    )
    if (autoName != null) {
        JwpText(text = stringResource(R.string.categorize_auto_hint, autoName), style = JwpTheme.type.caption, color = colors.accent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransferFields(state: EntryFormState, viewModel: EntryFormViewModel) {
    val colors = JwpTheme.colors
    if (state.accounts.size < 2) {
        JwpText(text = stringResource(R.string.transfer_need_two), color = colors.textMuted)
        return
    }

    if (state.usablePairs.isNotEmpty() && !state.editing) {
        JwpText(text = stringResource(R.string.transfer_frequent), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.usablePairs.forEach { pair ->
                val from = state.accounts.firstOrNull { it.id == pair.fromAccountId }?.name.orEmpty()
                val to = state.accounts.firstOrNull { it.id == pair.toAccountId }?.name.orEmpty()
                JwpChip(
                    text = stringResource(R.string.transfer_route, from, to),
                    selected = state.effectiveAccountId == pair.fromAccountId &&
                        state.effectiveToAccountId == pair.toAccountId,
                    onClick = { viewModel.applyPair(pair) },
                )
            }
        }
    }

    JwpText(text = stringResource(R.string.transfer_from), style = JwpTheme.type.caption, color = colors.textMuted)
    ChipRow(
        items = state.accounts,
        isSelected = { account -> state.effectiveAccountId == account.id },
        text = { account -> account.name },
        onClick = { account -> viewModel.setAccount(account.id) },
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(SWAP_BUTTON_SIZE)
                .background(colors.surfaceAlt, CircleShape)
                .clickable(role = Role.Button, onClick = viewModel::swapAccounts),
            contentAlignment = Alignment.Center,
        ) {
            JwpIconView(
                icon = JwpIcon.SWAP,
                tint = colors.text,
                contentDescription = stringResource(R.string.transfer_swap),
            )
        }
        JwpText(
            text = stringResource(R.string.transfer_to),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
    ChipRow(
        items = state.accounts.filter { it.id != state.effectiveAccountId },
        isSelected = { account -> state.effectiveToAccountId == account.id },
        text = { account -> account.name },
        onClick = { account -> viewModel.setToAccount(account.id) },
    )

    JwpTextField(
        label = stringResource(R.string.transfer_fee),
        value = state.feeText,
        onValueChange = viewModel::setFee,
        placeholder = stringResource(R.string.transfer_fee_hint),
        isAmount = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
    )
}
