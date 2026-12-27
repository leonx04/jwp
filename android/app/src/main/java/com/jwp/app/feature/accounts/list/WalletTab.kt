package com.jwp.app.feature.accounts.list

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.shell.navigation.WalletMode
import com.jwp.app.feature.debts.list.DebtsScreen
import com.jwp.app.feature.goals.list.GoalsScreen
import com.jwp.app.ui.components.form.SegmentedModes

/** Tab Ví: tiền của tôi nằm ở đâu (ví), ai nợ ai (nợ), và dành dụm cho gì (mục tiêu). */
@Composable
fun WalletTab(
    mode: WalletMode,
    onModeChange: (WalletMode) -> Unit,
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: () -> Unit,
    onSplitBill: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onAddGoal: () -> Unit,
) {
    val header: LazyListScope.() -> Unit = {
        item(key = "wallet-mode") {
            SegmentedModes(
                labels = listOf(
                    stringResource(R.string.tab_accounts),
                    stringResource(R.string.debts_title),
                    stringResource(R.string.wallet_goals_short),
                ),
                selected = mode.ordinal,
                onSelect = { onModeChange(WalletMode.entries[it]) },
            )
        }
    }
    when (mode) {
        WalletMode.DEBTS -> DebtsScreen(onBack = {}, onOpenDebt = onOpenDebt, onAddDebt = onAddDebt, onSplitBill = onSplitBill, embedded = true, header = header)
        WalletMode.GOALS -> GoalsScreen(onBack = {}, onOpenGoal = onOpenGoal, onAddGoal = onAddGoal, embedded = true, header = header)
        WalletMode.WALLETS -> AccountsScreen(
            viewModel = appViewModel { AccountsViewModel(it.gateway, it.changes) },
            onAddAccount = onAddAccount,
            onOpenAccount = onOpenAccount,
            header = header,
        )
    }
}
