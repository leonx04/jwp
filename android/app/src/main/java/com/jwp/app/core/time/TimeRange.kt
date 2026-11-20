package com.jwp.app.core.time

import java.time.Instant
import java.time.ZoneId

/** Khoảng thời gian `[fromMs, toMs)`, mili-giây UTC. */
data class TimeRange(val fromMs: Long, val toMs: Long)

/** Khoảng của tháng chứa `nowMs`, theo múi giờ của máy. */
fun monthRange(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): TimeRange {
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val start = today.withDayOfMonth(1).atStartOfDay(zone)
    val next = start.plusMonths(1)
    return TimeRange(start.toInstant().toEpochMilli(), next.toInstant().toEpochMilli())
}

/** Khoảng của tháng cách tháng hiện tại `monthsBack` tháng (0 = tháng này, 1 = tháng trước...). */
fun monthRangeBack(nowMs: Long, monthsBack: Int, zone: ZoneId = ZoneId.systemDefault()): TimeRange {
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val start = today.withDayOfMonth(1).minusMonths(monthsBack.toLong()).atStartOfDay(zone)
    val next = start.plusMonths(1)
    return TimeRange(start.toInstant().toEpochMilli(), next.toInstant().toEpochMilli())
}

/** Năm và tháng (1–12) của một mốc thời gian theo múi giờ của máy. */
fun yearMonthOf(ms: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Int, Int> {
    val date = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    return date.year to date.monthValue
}
