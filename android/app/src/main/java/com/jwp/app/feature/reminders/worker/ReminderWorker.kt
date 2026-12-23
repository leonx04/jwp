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
import com.jwp.app.feature.reminders.action.ReminderActionReceiver
import com.jwp.app.feature.reminders.channel.CHANNEL_REMINDERS
import com.jwp.app.feature.reminders.channel.ensureReminderChannel
import com.jwp.app.feature.reminders.schedule.NotificationRules
import com.jwp.app.feature.reminders.schedule.ReminderTiming
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.feature.settings.notifications.readNotificationPrefs
import com.jwp.app.feature.today.upcoming.loadUpcomingExpenses
import java.time.ZonedDateTime
import java.util.Locale
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Reminder

private const val PREFS = "reminders"
private const val PREF_NOTIFIED = "notified"
private const val PREF_CREDIT_NOTIFIED = "credit_notified"

private const val PREF_MORNING_SENT = "morning_sent"

/** Mã thông báo cố định của báo cáo buổi sáng (mỗi ngày một cái, cái mới thay cái cũ). */
private const val MORNING_NOTIFICATION_ID = 7_001

private const val CHECKUP_NOTIFICATION_ID = 7_002
private const val PREF_CHECKUP_SENT = "checkup_sent_day"
private const val CHECKUP_FROM_HOUR = 9

