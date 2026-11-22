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
        /** Tổng thu / chi của khoảng thời gian đang xem (không kể các bộ lọc khác). */
        val income: Long,
        val expense: Long,
    ) : TransactionsUiState

    data class Failure(@StringRes val messageRes: Int) : TransactionsUiState
}

/** Tham số tải danh sách; đổi bất kỳ giá trị nào là tải lại. */
data class TransactionsQuery(
    val filter: TimelineFilter,
    val search: String,
    val limit: Int,
    val advanced: AdvancedFilter,
    val period: TimelinePeriod,
)

/**
 * Bộ lọc nâng cao: ví, danh mục, nhãn và khoảng số tiền (chuỗi người dùng gõ, lõi Rust đọc ra số đồng).
 */
data class AdvancedFilter(
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val tagId: Long? = null,
    val minAmountText: String = "",
    val maxAmountText: String = "",
) {
    /** Điều kiện chỉ giao dịch thu/chi mới có (chuyển tiền không có danh mục, nhãn, số tiền kiểu này). */
    val limitsToTransactions: Boolean
        get() = categoryId != null || tagId != null || minAmountText.isNotBlank() || maxAmountText.isNotBlank()

    /** Số điều kiện đang bật, hiện trên nút "Bộ lọc". */
    val activeCount: Int
        get() = listOf(
            accountId != null,
            categoryId != null,
            tagId != null,
            minAmountText.isNotBlank(),
            maxAmountText.isNotBlank(),
        ).count { it }

    val isActive: Boolean get() = activeCount > 0
}
