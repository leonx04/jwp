package com.jwp.app.feature.debts.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uniffi.jwp_core.DebtStatusFilter
import uniffi.jwp_core.DebtSuggestion

private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class DebtsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val _filter = MutableStateFlow(DebtStatusFilter.OPEN)
    val filter: StateFlow<DebtStatusFilter> = _filter.asStateFlow()

    val state: StateFlow<DebtsUiState> = combine(changes.version, _filter) { _, filter -> filter }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DebtsUiState.Loading)

    fun setFilter(value: DebtStatusFilter) {
        _filter.value = value
    }

    fun retry() = changes.notifyChanged()

    /** Thêm giao dịch được gợi ý vào sổ nợ. */
    fun adopt(suggestion: DebtSuggestion) {
        viewModelScope.launch {
            runCatching { gateway.mutate { it.adoptDebtSuggestion(suggestion.transactionId, suggestion.personName) } }
        }
    }

    /** Không gợi ý lại giao dịch này. */
    fun dismiss(suggestion: DebtSuggestion) {
        viewModelScope.launch {
            runCatching { gateway.mutate { it.dismissDebtSuggestion(suggestion.transactionId) } }
        }
    }

    private suspend fun load(filter: DebtStatusFilter): DebtsUiState = try {
        gateway.query { core ->
            DebtsUiState.Ready(summary = core.debtSummary(), debts = core.listDebts(filter), suggestions = core.suggestDebts())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DebtsUiState.Failure(e.errorMessageRes())
    }
}
