package com.jwp.app.feature.tags.form

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.colorpicker.ColorSwatches
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/** Form tạo / sửa / xoá nhãn. */
@Composable
fun TagFormSheet(tagId: Long?, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "tag-form-${tagId ?: 0}") { TagFormViewModel(it.gateway, tagId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(if (state.editing) R.string.tags_edit else R.string.tags_new),
        onClose = onClose,
    ) {
        JwpTextField(
            label = stringResource(R.string.field_name),
            value = state.name,
            onValueChange = viewModel::setName,
        )
        JwpText(text = stringResource(R.string.accounts_color), style = JwpTheme.type.caption, color = colors.textMuted)
        ColorSwatches(selected = state.color, onSelect = viewModel::setColor)

        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.editing) {
            JwpText(
                text = stringResource(R.string.tags_delete_hint),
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
