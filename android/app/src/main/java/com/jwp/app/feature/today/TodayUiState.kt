package com.jwp.app.feature.today

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.core.timeline.DayGroup
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.today.upcoming.UpcomingExpenses
import uniffi.jwp_core.CycleOverview
import uniffi.jwp_core.SafeToSpend

/** Số dòng "Gần đây" trên màn Hôm nay. */
const val RECENT_COUNT = 5

/** Số ngày của biểu đồ chi gần đây. */
const val RECENT_SPEND_DAYS = 7

/** Trạng thái màn Hôm nay. */
sealed interface TodayUiState {
    data object Loading : TodayUiState

    @Immutable
    data class Ready(
        val totalBalance: Long,
        val monthIncome: Long,
        val monthExpense: Long,
        /** Chưa có ví nào: hiện hướng dẫn tạo ví thay vì số liệu. */
        val hasAccounts: Boolean,
        val recent: List<DayGroup>,
        val lookups: Lookups,
        val safeToSpend: SafeToSpend,
        /** Chi mỗi ngày của [RECENT_SPEND_DAYS] ngày gần nhất, cũ nhất trước (vẽ biểu đồ nhỏ). */
        val recentSpend: List<Long>,
        val upcoming: UpcomingExpenses,
        /** Nhắc bật tự sao lưu (chưa chọn thư mục, đã có dữ liệu, chưa bấm "để sau"). */
        val showBackupNudge: Boolean,
        /** Số giao dịch chưa phân loại mà app đoán được danh mục. */
        val categorizable: Int,
        /** Kỳ lương đang chạy; `null` khi chưa đoán được thu nhập. */
        val payCycle: CycleOverview?,
        /** Đã lâu chưa đối chiếu số dư. */
        val checkupDue: Boolean,
    ) : TodayUiState

    data class Failure(@StringRes val messageRes: Int) : TodayUiState
}
