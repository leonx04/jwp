package com.jwp.app.feature.reminders.channel

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.jwp.app.R

/** Mã kênh thông báo nhắc hạn thu/chi. */
const val CHANNEL_REMINDERS = "reminders"

/** Tạo kênh thông báo (gọi nhiều lần cũng an toàn). Tên kênh hiển thị trong cài đặt hệ thống nên phải dịch được. */
fun ensureReminderChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channel = NotificationChannel(
        CHANNEL_REMINDERS,
        context.getString(R.string.notif_channel_reminders),
        NotificationManager.IMPORTANCE_DEFAULT,
    ).apply { description = context.getString(R.string.notif_channel_reminders_desc) }
    manager.createNotificationChannel(channel)
}
