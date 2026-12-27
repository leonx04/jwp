package com.jwp.app.feature.shell

import android.app.Activity
import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.LocalAppContainer
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.launch.LaunchRequest
import com.jwp.app.core.notice.Notice
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.notice.NoticeBanner
import com.jwp.app.feature.plan.overview.UpcomingMode
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.feature.receipt.recent.ui.ScreenshotSuggestionCard
import com.jwp.app.feature.receipt.recent.ui.rememberScreenshotSuggestion
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.feature.shell.addmenu.AddMenu
import com.jwp.app.feature.shell.navigation.AppTab
import com.jwp.app.feature.shell.navigation.WalletMode
import com.jwp.app.feature.shell.navigation.Route
import com.jwp.app.feature.shell.navigation.SheetRequest
import com.jwp.app.feature.shell.navigation.ShellActions
import com.jwp.app.feature.today.frequent.FrequentViewModel
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.glass.aurora.Aurora
import com.jwp.app.ui.glass.button.GlassButton
import com.jwp.app.ui.glass.surface.GlassHost
import com.jwp.app.ui.glass.tabbar.GlassTabBar
import com.jwp.app.ui.glass.topbar.GlassTopBar
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/** Thời gian chuyển tab (ms). Ngắn để đổi qua lại nhanh không bị chờ. */
private const val TAB_FADE_MS = 140

/** Thẻ gợi ý ảnh vừa chụp nằm ngay trên nút +. */
private val SUGGESTION_BOTTOM = 166.dp

/** Dải thông báo nằm dưới thanh tiêu đề kính. */
private val NOTICE_TOP_OFFSET = 76.dp

/**
 * Khung app: nền loang + nội dung từng tab nằm trong lớp được kính làm mờ; thanh tiêu đề,
 * thanh tab và nút + nổi phía trên bằng kính. ViewModel của mỗi tab sống ở cấp Activity
 * nên đổi tab không dựng lại hay tải lại dữ liệu. Màn phủ (chi tiết ví, danh mục) và bảng trượt
 * (form nhập) nằm trên cùng.
 */
@Composable
fun AppShell(preferencesViewModel: PreferencesViewModel) {
    val colors = JwpTheme.colors
    val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    var sheet by remember { mutableStateOf<SheetRequest?>(null) }
    var routes by remember { mutableStateOf(emptyList<Route>()) }
    val modePrefs = LocalContext.current.getSharedPreferences("ui_state", Context.MODE_PRIVATE)
    var upcomingMode by rememberSaveable {
        mutableStateOf(runCatching { UpcomingMode.valueOf(modePrefs.getString("upcoming_mode", null).orEmpty()) }.getOrDefault(UpcomingMode.LIST))
    }

    var walletMode by rememberSaveable { mutableStateOf(WalletMode.WALLETS) }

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
            showWalletTab = { mode ->
                routes = emptyList()
                walletMode = mode
                tab = AppTab.ACCOUNTS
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
            LaunchRequest.AddIncome -> sheet = SheetRequest.Entry(EntryRequest.New(EntryKind.INCOME))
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
                    TabContent(current, actions, upcomingMode, walletMode, onWalletMode = { walletMode = it }) {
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
