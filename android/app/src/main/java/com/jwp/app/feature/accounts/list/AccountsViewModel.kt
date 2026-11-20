package com.jwp.app.feature.accounts.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    /** Dời ví `id` lên (`delta = -1`) hoặc xuống (`delta = +1`) một bậc rồi lưu thứ tự mới. */
    fun move(id: Long, delta: Int) {
        val ready = state.value as? AccountsUiState.Ready ?: return
        val ids = ready.accounts.filter { !it.archived }.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch {
            runCatching { gateway.mutate { it.reorderAccounts(ids) } }
        }
    }

    private suspend fun load(): AccountsUiState = try {
        gateway.query { core ->
            AccountsUiState.Ready(
                // Lấy cả ví đã lưu trữ; giao diện tách riêng để có thể mở lại
                accounts = core.listAccounts(includeArchived = true),
                total = core.totalBalance(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AccountsUiState.Failure(e.errorMessageRes())
    }
}
