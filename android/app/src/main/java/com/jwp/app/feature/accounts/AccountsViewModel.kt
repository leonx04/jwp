package com.jwp.app.feature.accounts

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
class AccountsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<AccountsUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AccountsUiState.Loading)

    fun retry() = changes.notifyChanged()

    private suspend fun load(): AccountsUiState = try {
        gateway.query { core ->
            AccountsUiState.Ready(
                accounts = core.listAccounts(includeArchived = false),
                total = core.totalBalance(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AccountsUiState.Failure(e.errorMessageRes())
    }
}
