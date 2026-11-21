package com.jwp.app.feature.datacheck

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.Flow
import uniffi.jwp_core.IssueKind
import uniffi.jwp_core.Transaction

private fun IssueKind.labelRes(): Int = when (this) {
    IssueKind.BAD_DATE -> R.string.issue_bad_date
    IssueKind.DUPLICATE -> R.string.issue_duplicate
    IssueKind.OUTLIER -> R.string.issue_outlier
    IssueKind.UNCATEGORIZED -> R.string.issue_uncategorized
    IssueKind.UNUSED_TAG -> R.string.issue_unused_tag
}

/** Màn Kiểm tra dữ liệu: các nhóm vấn đề, chạm giao dịch mẫu để mở và sửa. */
@Composable
fun DataCheckScreen(onBack: () -> Unit, onOpenTransaction: (Long) -> Unit) {
    val viewModel = appViewModel(key = "data-check") { DataCheckViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.datacheck_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                DataCheckUiState.Loading -> item(key = "loading") { LoadingState() }
                is DataCheckUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is DataCheckUiState.Ready -> {
                    if (current.groups.isEmpty()) {
                        item(key = "ok") { EmptyState(title = stringResource(R.string.datacheck_ok)) }
                    }
                    items(current.groups, key = { it.kind.name }, contentType = { "group" }) { group ->
                        GroupCard(group, current, onOpenTransaction)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(group: IssueGroup, state: DataCheckUiState.Ready, onOpenTransaction: (Long) -> Unit) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(text = stringResource(group.kind.labelRes()), style = JwpTheme.type.bodyStrong)
        JwpText(
            text = stringResource(R.string.issue_count, group.count),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        group.samples.forEach { tx -> SampleRow(tx, state, onOpenTransaction) }
    }
}

@Composable
private fun SampleRow(tx: Transaction, state: DataCheckUiState.Ready, onOpenTransaction: (Long) -> Unit) {
    val colors = JwpTheme.colors
    val category = tx.categoryId?.let(state.lookups.categories::get)
    val label = tx.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.tx_uncategorized) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpenTransaction(tx.id) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(text = label, maxLines = 1)
            JwpText(
                text = LocalDateFormatter.current.dateTime(tx.occurredAt),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
                maxLines = 1,
            )
        }
        MoneyText(
            amount = tx.amount,
            style = JwpTheme.type.bodyStrong,
            color = if (tx.kind == Flow.INCOME) colors.income else colors.expense,
        )
    }
}
