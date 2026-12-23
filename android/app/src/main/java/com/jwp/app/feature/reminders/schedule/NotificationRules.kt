package com.jwp.app.feature.reminders.schedule

import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.ui.components.timefield.parseTimeOrNull
import java.time.LocalTime
import uniffi.jwp_core.CreditStatus

/** Quy tắc thuần của thông báo: giờ yên lặng và báo cáo buổi sáng. */
object NotificationRules {

    /** Báo thẻ trả sau từ giờ này trở đi trong ngày. */
    const val CREDIT_FROM_HOUR = 9

    /** Báo trước hạn từng này ngày (và đúng hạn); quá hạn thì báo mỗi ngày nếu bật "quá hạn". */
    private val CREDIT_REMIND_DAYS = setOf(3L, 1L, 0L)

    /** Khoá chống báo trùng: mỗi thẻ, mỗi hạn, mỗi ngày một lần. */
    fun creditKey(today: String, credit: CreditStatus): String = "$today|${credit.accountId}|${credit.dueDate}"

    /** Các thẻ cần báo lúc [hour] giờ, bỏ những thẻ đã báo hôm nay ([done]). Công tắc "chi" tắt hoặc chưa tới giờ thì rỗng. */
    fun creditsToNotify(
        prefs: NotificationPrefs,
        hour: Int,
        today: String,
        credits: List<CreditStatus>,
        done: Set<String>,
    ): List<CreditStatus> {
        if (!prefs.payments || hour < CREDIT_FROM_HOUR) return emptyList()
        return credits.filter { credit ->
            val days = credit.daysToDue
            credit.remainingDue > 0 && days != null &&
                (days in CREDIT_REMIND_DAYS || (days < 0 && prefs.overdue)) &&
                creditKey(today, credit) !in done
        }
    }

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
