package com.jwp.app.feature.reminders.schedule

import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.ui.components.timefield.parseTimeOrNull
import java.time.LocalTime

/** Quy tắc thuần của thông báo: giờ yên lặng và báo cáo buổi sáng. */
object NotificationRules {

    /**
     * Đang trong giờ yên lặng không. Khoảng có thể qua nửa đêm (22:00 → 07:00). Bắt đầu = kết thúc, hoặc
     * giờ sai định dạng thì coi là không có giờ yên lặng (còn hơn nuốt mất thông báo).
     */
    fun isQuiet(prefs: NotificationPrefs, now: LocalTime): Boolean {
        if (!prefs.quiet) return false
        val start = parseTimeOrNull(prefs.quietStart) ?: return false
        val end = parseTimeOrNull(prefs.quietEnd) ?: return false
        return when {
            start == end -> false
            start < end -> !now.isBefore(start) && now.isBefore(end)
            else -> !now.isBefore(start) || now.isBefore(end)
        }
    }

    /**
     * Có nên thông báo nhắc đối chiếu không: đã bật, lõi báo đến hạn, và lần thông báo trước (ngày epoch) đã
     * cách ít nhất [CHECKUP_REPEAT_DAYS] ngày, để không nhắc dồn mỗi lần việc nền chạy.
     */
    fun checkupNoticeDue(prefs: NotificationPrefs, due: Boolean, todayEpochDay: Long, lastSentEpochDay: Long?): Boolean =
        prefs.enabled && prefs.reconcile && due &&
            (lastSentEpochDay == null || todayEpochDay - lastSentEpochDay >= CHECKUP_REPEAT_DAYS)

    private const val CHECKUP_REPEAT_DAYS = 7L

    /**
     * Đến lúc gửi báo cáo buổi sáng chưa: đã bật, đã qua giờ hẹn, và hôm nay chưa gửi.
     * `lastSentIso` là ngày `YYYY-MM-DD` đã gửi gần nhất.
     */
    fun morningDue(prefs: NotificationPrefs, now: LocalTime, todayIso: String, lastSentIso: String?): Boolean {
        if (!prefs.enabled || !prefs.morning || lastSentIso == todayIso) return false
        val at = parseTimeOrNull(prefs.morningTime) ?: return false
        return !now.isBefore(at)
    }
}
