package com.jwp.app.feature.reports.month

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.lookup.data.loadLookups
import com.jwp.app.feature.paycycle.format.cycleMonthOf
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.MonthReport

private const val STOP_TIMEOUT_MS = 5_000L

private const val KEY_REPORT_BY_CYCLE = "report_by_pay_cycle"
private const val FLAG_ON = "1"
private const val FLAG_OFF = "0"

/** Xem lùi tối đa bấy nhiêu tháng. */
private const val MAX_MONTHS_BACK = 60

sealed interface MonthReportUiState {
    data object Loading : MonthReportUiState

    @Immutable
    data class Ready(
        val report: MonthReport,
        val lookups: Lookups,
        val canGoNext: Boolean,
        /** Đang chia theo kỳ lương (thay vì tháng lịch) và ngày nhận lương đang dùng. */
        val byPayCycle: Boolean,
        val payDay: Int,
    ) : MonthReportUiState

    data class Failure(@StringRes val messageRes: Int) : MonthReportUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MonthReportViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val monthsBack = MutableStateFlow(0)

    val state: StateFlow<MonthReportUiState> = combine(changes.version, monthsBack) { _, back -> back }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MonthReportUiState.Loading)

    fun previousMonth() = monthsBack.update { (it + 1).coerceAtMost(MAX_MONTHS_BACK) }

    fun nextMonth() = monthsBack.update { (it - 1).coerceAtLeast(0) }

    fun retry() = changes.notifyChanged()

    /** Đổi cách chia và quay về kỳ hiện tại. */
    fun setByPayCycle(value: Boolean) {
        monthsBack.value = 0
        viewModelScope.launch {
            runCatching { gateway.mutate { it.setSetting(KEY_REPORT_BY_CYCLE, if (value) FLAG_ON else FLAG_OFF) } }
        }
    }

    private suspend fun load(back: Int): MonthReportUiState = try {
        gateway.query { core ->
            val byCycle = core.getSetting(KEY_REPORT_BY_CYCLE) == FLAG_ON
            val payDay = core.payCycleOverview(0).payDay.toInt()
            val current = if (byCycle) cycleMonthOf(LocalDate.now(), payDay) else YearMonth.now()
            val month = current.minusMonths(back.toLong())
            MonthReportUiState.Ready(
                report = core.monthReport(month.year, month.monthValue.toUInt(), if (byCycle) payDay.toUInt() else 1u),
                lookups = core.loadLookups(),
                canGoNext = back > 0,
                byPayCycle = byCycle,
                payDay = payDay,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        MonthReportUiState.Failure(e.errorMessageRes())
    }
}
