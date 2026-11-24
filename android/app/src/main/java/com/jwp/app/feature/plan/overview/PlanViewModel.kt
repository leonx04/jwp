package com.jwp.app.feature.plan.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import uniffi.jwp_core.ItemState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MS = 5_000L

/** Lùi bao nhiêu ngày để thấy các kỳ quá hạn (khớp thời hạn tự ghi của lõi). */
private const val OVERDUE_LOOKBACK_DAYS = 62L

@OptIn(ExperimentalCoroutinesApi::class)
class PlanViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    val state: StateFlow<PlanUiState> = changes.version
        .mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlanUiState.Loading)

    fun retry() = changes.notifyChanged()

    private suspend fun load(): PlanUiState = try {
        gateway.query { core ->
            val today = todayVn()
            val todayIso = today.toIso()
            val pending = core.scheduledItems(
                today.minusDays(OVERDUE_LOOKBACK_DAYS).toIso(),
                today.plusDays(PLAN_HORIZON_DAYS.toLong()).toIso(),
                includeDone = false,
            )
            PlanUiState.Ready(
                overdue = pending.filter { it.date < todayIso },
                upcoming = pending.filter { it.date >= todayIso },
                recent = core.scheduledItems(
                    today.minusDays(RECENT_LOOKBACK_DAYS).toIso(),
                    todayIso,
                    includeDone = true,
                ).filter { it.state != ItemState.PENDING }.sortedByDescending { it.date }.take(RECENT_MAX),
                credits = core.creditStatuses().filter { it.remainingDue > 0 && it.dueDate != null }.sortedBy { it.dueDate },
                schedules = core.listSchedules(includeInactive = true),
                forecast = core.cashflowForecast(FORECAST_DAYS),
                suggestions = core.detectRecurring(),
                lookups = core.loadLookups(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PlanUiState.Failure(e.errorMessageRes())
    }
}
