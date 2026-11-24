package com.jwp.app.feature.plan.overview

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.feature.lookup.data.Lookups
import uniffi.jwp_core.CashflowForecast
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.RecurringSuggestion
import uniffi.jwp_core.Schedule
import uniffi.jwp_core.ScheduledItem

/** Số ngày tới hiện trong danh sách "Sắp tới" và dòng tiền. */
const val PLAN_HORIZON_DAYS = 45

/** Số ngày dự báo dòng tiền. */
const val FORECAST_DAYS = 30u

/** Số ngày lùi để liệt kê các kỳ đã xử lý. */
const val RECENT_LOOKBACK_DAYS = 30L

/** Số kỳ đã xử lý tối đa hiện ra. */
const val RECENT_MAX = 10

/** Trạng thái màn Kế hoạch. */
sealed interface PlanUiState {
    data object Loading : PlanUiState

    @Immutable
    data class Ready(
        /** Các kỳ chưa trả có ngày trước hôm nay. */
        val overdue: List<ScheduledItem>,
        /** Các kỳ chưa trả từ hôm nay đến hết [PLAN_HORIZON_DAYS] ngày. */
        val upcoming: List<ScheduledItem>,
        /** Các kỳ đã trả / bỏ qua gần đây, mới nhất trước; chạm để xem và hoàn tác. */
        val recent: List<ScheduledItem>,
        /** Thẻ / ví trả sau còn phải thanh toán kỳ sao kê, hạn gần nhất trước. */
        val credits: List<CreditStatus>,
        val schedules: List<Schedule>,
        val forecast: CashflowForecast,
        val suggestions: List<RecurringSuggestion>,
        val lookups: Lookups,
    ) : PlanUiState

    data class Failure(@StringRes val messageRes: Int) : PlanUiState
}
