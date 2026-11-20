package com.jwp.app.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.ui.components.EmptyState
import com.jwp.app.ui.components.ErrorState
import com.jwp.app.ui.components.JwpButton
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.components.LoadingState
import com.jwp.app.ui.components.MoneyText
import com.jwp.app.ui.components.rememberContentPadding
import com.jwp.app.ui.theme.Dimens
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Account

@Composable
fun AccountsScreen(viewModel: AccountsViewModel, onAddAccount: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        when (val current = state) {
            AccountsUiState.Loading -> item(key = "loading") { LoadingState() }
            is AccountsUiState.Failure -> item(key = "error") {
                ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
            }
            is AccountsUiState.Ready -> {
                item(key = "total", contentType = "total") { TotalCard(current.total) }
                if (current.accounts.isEmpty()) {
                    item(key = "empty") { EmptyState(title = stringResource(R.string.accounts_empty)) }
                } else {
                    items(current.accounts, key = { it.id }, contentType = { "account" }) { account ->
                        AccountCard(account)
                    }
                }
                item(key = "add") {
                    JwpButton(
                        text = stringResource(R.string.accounts_new),
                        onClick = onAddAccount,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TotalCard(total: Long) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(JwpTheme.colors.surface, RoundedCornerShape(Dimens.RadiusXLarge))
            .padding(20.dp),
    ) {
        JwpText(
            text = stringResource(R.string.accounts_total),
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
        )
        MoneyText(amount = total, style = JwpTheme.type.hero, color = JwpTheme.colors.text)
    }
}

@Composable
private fun AccountCard(account: Account) {
    val colors = JwpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .clickable(role = Role.Button) {}
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(colors.accent, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            JwpText(
                text = account.name.take(1).uppercase(),
                style = JwpTheme.type.bodyStrong,
                color = colors.onAccent,
            )
        }
        Column(Modifier.weight(1f)) {
            JwpText(text = account.name, style = JwpTheme.type.bodyStrong, maxLines = 1)
            JwpText(
                text = stringResource(account.kind.labelRes()),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        MoneyText(amount = account.balance, style = JwpTheme.type.bodyStrong, color = colors.text)
    }
}
