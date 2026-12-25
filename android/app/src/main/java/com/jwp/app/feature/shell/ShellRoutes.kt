package com.jwp.app.feature.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jwp.app.R
import com.jwp.app.feature.accounts.detail.AccountDetailScreen
import com.jwp.app.feature.ask.AskScreen
import com.jwp.app.feature.backup.screen.BackupScreen
import com.jwp.app.feature.budgets.list.BudgetsScreen
import com.jwp.app.feature.categories.list.CategoriesScreen
import com.jwp.app.feature.categorize.list.CategorizeScreen
import com.jwp.app.feature.checkup.list.CheckupScreen
import com.jwp.app.feature.datacheck.DataCheckScreen
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.fuel.stats.FuelStatsScreen
import com.jwp.app.feature.items.list.PurchasedItemsScreen
import com.jwp.app.feature.loans.calculator.LoanScreen
import com.jwp.app.feature.receipt.batch.BatchScanScreen
import com.jwp.app.feature.reports.flow.SalaryFlowScreen
import com.jwp.app.feature.reports.month.MonthReportScreen
import com.jwp.app.feature.reports.wrapped.WrappedScreen
import com.jwp.app.feature.salary.SalaryScreen
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.feature.settings.screen.SettingsScreen
import com.jwp.app.feature.shell.navigation.Route
import com.jwp.app.feature.shell.navigation.WalletMode
import com.jwp.app.feature.shell.navigation.SheetRequest
import com.jwp.app.feature.shell.navigation.ShellActions
import com.jwp.app.feature.shell.navigation.toEditRequest
import com.jwp.app.feature.tags.list.TagsScreen
import com.jwp.app.feature.tet.TetScreen
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.overlay.OverlayScaffold

/** Màn phủ (ngăn xếp [Route]) và màn Cài đặt. */
@Composable
internal fun RouteContent(route: Route, actions: ShellActions, preferencesViewModel: PreferencesViewModel, onBack: () -> Unit) {
    when (route) {
        is Route.AccountDetail -> AccountDetailScreen(
            accountId = route.accountId,
            onBack = onBack,
            onEdit = { actions.openSheet(SheetRequest.AccountForm(route.accountId)) },
            onAdjust = { actions.openSheet(SheetRequest.AdjustBalance(route.accountId)) },
            onTransfer = {
                actions.openSheet(SheetRequest.Entry(EntryRequest.New(EntryKind.TRANSFER, route.accountId)))
            },
            onReconcile = { actions.openSheet(SheetRequest.Reconcile(route.accountId)) },
            onOpenItem = { actions.openSheet(SheetRequest.Entry(it.toEditRequest())) },
        )
        Route.LoanCalculator -> LoanScreen(onBack = onBack)
        Route.Backup -> BackupScreen(onBack = onBack)
        Route.Salary -> SalaryScreen(onBack = onBack)
        Route.Tet -> TetScreen(onBack = onBack)
        Route.MonthReport -> MonthReportScreen(onBack = onBack)
        Route.SalaryFlow -> SalaryFlowScreen(onBack = onBack)
        Route.Wrapped -> WrappedScreen(onBack = onBack)
        Route.FuelStats -> FuelStatsScreen(onBack = onBack)
        Route.Ask -> AskScreen(onBack = onBack)
        Route.Categorize -> CategorizeScreen(onBack = onBack)
        Route.Checkup -> CheckupScreen(onBack = onBack)
        is Route.BatchScan -> BatchScanScreen(batchId = route.batchId, uris = route.uris, onBack = onBack)
        Route.PurchasedItems -> PurchasedItemsScreen(
            onBack = onBack,
            onOpenItem = { actions.openSheet(SheetRequest.ItemHistory(it.nameKey, it.name)) },
        )
        Route.DataCheck -> DataCheckScreen(
            onBack = onBack,
            onOpenTransaction = { actions.openSheet(SheetRequest.Entry(EntryRequest.EditTransaction(it))) },
        )
        Route.Settings -> SettingsRoute(actions, preferencesViewModel, onBack)
        Route.Budgets -> BudgetsScreen(
            onBack = onBack,
            onOpenBudget = { actions.openSheet(SheetRequest.BudgetForm(it)) },
            onAddBudget = { actions.openSheet(SheetRequest.BudgetForm(null)) },
        )
        Route.Tags -> TagsScreen(
            onBack = onBack,
            onOpenTag = { actions.openSheet(SheetRequest.TagForm(it)) },
            onAddTag = { actions.openSheet(SheetRequest.TagForm(null)) },
        )
        Route.Categories -> CategoriesScreen(
            onBack = onBack,
            onOpenCategory = { id, kind -> actions.openSheet(SheetRequest.CategoryForm(id, kind)) },
            onAddCategory = { kind -> actions.openSheet(SheetRequest.CategoryForm(null, kind)) },
        )
    }
}

/** Cài đặt: mở từ nút ⚙ ở thanh trên, không chiếm một tab. */
@Composable
internal fun SettingsRoute(actions: ShellActions, preferencesViewModel: PreferencesViewModel, onBack: () -> Unit) {
    OverlayScaffold(title = stringResource(R.string.tab_settings), onBack = onBack) {
        SettingsScreen(
            viewModel = preferencesViewModel,
            bottomInset = OVERLAY_BOTTOM_INSET,
            onOpenCategories = { actions.openRoute(Route.Categories) },
            onOpenTags = { actions.openRoute(Route.Tags) },
            onOpenLoan = { actions.openRoute(Route.LoanCalculator) },
            onOpenDataCheck = { actions.openRoute(Route.DataCheck) },
            onOpenCheckup = { actions.openRoute(Route.Checkup) },
            onOpenCategorize = { actions.openRoute(Route.Categorize) },
            onOpenBackup = { actions.openRoute(Route.Backup) },
            onOpenSalary = { actions.openRoute(Route.Salary) },
            onOpenTet = { actions.openRoute(Route.Tet) },
            onOpenFuelStats = { actions.openRoute(Route.FuelStats) },
            onOpenAsk = { actions.openRoute(Route.Ask) },
            onOpenDebts = { actions.showWalletTab(WalletMode.DEBTS) },
            onOpenGoals = { actions.showWalletTab(WalletMode.GOALS) },
        )
    }
}
