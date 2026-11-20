package com.jwp.app.feature.transactions.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.core.timeline.DayGroup
import com.jwp.app.feature.lookup.data.Lookups

/** Trạng thái danh sách giao dịch. */
sealed interface TransactionsUiState {
    data object Loading : TransactionsUiState

    @Immutable
    data class Ready(
        val groups: List<DayGroup>,
        val lookups: Lookups,
        /** Còn dòng cũ hơn chưa tải. */
        val canLoadMore: Boolean,
    ) : TransactionsUiState

    data class Failure(@StringRes val messageRes: Int) : TransactionsUiState
}

/** Tham số tải danh sách; đổi bất kỳ giá trị nào là tải lại. */
data class TransactionsQuery(
    val filter: TimelineFilter,
    val search: String,
    val limit: Int,
)
