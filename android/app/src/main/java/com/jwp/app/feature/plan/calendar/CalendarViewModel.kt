package com.jwp.app.feature.plan.calendar

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.ScheduledItem
import java.time.LocalDate
import java.time.YearMonth

private const val STOP_TIMEOUT_MS = 5_000L

/** Dữ liệu một tháng của lịch: các kỳ (kể cả đã xử lý) theo ngày hiệu lực, và hạn sao kê thẻ trả sau. */
@Immutable
data class CalendarData(
    val month: YearMonth,
    val byDate: Map<String, List<ScheduledItem>>,
    val credits: List<CreditStatus>,
    val lookups: Lookups,
)

/** Lịch tháng: mỗi ngày có khoản phải trả / nhận thì có chấm; chạm ngày để xem các khoản của ngày đó. */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {
    private val _month = MutableStateFlow(YearMonth.from(todayVn()))
    val month: StateFlow<YearMonth> = _month

    private val _selected = MutableStateFlow<LocalDate?>(todayVn())
    val selected: StateFlow<LocalDate?> = _selected

    val data: StateFlow<CalendarData?> = combine(_month, changes.version) { month, _ -> month }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun previous() = moveTo(_month.value.minusMonths(1))

    fun next() = moveTo(_month.value.plusMonths(1))

    /** Sang tháng khác thì chọn sẵn một ngày (hôm nay nếu đúng tháng hiện tại, không thì ngày 1) để phần dưới không trống. */
    private fun moveTo(month: YearMonth) {
        _month.value = month
        val today = todayVn()
        _selected.value = if (YearMonth.from(today) == month) today else month.atDay(1)
    }

    fun select(day: LocalDate) {
        _selected.value = day
    }

    private suspend fun load(month: YearMonth): CalendarData? = try {
        gateway.query { core ->
            val items = core.scheduledItems(month.atDay(1).toIso(), month.atEndOfMonth().toIso(), includeDone = true)
            CalendarData(
                month = month,
                byDate = items.groupBy { it.date },
                credits = core.creditStatuses().filter { it.remainingDue > 0 && it.dueDate != null },
                lookups = core.loadLookups(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
