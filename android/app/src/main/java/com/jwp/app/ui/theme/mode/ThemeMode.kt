package com.jwp.app.ui.theme.mode

/** Chủ đề giao diện. `storageValue` là chuỗi lưu trong bảng cài đặt, không đổi giữa các phiên bản. */
enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    AMOLED("amoled");

    companion object {
        /** Đọc từ giá trị đã lưu; không hợp lệ thì theo hệ thống. */
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}
