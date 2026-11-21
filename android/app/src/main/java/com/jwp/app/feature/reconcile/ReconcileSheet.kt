package com.jwp.app.feature.reconcile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.HintKind
import uniffi.jwp_core.ReconcileHint

/** Câu gợi ý theo loại nguyên nhân. */
@Composable
private fun ReconcileHint.text(): String = when (kind) {
    HintKind.DUPLICATE -> stringResource(R.string.hint_duplicate, moneyString(amount))
    HintKind.WRONG_TYPE -> stringResource(R.string.hint_wrong_type, moneyString(amount))
    HintKind.WRONG_WALLET -> stringResource(R.string.hint_wrong_wallet, moneyString(amount))
    HintKind.FEE -> stringResource(R.string.hint_fee, moneyString(amount))
    HintKind.MISSING -> stringResource(R.string.hint_missing)
}

/** Đối chiếu số dư thật của ví với số dư trong app và gợi ý nguyên nhân lệch. */
@Composable
fun ReconcileSheet(accountId: Long, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "reconcile-$accountId") { ReconcileViewModel(it.gateway, accountId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(title = stringResource(R.string.reconcile_title), onClose = onClose) {
        if (state.accountName.isNotEmpty()) JwpText(text = state.accountName, style = JwpTheme.type.heading)
        JwpTextField(
            label = stringResource(R.string.reconcile_real),
            value = state.realText,
            onValueChange = viewModel::setReal,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(R.string.reconcile_check),
            onClick = viewModel::check,
            enabled = !state.working && state.realText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )

        val result = state.result ?: return@JwpSheet
        JwpText(text = stringResource(R.string.reconcile_app, moneyString(result.appBalance)))
        when {
            result.diff == 0L -> JwpText(text = stringResource(R.string.reconcile_match), color = colors.income)
            result.diff > 0 -> JwpText(
                text = stringResource(R.string.reconcile_diff_up, moneyString(result.diff)),
                style = JwpTheme.type.bodyStrong,
                color = colors.expense,
            )
            else -> JwpText(
                text = stringResource(R.string.reconcile_diff_down, moneyString(-result.diff)),
                style = JwpTheme.type.bodyStrong,
                color = colors.expense,
            )
        }
        result.hints.forEach { hint -> JwpText(text = hint.text(), color = colors.textMuted) }
        if (result.diff != 0L) {
            JwpButton(
                text = stringResource(R.string.reconcile_adjust),
                onClick = viewModel::adjust,
                kind = ButtonKind.TONAL,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
