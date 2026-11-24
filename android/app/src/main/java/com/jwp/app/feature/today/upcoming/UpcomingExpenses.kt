package com.jwp.app.feature.today.upcoming

import androidx.compose.runtime.Immutable
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import java.time.LocalDate
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DueInstallment
import uniffi.jwp_core.Flow
import uniffi.jwp_core.ItemState
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.SafeToSpend
import uniffi.jwp_core.ScheduledItem

/** Lùi bao nhiêu ngày để vẫn thấy các khoản đã quá hạn mà chưa trả. */
private const val OVERDUE_LOOKBACK_DAYS = 90L

/** Nguồn của một dòng: lịch định kỳ hay kỳ trả góp của khoản nợ. */
enum class UpcomingSource { SCHEDULE, INSTALLMENT, CREDIT }

/** Một khoản cần chi: tên (rỗng = dùng tên mặc định), ngày hiệu lực `YYYY-MM-DD`, số tiền. */
@Immutable
data class UpcomingItem(val title: String, val date: String, val amount: Long, val source: UpcomingSource)

/** Các khoản chi cần trả từ giờ đến ngày nhận thu nhập kế tiếp (kể cả khoản đã quá hạn). */
@Immutable
data class UpcomingExpenses(
    val items: List<UpcomingItem>,
    val total: Long,
    /** Ngày mốc `YYYY-MM-DD`: ngày nhận thu nhập định kỳ kế tiếp. */
    val untilDate: String,
    val overdueCount: Int,
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/**
 * Lọc và sắp xếp: chỉ khoản chi chưa trả có ngày hiệu lực không muộn hơn mốc, theo ngày (quá hạn tự nằm
 * đầu vì ngày cũ hơn). Kỳ trả góp chỉ tính khi mình là người phải trả (đi vay); kỳ sao kê của thẻ / ví trả sau
 * tính theo số còn phải trả. Thuần để test được.
 */
fun buildUpcoming(
    scheduled: List<ScheduledItem>,
    installments: List<DueInstallment>,
    credits: List<CreditStatus>,
    untilDate: String,
    today: LocalDate,
): UpcomingExpenses {
    val todayIso = today.toIso()
    val fromSchedules = scheduled
        .filter { it.flow == Flow.EXPENSE && it.state == ItemState.PENDING && it.date <= untilDate }
        .map { UpcomingItem(it.title, it.date, it.amount, UpcomingSource.SCHEDULE) }
    val fromDebts = installments
        .filter { it.direction == DebtDirection.BORROWED && it.dueDate <= untilDate }
        .map { UpcomingItem(it.personName, it.dueDate, it.amount, UpcomingSource.INSTALLMENT) }
    val fromCredits = credits.mapNotNull { credit ->
        val due = credit.dueDate
        if (credit.remainingDue > 0 && due != null && due <= untilDate) {
            UpcomingItem(credit.accountName, due, credit.remainingDue, UpcomingSource.CREDIT)
        } else {
            null
        }
    }
    val items = (fromSchedules + fromDebts + fromCredits).sortedWith(compareBy({ it.date }, { it.title }))
    return UpcomingExpenses(
        items = items,
        total = items.sumOf { it.amount },
        untilDate = untilDate,
        overdueCount = items.count { it.date < todayIso },
    )
}

/** Đọc các kỳ từ lõi rồi gom lại theo mốc của "còn được chi hôm nay". */
fun JwpCore.loadUpcomingExpenses(safe: SafeToSpend, today: LocalDate = todayVn()): UpcomingExpenses {
    val scheduled = scheduledItems(
        from = today.minusDays(OVERDUE_LOOKBACK_DAYS).toIso(),
        to = safe.untilDate,
        includeDone = false,
    )
    return buildUpcoming(scheduled, dueInstallments(safe.untilDate), creditStatuses(), safe.untilDate, today)
}
