package com.jwp.app.feature.fuel.stats

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.reports.wrapped.WrappedPeriod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import uniffi.jwp_core.FuelStats

private const val STOP_TIMEOUT_MS = 5_000L

sealed interface FuelStatsUiState {
    data object Loading : FuelStatsUiState

    @Immutable
    data class Ready(val stats: FuelStats) : FuelStatsUiState

    data class Failure(@StringRes val messageRes: Int) : FuelStatsUiState
}

/** Thống kê đổ xăng theo kỳ: số lần, giá trung bình, quãng đường, tiền và lít mỗi 100 km. */
@OptIn(ExperimentalCoroutinesApi::class)
class FuelStatsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val _period = MutableStateFlow(WrappedPeriod.THIS_YEAR)
    val period: StateFlow<WrappedPeriod> = _period.asStateFlow()

    val state: StateFlow<FuelStatsUiState> = combine(changes.version, _period) { _, period -> period }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), FuelStatsUiState.Loading)

    fun select(period: WrappedPeriod) {
        _period.value = period
    }

    fun retry() = changes.notifyChanged()

    private suspend fun load(period: WrappedPeriod): FuelStatsUiState = try {
        gateway.query { core ->
            val range = period.range(System.currentTimeMillis())
            FuelStatsUiState.Ready(core.fuelStats(range.fromMs, range.toMs))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FuelStatsUiState.Failure(e.errorMessageRes())
    }
}
