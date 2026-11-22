package com.jwp.app.feature.settings.notifications

import com.jwp.app.feature.settings.preferences.SettingKey
import uniffi.jwp_core.JwpCore

/** Đọc tuỳ chọn thông báo từ cài đặt. Dùng cả ở giao diện lẫn việc nền nhắc hạn. */
fun readNotificationPrefs(core: JwpCore): NotificationPrefs = NotificationPrefs(
    enabled = NotificationPrefs.flag(core.getSetting(SettingKey.NOTIFY_ENABLED.key)),
    payments = NotificationPrefs.flag(core.getSetting(SettingKey.NOTIFY_PAYMENTS.key)),
    income = NotificationPrefs.flag(core.getSetting(SettingKey.NOTIFY_INCOME.key)),
    overdue = NotificationPrefs.flag(core.getSetting(SettingKey.NOTIFY_OVERDUE.key)),
)
