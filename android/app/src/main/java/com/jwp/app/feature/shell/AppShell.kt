package com.jwp.app.feature.shell

import android.app.Activity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.accounts.adjust.AdjustBalanceSheet
import com.jwp.app.feature.accounts.detail.AccountDetailScreen
import com.jwp.app.feature.accounts.form.AccountFormSheet
import com.jwp.app.feature.accounts.list.WalletTab
import com.jwp.app.feature.categories.form.CategoryFormSheet
import com.jwp.app.feature.categories.list.CategoriesScreen
import com.jwp.app.feature.entry.form.EntrySheet
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.feature.settings.screen.SettingsScreen
import com.jwp.app.feature.shell.navigation.AppTab
import com.jwp.app.core.viewmodel.ProvideDisposableViewModelStore
import com.jwp.app.feature.budgets.form.BudgetFormSheet
import com.jwp.app.feature.budgets.list.BudgetsScreen
import com.jwp.app.feature.backup.screen.BackupScreen
import com.jwp.app.feature.categorize.list.CategorizeScreen
import com.jwp.app.feature.checkup.list.CheckupScreen
import com.jwp.app.feature.datacheck.DataCheckScreen
import com.jwp.app.feature.items.history.ItemHistorySheet
import com.jwp.app.feature.items.list.PurchasedItemsScreen
import com.jwp.app.feature.paycycle.envelopes.EnvelopeFormSheet
import com.jwp.app.feature.paycycle.overview.PayCycleActions
import com.jwp.app.feature.plan.overview.UpcomingActions
import com.jwp.app.feature.plan.overview.UpcomingMode
import com.jwp.app.feature.plan.overview.UpcomingTab
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.feature.goals.form.GoalFormSheet
import com.jwp.app.feature.salary.SalaryScreen
import com.jwp.app.feature.tet.TetScreen
import com.jwp.app.feature.debts.detail.DebtDetailSheet
import com.jwp.app.feature.debts.form.DebtFormSheet
import com.jwp.app.feature.loans.calculator.LoanScreen
import com.jwp.app.feature.credit.statement.CreditStatementSheet
import com.jwp.app.feature.plan.item.ScheduledItemSheet
import com.jwp.app.feature.reconcile.ReconcileSheet
import com.jwp.app.feature.plan.schedule.ScheduleFormSheet
import com.jwp.app.feature.shell.navigation.Route
import com.jwp.app.feature.stats.overview.StatsScreen
import com.jwp.app.feature.stats.overview.StatsViewModel
import com.jwp.app.feature.shell.navigation.SheetRequest
import com.jwp.app.feature.tags.form.TagFormSheet
import com.jwp.app.feature.tags.list.TagsScreen
import com.jwp.app.feature.shell.navigation.ShellActions
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.today.TodayScreen
import uniffi.jwp_core.FrequentEntry
import com.jwp.app.feature.today.frequent.FrequentCard
import com.jwp.app.feature.today.frequent.FrequentViewModel
import com.jwp.app.feature.today.TodayViewModel
import com.jwp.app.core.di.LocalAppContainer
import com.jwp.app.core.notice.Notice
import com.jwp.app.feature.ask.AskScreen
import com.jwp.app.feature.fuel.stats.FuelStatsScreen
import com.jwp.app.feature.notice.NoticeBanner
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.feature.receipt.recent.ui.ScreenshotSuggestionCard
import com.jwp.app.feature.receipt.recent.ui.rememberScreenshotSuggestion
import com.jwp.app.core.launch.LaunchRequest
import com.jwp.app.feature.receipt.batch.BatchScanScreen
import com.jwp.app.feature.receipt.scan.ReceiptScanSheet
import com.jwp.app.feature.shell.addmenu.AddMenu
import com.jwp.app.feature.reports.flow.SalaryFlowScreen
import com.jwp.app.feature.reports.month.MonthReportScreen
import com.jwp.app.feature.reports.wrapped.WrappedScreen
import com.jwp.app.feature.transactions.list.TransactionsScreen
import com.jwp.app.feature.transactions.list.TransactionsViewModel
import com.jwp.app.R
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.glass.aurora.Aurora
import com.jwp.app.ui.glass.button.GlassButton
import com.jwp.app.ui.glass.surface.GlassHost
import com.jwp.app.ui.glass.tabbar.GlassTabBar
import com.jwp.app.ui.glass.topbar.GlassTopBar
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.feature.shell.navigation.toEditRequest

/** Thời gian chuyển tab (ms). Ngắn để đổi qua lại nhanh không bị chờ. */
private const val TAB_FADE_MS = 140

