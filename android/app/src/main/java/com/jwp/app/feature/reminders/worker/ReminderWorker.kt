package com.jwp.app.feature.reminders.worker

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jwp.app.JwpApplication
import com.jwp.app.MainActivity
import com.jwp.app.R
import com.jwp.app.core.format.MoneyFormatter
import com.jwp.app.core.time.VN_ZONE
import com.jwp.app.feature.reminders.channel.CHANNEL_REMINDERS
import com.jwp.app.feature.reminders.channel.ensureReminderChannel
import com.jwp.app.feature.reminders.schedule.ReminderTiming
import com.jwp.app.feature.settings.notifications.readNotificationPrefs
import java.time.ZonedDateTime
import java.util.Locale
import uniffi.jwp_core.Reminder

private const val PREFS = "reminders"
private const val PREF_NOTIFIED = "notified"

/**
 * Việc nền định kỳ: tự ghi các kỳ "tự ghi" đã đến hạn, rồi báo các khoản sắp đến hạn / quá hạn.
 * Mỗi nhắc nhở chỉ báo một lần mỗi ngày, và chỉ sau giờ nhắc đã đặt cho lịch đó.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as JwpApplication).container
        return try {
            container.gateway.mutate { it.autoPostDueSchedules() }
            val prefs = container.gateway.query { readNotificationPrefs(it) }
            val reminders = container.gateway.query { it.dueReminders() }.filter(prefs::allows)
            notifyNew(reminders)
            Result.success()
        } catch (e: Exception) {
            // Lỗi tạm thời (DB bận...): thử lại ở lần chạy sau, không cần retry dồn dập
            Result.success()
        }
    }

    private fun notifyNew(reminders: List<Reminder>) {
        if (reminders.isEmpty() || !canNotify()) return
        ensureReminderChannel(applicationContext)
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = ZonedDateTime.now(VN_ZONE)
        val today = now.toLocalDate()
        // Chỉ giữ khoá của hôm nay: danh sách tự dọn mỗi ngày
        val done = prefs.getStringSet(PREF_NOTIFIED, emptySet()).orEmpty()
            .filter { it.startsWith("$today|") }.toMutableSet()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val money = MoneyFormatter(Locale.getDefault())

        for (reminder in reminders) {
            val key = "$today|${reminder.scheduleId}|${reminder.dueDate}"
            if (key in done || !ReminderTiming.isTimeReached(reminder.remindTime, now.toLocalTime())) continue
            val title = reminder.title.ifBlank { applicationContext.getString(R.string.plan_title) }
            val text = ReminderTiming.message(
                context = applicationContext,
                daysLeft = reminder.daysLeft,
                amount = money.full(reminder.amount),
                estimate = reminder.isEstimate,
            )
            val open = PendingIntent.getActivity(
                applicationContext,
                key.hashCode(),
                Intent(applicationContext, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(key.hashCode(), notification)
            done += key
        }
        prefs.edit().putStringSet(PREF_NOTIFIED, done).apply()
    }

    private fun canNotify(): Boolean =
        applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
