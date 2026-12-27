package com.jwp.app.feature.entry.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.entry.fuel.FuelFields
import com.jwp.app.feature.entry.quickadd.QuickAddField
import com.jwp.app.feature.entry.suggest.TitleSuggestions
import com.jwp.app.feature.entry.attach.AttachmentsSection
import com.jwp.app.feature.entry.tagpicker.TagPicker
import com.jwp.app.R
import com.jwp.app.ui.components.form.CloseWhenDone
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.form.CollapsibleSection
import com.jwp.app.ui.components.datetime.DateTimeField
import com.jwp.app.ui.components.segmented.SegmentedControl
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

private val AMOUNT_FIELD_HEIGHT = 60.dp

/** Form nhập chi / thu / chuyển tiền, dùng cho cả tạo mới lẫn sửa. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntrySheet(request: EntryRequest, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "entry-${request.key}") { EntryFormViewModel(it.gateway, request, it.notices, it.attachments) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CloseWhenDone(state.done, onClose)

    val colors = JwpTheme.colors
    val title = when {
        state.editing -> R.string.tx_title_edit
        state.isTransfer -> R.string.transfer_title
        else -> R.string.tx_title_new
    }
    val canSave = !state.saving && state.amountText.isNotBlank() &&
        (!state.isTransfer || state.effectiveToAccountId != null)
    val showBar = state.loading || state.accounts.isNotEmpty()
    JwpSheet(
        title = stringResource(title),
        onClose = onClose,
        bottomBar = if (!showBar) null else ({
            state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
            JwpButton(
                text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
                onClick = viewModel::save,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            )
        }),
    ) {
        if (!state.loading && state.accounts.isEmpty()) {
            JwpText(text = stringResource(R.string.tx_need_account), color = colors.textMuted)
            return@JwpSheet
        }

        if (!state.editing) {
            SegmentedControl(
                options = EntryKind.entries.map { kind ->
                    SegmentOption(
                        value = kind,
                        label = stringResource(kind.labelRes),
                        accent = when (kind) {
                            EntryKind.EXPENSE -> colors.expense
                            EntryKind.INCOME -> colors.income
                            EntryKind.TRANSFER -> null
                        },
                    )
                },
                selected = state.kind,
                onSelect = viewModel::setKind,
            )
        }

        if (!state.editing) {
            QuickAddField(
                value = state.quickText,
                onValueChange = viewModel::setQuickText,
                onApply = viewModel::applyQuickText,
            )
        }

        JwpTextField(
            label = stringResource(R.string.field_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            textStyle = JwpTheme.type.amountInput,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            minHeight = AMOUNT_FIELD_HEIGHT,
        )

        // Hoá đơn có nhiều món (vừa quét hoặc đã lưu) thì hiện ngay dưới số tiền để soát
        if (state.kind == EntryKind.EXPENSE && state.items.isNotEmpty()) {
            EntryItems(state, viewModel)
        }

        if (state.isTransfer) {
            TransferFields(state, viewModel)
        } else {
            TransactionFields(state, viewModel)
        }

        JwpTextField(
            label = stringResource(R.string.field_title),
            value = state.title,
            onValueChange = viewModel::setTitle,
        )
        TitleSuggestions(items = state.suggestions, onPick = viewModel::applySuggestion)
        if (state.isFuel) {
            FuelFields(state, viewModel)
        }
        DateTimeField(
            label = stringResource(R.string.field_date),
            valueMs = state.whenMs,
            onChange = viewModel::setWhen,
        )
        CollapsibleSection(
            title = stringResource(R.string.entry_more),
            startOpen = state.note.isNotBlank() || state.tagIds.isNotEmpty(),
        ) {
            JwpTextField(
                label = stringResource(R.string.field_note),
                value = state.note,
                onValueChange = viewModel::setNote,
                singleLine = false,
            )
            if (!state.isTransfer) {
                TagPicker(
                    tags = state.tags,
                    selected = state.tagIds,
                    onToggle = viewModel::toggleTag,
                    suggested = state.suggestedTagIds,
                )
            }
            if (state.kind == EntryKind.EXPENSE && state.items.isEmpty()) {
                EntryItems(state, viewModel)
            }
        }
        if (!state.isTransfer) AttachmentsSection(state, viewModel)

        if (state.editing) {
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
