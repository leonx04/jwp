package com.jwp.app.feature.accounts.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.feature.timeline.timelineSection
import com.jwp.app.R
import com.jwp.app.ui.components.iconbadge.CustomIconImage
import com.jwp.app.ui.components.iconbadge.IconBadge
import com.jwp.app.ui.components.iconbadge.rememberCustomIcon
import com.jwp.app.ui.components.iconcatalog.iconForAccount
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.palette.parseHexColor
import uniffi.jwp_core.Account
import com.jwp.app.feature.accounts.common.labelRes
import com.jwp.app.feature.credit.CreditStatusCard

/** Chi tiết một ví: số dư, thông tin thẻ (nếu có), các thao tác và lịch sử giao dịch của ví. */
@Composable
fun AccountDetailScreen(
    accountId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAdjust: () -> Unit,
    onTransfer: () -> Unit,
    onReconcile: () -> Unit,
    onOpenItem: (TimelineItem) -> Unit,
) {
    val viewModel = appViewModel(key = "account-detail-$accountId") {
        AccountDetailViewModel(it.gateway, it.changes, accountId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = (state as? AccountDetailUiState.Ready)?.account?.name.orEmpty()

    OverlayScaffold(title = title, onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                AccountDetailUiState.Loading -> item(key = "loading") { LoadingState() }
                is AccountDetailUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is AccountDetailUiState.Ready -> ready(current, onEdit, onAdjust, onTransfer, onReconcile, onOpenItem)
            }
        }
    }
}

private fun LazyListScope.ready(
    state: AccountDetailUiState.Ready,
    onEdit: () -> Unit,
    onAdjust: () -> Unit,
    onTransfer: () -> Unit,
    onReconcile: () -> Unit,
    onOpenItem: (TimelineItem) -> Unit,
) {
    item(key = "summary", contentType = "summary") { SummaryCard(state) }
    state.credit?.let { credit ->
        item(key = "credit", contentType = "credit") { CreditStatusCard(credit) }
    }
    item(key = "actions", contentType = "actions") {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Gap)) {
            JwpButton(stringResource(R.string.action_edit), onEdit, Modifier.weight(1f), ButtonKind.TONAL)
            JwpButton(stringResource(R.string.accounts_adjust_short), onAdjust, Modifier.weight(1f), ButtonKind.TONAL)
            JwpButton(stringResource(R.string.flow_transfer), onTransfer, Modifier.weight(1f), ButtonKind.TONAL)
        }
    }
    item(key = "reconcile", contentType = "reconcile") {
        JwpButton(
            stringResource(R.string.reconcile_open),
            onReconcile,
            Modifier.fillMaxWidth(),
            ButtonKind.TONAL,
        )
    }
    if (state.groups.isEmpty()) {
        item(key = "empty") { EmptyState(title = stringResource(R.string.tx_empty)) }
    } else {
        timelineSection(groups = state.groups, lookups = state.lookups, onClick = onOpenItem)
    }
}

@Composable
private fun SummaryCard(state: AccountDetailUiState.Ready) {
    val account: Account = state.account
    val colors = JwpTheme.colors
    val accent = parseHexColor(account.color) ?: colors.accent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusXLarge))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val custom = rememberCustomIcon(account.icon)
            if (custom != null) {
                CustomIconImage(bitmap = custom, size = 34.dp)
            } else {
                IconBadge(icon = iconForAccount(account.icon, account.kind), color = accent, size = 34.dp)
            }
            JwpText(
                text = stringResource(account.kind.labelRes()) +
                    if (account.archived) " · " + stringResource(R.string.accounts_archived_badge) else "",
                style = JwpTheme.type.caption,
                color = accent,
            )
        }
        MoneyText(amount = account.balance, style = JwpTheme.type.hero, color = colors.text)
        if (!account.includeInTotal) {
            JwpText(
                text = stringResource(R.string.accounts_not_in_total),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        state.availableCredit?.let { available ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                JwpText(
                    text = stringResource(R.string.accounts_available_credit),
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
                MoneyText(amount = available, style = JwpTheme.type.caption, color = colors.text)
            }
        }
        account.statementDay?.let { day ->
            JwpText(
                text = stringResource(R.string.accounts_statement_on, day),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        account.dueDay?.let { day ->
            JwpText(
                text = stringResource(R.string.accounts_due_on, day),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
    }
}
