package com.jwp.app.feature.settings.notifications

import com.jwp.app.feature.settings.preferences.FLAG_OFF
import com.jwp.app.feature.settings.preferences.FLAG_ON
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Reminder

/** Tuỳ chọn thông báo nhắc hạn. Chưa đặt thì mặc định là bật hết. */
data class NotificationPrefs(
    val enabled: Boolean = true,
    val payments: Boolean = true,
    val income: Boolean = true,
    val overdue: Boolean = true,
    /** Nhắc đối chiếu số dư khi quá một tuần. */
    val reconcile: Boolean = true,
    /** Báo cáo buổi sáng (mặc định tắt). */
    val morning: Boolean = false,
    val morningTime: String = DEFAULT_MORNING_TIME,
    /** Giờ yên lặng (mặc định tắt): không báo trong khoảng này. */
    val quiet: Boolean = false,
    val quietStart: String = DEFAULT_QUIET_START,
    val quietEnd: String = DEFAULT_QUIET_END,
) {
    /** Nhắc nhở này có được phép báo không. */
    fun allows(reminder: Reminder): Boolean {
        if (!enabled) return false
        if (reminder.daysLeft < 0 && !overdue) return false
        return when (reminder.flow) {
            Flow.EXPENSE -> payments
            Flow.INCOME -> income
        }
    }

    companion object {
        const val DEFAULT_MORNING_TIME = "08:00"
        const val DEFAULT_QUIET_START = "22:00"
        const val DEFAULT_QUIET_END = "07:00"

        /** Tuỳ chọn mặc định tắt: chỉ bật khi đã lưu rõ là bật. */
        fun optIn(stored: String?): Boolean = stored == FLAG_ON

        /** Giá trị lưu: thiếu hoặc lạ thì coi là bật. */
        fun flag(stored: String?): Boolean = stored != FLAG_OFF

        fun store(on: Boolean): String = if (on) FLAG_ON else FLAG_OFF
    }
}
