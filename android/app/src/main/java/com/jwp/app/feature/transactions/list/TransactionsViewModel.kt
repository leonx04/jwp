package com.jwp.app.feature.transactions.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.timeline.groupByDay
import com.jwp.app.core.timeline.mergeTimeline
import com.jwp.app.feature.lookup.data.loadLookups
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.FlowPreview
import uniffi.jwp_core.Flow
import uniffi.jwp_core.parseAmount
import uniffi.jwp_core.TransactionFilter
import uniffi.jwp_core.TransferFilter

private const val STOP_TIMEOUT_MS = 5_000L

/** Chờ người dùng gõ xong rồi mới tìm, để không gọi DB theo từng phím. */
private const val SEARCH_DEBOUNCE_MS = 250L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class TransactionsViewModel(
    private val gateway: CoreGateway,
    private val changes: DataChanges,
) : ViewModel() {

    private val _filter = MutableStateFlow(TimelineFilter.ALL)
    val filter: StateFlow<TimelineFilter> = _filter.asStateFlow()

    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    private val _advanced = MutableStateFlow(AdvancedFilter())
    val advanced: StateFlow<AdvancedFilter> = _advanced.asStateFlow()

    private val _limit = MutableStateFlow(PAGE_SIZE)

    /** Xoá chữ tìm thì áp dụng ngay; đang gõ thì chờ một nhịp. */
    private val debouncedSearch = _search.debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS }

    val state: StateFlow<TransactionsUiState> =
        combine(changes.version, _filter, debouncedSearch, _limit, _advanced) { _, filter, search, limit, advanced ->
            TransactionsQuery(filter, search.trim(), limit, advanced)
        }
            .mapLatest { load(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TransactionsUiState.Loading)

    fun setFilter(value: TimelineFilter) {
        _filter.value = value
        _limit.value = PAGE_SIZE
    }

    fun setSearch(value: String) {
        _search.value = value
        _limit.value = PAGE_SIZE
    }

    fun setTag(id: Long?) = updateAdvanced { it.copy(tagId = if (it.tagId == id) null else id) }

    fun setMinAmount(value: String) = updateAdvanced { it.copy(minAmountText = value) }

    fun setMaxAmount(value: String) = updateAdvanced { it.copy(maxAmountText = value) }

    private fun updateAdvanced(change: (AdvancedFilter) -> AdvancedFilter) {
        _advanced.update(change)
        _limit.value = PAGE_SIZE
    }

    fun loadMore() = _limit.update { it + PAGE_SIZE }

    fun retry() = changes.notifyChanged()

    private suspend fun load(query: TransactionsQuery): TransactionsUiState = try {
        gateway.query { core ->
            val fetch = (query.limit + 1).toUInt() // lấy dư một dòng để biết còn trang sau không
            val kind = when (query.filter) {
                TimelineFilter.INCOME -> Flow.INCOME
                TimelineFilter.EXPENSE -> Flow.EXPENSE
                else -> null
            }
            val showTransactions = query.filter != TimelineFilter.TRANSFER
            // Chuyển tiền không có nhãn / số tiền kiểu này / ghi chú tìm kiếm, nên ẩn khi đang lọc.
            val showTransfers = query.search.isEmpty() && !query.advanced.isActive &&
                (query.filter == TimelineFilter.ALL || query.filter == TimelineFilter.TRANSFER)

            val transactions = if (showTransactions) {
                core.listTransactions(
                    TransactionFilter(
                        kind = kind,
                        search = query.search.ifEmpty { null },
                        tagId = query.advanced.tagId,
                        minAmount = amountOrNull(query.advanced.minAmountText),
                        maxAmount = amountOrNull(query.advanced.maxAmountText),
                        limit = fetch,
                    ),
                )
            } else {
                emptyList()
            }
            val transfers = if (showTransfers) core.listTransfers(TransferFilter(limit = fetch)) else emptyList()

            val merged = mergeTimeline(transactions, transfers)
            TransactionsUiState.Ready(
                groups = groupByDay(merged.take(query.limit)),
                lookups = core.loadLookups(),
                canLoadMore = merged.size > query.limit,
                tags = core.listTags(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        TransactionsUiState.Failure(e.errorMessageRes())
    }
}

/** Số tiền người dùng gõ; bỏ qua nếu trống hoặc chưa hợp lệ (đang gõ dở). */
private fun amountOrNull(text: String): Long? =
    text.trim().takeIf { it.isNotEmpty() }?.let { runCatching { parseAmount(it) }.getOrNull() }
