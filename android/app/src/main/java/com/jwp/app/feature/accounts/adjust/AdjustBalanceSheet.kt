package com.jwp.app.feature.accounts.adjust

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.R
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

private val AMOUNT_FIELD_HEIGHT = 60.dp

/** Form "Điều chỉnh số dư": nhập số dư thực tế, app ghi khoản bù chênh lệch. */
@Composable
fun AdjustBalanceSheet(accountId: Long, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "adjust-$accountId") { AdjustBalanceViewModel(it.gateway, accountId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(title = stringResource(R.string.accounts_adjust_title), onClose = onClose) {
        state.account?.let { account ->
            JwpText(text = account.name, style = JwpTheme.type.heading)
            JwpText(
                text = stringResource(R.string.accounts_current_balance),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
            MoneyText(amount = account.balance, style = JwpTheme.type.hero, color = colors.text)
        }
        JwpTextField(
            label = stringResource(R.string.accounts_target_balance),
            value = state.targetText,
            onValueChange = viewModel::setTarget,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            textStyle = JwpTheme.type.amountInput,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            minHeight = AMOUNT_FIELD_HEIGHT,
        )
        JwpText(
            text = stringResource(R.string.accounts_adjust_hint),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        if (state.alreadyMatches) {
            JwpText(text = stringResource(R.string.accounts_adjust_same), color = colors.income)
        }
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.targetText.isNotBlank() && state.account != null,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
