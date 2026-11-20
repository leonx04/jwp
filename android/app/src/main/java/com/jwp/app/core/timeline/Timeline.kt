package com.jwp.app.core.timeline

import uniffi.jwp_core.Transaction
import uniffi.jwp_core.Transfer
import java.time.Instant
import java.time.ZoneId

private val newestFirst = compareByDescending<TimelineItem> { it.at }.thenByDescending { it.key }

/** Gộp giao dịch và chuyển tiền thành một danh sách, mới nhất trước. */
fun mergeTimeline(
    transactions: List<Transaction>,
    transfers: List<Transfer>,
): List<TimelineItem> =
    (transactions.map(::TransactionItem) + transfers.map(::TransferItem)).sortedWith(newestFirst)

/**
 * Gom các dòng theo ngày (theo múi giờ của máy), giữ nguyên thứ tự.
 * `groupBy` trả về map theo thứ tự xuất hiện nên các ngày vẫn mới nhất trước.
 */
fun groupByDay(items: List<TimelineItem>, zone: ZoneId = ZoneId.systemDefault()): List<DayGroup> =
    items
        .groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
        .map { (day, dayItems) -> DayGroup(day, dayItems) }
