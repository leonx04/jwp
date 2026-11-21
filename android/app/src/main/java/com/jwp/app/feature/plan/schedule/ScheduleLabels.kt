package com.jwp.app.feature.plan.schedule

import androidx.annotation.StringRes
import com.jwp.app.R
import uniffi.jwp_core.EndType
import uniffi.jwp_core.Frequency
import uniffi.jwp_core.WeekendRule

/** Chữ hiển thị của tần suất lặp. */
@StringRes
fun Frequency.labelRes(): Int = when (this) {
    Frequency.ONCE -> R.string.freq_once
    Frequency.DAILY -> R.string.freq_daily
    Frequency.WEEKLY -> R.string.freq_weekly
    Frequency.MONTHLY -> R.string.freq_monthly
    Frequency.YEARLY -> R.string.freq_yearly
}

/** Chữ hiển thị của cách kết thúc. */
@StringRes
fun EndType.labelRes(): Int = when (this) {
    EndType.NEVER -> R.string.end_never
    EndType.UNTIL -> R.string.end_until
    EndType.COUNT -> R.string.end_count
}

/** Chữ hiển thị của quy tắc cuối tuần (dùng chung chuỗi với ngân sách). */
@StringRes
fun WeekendRule.labelRes(): Int = when (this) {
    WeekendRule.NONE -> R.string.budgets_weekend_none
    WeekendRule.BEFORE -> R.string.budgets_weekend_before
    WeekendRule.AFTER -> R.string.budgets_weekend_after
}

/** Chữ viết tắt của thứ (1 = Thứ Hai … 7 = Chủ nhật). */
@StringRes
fun weekdayLabelRes(day: Int): Int = when (day) {
    1 -> R.string.weekday_1
    2 -> R.string.weekday_2
    3 -> R.string.weekday_3
    4 -> R.string.weekday_4
    5 -> R.string.weekday_5
    6 -> R.string.weekday_6
    else -> R.string.weekday_7
}
