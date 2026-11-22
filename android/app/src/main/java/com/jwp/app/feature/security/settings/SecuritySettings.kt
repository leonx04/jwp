package com.jwp.app.feature.security.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.security.lock.BiometricAuth
import com.jwp.app.feature.security.lock.LockUiState
import com.jwp.app.feature.security.lock.LockViewModel
import com.jwp.app.feature.security.pin.PIN_LENGTH
import com.jwp.app.feature.security.pin.PinHasher
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/**
 * Nội dung nhóm "Bảo mật" trong Cài đặt: bật / tắt khoá bằng PIN 6 số và mở khoá bằng sinh trắc học.
 * `switchRow` là hàng công tắc dùng chung của màn Cài đặt để giữ cùng kiểu giao diện.
 */
@Composable
fun SecuritySettings(
    state: LockUiState,
    viewModel: LockViewModel,
    switchRow: @Composable (title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var setting by remember { mutableStateOf(false) }

    switchRow(
        stringResource(R.string.lock_setting_title),
        stringResource(R.string.lock_setting_hint),
        state.enabled || setting,
    ) { on ->
        if (on) setting = true else { setting = false; viewModel.disable() }
    }

    if (setting && !state.enabled) {
        NewPinForm(
            onSave = { pin -> viewModel.enable(pin); setting = false },
            onCancel = { setting = false },
        )
    }
    if (state.enabled && remember { BiometricAuth.isAvailable(context) }) {
        switchRow(
            stringResource(R.string.lock_biometric_setting),
            stringResource(R.string.lock_biometric_setting_hint),
            state.biometric,
            viewModel::setBiometric,
        )
    }
}

/** Nhập PIN mới hai lần để chắc không gõ nhầm. */
@Composable
private fun NewPinForm(onSave: (String) -> Unit, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val mismatch = confirm.length == PIN_LENGTH && confirm != pin
    val ready = PinHasher.isValid(pin) && pin == confirm
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        JwpTextField(
            label = stringResource(R.string.lock_new_pin),
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(PIN_LENGTH) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
        )
        JwpTextField(
            label = stringResource(R.string.lock_confirm_pin),
            value = confirm,
            onValueChange = { confirm = it.filter(Char::isDigit).take(PIN_LENGTH) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
        )
        if (mismatch) {
            JwpText(text = stringResource(R.string.lock_pin_mismatch), style = JwpTheme.type.caption, color = JwpTheme.colors.expense)
        }
        JwpText(
            text = stringResource(R.string.lock_forgot_warning),
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
        )
        JwpButton(text = stringResource(R.string.action_save), onClick = { onSave(pin) }, enabled = ready)
        JwpButton(text = stringResource(R.string.action_cancel), onClick = onCancel, kind = ButtonKind.TONAL)
    }
}
