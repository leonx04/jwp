package com.jwp.app.feature.goals.list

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
class GoalsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<GoalsUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GoalsUiState.Loading)

    fun retry() = changes.notifyChanged()

    /** Các mục tiêu đã đạt ở lần tải trước; `null` = chưa tải lần nào (lần đầu mở màn thì không ăn mừng). */
    private var knownDone: Set<Long>? = null

    private suspend fun load(): GoalsUiState = try {
        gateway.query { core ->
            val goals = core.listGoals()
            val done = goals.filter { it.progress.done }.map { it.goal.id }.toSet()
            val fresh = knownDone?.let { done - it }.orEmpty()
            knownDone = done
            GoalsUiState.Ready(goals, justCompleted = goals.firstOrNull { it.goal.id in fresh }?.goal?.name)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        GoalsUiState.Failure(e.errorMessageRes())
    }
}
