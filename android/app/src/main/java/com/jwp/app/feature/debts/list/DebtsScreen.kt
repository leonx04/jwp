package com.jwp.app.feature.debts.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.feature.debts.list.row.sortedForDisplay
import com.jwp.app.ui.components.form.ChipRow
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DebtStatusFilter

/** Màn Sổ nợ: tổng hợp, danh sách khoản nợ, thêm mới. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtsScreen(
    onBack: () -> Unit,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: () -> Unit,
    onSplitBill: () -> Unit,
    embedded: Boolean = false,
    header: LazyListScope.() -> Unit = {},
) {
    val viewModel = appViewModel(key = "debts") { DebtsViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()

    val body: @Composable () -> Unit = {
        LazyColumn(
            contentPadding = rememberContentPadding(if (embedded) Dimens.ContentBottomInset else OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            header()
            item(key = "filters") {
                ChipRow(
                    items = DebtStatusFilter.entries,
                    isSelected = { option -> filter == option },
                    text = { option -> stringResource(option.labelRes()) },
                    onClick = { option -> viewModel.setFilter(option) },
                )
            }
            when (val current = state) {
                DebtsUiState.Loading -> item(key = "loading") { LoadingState() }
                is DebtsUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is DebtsUiState.Ready -> ready(current, viewModel, onOpenDebt, onAddDebt, onSplitBill)
            }
        }
    }
    if (embedded) body() else OverlayScaffold(title = stringResource(R.string.debts_title), onBack = onBack) { body() }
}

private fun DebtStatusFilter.labelRes(): Int = when (this) {
    DebtStatusFilter.OPEN -> R.string.debts_filter_open
    DebtStatusFilter.CLOSED -> R.string.debts_filter_closed
    DebtStatusFilter.ALL -> R.string.debts_filter_all
}

private fun LazyListScope.ready(
    state: DebtsUiState.Ready,
    viewModel: DebtsViewModel,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: () -> Unit,
    onSplitBill: () -> Unit,
) {
    item(key = "summary") { SummaryCard(state.summary) }
    // Nút thêm nằm ngay đầu: không phải kéo hết danh sách mới thấy
    item(key = "add") {
        JwpButton(
            text = stringResource(R.string.debts_add),
            onClick = onAddDebt,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item(key = "split") {
        JwpButton(
            text = stringResource(R.string.split_open),
            onClick = onSplitBill,
            kind = ButtonKind.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (state.suggestions.isNotEmpty()) {
        item(key = "suggest-head") { GroupHeading(stringResource(R.string.debts_suggestions), caption = stringResource(R.string.debts_suggestions_hint)) }
        items(state.suggestions, key = { "sg-${it.transactionId}" }, contentType = { "suggestion" }) { suggestion ->
            SuggestionRow(suggestion, onAdd = { viewModel.adopt(suggestion) }, onDismiss = { viewModel.dismiss(suggestion) })
        }
    }
    if (state.debts.isEmpty()) {
        item(key = "empty") { EmptyState(title = stringResource(R.string.debts_empty)) }
    }
    // Chia theo chiều để một dòng chỉ cần nói tên, hạn và số còn lại; ai nợ ai đã rõ từ tiêu đề nhóm
    val open = state.debts.filter { it.debt.closedAt == null }
    val groups = listOf(
        Triple(R.string.debts_borrowed, open.filter { it.debt.direction == DebtDirection.BORROWED }, false),
        Triple(R.string.debts_lent, open.filter { it.debt.direction == DebtDirection.LENT }, true),
    )
    groups.forEach { (titleRes, list, lent) ->
        if (list.isEmpty()) return@forEach
        item(key = "head-$titleRes") {
            GroupHeading(
                title = stringResource(titleRes),
                caption = stringResource(R.string.debts_group_total, list.size, moneyString(list.sumOf { it.outstanding })),
                tone = if (lent) JwpTheme.colors.income else JwpTheme.colors.expense,
            )
        }
        items(list.sortedForDisplay(), key = { it.debt.id }, contentType = { "debt" }) { view ->
            DebtRow(view) { onOpenDebt(view.debt.id) }
        }
    }
    val closed = state.debts.filter { it.debt.closedAt != null }
    if (closed.isNotEmpty()) {
        item(key = "head-closed") { GroupHeading(stringResource(R.string.debt_closed), caption = closed.size.toString()) }
        items(closed.sortedForDisplay(), key = { it.debt.id }, contentType = { "debt" }) { view ->
            DebtRow(view) { onOpenDebt(view.debt.id) }
        }
    }
}
