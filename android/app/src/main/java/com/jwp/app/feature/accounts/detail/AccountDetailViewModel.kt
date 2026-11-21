package com.jwp.app.feature.accounts.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.timeline.groupByDay
import com.jwp.app.core.timeline.mergeTimeline
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import uniffi.jwp_core.AccountKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import uniffi.jwp_core.TransactionFilter
import uniffi.jwp_core.TransferFilter

private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDetailViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
    private val accountId: Long,
) : ViewModel() {

    val state: StateFlow<AccountDetailUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AccountDetailUiState.Loading)

    fun retry() = changes.notifyChanged()

    private suspend fun load(): AccountDetailUiState = try {
        gateway.query { core ->
            val limit = ACCOUNT_HISTORY_LIMIT.toUInt()
            val account = core.getAccount(accountId)
            val transactions = core.listTransactions(TransactionFilter(accountId = accountId, limit = limit))
            val transfers = core.listTransfers(TransferFilter(accountId = accountId, limit = limit))
            AccountDetailUiState.Ready(
                account = account,
                availableCredit = account.creditLimit?.let { it + account.balance },
                credit = if (account.kind == AccountKind.CREDIT) {
                    core.creditStatuses().firstOrNull { it.accountId == accountId }
                } else {
                    null
                },
                groups = groupByDay(mergeTimeline(transactions, transfers).take(ACCOUNT_HISTORY_LIMIT)),
                lookups = core.loadLookups(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AccountDetailUiState.Failure(e.errorMessageRes())
    }
}
