package com.jwp.app.feature.transactions.list

import com.jwp.app.core.time.TimeRange
import java.time.YearMonth
import java.time.ZoneId

/** Khoảng thời gian đang xem ở danh sách giao dịch: một tháng hoặc toàn bộ. */
sealed interface TimelinePeriod {
    /** Toàn bộ thời gian. */
    data object All : TimelinePeriod

    data class Month(val month: YearMonth) : TimelinePeriod

    /** Khoảng mili-giây `[from, to)`; `null` nghĩa là không giới hạn. */
    fun range(zone: ZoneId = ZoneId.systemDefault()): TimeRange? = when (this) {
        All -> null
        is Month -> TimeRange(
            fromMs = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            toMs = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }

    /** Lùi một tháng; "tất cả" thì giữ nguyên. */
    fun previous(): TimelinePeriod = if (this is Month) Month(month.minusMonths(1)) else this

    /** Tiến một tháng nhưng không vượt quá `latest`. */
    fun next(latest: YearMonth): TimelinePeriod =
        if (this is Month && month.isBefore(latest)) Month(month.plusMonths(1)) else this

    fun canGoNext(latest: YearMonth): Boolean = this is Month && month.isBefore(latest)
}