/**
 * Việc nền định kỳ: tự ghi các kỳ "tự ghi" đã đến hạn, rồi báo các khoản sắp đến hạn / quá hạn và (nếu bật)
 * báo cáo buổi sáng. Mỗi nhắc nhở chỉ báo một lần mỗi ngày, sau giờ nhắc đã đặt cho lịch đó, và không báo
 * trong giờ yên lặng (việc nền chạy lại định kỳ nên sẽ báo ngay khi hết giờ yên lặng).
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as JwpApplication).container
        return try {
            container.gateway.mutate { it.autoPostDueSchedules() }
            val prefs = container.gateway.query { readNotificationPrefs(it) }
            val now = ZonedDateTime.now(VN_ZONE)
            if (prefs.enabled && canNotify() && !NotificationRules.isQuiet(prefs, now.toLocalTime())) {
                val reminders = container.gateway.query { it.dueReminders() }.filter(prefs::allows)
                notifyNew(reminders, now)
                notifyCredits(prefs, now, container.gateway.query { it.creditStatuses() })
                sendMorningReportIfDue(prefs, now)
                sendCheckupNoticeIfDue(prefs, now)
            }
            Result.success()
        } catch (e: Exception) {
            // Lỗi tạm thời (DB bận...): thử lại ở lần chạy sau, không cần retry dồn dập
            Result.success()
        }
    }

    private fun notifyNew(reminders: List<Reminder>, now: ZonedDateTime) {
        if (reminders.isEmpty()) return
        ensureReminderChannel(applicationContext)
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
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
            val notificationId = key.hashCode()
            val builder = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openDue(reminder, notificationId))
                .setAutoCancel(true)
            // Khoản ước tính phải nhập số thực tế nên không cho "đã trả" ngay trên thông báo
            if (!reminder.isEstimate) {
                builder.addAction(0, paidLabel(reminder.flow), action(reminder, ReminderActionReceiver.ACTION_PAID, notificationId))
            }
            builder.addAction(0, applicationContext.getString(R.string.notif_action_snooze), action(reminder, ReminderActionReceiver.ACTION_SNOOZE, notificationId))
            manager.notify(notificationId, builder.build())
            done += key
        }
        prefs.edit().putStringSet(PREF_NOTIFIED, done).apply()
    }

    /**
     * Nhắc thanh toán sao kê thẻ / ví trả sau: 3 ngày, 1 ngày trước hạn, đúng hạn, và mỗi ngày khi quá hạn (nếu bật nhắc quá hạn).
     * Mỗi thẻ chỉ báo một lần mỗi ngày. Dùng chung công tắc "chi" và "quá hạn" của cài đặt thông báo.
     */
    private fun notifyCredits(prefs: NotificationPrefs, now: ZonedDateTime, credits: List<CreditStatus>) {
        val shared = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = now.toLocalDate().toString()
        val done = shared.getStringSet(PREF_CREDIT_NOTIFIED, emptySet()).orEmpty()
            .filter { it.startsWith("$today|") }.toMutableSet()
        val due = NotificationRules.creditsToNotify(prefs, now.hour, today, credits, done)
        if (due.isEmpty()) return
        ensureReminderChannel(applicationContext)
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val money = MoneyFormatter(Locale.getDefault())
        for (credit in due) {
            val key = NotificationRules.creditKey(today, credit)
            val id = "credit-${credit.accountId}".hashCode()
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(applicationContext.getString(R.string.plan_credit_row, credit.accountName))
                .setContentText(
                    ReminderTiming.message(applicationContext, credit.daysToDue ?: 0L, money.full(credit.remainingDue), estimate = false),
                )
                .setContentIntent(
                    PendingIntent.getActivity(
                        applicationContext,
                        id,
                        com.jwp.app.core.launch.openCreditIntent(applicationContext, credit.accountId),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .setAutoCancel(true)
                .build()
            manager.notify(id, notification)
            done += key
        }
        shared.edit().putStringSet(PREF_CREDIT_NOTIFIED, done).apply()
    }

    /** Báo cáo buổi sáng: số còn được chi hôm nay và các khoản cần chi đến kỳ lương. */
    private suspend fun sendMorningReportIfDue(prefs: NotificationPrefs, now: ZonedDateTime) {
        val shared = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = now.toLocalDate().toString()
        if (!NotificationRules.morningDue(prefs, now.toLocalTime(), today, shared.getString(PREF_MORNING_SENT, null))) return
        val container = (applicationContext as JwpApplication).container
        val (safe, upcoming) = container.gateway.query { core ->
            val safe = core.safeToSpend()
            safe to core.loadUpcomingExpenses(safe)
        }
        ensureReminderChannel(applicationContext)
        val money = MoneyFormatter(Locale.getDefault())
        val text = applicationContext.getString(
            R.string.notif_morning_text,
            money.full(safe.remainingToday),
            money.full(upcoming.total),
            upcoming.items.size,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(applicationContext.getString(R.string.notif_morning_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(MORNING_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        applicationContext.getSystemService(NotificationManager::class.java).notify(MORNING_NOTIFICATION_ID, notification)
        shared.edit().putString(PREF_MORNING_SENT, today).apply()
    }

    /** Nhắc đối chiếu số dư, nhiều nhất mỗi tuần một lần và chỉ vào ban ngày. */
    private suspend fun sendCheckupNoticeIfDue(prefs: NotificationPrefs, now: ZonedDateTime) {
        if (now.hour < CHECKUP_FROM_HOUR) return
        val shared = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = now.toLocalDate().toEpochDay()
        val last = shared.getLong(PREF_CHECKUP_SENT, -1L).takeIf { it >= 0 }
        val due = (applicationContext as JwpApplication).container.gateway.query { it.checkupStatus() }.due
        if (!NotificationRules.checkupNoticeDue(prefs, due, today, last)) return
        ensureReminderChannel(applicationContext)
        val text = applicationContext.getString(R.string.checkup_nudge_hint)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(applicationContext.getString(R.string.checkup_nudge_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(CHECKUP_NOTIFICATION_ID))
            .setAutoCancel(true)
            .build()
        applicationContext.getSystemService(NotificationManager::class.java).notify(CHECKUP_NOTIFICATION_ID, notification)
        shared.edit().putLong(PREF_CHECKUP_SENT, today).apply()
    }

    /** Chạm thông báo nhắc hạn thì mở thẳng kỳ đó để trả / dời / bỏ qua. */
    private fun openDue(reminder: Reminder, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        applicationContext,
        requestCode,
        com.jwp.app.core.launch.openDueIntent(applicationContext, reminder.scheduleId, reminder.dueDate),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openApp(requestCode: Int): PendingIntent = PendingIntent.getActivity(
        applicationContext,
        requestCode,
        Intent(applicationContext, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun paidLabel(flow: Flow): String = applicationContext.getString(
        if (flow == Flow.INCOME) R.string.notif_action_received else R.string.notif_action_paid,
    )

    /** Nút hành động gửi tới [ReminderActionReceiver] kèm kỳ cần xử lý. */
    private fun action(reminder: Reminder, action: String, notificationId: Int): PendingIntent {
        val intent = ReminderActionReceiver.intent(applicationContext, action, reminder.scheduleId, reminder.dueDate, reminder.date, notificationId)
        return PendingIntent.getBroadcast(
            applicationContext,
            "$action|$notificationId".hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun canNotify(): Boolean =
        applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
