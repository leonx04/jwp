package com.jwp.app.feature.reports.wrapped

import androidx.annotation.StringRes
import com.jwp.app.R
import com.jwp.app.core.time.TimeRange
import java.time.Instant
import java.time.ZoneId

/** Khoảng thời gian để tổng kết. */
enum class WrappedPeriod(@StringRes val labelRes: Int) {
    THIS_MONTH(R.string.wrapped_this_month),
    LAST_MONTH(R.string.wrapped_last_month),
    LAST_3_MONTHS(R.string.wrapped_last_3_months),
    THIS_YEAR(R.string.wrapped_this_year),
    ;

    /** Khoảng `[từ, đến)` theo múi giờ `zone`, tính từ thời điểm `nowMs`. */
    fun range(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeRange {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val thisMonth = today.withDayOfMonth(1)
        val (start, end) = when (this) {
            THIS_MONTH -> thisMonth to thisMonth.plusMonths(1)
            LAST_MONTH -> thisMonth.minusMonths(1) to thisMonth
            LAST_3_MONTHS -> thisMonth.minusMonths(2) to thisMonth.plusMonths(1)
            THIS_YEAR -> today.withDayOfYear(1) to today.withDayOfYear(1).plusYears(1)
        }
        return TimeRange(
            fromMs = start.atStartOfDay(zone).toInstant().toEpochMilli(),
            toMs = end.atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }
}
