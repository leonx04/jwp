package com.jwp.app.feature.reports.wrapped

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import uniffi.jwp_core.Wrapped

private const val STOP_TIMEOUT_MS = 5_000L

sealed interface WrappedUiState {
    data object Loading : WrappedUiState

    @Immutable
    data class Ready(val wrapped: Wrapped, val lookups: Lookups) : WrappedUiState

    data class Failure(@StringRes val messageRes: Int) : WrappedUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class WrappedViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val _period = MutableStateFlow(WrappedPeriod.THIS_MONTH)
    val period: StateFlow<WrappedPeriod> = _period.asStateFlow()

    val state: StateFlow<WrappedUiState> = combine(changes.version, _period) { _, period -> period }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), WrappedUiState.Loading)

    fun select(period: WrappedPeriod) {
        _period.value = period
    }

    fun retry() = changes.notifyChanged()

    private suspend fun load(period: WrappedPeriod): WrappedUiState = try {
        gateway.query { core ->
            val range = period.range(System.currentTimeMillis())
            WrappedUiState.Ready(core.periodWrapped(range.fromMs, range.toMs), core.loadLookups())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        WrappedUiState.Failure(e.errorMessageRes())
    }
}
