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
