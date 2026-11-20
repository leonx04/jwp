package com.jwp.app.feature.entry.quickadd

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.jwp.app.R
import com.jwp.app.ui.components.textfield.JwpTextField

/** Ô nhập nhanh: gõ "phở 50k" rồi bấm xong để điền sẵn số tiền, tiêu đề và thu/chi. */
@Composable
fun QuickAddField(value: String, onValueChange: (String) -> Unit, onApply: () -> Unit) {
    JwpTextField(
        label = stringResource(R.string.quick_title),
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(R.string.quick_hint),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onApply() }),
    )
}