/**
 * Khung app: nền loang + nội dung từng tab nằm trong lớp được kính làm mờ; thanh tiêu đề,
 * thanh tab và nút + nổi phía trên bằng kính. ViewModel của mỗi tab sống ở cấp Activity
 * nên đổi tab không dựng lại hay tải lại dữ liệu. Màn phủ (chi tiết ví, danh mục) và bảng trượt
 * (form nhập) nằm trên cùng.
 */
/** Thẻ gợi ý ảnh vừa chụp nằm ngay trên nút +. */
private val SUGGESTION_BOTTOM = 166.dp

/** Dải thông báo nằm dưới thanh tiêu đề kính. */
private val NOTICE_TOP_OFFSET = 76.dp

@Composable
fun AppShell(preferencesViewModel: PreferencesViewModel) {
    val colors = JwpTheme.colors
    val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    var sheet by remember { mutableStateOf<SheetRequest?>(null) }
    var routes by remember { mutableStateOf(emptyList<Route>()) }
    val modePrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("ui_state", android.content.Context.MODE_PRIVATE)
    var upcomingMode by rememberSaveable {
        mutableStateOf(runCatching { UpcomingMode.valueOf(modePrefs.getString("upcoming_mode", null).orEmpty()) }.getOrDefault(UpcomingMode.LIST))
    }

    val actions = remember {
        ShellActions(
            openSheet = { sheet = it },
            openRoute = { routes = routes + it },
            showTransactionsTab = { tab = AppTab.TRANSACTIONS },
            showPlanTab = { cycle ->
                routes = emptyList()
                upcomingMode = if (cycle) UpcomingMode.CYCLE else UpcomingMode.LIST
                tab = AppTab.PLAN
            },
        )
    }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var addMenuOpen by remember { mutableStateOf(false) }
    // Xét lại khi bảng trượt mở / đóng: ảnh vừa dùng trong bảng quét thì không gợi ý nữa
    val screenshot = rememberScreenshotSuggestion(refreshKey = sheet == null)
    val container = LocalAppContainer.current
    LaunchedEffect(container) { container.notices.events.collect { notice = it } }
    // Mở từ bên ngoài: nút widget, lối tắt ở biểu tượng app, ảnh được chia sẻ
    val launch by container.launchRequests.pending.collectAsStateWithLifecycle()
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(launch) {
        val request = launch ?: return@LaunchedEffect
        addMenuOpen = false
        when (request) {
            is LaunchRequest.Entry -> {
                val prefill = request.prefill
                sheet = SheetRequest.Entry(EntryRequest.New(prefill.kind, prefill.accountId, prefill))
            }
            is LaunchRequest.OpenDue -> {
                routes = emptyList()
                upcomingMode = UpcomingMode.LIST
                tab = AppTab.PLAN
                sheet = SheetRequest.ScheduledItemAction(request.scheduleId, request.dueDate)
            }
            is LaunchRequest.OpenCredit -> {
                routes = emptyList()
                upcomingMode = UpcomingMode.LIST
                tab = AppTab.PLAN
                sheet = SheetRequest.CreditStatement(request.accountId)
            }
            LaunchRequest.AddExpense -> sheet = SheetRequest.Entry(EntryRequest.New(EntryKind.EXPENSE))
            LaunchRequest.ScanLatest -> {
                val latest = RecentScreenshots.suggestion(appContext)
                latest?.let { RecentScreenshots.markHandled(appContext, it.id) }
                sheet = SheetRequest.ReceiptScan(imageUri = latest?.let { RecentScreenshots.uriOf(it.id).toString() })
            }
            is LaunchRequest.SharedImages -> if (request.uris.size == 1) {
                sheet = SheetRequest.ReceiptScan(imageUri = request.uris.first())
            } else {
                sheet = null
                routes = routes + Route.BatchScan(System.currentTimeMillis(), request.uris)
            }
        }
        container.launchRequests.consume()
    }
    val frequentViewModel = appViewModel(key = "frequent") { FrequentViewModel(it.gateway, it.changes, it.notices) }
    val frequentEntries by frequentViewModel.entries.collectAsStateWithLifecycle()
    val closeSheet = { sheet = null }
    val popRoute = { routes = routes.dropLast(1) }

    SystemBarIcons(lightIcons = !colors.isDark)

    // Mở bảng trượt thì thanh tab và nút + mờ dần đi, không lộ xuyên qua bảng
    val chromeAlpha by animateFloatAsState(
        targetValue = if (sheet == null) 1f else 0f,
        label = "chromeAlpha",
    )

    GlassHost(Modifier.fillMaxSize()) { backdropModifier ->
        Box(Modifier.fillMaxSize().background(colors.background)) {
            // Lớp nền: kính ở trên lấy ảnh từ đây
            Box(backdropModifier.fillMaxSize()) {
                Aurora()
                Crossfade(targetState = tab, animationSpec = tween(TAB_FADE_MS), label = "tabContent") { current ->
                    TabContent(current, actions, upcomingMode) {
                        upcomingMode = it
                        modePrefs.edit().putString("upcoming_mode", it.name).apply()
                    }
                }
            }

            GlassTopBar(
                title = stringResource(tab.titleRes),
                hideBalance = preferences.hideBalance,
                onToggleHideBalance = { preferencesViewModel.setHideBalance(!preferences.hideBalance) },
                onOpenSettings = { actions.openRoute(Route.Settings) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = Dimens.TopBarMargin, start = Dimens.TopBarMargin, end = Dimens.TopBarMargin),
            )

            if (tab == AppTab.TODAY || tab == AppTab.TRANSACTIONS) {
                AddButton(
                    onClick = { addMenuOpen = !addMenuOpen },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .graphicsLayer { alpha = chromeAlpha }
                        .navigationBarsPadding()
                        .padding(end = 22.dp, bottom = 98.dp),
                )
            }

            // Như ứng dụng nhắn tin: vừa chụp biên lai ở app ngân hàng rồi chuyển sang thì gợi ý quét luôn
            val suggested = screenshot.suggestion
            if (suggested != null && sheet == null && !addMenuOpen && (tab == AppTab.TODAY || tab == AppTab.TRANSACTIONS)) {
                ScreenshotSuggestionCard(
                    screenshot = suggested,
                    onUse = {
                        screenshot.consume()
                        sheet = SheetRequest.ReceiptScan(imageUri = RecentScreenshots.uriOf(suggested.id).toString())
                    },
                    onDismiss = screenshot.consume,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = SUGGESTION_BOTTOM),
                )
            }

            if (addMenuOpen && (tab == AppTab.TODAY || tab == AppTab.TRANSACTIONS)) {
                AddMenu(
                    frequent = frequentEntries,
                    onFrequent = { entry ->
                        addMenuOpen = false
                        sheet = SheetRequest.Entry(entry.toPrefillRequest())
                    },
                    onPasteReceipt = {
                        addMenuOpen = false
                        sheet = SheetRequest.ReceiptScan(pasteNow = true)
                    },
                    onAddManually = {
                        addMenuOpen = false
                        sheet = SheetRequest.Entry(EntryRequest.New(EntryKind.EXPENSE))
                    },
                    onDismiss = { addMenuOpen = false },
                )
            }

            GlassTabBar(
                tabs = AppTab.entries,
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = chromeAlpha }
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.TabBarMargin, vertical = Dimens.TabBarMargin),
            )

            // Màn phủ: chỉ vẽ màn trên cùng của ngăn xếp
            routes.lastOrNull()?.let { route -> RouteContent(route, actions, preferencesViewModel, onBack = popRoute) }

            NoticeBanner(
                notice = notice,
                onDismiss = { notice = null },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = NOTICE_TOP_OFFSET, start = Dimens.TopBarMargin, end = Dimens.TopBarMargin),
            )

            // Bảng trượt luôn nằm trên cùng
            SheetHost(
                sheet,
                onClose = closeSheet,
                onOpen = { sheet = it },
                onBatch = { uris ->
                    sheet = null
                    routes = routes + Route.BatchScan(System.currentTimeMillis(), uris)
                },
            )
        }
    }
}

