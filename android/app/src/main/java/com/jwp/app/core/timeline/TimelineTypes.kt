package com.jwp.app.core.timeline

import java.time.LocalDate
import uniffi.jwp_core.Transaction
import uniffi.jwp_core.Transfer

/** Một dòng trong danh sách: giao dịch thu/chi hoặc chuyển tiền. */
sealed interface TimelineItem {
    /** Khoá ổn định, không trùng giữa giao dịch và chuyển tiền (dùng làm key của LazyColumn). */
    val key: String

    /** Thời điểm xảy ra, mili-giây UTC. */
    val at: Long
}

data class TransactionItem(val transaction: Transaction) : TimelineItem {
    override val key: String = "t${transaction.id}"
    override val at: Long = transaction.occurredAt
}

data class TransferItem(val transfer: Transfer) : TimelineItem {
    override val key: String = "x${transfer.id}"
    override val at: Long = transfer.occurredAt
}

/** Các dòng cùng một ngày (theo múi giờ của máy). */
data class DayGroup(val day: LocalDate, val items: List<TimelineItem>)
