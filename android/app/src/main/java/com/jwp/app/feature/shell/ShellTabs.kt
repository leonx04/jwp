package com.jwp.app.feature.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.accounts.list.WalletTab
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.paycycle.overview.PayCycleActions
import com.jwp.app.feature.plan.overview.UpcomingActions
import com.jwp.app.feature.plan.overview.UpcomingMode
import com.jwp.app.feature.plan.overview.UpcomingTab
import com.jwp.app.feature.shell.navigation.AppTab
import com.jwp.app.feature.shell.navigation.WalletMode
import com.jwp.app.feature.shell.navigation.Route
import com.jwp.app.feature.shell.navigation.SheetRequest
import com.jwp.app.feature.shell.navigation.ShellActions
import com.jwp.app.feature.shell.navigation.toDuplicateRequest
import com.jwp.app.feature.shell.navigation.toEditRequest
import com.jwp.app.feature.stats.overview.StatsScreen
import com.jwp.app.feature.stats.overview.StatsViewModel
import com.jwp.app.feature.today.TodayScreen
import com.jwp.app.feature.today.TodayViewModel
import com.jwp.app.feature.today.frequent.FrequentCard
import com.jwp.app.feature.today.frequent.FrequentViewModel
import com.jwp.app.feature.transactions.list.TransactionsScreen
import com.jwp.app.feature.transactions.list.TransactionsViewModel
import uniffi.jwp_core.FrequentEntry

/** Nội dung từng tab của khung app, và các lối mở form/màn phủ từ tab. */
/** Form chi mới điền sẵn theo một khoản hay dùng. */
internal fun FrequentEntry.toPrefillRequest(): EntryRequest.New {
    val prefill = EntryPrefill(EntryKind.EXPENSE, amount, title, accountId = accountId)
    return EntryRequest.New(EntryKind.EXPENSE, accountId, prefill)
}

@Composable
internal fun TabContent(
    tab: AppTab,
    actions: ShellActions,
    upcomingMode: UpcomingMode,
    walletMode: WalletMode,
    onWalletMode: (WalletMode) -> Unit,
    onUpcomingMode: (UpcomingMode) -> Unit,
) {
    when (tab) {
        AppTab.TODAY -> TodayScreen(
            viewModel = appViewModel { TodayViewModel(it.gateway, it.changes) },
            onSeeAll = actions.showTransactionsTab,
            onAddEntry = { kind -> actions.openSheet(SheetRequest.Entry(EntryRequest.New(kind))) },
            onAddAccount = { actions.openSheet(SheetRequest.AccountForm(null)) },
            onOpenItem = { actions.openSheet(SheetRequest.Entry(it.toEditRequest())) },
            onOpenPlan = { actions.showPlanTab(false) },
            onOpenBackup = { actions.openRoute(Route.Backup) },
            onScanReceipt = { actions.openSheet(SheetRequest.ReceiptScan()) },
            onOpenCategorize = { actions.openRoute(Route.Categorize) },
            onOpenPayCycle = { actions.showPlanTab(true) },
            onOpenCheckup = { actions.openRoute(Route.Checkup) },
            frequent = {
                val frequentViewModel = appViewModel(key = "frequent") { FrequentViewModel(it.gateway, it.changes, it.notices) }
                FrequentCard(frequentViewModel) { entry ->
                    actions.openSheet(SheetRequest.Entry(entry.toPrefillRequest()))
                }
            },
        )
        AppTab.TRANSACTIONS -> TransactionsScreen(
            viewModel = appViewModel { TransactionsViewModel(it.gateway, it.changes) },
            onOpenItem = { actions.openSheet(SheetRequest.Entry(it.toEditRequest())) },
            onDuplicate = { actions.openSheet(SheetRequest.Entry(it.toDuplicateRequest())) },
        )
        AppTab.ACCOUNTS -> WalletTab(
            mode = walletMode,
            onModeChange = onWalletMode,
            onAddAccount = { actions.openSheet(SheetRequest.AccountForm(null)) },
            onOpenAccount = { actions.openRoute(Route.AccountDetail(it)) },
            onOpenDebt = { actions.openSheet(SheetRequest.DebtDetail(it)) },
            onAddDebt = { actions.openSheet(SheetRequest.DebtForm) },
            onSplitBill = { actions.openSheet(SheetRequest.SplitBill) },
            onOpenGoal = { actions.openSheet(SheetRequest.GoalForm(it)) },
            onAddGoal = { actions.openSheet(SheetRequest.GoalForm(null)) },
        )
        AppTab.INSIGHTS -> StatsScreen(
            viewModel = appViewModel { StatsViewModel(it.gateway, it.changes) },
            onOpenBudgets = { actions.openRoute(Route.Budgets) },
            onOpenBudget = { actions.openSheet(SheetRequest.BudgetForm(it)) },
            onOpenReport = { actions.openRoute(Route.MonthReport) },
            onOpenFlow = { actions.openRoute(Route.SalaryFlow) },
            onOpenWrapped = { actions.openRoute(Route.Wrapped) },
            onOpenAsk = { actions.openRoute(Route.Ask) },
            onOpenItems = { actions.openRoute(Route.PurchasedItems) },
        )
        AppTab.PLAN -> UpcomingTab(
            mode = upcomingMode,
            onModeChange = onUpcomingMode,
            actions = UpcomingActions(
                onOpenItem = { id, due -> actions.openSheet(SheetRequest.ScheduledItemAction(id, due)) },
                onOpenCredit = { actions.openSheet(SheetRequest.CreditStatement(it)) },
                onOpenSchedule = { actions.openSheet(SheetRequest.ScheduleForm(it)) },
                onAddSchedule = { prefill -> actions.openSheet(SheetRequest.ScheduleForm(null, prefill)) },
                cycle = PayCycleActions(
                    onAddEnvelope = { s -> actions.openSheet(SheetRequest.EnvelopeForm(null, s?.name.orEmpty(), s?.amount, s?.categoryId)) },
                    onEditEnvelope = { actions.openSheet(SheetRequest.EnvelopeForm(it)) },
                    onOpenDebt = { actions.openSheet(SheetRequest.DebtDetail(it)) },
                    onOpenPlan = { onUpcomingMode(UpcomingMode.LIST) },
                ),
            ),
        )
    }
}
