package com.jwp.app.feature.paycycle.envelopes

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

/** Tạo, sửa hoặc xoá một phong bì: tên, số để riêng mỗi kỳ và danh mục chi liên kết (không bắt buộc). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnvelopeFormSheet(
    envelopeId: Long?,
    initialName: String,
    initialAmount: Long?,
    initialCategoryId: Long?,
    onClose: () -> Unit,
) {
    val viewModel = appViewModel(key = "envelope-$envelopeId") {
        EnvelopeFormViewModel(it.gateway, envelopeId, initialName, initialAmount, initialCategoryId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }
    val colors = JwpTheme.colors

    JwpSheet(
        title = stringResource(if (envelopeId == null) R.string.envelope_new else R.string.envelope_edit),
        onClose = onClose,
    ) {
        JwpText(text = stringResource(R.string.envelope_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        JwpTextField(label = stringResource(R.string.envelope_name), value = state.name, onValueChange = viewModel::setName)
        JwpTextField(
            label = stringResource(R.string.envelope_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpText(text = stringResource(R.string.envelope_category), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpChip(
                text = stringResource(R.string.envelope_no_category),
                selected = state.categoryId == null,
                onClick = { viewModel.setCategory(null) },
            )
            state.categories.forEach { category ->
                JwpChip(
                    text = category.displayName(),
                    selected = state.categoryId == category.id,
                    onClick = { viewModel.setCategory(category.id) },
                )
            }
        }
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(R.string.envelope_save),
            onClick = viewModel::save,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth(),
        )
        if (envelopeId != null) {
            JwpButton(
                text = stringResource(if (state.confirmingDelete) R.string.envelope_delete_confirm else R.string.envelope_delete),
                onClick = viewModel::delete,
                kind = ButtonKind.DANGER,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
