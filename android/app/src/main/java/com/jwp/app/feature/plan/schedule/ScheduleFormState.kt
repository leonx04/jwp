package com.jwp.app.feature.plan.schedule

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import uniffi.jwp_core.Account
import uniffi.jwp_core.Category
import uniffi.jwp_core.EndType
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Frequency
import uniffi.jwp_core.WeekendRule

/** Gợi ý điền sẵn khi tạo lịch từ một khoản lặp phát hiện được. */
@Immutable
data class SchedulePrefill(
    val title: String,
    val flow: Flow,
    val amount: Long,
    val accountId: Long,
    val categoryId: Long?,
    /** Ngày trong tháng của lần gần nhất. */
    val dayOfMonth: Int,
)

/** Trạng thái form tạo / sửa lịch định kỳ. */
@Immutable
data class ScheduleFormState(
    val editing: Boolean,
    val flow: Flow = Flow.EXPENSE,
    /** Số tiền người dùng gõ (`5tr`...); Rust đọc ra số đồng khi lưu. */
    val amountText: String = "",
    val isEstimate: Boolean = false,
    val title: String = "",
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val startDate: String = todayVn().toIso(),
    val frequency: Frequency = Frequency.MONTHLY,
    val intervalText: String = "1",
    val weekdays: Set<Int> = emptySet(),
    val monthDayText: String = "",
    val weekendRule: WeekendRule = WeekendRule.NONE,
    val endType: EndType = EndType.NEVER,
    val endDate: String = todayVn().plusYears(1).toIso(),
    val endCountText: String = "12",
    val autoPost: Boolean = false,
    val remindDaysText: String = "1",
    val remindTime: String = "09:00",
    val active: Boolean = true,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    /** Ví đang chọn; mặc định là ví đầu tiên. */
    val effectiveAccountId: Long? get() = accountId ?: accounts.firstOrNull()?.id

    /** Danh mục cùng chiều thu/chi với lịch. */
    val categoriesForFlow: List<Category> get() = categories.filter { it.kind == flow }

    /** Danh mục đang chọn, chỉ hợp lệ nếu cùng chiều. */
    val effectiveCategoryId: Long? get() = categoryId?.takeIf { id -> categoriesForFlow.any { it.id == id } }
}
