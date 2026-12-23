package com.jwp.app.feature.accounts.list

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.debts.list.DebtsScreen
import com.jwp.app.feature.goals.list.GoalsScreen
import com.jwp.app.ui.components.form.SegmentedModes

/** Tab Ví: tiền của tôi nằm ở đâu (ví), ai nợ ai (nợ), và dành dụm cho gì (mục tiêu). */
@Composable
fun WalletTab(
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onOpenDebt: (Long) -> Unit,
    onAddDebt: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onAddGoal: () -> Unit,
) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val header: LazyListScope.() -> Unit = {
        item(key = "wallet-mode") {
            SegmentedModes(
                labels = listOf(
                    stringResource(R.string.tab_accounts),
                    stringResource(R.string.debts_title),
                    stringResource(R.string.wallet_goals_short),
                ),
                selected = mode,
                onSelect = { mode = it },
            )
        }
    }
    when (mode) {
        1 -> DebtsScreen(onBack = {}, onOpenDebt = onOpenDebt, onAddDebt = onAddDebt, embedded = true, header = header)
        2 -> GoalsScreen(onBack = {}, onOpenGoal = onOpenGoal, onAddGoal = onAddGoal, embedded = true, header = header)
        else -> AccountsScreen(
            viewModel = appViewModel { AccountsViewModel(it.gateway, it.changes) },
            onAddAccount = onAddAccount,
            onOpenAccount = onOpenAccount,
            header = header,
        )
    }
}
