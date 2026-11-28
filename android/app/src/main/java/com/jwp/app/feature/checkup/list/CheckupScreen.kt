package com.jwp.app.feature.checkup.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/**
 * Đối chiếu nhanh: mở app ngân hàng, ví rồi gõ số dư thật của những ví bị lệch; ví để trống coi như khớp.
 * Một nút chốt tất cả, app tự ghi khoản điều chỉnh.
 */
@Composable
fun CheckupScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "checkup") { CheckupViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors

    OverlayScaffold(title = stringResource(R.string.checkup_title), onBack = onBack) {
        LazyColumn(
            modifier = Modifier.imePadding(),
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            if (state.loading) {
                item(key = "loading") { LoadingState() }
                return@LazyColumn
            }
            val adjusted = state.adjusted
            if (adjusted != null) {
                item(key = "done") {
                    JwpText(
                        text = if (adjusted == 0) {
                            stringResource(R.string.checkup_done_match)
                        } else {
                            pluralStringResource(R.plurals.checkup_done_adjusted, adjusted, adjusted)
                        },
                        style = JwpTheme.type.heading,
                        color = colors.income,
                    )
                }
                item(key = "close") { JwpButton(text = stringResource(R.string.action_done), onClick = onBack, modifier = Modifier.fillMaxWidth()) }
                return@LazyColumn
            }
            item(key = "intro") {
                Column {
                    JwpText(text = stringResource(R.string.checkup_intro), style = JwpTheme.type.caption, color = colors.textMuted)
                    state.daysSince?.let {
                        JwpText(text = pluralStringResource(R.plurals.checkup_last, it, it), style = JwpTheme.type.caption, color = colors.textMuted)
                    }
                }
            }
            items(state.rows, key = { it.account.id }) { row -> CheckupCard(row) { viewModel.setBalance(row.account.id, it) } }
            state.errorRes?.let { error -> item(key = "error") { JwpText(text = stringResource(error), color = colors.expense) } }
            item(key = "confirm") {
                val changed = state.changedCount
                JwpButton(
                    text = if (changed == 0) {
                        stringResource(R.string.checkup_confirm_match)
                    } else {
                        pluralStringResource(R.plurals.checkup_confirm_adjust, changed, changed)
                    },
                    onClick = viewModel::confirm,
                    enabled = state.canConfirm,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CheckupCard(row: CheckupRow, onChange: (String) -> Unit) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JwpText(text = row.account.name, style = JwpTheme.type.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
            MoneyText(amount = row.account.balance, style = JwpTheme.type.bodyStrong, color = colors.text)
        }
        JwpTextField(
            label = stringResource(R.string.checkup_real),
            value = row.text,
            onValueChange = onChange,
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        val diff = row.diff
        when {
            row.invalid -> JwpText(text = stringResource(R.string.tx_invalid_amount), style = JwpTheme.type.caption, color = colors.expense)
            diff == null -> Unit
            diff == 0L -> JwpText(text = stringResource(R.string.checkup_match), style = JwpTheme.type.caption, color = colors.income)
            else -> JwpText(
                text = stringResource(if (diff > 0) R.string.checkup_more else R.string.checkup_less, moneyString(kotlin.math.abs(diff))),
                style = JwpTheme.type.caption,
                color = colors.expense,
            )
        }
    }
}