/** Form chi mới điền sẵn theo một khoản hay dùng. */
private fun FrequentEntry.toPrefillRequest(): EntryRequest.New {
    val prefill = EntryPrefill(EntryKind.EXPENSE, amount, title, accountId = accountId)
    return EntryRequest.New(EntryKind.EXPENSE, accountId, prefill)
}

@Composable
private fun TabContent(tab: AppTab, actions: ShellActions, upcomingMode: UpcomingMode, onUpcomingMode: (UpcomingMode) -> Unit) {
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
        )
        AppTab.ACCOUNTS -> WalletTab(
            onAddAccount = { actions.openSheet(SheetRequest.AccountForm(null)) },
            onOpenAccount = { actions.openRoute(Route.AccountDetail(it)) },
            onOpenDebt = { actions.openSheet(SheetRequest.DebtDetail(it)) },
            onAddDebt = { actions.openSheet(SheetRequest.DebtForm) },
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

@Composable
private fun RouteContent(route: Route, actions: ShellActions, preferencesViewModel: PreferencesViewModel, onBack: () -> Unit) {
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

@Composable
private fun SheetHost(
    sheet: SheetRequest?,
    onClose: () -> Unit,
    onOpen: (SheetRequest) -> Unit,
    onBatch: (List<String>) -> Unit,
) {
    if (sheet == null) return
    // Mỗi lần mở có kho ViewModel riêng, đóng là xoá: form luôn bắt đầu mới, không dùng lại trạng thái "đã xong".
    key(sheet) { ProvideDisposableViewModelStore { SheetContent(sheet, onClose, onOpen, onBatch) } }
}

@Composable
private fun SheetContent(
    sheet: SheetRequest,
    onClose: () -> Unit,
    onOpen: (SheetRequest) -> Unit,
    onBatch: (List<String>) -> Unit,
) {
    when (sheet) {
        is SheetRequest.Entry -> EntrySheet(request = sheet.request, onClose = onClose)
        is SheetRequest.ReceiptScan -> ReceiptScanSheet(
            onBatch = onBatch,
            pasteNow = sheet.pasteNow,
            imageUri = sheet.imageUri,
            onClose = onClose,
            onResult = { prefill -> onOpen(SheetRequest.Entry(EntryRequest.New(prefill.kind, prefill.accountId, prefill))) },
        )
        is SheetRequest.AccountForm -> AccountFormSheet(accountId = sheet.accountId, onClose = onClose)
        is SheetRequest.AdjustBalance -> AdjustBalanceSheet(accountId = sheet.accountId, onClose = onClose)
        is SheetRequest.CategoryForm -> CategoryFormSheet(
            categoryId = sheet.categoryId,
            kind = sheet.kind,
            onClose = onClose,
        )
        SheetRequest.DebtForm -> DebtFormSheet(onClose = onClose)
        is SheetRequest.GoalForm -> GoalFormSheet(goalId = sheet.goalId, onClose = onClose)
        is SheetRequest.DebtDetail -> DebtDetailSheet(debtId = sheet.debtId, onClose = onClose)
        is SheetRequest.Reconcile -> ReconcileSheet(accountId = sheet.accountId, onClose = onClose)
        is SheetRequest.ScheduleForm -> ScheduleFormSheet(
            scheduleId = sheet.scheduleId,
            prefill = sheet.prefill,
            onClose = onClose,
        )
        is SheetRequest.ScheduledItemAction -> ScheduledItemSheet(
            scheduleId = sheet.scheduleId,
            dueDate = sheet.dueDate,
            onClose = onClose,
        )
        is SheetRequest.CreditStatement -> CreditStatementSheet(
            accountId = sheet.accountId,
            onClose = onClose,
            onPay = { prefill -> onOpen(SheetRequest.Entry(EntryRequest.New(prefill.kind, null, prefill))) },
        )
        is SheetRequest.EnvelopeForm -> EnvelopeFormSheet(
            envelopeId = sheet.envelopeId,
            initialName = sheet.name,
            initialAmount = sheet.amount,
            initialCategoryId = sheet.categoryId,
            onClose = onClose,
        )
        is SheetRequest.ItemHistory -> ItemHistorySheet(
            nameKey = sheet.nameKey,
            name = sheet.name,
            onClose = onClose,
            onOpenTransaction = { onOpen(SheetRequest.Entry(EntryRequest.EditTransaction(it))) },
        )
        is SheetRequest.BudgetForm -> BudgetFormSheet(budgetId = sheet.budgetId, onClose = onClose)
        is SheetRequest.TagForm -> TagFormSheet(tagId = sheet.tagId, onClose = onClose)
    }
}

@Composable
private fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassButton(onClick = onClick, modifier = modifier.size(56.dp)) {
        JwpIconView(
            icon = JwpIcon.PLUS,
            tint = JwpTheme.colors.accent,
            size = 26.dp,
            contentDescription = stringResource(R.string.a11y_add_transaction),
        )
    }
}

/** Đổi màu biểu tượng thanh trạng thái/điều hướng theo chủ đề của app (không theo hệ thống). */
@Composable
private fun SystemBarIcons(lightIcons: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightIcons
                isAppearanceLightNavigationBars = lightIcons
            }
        }
    }
}

/** Cài đặt: mở từ nút ⚙ ở thanh trên, không chiếm một tab. */
@Composable
private fun SettingsRoute(actions: ShellActions, preferencesViewModel: PreferencesViewModel, onBack: () -> Unit) {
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
        )
    }
}
