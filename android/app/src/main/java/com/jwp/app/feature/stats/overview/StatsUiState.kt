package com.jwp.app.feature.stats.overview

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.feature.lookup.data.Lookups
import uniffi.jwp_core.BudgetProgress
import uniffi.jwp_core.HealthSnapshot
import uniffi.jwp_core.MonthTotal
import uniffi.jwp_core.Transaction

/** Tổng chi của một danh mục; `categoryId == null` là chưa phân loại. */
@Immutable
data class CategoryShare(val categoryId: Long?, val amount: Long, val count: Long)

/** Trạng thái màn Phân tích. */
sealed interface StatsUiState {
    data object Loading : StatsUiState

    @Immutable
    data class Ready(
        val year: Int,
        val month: Int,
        /** 0 = tháng này, 1 = tháng trước... */
        val monthsBack: Int,
        val income: Long,
        val expense: Long,
        /** Tổng chi của tháng liền trước, để so sánh. */
        val previousExpense: Long,
        val categories: List<CategoryShare>,
        /** Thu chi các tháng gần đây, cũ nhất trước. */
        val series: List<MonthTotal>,
        val topExpenses: List<Transaction>,
        val budgets: List<BudgetProgress>,
        val lookups: Lookups,
        val health: HealthSnapshot,
    ) : StatsUiState {
        val canGoNext: Boolean get() = monthsBack > 0

        /** Chi tháng này tăng/giảm bao nhiêu phần trăm so với tháng trước; `null` nếu không có gốc để so. */
        val expenseChangePercent: Int?
            get() = percentChange(previousExpense, expense)
    }

    data class Failure(@StringRes val messageRes: Int) : StatsUiState
}

/** Phần trăm thay đổi, làm tròn như lõi Rust (nửa thì ra xa 0); `null` nếu gốc không dương. */
fun percentChange(previous: Long, current: Long): Int? {
    if (previous <= 0) return null
    val delta = (current - previous) * 100
    val half = previous / 2
    return (if (delta >= 0) (delta + half) / previous else (delta - half) / previous).toInt()
}

/** Số tháng hiện trong biểu đồ cột. */
const val SERIES_MONTHS = 6u

/** Số khoản chi lớn nhất hiện ra. */
const val TOP_EXPENSES = 5u

/** Số tháng lùi tối đa khi xem lại. */
const val MAX_MONTHS_BACK = 60
