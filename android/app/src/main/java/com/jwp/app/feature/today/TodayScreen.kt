package com.jwp.app.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.feature.timeline.timelineSection
import com.jwp.app.ui.components.ButtonKind
import com.jwp.app.ui.components.EmptyState
import com.jwp.app.ui.components.ErrorState
import com.jwp.app.ui.components.JwpButton
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.components.JwpTextButton
import com.jwp.app.ui.components.LoadingState
import com.jwp.app.ui.components.MoneyText
import com.jwp.app.ui.components.rememberContentPadding
import com.jwp.app.ui.theme.Dimens
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Flow

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onSeeAll: () -> Unit,
    onAddTransaction: (Flow) -> Unit,
    onAddAccount: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        when (val current = state) {
            TodayUiState.Loading -> item(key = "loading") { LoadingState() }
            is TodayUiState.Failure -> item(key = "error") {
                ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
            }
            is TodayUiState.Ready -> ready(current, onSeeAll, onAddTransaction, onAddAccount)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.ready(
    state: TodayUiState.Ready,
    onSeeAll: () -> Unit,
    onAddTransaction: (Flow) -> Unit,
    onAddAccount: () -> Unit,
) {
    if (!state.hasAccounts) {
        item(key = "no-accounts") {
            EmptyState(
                title = stringResourceCompat(R.string.today_no_accounts_title),
                hint = stringResourceCompat(R.string.today_no_accounts_hint),
                action = {
                    JwpButton(
                        text = stringResourceCompat(R.string.today_create_account),
                        onClick = onAddAccount,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                },
            )
        }
        return
    }

    item(key = "hero", contentType = "hero") { BalanceCard(state.totalBalance) }
    item(key = "stats", contentType = "stats") { MonthStats(state.monthIncome, state.monthExpense) }
    item(key = "quick", contentType = "quick") {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Gap)) {
            JwpButton(
                text = stringResourceCompat(R.string.today_add_expense),
                onClick = { onAddTransaction(Flow.EXPENSE) },
                kind = ButtonKind.TONAL,
                modifier = Modifier.weight(1f),
            )
            JwpButton(
                text = stringResourceCompat(R.string.today_add_income),
                onClick = { onAddTransaction(Flow.INCOME) },
                kind = ButtonKind.TONAL,
                modifier = Modifier.weight(1f),
            )
        }
    }
    item(key = "recent-head", contentType = "head") {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            JwpText(text = stringResourceCompat(R.string.today_recent), style = JwpTheme.type.heading)
            JwpTextButton(text = stringResourceCompat(R.string.today_see_all), onClick = onSeeAll)
        }
    }
    if (state.recent.isEmpty()) {
        item(key = "empty") {
            JwpText(
                text = stringResourceCompat(R.string.today_no_transactions),
                color = JwpTheme.colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    } else {
        timelineSection(groups = state.recent, lookups = state.lookups, onClick = {})
    }
}

@Composable
private fun stringResourceCompat(id: Int): String = stringResource(id)

@Composable
private fun BalanceCard(total: Long) {
    val colors = JwpTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(colors.accent, androidx.compose.ui.graphics.lerp(colors.accent, colors.accentSecondary, 0.45f)),
                ),
                RoundedCornerShape(Dimens.RadiusXLarge),
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        JwpText(
            text = stringResource(R.string.today_total_balance),
            style = JwpTheme.type.caption,
            color = colors.onAccent.copy(alpha = 0.8f),
        )
        MoneyText(amount = total, style = JwpTheme.type.hero, color = colors.onAccent)
    }
}

@Composable
private fun MonthStats(income: Long, expense: Long) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Gap)) {
        StatCard(
            label = stringResource(R.string.today_income_month),
            amount = income,
            color = JwpTheme.colors.income,
            modifier = Modifier.weight(1f),
        )
        StatCard(
            label = stringResource(R.string.today_expense_month),
            amount = expense,
            color = JwpTheme.colors.expense,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatCard(label: String, amount: Long, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(
        modifier = modifier
            .background(JwpTheme.colors.surface, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        JwpText(text = label, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        MoneyText(amount = amount, style = JwpTheme.type.bodyStrong, color = color)
    }
}
