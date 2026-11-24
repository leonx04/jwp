package com.jwp.app.feature.reminders.action

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jwp.app.JwpApplication
import com.jwp.app.core.time.parseIso
import com.jwp.app.core.time.toIso
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Nhận các nút trên thông báo nhắc hạn: "Đã trả / đã nhận" ghi giao dịch theo số của lịch, "Hoãn 1 ngày" dời
 * kỳ sang ngày mai. Xong thì tắt thông báo. Chạy ở nền nên dùng `goAsync` để không bị hệ thống dừng giữa chừng.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra(EXTRA_SCHEDULE_ID, NO_ID).takeIf { it != NO_ID } ?: return
        val dueDate = intent.getStringExtra(EXTRA_DUE_DATE) ?: return
        val effectiveDate = intent.getStringExtra(EXTRA_DATE) ?: dueDate
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        val action = intent.action ?: return
        val container = (context.applicationContext as JwpApplication).container

        val pending = goAsync()
        scope.launch {
            try {
                when (action) {
                    ACTION_PAID -> container.gateway.mutate {
                        it.payScheduled(scheduleId, dueDate, null, System.currentTimeMillis())
                    }
                    ACTION_SNOOZE -> {
                        val tomorrow = parseIso(effectiveDate)?.plusDays(1)?.toIso() ?: return@launch
                        container.gateway.mutate { it.rescheduleScheduled(scheduleId, dueDate, tomorrow) }
                    }
                }
            } catch (e: Exception) {
                // Đã xử lý ở nơi khác (vd mở app trả trước) hoặc DB bận: bỏ qua, người dùng vẫn thấy khoản trong Kế hoạch
            } finally {
                context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAID = "com.jwp.app.action.REMINDER_PAID"
        const val ACTION_SNOOZE = "com.jwp.app.action.REMINDER_SNOOZE"

        private const val EXTRA_SCHEDULE_ID = "schedule_id"
        private const val EXTRA_DUE_DATE = "due_date"
        private const val EXTRA_DATE = "date"
        private const val EXTRA_NOTIFICATION_ID = "notification_id"
        private const val NO_ID = -1L

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Dựng intent cho một nút hành động (gửi thẳng tới receiver này, không qua khai báo ngoài). */
        fun intent(context: Context, action: String, scheduleId: Long, dueDate: String, date: String, notificationId: Int): Intent =
            Intent(context, ReminderActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_SCHEDULE_ID, scheduleId)
                putExtra(EXTRA_DUE_DATE, dueDate)
                putExtra(EXTRA_DATE, date)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
    }
}
