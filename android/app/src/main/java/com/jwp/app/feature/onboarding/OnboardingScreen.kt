package com.jwp.app.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

/**
 * Màn chào mừng lần đầu mở app: giới thiệu ngắn rồi chọn vài ví để bắt đầu (kèm số dư hiện tại).
 * Có thể bỏ qua; ví thêm sau trong tab Ví. `onFinish` được gọi khi xong hoặc bỏ qua.
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val viewModel = appViewModel(key = "onboarding") { OnboardingViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors

    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        when (state.step) {
            OnboardingStep.WELCOME -> {
                JwpText(text = stringResource(R.string.onboarding_title), style = JwpTheme.type.hero)
                JwpText(text = stringResource(R.string.onboarding_intro), color = colors.textMuted)
                JwpText(text = stringResource(R.string.onboarding_privacy), style = JwpTheme.type.caption, color = colors.textMuted)
                JwpButton(
                    text = stringResource(R.string.onboarding_start),
                    onClick = viewModel::next,
                    modifier = Modifier.fillMaxWidth(),
                )
                JwpButton(
                    text = stringResource(R.string.onboarding_skip),
                    onClick = onFinish,
                    kind = ButtonKind.TONAL,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OnboardingStep.WALLETS -> {
                val names = StarterWallet.entries.associateWith { stringResource(it.nameRes) }
                JwpText(text = stringResource(R.string.onboarding_wallets_title), style = JwpTheme.type.title)
                JwpText(text = stringResource(R.string.onboarding_wallets_hint), color = colors.textMuted)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StarterWallet.entries.forEach { wallet ->
                        JwpChip(
                            text = names.getValue(wallet),
                            selected = wallet in state.selected,
                            onClick = { viewModel.toggle(wallet) },
                        )
                    }
                }
                StarterWallet.entries.filter { it in state.selected }.forEach { wallet ->
                    JwpTextField(
                        label = stringResource(R.string.onboarding_balance_of, names.getValue(wallet)),
                        value = state.balances[wallet].orEmpty(),
                        onValueChange = { viewModel.setBalance(wallet, it) },
                        placeholder = stringResource(R.string.tx_amount_hint),
                        isAmount = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                }
                state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
                JwpButton(
                    text = stringResource(if (state.working) R.string.state_saving else R.string.onboarding_finish),
                    onClick = { viewModel.create(names, onFinish) },
                    enabled = !state.working && state.selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                )
                JwpButton(
                    text = stringResource(R.string.onboarding_skip),
                    onClick = onFinish,
                    kind = ButtonKind.TONAL,
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
