package com.jwp.app.feature.reminders.schedule

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.jwp.app.feature.reminders.worker.ReminderWorker
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "reminders"

/** Chu kỳ kiểm tra nhắc hạn (giờ). Đủ dày để bắt đúng giờ nhắc mà vẫn tiết kiệm pin. */
private const val CHECK_EVERY_HOURS = 3L

/** Đăng ký việc nền kiểm tra nhắc hạn. Gọi mỗi lần mở app; đã đăng ký rồi thì giữ nguyên. */
fun scheduleReminderChecks(context: Context) {
    val request = PeriodicWorkRequestBuilder<ReminderWorker>(CHECK_EVERY_HOURS, TimeUnit.HOURS).build()
    WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
}
