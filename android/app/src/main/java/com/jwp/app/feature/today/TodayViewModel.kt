package com.jwp.app.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.categorize.list.suggestedCount
import com.jwp.app.core.time.monthRange
import com.jwp.app.core.timeline.groupByDay
import com.jwp.app.core.timeline.mergeTimeline
import com.jwp.app.feature.lookup.data.loadLookups
import com.jwp.app.feature.backup.auto.AutoBackupKeys
import com.jwp.app.feature.today.nudge.NUDGE_MIN_TRANSACTIONS
import com.jwp.app.feature.today.nudge.NUDGE_SNOOZE_MS
import com.jwp.app.feature.today.nudge.NUDGE_UNTIL_KEY
import com.jwp.app.feature.today.nudge.shouldNudgeBackup
import com.jwp.app.feature.today.upcoming.loadUpcomingExpenses
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uniffi.jwp_core.TransactionFilter
import uniffi.jwp_core.TransferFilter

private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Tải số liệu màn Hôm nay mỗi khi dữ liệu đổi. `mapLatest` huỷ lần tải cũ nếu có lần mới,
 * và giữ kết quả cũ trên màn hình trong lúc tải nên không bị nháy.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<TodayUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TodayUiState.Loading)

    fun retry() = changes.notifyChanged()

    /** "Để sau" của lời nhắc đối chiếu số dư. */
    fun snoozeCheckup() {
        viewModelScope.launch { runCatching { gateway.mutate { it.snoozeCheckup() } } }
    }

    /** "Để sau": ẩn lời nhắc bật tự sao lưu trong [NUDGE_SNOOZE_MS]. */
    fun snoozeBackupNudge() {
        viewModelScope.launch {
            runCatching {
                gateway.mutate { it.setSetting(NUDGE_UNTIL_KEY, (System.currentTimeMillis() + NUDGE_SNOOZE_MS).toString()) }
            }
        }
    }

    private suspend fun load(): TodayUiState = try {
        gateway.query { core ->
            val month = monthRange(System.currentTimeMillis())
            val summary = core.flowSummary(month.fromMs, month.toMs)
            val limit = RECENT_COUNT.toUInt()
            val transactions = core.listTransactions(TransactionFilter(limit = limit))
            val transfers = core.listTransfers(TransferFilter(limit = limit))
            val safe = core.safeToSpend()
            TodayUiState.Ready(
                totalBalance = core.totalBalance(),
                monthIncome = summary.income,
                monthExpense = summary.expense,
                hasAccounts = core.listAccounts(includeArchived = false).isNotEmpty(),
                recent = groupByDay(mergeTimeline(transactions, transfers).take(RECENT_COUNT)),
                lookups = core.loadLookups(),
                safeToSpend = safe,
                recentSpend = core.recentDailyExpense(RECENT_SPEND_DAYS.toUInt()),
                upcoming = core.loadUpcomingExpenses(safe),
                categorizable = suggestedCount(core.uncategorizedGroups()),
                payCycle = core.payCycleOverview(0).takeIf { it.incomeBase > 0 },
                checkupDue = core.checkupStatus().due,
                showBackupNudge = shouldNudgeBackup(
                    autoBackupFolder = core.getSetting(AutoBackupKeys.FOLDER),
                    transactionCount = core.listTransactions(TransactionFilter(limit = (NUDGE_MIN_TRANSACTIONS).toUInt())).size,
                    snoozedUntilMs = core.getSetting(NUDGE_UNTIL_KEY)?.toLongOrNull(),
                    nowMs = System.currentTimeMillis(),
                ),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        TodayUiState.Failure(e.errorMessageRes())
    }
}
