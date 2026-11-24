package com.jwp.app.ui.splash.intro

/**
 * Cờ theo tiến trình: hiệu ứng mở app chỉ chạy một lần mỗi lần khởi động nguội. Xoay màn hình hay
 * Activity dựng lại giữa chừng không chạy lại, và quay lại từ nền cũng không.
 */
object SplashGate {
    @Volatile
    var played: Boolean = false
}
