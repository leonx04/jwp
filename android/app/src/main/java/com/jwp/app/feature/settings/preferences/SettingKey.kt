package com.jwp.app.feature.settings.preferences

/** Khoá cài đặt lưu trong bảng `app_settings`. Không đổi giá trị đã phát hành. */
enum class SettingKey(val key: String) {
    THEME("theme"),
    HIDE_BALANCE("hide_balance"),
    CURRENCY("currency"),
    ACCENT("accent"),
    NOTIFY_ENABLED("notify_enabled"),
    NOTIFY_PAYMENTS("notify_payments"),
    NOTIFY_INCOME("notify_income"),
    NOTIFY_OVERDUE("notify_overdue"),
    NOTIFY_MORNING("notify_morning"),
    NOTIFY_MORNING_TIME("notify_morning_time"),
    NOTIFY_QUIET("notify_quiet"),
    NOTIFY_QUIET_START("notify_quiet_start"),
    NOTIFY_QUIET_END("notify_quiet_end"),
    NOTIFY_RECONCILE("notify_reconcile"),
}

/** Giá trị lưu cho cài đặt dạng bật/tắt. */
const val FLAG_ON = "1"
const val FLAG_OFF = "0"
