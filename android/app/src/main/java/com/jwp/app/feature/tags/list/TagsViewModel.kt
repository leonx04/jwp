package com.jwp.app.feature.tags.list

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
class TagsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<TagsUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TagsUiState.Loading)

    fun retry() = changes.notifyChanged()

    private suspend fun load(): TagsUiState = try {
        gateway.query { core -> TagsUiState.Ready(core.listTags()) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        TagsUiState.Failure(e.errorMessageRes())
    }
}
