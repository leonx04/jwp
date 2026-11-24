package com.jwp.app.feature.today.nudge

/** Khoá cài đặt: đến thời điểm này (UTC ms) mới nhắc lại sau khi người dùng chọn "để sau". */
const val NUDGE_UNTIL_KEY = "backup_nudge_until"

/** Chỉ nhắc khi đã có ngần này giao dịch trở lên (người mới dùng chưa có gì đáng mất). */
const val NUDGE_MIN_TRANSACTIONS = 10

/** "Để sau" thì nhắc lại sau ngần này mili-giây (14 ngày). */
const val NUDGE_SNOOZE_MS = 14L * 24 * 60 * 60 * 1000

/**
 * Có nên nhắc bật tự sao lưu ở màn Hôm nay không: chưa chọn thư mục tự sao lưu, đã có đủ dữ liệu,
 * và không đang trong thời gian "để sau". Thuần để test được.
 */
fun shouldNudgeBackup(
    autoBackupFolder: String?,
    transactionCount: Int,
    snoozedUntilMs: Long?,
    nowMs: Long,
): Boolean =
    autoBackupFolder.isNullOrEmpty() &&
        transactionCount >= NUDGE_MIN_TRANSACTIONS &&
        (snoozedUntilMs == null || nowMs >= snoozedUntilMs)
