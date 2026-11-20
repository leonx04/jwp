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
