package com.jwp.app.feature.budgets.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<BudgetsUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BudgetsUiState.Loading)

    fun retry() = changes.notifyChanged()

    private suspend fun load(): BudgetsUiState = try {
        gateway.query { core -> BudgetsUiState.Ready(core.budgetProgress(DEFAULT_CYCLE_START_DAY)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        BudgetsUiState.Failure(e.errorMessageRes())
    }
}
