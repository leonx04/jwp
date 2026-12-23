package com.jwp.app.feature.accounts.list

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.ui.components.iconcatalog.iconForAccount
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.iconbadge.CustomIconImage
import com.jwp.app.ui.components.iconbadge.rememberCustomIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.palette.parseHexColor
import uniffi.jwp_core.Account
import com.jwp.app.feature.accounts.common.labelRes

@Composable
fun AccountsScreen(
    viewModel: AccountsViewModel,
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    header: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var reordering by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        header()
        when (val current = state) {
            AccountsUiState.Loading -> item(key = "loading") { LoadingState() }
            is AccountsUiState.Failure -> item(key = "error") {
                ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
            }
            is AccountsUiState.Ready -> {
                item(key = "total", contentType = "total") { TotalCard(current.total) }
                if (current.active.isEmpty()) {
                    item(key = "empty") { EmptyState(title = stringResource(R.string.accounts_empty)) }
                } else {
                    val last = current.active.lastIndex
                    items(current.active, key = { it.id }, contentType = { "account" }) { account ->
                        val index = current.active.indexOf(account)
                        AccountCard(
                            account = account,
                            reordering = reordering,
                            canMoveUp = index > 0,
                            canMoveDown = index < last,
                            onClick = { onOpenAccount(account.id) },
                            onMove = { delta -> viewModel.move(account.id, delta) },
                        )
                    }
                }
                item(key = "actions") {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Gap)) {
                        JwpButton(
                            text = stringResource(R.string.accounts_new),
                            onClick = onAddAccount,
                            modifier = Modifier.weight(1f),
                        )
                        if (current.active.size > 1) {
                            JwpButton(
                                text = stringResource(if (reordering) R.string.action_done else R.string.accounts_reorder),
                                onClick = { reordering = !reordering },
                                kind = ButtonKind.TONAL,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (current.archived.isNotEmpty()) {
                    item(key = "archived-toggle") {
                        JwpButton(
                            text = stringResource(
                                if (showArchived) R.string.accounts_hide_archived else R.string.accounts_show_archived,
                                current.archived.size,
                            ),
                            onClick = { showArchived = !showArchived },
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (showArchived) {
                        items(current.archived, key = { "archived-${it.id}" }, contentType = { "account" }) { account ->
                            AccountCard(
                                account = account,
                                reordering = false,
                                canMoveUp = false,
                                canMoveDown = false,
                                onClick = { onOpenAccount(account.id) },
                                onMove = {},
                            )
                        }
                    }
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
private fun AccountCard(
    account: Account,
    reordering: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
) {
    val colors = JwpTheme.colors
    val accent = parseHexColor(account.color) ?: colors.accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val custom = rememberCustomIcon(account.icon)
        if (custom != null) {
            CustomIconImage(bitmap = custom, size = 44.dp, shape = RoundedCornerShape(14.dp))
        } else {
            Box(
                modifier = Modifier.size(44.dp).background(accent, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = iconForAccount(account.icon, account.kind),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.onAccent),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            JwpText(text = account.name, style = JwpTheme.type.bodyStrong, maxLines = 1)
            JwpText(
                text = stringResource(account.kind.labelRes()) +
                    if (account.archived) " · " + stringResource(R.string.accounts_archived_badge) else "",
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        if (reordering) {
            MoveButton(JwpIcon.UP, enabled = canMoveUp) { onMove(-1) }
            MoveButton(JwpIcon.DOWN, enabled = canMoveDown) { onMove(1) }
        } else {
            MoneyText(amount = account.balance, style = JwpTheme.type.bodyStrong, color = colors.text)
        }
    }
}

@Composable
private fun MoveButton(icon: JwpIcon, enabled: Boolean, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    Box(
        Modifier
            .size(40.dp)
            .background(colors.surfaceAlt, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        JwpIconView(icon = icon, tint = if (enabled) colors.text else colors.textMuted.copy(alpha = 0.4f))
    }
}
