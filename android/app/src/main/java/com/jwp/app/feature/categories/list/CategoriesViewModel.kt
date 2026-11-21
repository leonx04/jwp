package com.jwp.app.feature.categories.list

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
import uniffi.jwp_core.Flow

private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<CategoriesUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CategoriesUiState.Loading)

    fun retry() = changes.notifyChanged()

    /** Dời danh mục `id` lên (`delta = -1`) hoặc xuống (`+1`) một bậc trong cùng chiều thu/chi. */
    fun move(id: Long, kind: Flow, delta: Int) {
        val ready = state.value as? CategoriesUiState.Ready ?: return
        val list = if (kind == Flow.EXPENSE) ready.expense else ready.income
        val ids = list.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch {
            runCatching { gateway.mutate { it.reorderCategories(kind, ids) } }
        }
    }

    private suspend fun load(): CategoriesUiState = try {
        gateway.query { core ->
            // Lấy cả danh mục đã ẩn để có thể hiện lại
            val all = core.listCategories(includeArchived = true)
            CategoriesUiState.Ready(
                expense = all.filter { it.kind == Flow.EXPENSE },
                income = all.filter { it.kind == Flow.INCOME },
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CategoriesUiState.Failure(e.errorMessageRes())
    }
}
