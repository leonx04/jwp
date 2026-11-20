package com.jwp.app.feature.transactions.list

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.core.timeline.DayGroup
import com.jwp.app.feature.lookup.data.Lookups
import uniffi.jwp_core.Tag

/** Trạng thái danh sách giao dịch. */
sealed interface TransactionsUiState {
    data object Loading : TransactionsUiState

    @Immutable
    data class Ready(
        val groups: List<DayGroup>,
        val lookups: Lookups,
        /** Còn dòng cũ hơn chưa tải. */
        val canLoadMore: Boolean,
        /** Mọi nhãn, để lọc theo nhãn. */
        val tags: List<Tag>,
    ) : TransactionsUiState

    data class Failure(@StringRes val messageRes: Int) : TransactionsUiState
}

/** Tham số tải danh sách; đổi bất kỳ giá trị nào là tải lại. */
data class TransactionsQuery(
    val filter: TimelineFilter,
    val search: String,
    val limit: Int,
    val advanced: AdvancedFilter,
)

/** Bộ lọc nâng cao: nhãn và khoảng số tiền (chuỗi người dùng gõ, lõi Rust đọc ra số đồng). */
data class AdvancedFilter(
    val tagId: Long? = null,
    val minAmountText: String = "",
    val maxAmountText: String = "",
) {
    /** Có điều kiện nào đang bật không (chuyển tiền không có nhãn / lọc số tiền kiểu này nên ẩn đi). */
    val isActive: Boolean get() = tagId != null || minAmountText.isNotBlank() || maxAmountText.isNotBlank()
}
