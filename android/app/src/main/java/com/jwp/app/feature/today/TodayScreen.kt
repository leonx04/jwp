package com.jwp.app.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.timeline.timelineSection
import com.jwp.app.R
import com.jwp.app.feature.checkup.nudge.CheckupNudgeCard
import com.jwp.app.feature.paycycle.today.PayCycleCard
import com.jwp.app.feature.categorize.nudge.CATEGORIZE_NUDGE_MIN
import com.jwp.app.feature.categorize.nudge.CategorizeNudgeCard
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.feature.today.nudge.BackupNudgeCard
import com.jwp.app.feature.today.safe.SafeToSpendCard
import com.jwp.app.feature.today.upcoming.UpcomingExpensesCard
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onSeeAll: () -> Unit,
    onAddEntry: (EntryKind) -> Unit,
    onAddAccount: () -> Unit,
    onOpenItem: (TimelineItem) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenBackup: () -> Unit,
    onScanReceipt: () -> Unit,
    onOpenCategorize: () -> Unit,
    frequent: @Composable () -> Unit,
    onOpenPayCycle: () -> Unit,
    onOpenCheckup: () -> Unit,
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
            is TodayUiState.Ready -> ready(current, viewModel, onSeeAll, onAddEntry, onAddAccount, onOpenItem, onOpenPlan, onOpenBackup, onScanReceipt, onOpenCategorize, frequent, onOpenPayCycle, onOpenCheckup)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.ready(
    state: TodayUiState.Ready,
    viewModel: TodayViewModel,
    onSeeAll: () -> Unit,
    onAddEntry: (EntryKind) -> Unit,
    onAddAccount: () -> Unit,
    onOpenItem: (TimelineItem) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenBackup: () -> Unit,
    onScanReceipt: () -> Unit,
    onOpenCategorize: () -> Unit,
    frequent: @Composable () -> Unit,
    onOpenPayCycle: () -> Unit,
    onOpenCheckup: () -> Unit,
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

    if (state.showBackupNudge) {
        item(key = "nudge", contentType = "nudge") { BackupNudgeCard(onEnable = onOpenBackup, onLater = viewModel::snoozeBackupNudge) }
    }
    // Mỗi lúc chỉ hiện một lời nhắc ở đầu trang cho đỡ rối: sao lưu quan trọng hơn đối chiếu
    if (state.checkupDue && !state.showBackupNudge) {
        item(key = "checkup", contentType = "checkup") { CheckupNudgeCard(onOpen = onOpenCheckup, onLater = viewModel::snoozeCheckup) }
    }
    item(key = "hero", contentType = "hero") { BalanceCard(state.totalBalance) }
    item(key = "safe", contentType = "safe") { SafeToSpendCard(state.safeToSpend, onOpenPlan) }
    // Thao tác hằng ngày nên đặt ngay dưới số được chi
    item(key = "frequent", contentType = "frequent") { frequent() }
    state.payCycle?.let { cycle ->
        item(key = "pay-cycle", contentType = "pay-cycle") { PayCycleCard(cycle, onOpenPayCycle) }
    }
    item(key = "upcoming", contentType = "upcoming") { UpcomingExpensesCard(state.upcoming, onOpenPlan) }
    if (state.categorizable >= CATEGORIZE_NUDGE_MIN) {
        item(key = "categorize", contentType = "categorize") { CategorizeNudgeCard(state.categorizable, onOpenCategorize) }
    }
    item(key = "stats", contentType = "stats") { MonthStats(state.monthIncome, state.monthExpense) }
    item(key = "quick", contentType = "quick") {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Gap)) {
            JwpButton(
                text = stringResourceCompat(R.string.today_add_expense),
                onClick = { onAddEntry(EntryKind.EXPENSE) },
                kind = ButtonKind.TONAL,
                modifier = Modifier.weight(1f),
            )
            JwpButton(
                text = stringResourceCompat(R.string.today_add_income),
                onClick = { onAddEntry(EntryKind.INCOME) },
                kind = ButtonKind.TONAL,
                modifier = Modifier.weight(1f),
            )
        }
    }
    item(key = "scan", contentType = "scan") {
        JwpButton(
            text = stringResourceCompat(R.string.receipt_title),
            onClick = onScanReceipt,
            kind = ButtonKind.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )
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
        timelineSection(groups = state.recent, lookups = state.lookups, onClick = onOpenItem)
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
