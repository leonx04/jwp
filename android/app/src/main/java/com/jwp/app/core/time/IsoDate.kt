package com.jwp.app.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Múi giờ Việt Nam: lõi Rust tính "ngày" theo múi giờ này nên giao diện dùng chung để không lệch ngày. */
val VN_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

/** Hôm nay theo giờ Việt Nam. */
fun todayVn(nowMs: Long = System.currentTimeMillis()): LocalDate =
    Instant.ofEpochMilli(nowMs).atZone(VN_ZONE).toLocalDate()

/** `YYYY-MM-DD`, dạng lõi Rust nhận và trả. */
fun LocalDate.toIso(): String = toString()

/** Đọc `YYYY-MM-DD`; sai định dạng thì `null`. */
fun parseIso(text: String): LocalDate? = runCatching { LocalDate.parse(text) }.getOrNull()

/** Số ngày từ hôm nay đến `date` (âm nếu đã qua). */
fun daysFromToday(date: LocalDate, today: LocalDate = todayVn()): Long =
    java.time.temporal.ChronoUnit.DAYS.between(today, date)

/**
 * Thời điểm (UTC ms) của ngày `iso` (`YYYY-MM-DD`, giờ Việt Nam) với giờ trong ngày lấy từ `timeOfDayFromMs`.
 * Dùng khi người dùng nhập "hôm qua": giữ nguyên giờ hiện tại nhưng đổi sang ngày đó. Sai định dạng thì `null`.
 */
fun isoDateAtTimeOf(iso: String, timeOfDayFromMs: Long): Long? {
    val date = parseIso(iso) ?: return null
    val time = Instant.ofEpochMilli(timeOfDayFromMs).atZone(VN_ZONE).toLocalTime()
    return date.atTime(time).atZone(VN_ZONE).toInstant().toEpochMilli()
}
