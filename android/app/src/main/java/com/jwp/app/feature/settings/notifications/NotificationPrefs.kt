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
        /** Giá trị lưu: thiếu hoặc lạ thì coi là bật. */
        fun flag(stored: String?): Boolean = stored != FLAG_OFF

        fun store(on: Boolean): String = if (on) FLAG_ON else FLAG_OFF
    }
}
