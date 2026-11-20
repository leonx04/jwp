package com.jwp.app.core.timeline

import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Transaction
import uniffi.jwp_core.Transfer

class TimelineTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    private fun at(day: Int, hour: Int = 12): Long =
        ZonedDateTime.of(2026, 11, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun tx(id: Long, occurredAt: Long) = Transaction(
        id = id,
        accountId = 1,
        categoryId = null,
        kind = Flow.EXPENSE,
        amount = 10,
        note = null,
        occurredAt = occurredAt,
        isAdjustment = false,
        title = "",
    )

    private fun transfer(id: Long, occurredAt: Long) = Transfer(
        id = id,
        fromAccountId = 1,
        toAccountId = 2,
        amount = 10,
        fee = 0,
        note = null,
        occurredAt = occurredAt,
        title = "",
    )

    @Test
    fun `gop giao dich va chuyen tien, moi nhat truoc`() {
        val merged = mergeTimeline(listOf(tx(1, at(1)), tx(2, at(3))), listOf(transfer(1, at(2))))
        assertEquals(listOf("t2", "x1", "t1"), merged.map { it.key })
    }

    @Test
    fun `khoa khong trung du id giong nhau`() {
        val merged = mergeTimeline(listOf(tx(1, at(1))), listOf(transfer(1, at(1))))
        assertEquals(2, merged.map { it.key }.toSet().size)
    }

    @Test
    fun `danh sach rong`() {
        assertTrue(mergeTimeline(emptyList(), emptyList()).isEmpty())
        assertTrue(groupByDay(emptyList(), zone).isEmpty())
    }

    @Test
    fun `gom theo ngay giu nguyen thu tu`() {
        val merged = mergeTimeline(
            listOf(tx(1, at(5, 8)), tx(2, at(5, 20)), tx(3, at(4))),
            listOf(transfer(1, at(5, 12))),
        )
        val groups = groupByDay(merged, zone)
        assertEquals(2, groups.size)
        assertEquals(LocalDate.of(2026, 11, 5), groups[0].day)
        assertEquals(listOf("t2", "x1", "t1"), groups[0].items.map { it.key })
        assertEquals(listOf("t3"), groups[1].items.map { it.key })
    }

    @Test
    fun `giao dich sat nua dem tinh theo gio may`() {
        // 23:30 ngày 5 theo giờ VN là 16:30 UTC cùng ngày; 00:30 ngày 6 theo giờ VN vẫn là ngày 5 UTC.
        val groups = groupByDay(mergeTimeline(listOf(tx(1, at(5, 23)), tx(2, at(6, 0))), emptyList()), zone)
        assertEquals(2, groups.size)
    }
}
