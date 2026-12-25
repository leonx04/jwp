package com.jwp.app.feature.categories.form

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.lookup.category.displayColorOrNull
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.form.CollapsibleSection
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.colorpicker.ColorSwatches
import com.jwp.app.ui.components.iconcatalog.defaultCategoryIconKey
import com.jwp.app.ui.components.iconcatalog.iconVector
import com.jwp.app.ui.components.iconpicker.IconPicker
import com.jwp.app.ui.theme.palette.parseHexColor
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Flow

/** Form tạo / sửa danh mục. Danh mục mặc định chỉ có nút ẩn/hiện. */
@Composable
fun CategoryFormSheet(categoryId: Long?, kind: Flow, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "category-form-${categoryId ?: 0}-${kind.name}") {
        CategoryFormViewModel(it.gateway, categoryId, kind)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(if (state.editing) R.string.categories_edit else R.string.categories_new),
        onClose = onClose,
        bottomBar = {
            state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
            JwpButton(
                text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
                onClick = viewModel::save,
                enabled = !state.saving && (state.builtIn || state.name.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (state.builtIn) {
            JwpText(text = state.category?.displayName().orEmpty(), style = JwpTheme.type.heading)
            JwpText(
                text = stringResource(R.string.categories_builtin_hint),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        } else {
            JwpTextField(
                label = stringResource(R.string.field_name),
                value = state.name,
                onValueChange = viewModel::setName,
            )
        }
        CollapsibleSection(stringResource(R.string.form_appearance)) {
            JwpText(text = stringResource(R.string.accounts_color), style = JwpTheme.type.caption, color = colors.textMuted)
            ColorSwatches(selected = state.color, onSelect = viewModel::setColor)
            JwpText(text = stringResource(R.string.icon_title), style = JwpTheme.type.caption, color = colors.textMuted)
            IconPicker(
                selected = state.icon,
                preview = iconVector(state.icon ?: defaultCategoryIconKey(state.category?.key, state.kind)),
                accent = parseHexColor(state.color) ?: state.category?.displayColorOrNull() ?: colors.accent,
                onSelect = viewModel::setIcon,
            )
        }

        if (state.editing) {
            JwpButton(
                text = stringResource(if (state.archived) R.string.categories_unarchive else R.string.categories_archive),
                onClick = viewModel::toggleArchive,
                kind = ButtonKind.TONAL,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
