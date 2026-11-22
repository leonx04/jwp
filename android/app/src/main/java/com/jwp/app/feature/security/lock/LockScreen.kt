package com.jwp.app.feature.security.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.security.pin.PIN_LENGTH
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import kotlinx.coroutines.delay

private const val TICK_MS = 500L

/**
 * Màn khoá: nhập PIN, hoặc vân tay / khuôn mặt nếu đã bật. Phủ kín màn hình, chặn mọi thao tác phía sau.
 * Tự gọi vân tay một lần khi hiện ra; huỷ thì dùng PIN.
 */
@Composable
fun LockScreen(state: LockUiState, viewModel: LockViewModel) {
    val colors = JwpTheme.colors
    val context = LocalContext.current
    val biometricReady = state.biometric && remember { BiometricAuth.isAvailable(context) }
    var entered by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lockoutMs = LockPolicy.lockoutRemaining(state.failedAttempts, state.lastFailureAt, now)
    val showError = state.failedAttempts > 0 && entered.isEmpty()

    // Đếm ngược thời gian tạm khoá để cập nhật dòng chữ
    LaunchedEffect(state.failedAttempts, state.lastFailureAt) {
        while (LockPolicy.lockoutRemaining(state.failedAttempts, state.lastFailureAt, now) > 0) {
            delay(TICK_MS)
            now = System.currentTimeMillis()
        }
    }
    // Sai PIN thì xoá ô nhập để thử lại
    LaunchedEffect(state.failedAttempts) { entered = ""; now = System.currentTimeMillis() }

    val promptTitle = stringResource(R.string.lock_biometric_title)
    val promptCancel = stringResource(R.string.lock_use_pin)
    val askBiometric = { BiometricAuth.prompt(context, promptTitle, promptCancel, viewModel::unlockWithBiometric) }
    LaunchedEffect(biometricReady) { if (biometricReady) askBiometric() }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .clickable(enabled = false) {}
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
            JwpText(text = stringResource(R.string.lock_title), style = JwpTheme.type.heading)
            PinDots(filled = entered.length, error = showError)
            JwpText(
                text = when {
                    lockoutMs > 0 -> stringResource(R.string.lock_try_later, ((lockoutMs + 999) / 1000).toInt())
                    showError -> stringResource(R.string.lock_wrong_pin)
                    else -> stringResource(R.string.lock_enter_pin)
                },
                style = JwpTheme.type.caption,
                color = if (showError || lockoutMs > 0) colors.expense else colors.textMuted,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            PinPad(
                enabled = lockoutMs == 0L && !state.checking,
                onDigit = { digit ->
                    if (entered.length < PIN_LENGTH) {
                        entered += digit
                        if (entered.length == PIN_LENGTH) viewModel.unlock(entered)
                    }
                },
                onBackspace = { entered = entered.dropLast(1) },
                extra = if (biometricReady) {
                    {
                        JwpText(
                            text = stringResource(R.string.lock_biometric_short),
                            style = JwpTheme.type.caption,
                            modifier = Modifier
                                .size(72.dp)
                                .clickable(role = Role.Button) { askBiometric() }
                                .padding(top = 28.dp),
                            color = colors.accent,
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}
