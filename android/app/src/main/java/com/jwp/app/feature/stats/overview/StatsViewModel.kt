package com.jwp.app.feature.stats.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.monthRangeBack
import com.jwp.app.core.time.yearMonthOf
import com.jwp.app.feature.budgets.list.DEFAULT_CYCLE_START_DAY
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import uniffi.jwp_core.Flow

private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val monthsBack = MutableStateFlow(0)

    val state: StateFlow<StatsUiState> = combine(changes.version, monthsBack) { _, back -> back }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StatsUiState.Loading)

    fun previousMonth() = monthsBack.update { (it + 1).coerceAtMost(MAX_MONTHS_BACK) }

    fun nextMonth() = monthsBack.update { (it - 1).coerceAtLeast(0) }

    fun retry() = changes.notifyChanged()

    private suspend fun load(back: Int): StatsUiState = try {
        gateway.query { core ->
            val now = System.currentTimeMillis()
            val range = monthRangeBack(now, back)
            val previous = monthRangeBack(now, back + 1)
            val summary = core.flowSummary(range.fromMs, range.toMs)
            val (year, month) = yearMonthOf(range.fromMs)
            StatsUiState.Ready(
                year = year,
                month = month,
                monthsBack = back,
                income = summary.income,
                expense = summary.expense,
                previousExpense = core.flowSummary(previous.fromMs, previous.toMs).expense,
                categories = core.categoryBreakdown(range.fromMs, range.toMs, Flow.EXPENSE)
                    .map { CategoryShare(it.categoryId, it.amount, it.count) },
                series = core.monthlySeries(SERIES_MONTHS),
                topExpenses = core.topTransactions(range.fromMs, range.toMs, Flow.EXPENSE, TOP_EXPENSES),
                budgets = core.budgetProgress(DEFAULT_CYCLE_START_DAY),
                lookups = core.loadLookups(),
                health = core.financialHealth(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        StatsUiState.Failure(e.errorMessageRes())
    }
}
