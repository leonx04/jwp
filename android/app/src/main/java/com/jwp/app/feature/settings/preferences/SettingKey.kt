package com.jwp.app.feature.settings.preferences

/** Khoá cài đặt lưu trong bảng `app_settings`. Không đổi giá trị đã phát hành. */
enum class SettingKey(val key: String) {
    THEME("theme"),
    HIDE_BALANCE("hide_balance"),
    CURRENCY("currency"),
    ACCENT("accent"),
}

/** Giá trị lưu cho cài đặt dạng bật/tắt. */
const val FLAG_ON = "1"
const val FLAG_OFF = "0"
