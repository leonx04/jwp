package com.jwp.app.feature.reports.flow

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.monthRangeBack
import com.jwp.app.core.time.yearMonthOf
import com.jwp.app.feature.lookup.data.Lookups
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
import uniffi.jwp_core.Sankey

private const val STOP_TIMEOUT_MS = 5_000L
private const val MAX_MONTHS_BACK = 60

sealed interface SalaryFlowUiState {
    data object Loading : SalaryFlowUiState

    @Immutable
    data class Ready(
        val year: Int,
        val month: Int,
        val sankey: Sankey,
        val lookups: Lookups,
        val canGoNext: Boolean,
    ) : SalaryFlowUiState

    data class Failure(@StringRes val messageRes: Int) : SalaryFlowUiState
}

/** Dòng chảy đồng lương của một tháng: tiền vào từ đâu, đi đâu, còn lại bao nhiêu. */
@OptIn(ExperimentalCoroutinesApi::class)
class SalaryFlowViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val monthsBack = MutableStateFlow(0)

    val state: StateFlow<SalaryFlowUiState> = combine(changes.version, monthsBack) { _, back -> back }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SalaryFlowUiState.Loading)

    fun previousMonth() = monthsBack.update { (it + 1).coerceAtMost(MAX_MONTHS_BACK) }

    fun nextMonth() = monthsBack.update { (it - 1).coerceAtLeast(0) }

    fun retry() = changes.notifyChanged()

    private suspend fun load(back: Int): SalaryFlowUiState = try {
        gateway.query { core ->
            val range = monthRangeBack(System.currentTimeMillis(), back)
            val (year, month) = yearMonthOf(range.fromMs)
            SalaryFlowUiState.Ready(
                year = year,
                month = month,
                sankey = core.salaryFlow(range.fromMs, range.toMs),
                lookups = core.loadLookups(),
                canGoNext = back > 0,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Tháng không có giao dịch nào cũng cho biểu đồ rỗng (không phải lỗi); chỉ lỗi thật mới hiện
        SalaryFlowUiState.Failure(e.errorMessageRes())
    }
}
