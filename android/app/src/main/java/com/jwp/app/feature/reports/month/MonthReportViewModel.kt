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
import uniffi.jwp_core.MonthReport

private const val STOP_TIMEOUT_MS = 5_000L

/** Xem lùi tối đa bấy nhiêu tháng. */
private const val MAX_MONTHS_BACK = 60

sealed interface MonthReportUiState {
    data object Loading : MonthReportUiState

    @Immutable
    data class Ready(val report: MonthReport, val lookups: Lookups, val canGoNext: Boolean) : MonthReportUiState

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

    private suspend fun load(back: Int): MonthReportUiState = try {
        val month = YearMonth.now().minusMonths(back.toLong())
        gateway.query { core ->
            MonthReportUiState.Ready(
                report = core.monthReport(month.year, month.monthValue.toUInt()),
                lookups = core.loadLookups(),
                canGoNext = back > 0,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        MonthReportUiState.Failure(e.errorMessageRes())
    }
}
