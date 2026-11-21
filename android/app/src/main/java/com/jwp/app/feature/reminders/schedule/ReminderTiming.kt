package com.jwp.app.feature.reminders.schedule

import android.content.Context
import com.jwp.app.R
import java.time.LocalTime

/** Logic thuần của nhắc hạn: đã đến giờ nhắc chưa, và câu thông báo. */
object ReminderTiming {

    /** `HH:MM` đã qua so với `now`; giờ sai định dạng thì coi như đã đến (còn hơn bỏ sót nhắc nhở). */
    fun isTimeReached(remindTime: String, now: LocalTime): Boolean {
        val time = runCatching { LocalTime.parse(remindTime) }.getOrNull() ?: return true
        return !now.isBefore(time)
    }

    /** Câu thông báo theo số ngày còn lại (âm = quá hạn). */
    fun message(context: Context, daysLeft: Long, amount: String, estimate: Boolean): String {
        val whenText = when {
            daysLeft == 0L -> context.getString(R.string.item_due_today)
            daysLeft > 0 -> context.getString(R.string.item_days_left, daysLeft.toInt())
            else -> context.getString(R.string.item_days_overdue, (-daysLeft).toInt())
        }
        val badge = if (estimate) " · " + context.getString(R.string.item_estimate_badge) else ""
        return "$whenText · $amount$badge"
    }
}
