package com.jwp.app.feature.items.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.VN_ZONE
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import uniffi.jwp_core.ItemSort
import uniffi.jwp_core.PurchasedItem

private const val STOP_TIMEOUT_MS = 5_000L
private const val LIMIT = 100u

/** Khoảng thời gian tổng hợp. */
enum class ItemPeriod { MONTH, QUARTER, YEAR, ALL }

/** `[from, to)` theo UTC ms của một khoảng tính đến hết ngày `today` (giờ Việt Nam). */
fun periodRange(period: ItemPeriod, today: LocalDate): Pair<Long, Long> {
    fun startOf(date: LocalDate) = date.atStartOfDay(VN_ZONE).toInstant().toEpochMilli()
    val from = when (period) {
        ItemPeriod.MONTH -> startOf(today.withDayOfMonth(1))
        ItemPeriod.QUARTER -> startOf(today.withDayOfMonth(1).minusMonths(2))
        ItemPeriod.YEAR -> startOf(today.withDayOfYear(1))
        ItemPeriod.ALL -> 0L
    }
    return from to startOf(today.plusDays(1))
}

@Immutable
data class ItemFilter(
    val period: ItemPeriod = ItemPeriod.YEAR,
    val sort: ItemSort = ItemSort.TIMES,
    val search: String = "",
)

sealed interface PurchasedItemsUiState {
    data object Loading : PurchasedItemsUiState

    @Immutable
    data class Ready(val items: List<PurchasedItem>) : PurchasedItemsUiState

    data class Failure(@StringRes val messageRes: Int) : PurchasedItemsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class PurchasedItemsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val _filter = MutableStateFlow(ItemFilter())
    val filter: StateFlow<ItemFilter> = _filter.asStateFlow()

    val state: StateFlow<PurchasedItemsUiState> = combine(changes.version, _filter) { _, value -> value }
        .mapLatest { load(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PurchasedItemsUiState.Loading)

    fun setPeriod(period: ItemPeriod) = _filter.update { it.copy(period = period) }

    fun setSort(sort: ItemSort) = _filter.update { it.copy(sort = sort) }

    fun setSearch(search: String) = _filter.update { it.copy(search = search) }

    fun retry() = changes.notifyChanged()

    private suspend fun load(filter: ItemFilter): PurchasedItemsUiState = try {
        val (from, to) = periodRange(filter.period, LocalDate.now(VN_ZONE))
        gateway.query { PurchasedItemsUiState.Ready(it.purchasedItems(from, to, filter.sort, filter.search, LIMIT)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PurchasedItemsUiState.Failure(e.errorMessageRes())
    }
}
