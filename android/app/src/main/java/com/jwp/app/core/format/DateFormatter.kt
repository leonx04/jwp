package com.jwp.app.core.format

import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Ngày giờ hiển thị theo ngôn ngữ và múi giờ của máy. */
class DateFormatter(
    locale: Locale,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    private val timeFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

    /** Tiêu đề nhóm ngày, ví dụ "Thứ Tư, 20 tháng 11, 2026". */
    fun day(day: LocalDate): String = dayFormat.format(day)

    /** Giờ trong ngày, ví dụ "12:05". */
    fun time(epochMs: Long): String = timeFormat.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /** Ngày và giờ gọn, ví dụ "20 thg 11, 2026 12:05". */
    fun dateTime(epochMs: Long): String =
        dateTimeFormat.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    private val dateTimeFormat =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale)
}
