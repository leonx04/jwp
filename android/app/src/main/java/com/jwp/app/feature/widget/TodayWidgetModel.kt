package com.jwp.app.feature.widget

import uniffi.jwp_core.BudgetProgress
import uniffi.jwp_core.BudgetState

/** Dữ liệu hiển thị trên widget, đã tách khỏi cách vẽ để test được. */
data class TodayWidgetModel(
    /** Số còn được chi hôm nay (có thể âm). */
    val remainingToday: Long,
    /** Mức chi mỗi ngày để không vượt. */
    val perDay: Long,
    /** Mốc tính `YYYY-MM-DD` và số ngày tới đó. */
    val untilDate: String,
    val days: Int,
    /** Ngân sách đáng chú ý nhất: tên và phần trăm đã dùng; `null` nếu chưa có ngân sách. */
    val budget: WidgetBudget?,
    /** Khoản hay dùng cho nút bấm trên widget (tối đa [WIDGET_QUICK]). */
    val quick: List<WidgetQuick> = emptyList(),
)

data class WidgetQuick(val title: String, val amount: Long, val accountId: Long)

/** Số nút khoản hay dùng trên widget. */
const val WIDGET_QUICK = 2

data class WidgetBudget(val name: String, val percent: Int, val over: Boolean)

/** Giới hạn phần trăm hiển thị (ngân sách vượt quá xa vẫn chỉ hiện "999%"). */
private const val MAX_PERCENT = 999

/**
 * Chọn ngân sách đáng chú ý nhất: ưu tiên đã vượt, rồi sắp hết, rồi dùng nhiều nhất; hoà thì lấy hạn mức lớn hơn.
 * Ngân sách hạn mức 0 bị bỏ qua (không có ý nghĩa để so).
 */
fun pickWidgetBudget(budgets: List<BudgetProgress>): WidgetBudget? {
    fun rank(state: BudgetState) = when (state) {
        BudgetState.OVER -> 2
        BudgetState.WARNING -> 1
        BudgetState.OK -> 0
    }
    val best = budgets
        .filter { it.budget.amount > 0 }
        .maxWithOrNull(compareBy<BudgetProgress>({ rank(it.state) }, { it.ratio }, { it.budget.amount }))
        ?: return null
    return WidgetBudget(
        name = best.budget.name,
        percent = (best.ratio * 100).toInt().coerceIn(0, MAX_PERCENT),
        over = best.state == BudgetState.OVER,
    )
}
