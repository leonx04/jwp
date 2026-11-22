package com.jwp.app.feature.today.upcoming

import androidx.compose.runtime.Immutable
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import java.time.LocalDate
import uniffi.jwp_core.Flow
import uniffi.jwp_core.ItemState
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.SafeToSpend
import uniffi.jwp_core.ScheduledItem

/** Lùi bao nhiêu ngày để vẫn thấy các khoản đã quá hạn mà chưa trả. */
private const val OVERDUE_LOOKBACK_DAYS = 90L

/** Các khoản chi cần trả từ giờ đến ngày nhận thu nhập kế tiếp (kể cả khoản đã quá hạn). */
@Immutable
data class UpcomingExpenses(
    val items: List<ScheduledItem>,
    val total: Long,
    /** Ngày mốc `YYYY-MM-DD`: ngày nhận thu nhập định kỳ kế tiếp. */
    val untilDate: String,
    val overdueCount: Int,
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/**
 * Lọc và sắp xếp: chỉ khoản chi chưa trả có ngày hiệu lực không muộn hơn mốc, quá hạn lên trước rồi
 * theo ngày. Thuần để test được.
 */
fun buildUpcoming(items: List<ScheduledItem>, untilDate: String, today: LocalDate): UpcomingExpenses {
    val todayIso = today.toIso()
    val pending = items
        .filter { it.flow == Flow.EXPENSE && it.state == ItemState.PENDING && it.date <= untilDate }
        .sortedWith(compareBy({ it.date }, { it.title }))
    return UpcomingExpenses(
        items = pending,
        total = pending.sumOf { it.amount },
        untilDate = untilDate,
        overdueCount = pending.count { it.date < todayIso },
    )
}

/** Đọc các kỳ từ lõi rồi gom lại theo mốc của "còn được chi hôm nay". */
fun JwpCore.loadUpcomingExpenses(safe: SafeToSpend, today: LocalDate = todayVn()): UpcomingExpenses {
    val items = scheduledItems(
        from = today.minusDays(OVERDUE_LOOKBACK_DAYS).toIso(),
        to = safe.untilDate,
        includeDone = false,
    )
    return buildUpcoming(items, safe.untilDate, today)
}
