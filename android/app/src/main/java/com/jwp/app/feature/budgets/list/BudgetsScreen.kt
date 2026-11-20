package com.jwp.app.feature.budgets.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.budgets.progress.BudgetProgressCard
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.theme.dimension.Dimens

/** Quản lý ngân sách: xem tiến độ, thêm, sửa, xoá. */
@Composable
fun BudgetsScreen(onBack: () -> Unit, onOpenBudget: (Long) -> Unit, onAddBudget: () -> Unit) {
    val viewModel = appViewModel(key = "budgets") { BudgetsViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.budgets_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                BudgetsUiState.Loading -> item(key = "loading") { LoadingState() }
                is BudgetsUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is BudgetsUiState.Ready -> {
                    if (current.budgets.isEmpty()) {
                        item(key = "empty") { EmptyState(title = stringResource(R.string.budgets_empty)) }
                    }
                    items(count = current.budgets.size, key = { current.budgets[it].budget.id }) { index ->
                        val progress = current.budgets[index]
                        BudgetProgressCard(progress, onClick = { onOpenBudget(progress.budget.id) })
                    }
                    item(key = "add") {
                        JwpButton(
                            text = stringResource(R.string.budgets_add),
                            onClick = onAddBudget,
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
