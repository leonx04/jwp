package com.jwp.app.feature.paycycle.format

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")

/** Ngày đầu của kỳ lương bắt đầu trong `month`; tháng thiếu ngày thì lấy ngày cuối tháng (như lõi Rust). */
fun cycleStartIn(month: YearMonth, payDay: Int): LocalDate = month.atDay(payDay.coerceIn(1, month.lengthOfMonth()))

/** Tháng chứa ngày đầu của kỳ lương đang chạy vào ngày `today`. */
fun cycleMonthOf(today: LocalDate, payDay: Int): YearMonth {
    val month = YearMonth.from(today)
    return if (today >= cycleStartIn(month, payDay)) month else month.minusMonths(1)
}

/** "17/11 – 16/12" */
fun rangeLabel(first: LocalDate, last: LocalDate): String = "${DAY_MONTH.format(first)} – ${DAY_MONTH.format(last)}"

/** Khoảng ngày của kỳ lương bắt đầu trong `month`. */
fun cycleRangeLabel(month: YearMonth, payDay: Int): String =
    rangeLabel(cycleStartIn(month, payDay), cycleStartIn(month.plusMonths(1), payDay).minusDays(1))

/** Khoảng ngày từ hai chuỗi `YYYY-MM-DD` do lõi trả về; chuỗi lạ thì hiện nguyên văn. */
fun isoRangeLabel(firstIso: String, lastIso: String): String =
    runCatching { rangeLabel(LocalDate.parse(firstIso), LocalDate.parse(lastIso)) }.getOrDefault("$firstIso – $lastIso")

/** `YYYY-MM-DD` → "05/12"; chuỗi lạ thì hiện nguyên văn. */
fun shortDate(iso: String): String = runCatching { DAY_MONTH.format(LocalDate.parse(iso)) }.getOrDefault(iso)
