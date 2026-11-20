package com.jwp.app.feature.shell

import android.app.Activity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.appViewModel
import com.jwp.app.feature.accounts.AccountFormSheet
import com.jwp.app.feature.accounts.AccountsScreen
import com.jwp.app.feature.accounts.AccountsViewModel
import com.jwp.app.feature.settings.PreferencesViewModel
import com.jwp.app.feature.settings.SettingsScreen
import com.jwp.app.feature.today.TodayScreen
import com.jwp.app.feature.today.TodayViewModel
import com.jwp.app.feature.transactions.TransactionFormSheet
import com.jwp.app.feature.transactions.TransactionsScreen
import com.jwp.app.feature.transactions.TransactionsViewModel
import com.jwp.app.ui.components.JwpIcon
import com.jwp.app.ui.components.JwpIconView
import com.jwp.app.ui.glass.Aurora
import com.jwp.app.ui.glass.GlassButton
import com.jwp.app.ui.glass.GlassHost
import com.jwp.app.ui.glass.GlassTabBar
import com.jwp.app.ui.glass.GlassTopBar
import com.jwp.app.ui.theme.Dimens
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Flow

/** Thời gian chuyển tab (ms). Ngắn để đổi qua lại nhanh không bị chờ. */
private const val TAB_FADE_MS = 140

/**
 * Khung app: nền loang + nội dung từng tab nằm trong lớp được kính làm mờ; thanh tiêu đề,
 * thanh tab và nút + nổi phía trên bằng kính. ViewModel của mỗi tab sống ở cấp Activity
 * nên đổi tab không dựng lại hay tải lại dữ liệu.
 */
@Composable
fun AppShell(preferencesViewModel: PreferencesViewModel) {
    val colors = JwpTheme.colors
    val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    var sheet by remember { mutableStateOf<SheetRequest?>(null) }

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
                    TabContent(
                        tab = current,
                        preferencesViewModel = preferencesViewModel,
                        onSeeAllTransactions = { tab = AppTab.TRANSACTIONS },
                        onOpen = { sheet = it },
                    )
                }
            }

            GlassTopBar(
                title = stringResource(tab.titleRes),
                hideBalance = preferences.hideBalance,
                onToggleHideBalance = { preferencesViewModel.setHideBalance(!preferences.hideBalance) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = Dimens.TopBarMargin, start = Dimens.TopBarMargin, end = Dimens.TopBarMargin),
            )

            if (tab == AppTab.TODAY || tab == AppTab.TRANSACTIONS) {
                AddButton(
                    onClick = { sheet = SheetRequest.AddTransaction(Flow.EXPENSE) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .graphicsLayer { alpha = chromeAlpha }
                        .navigationBarsPadding()
                        .padding(end = 22.dp, bottom = 98.dp),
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

            when (val current = sheet) {
                is SheetRequest.AddTransaction ->
                    TransactionFormSheet(initialKind = current.kind, onClose = { sheet = null })
                SheetRequest.AddAccount -> AccountFormSheet(onClose = { sheet = null })
                null -> Unit
            }
        }
    }
}

@Composable
private fun TabContent(
    tab: AppTab,
    preferencesViewModel: PreferencesViewModel,
    onSeeAllTransactions: () -> Unit,
    onOpen: (SheetRequest) -> Unit,
) {
    when (tab) {
        AppTab.TODAY -> TodayScreen(
            viewModel = appViewModel { TodayViewModel(it.gateway, it.changes) },
            onSeeAll = onSeeAllTransactions,
            onAddTransaction = { onOpen(SheetRequest.AddTransaction(it)) },
            onAddAccount = { onOpen(SheetRequest.AddAccount) },
        )
        AppTab.TRANSACTIONS -> TransactionsScreen(
            viewModel = appViewModel { TransactionsViewModel(it.gateway, it.changes) },
        )
        AppTab.ACCOUNTS -> AccountsScreen(
            viewModel = appViewModel { AccountsViewModel(it.gateway, it.changes) },
            onAddAccount = { onOpen(SheetRequest.AddAccount) },
        )
        AppTab.SETTINGS -> SettingsScreen(viewModel = preferencesViewModel)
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
