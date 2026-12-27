package com.jwp.app.ui.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Khi form báo đã lưu xong thì rung nhẹ xác nhận rồi đóng. Dùng thay cho `LaunchedEffect(done)` lặp ở từng form. */
@Composable
fun CloseWhenDone(done: Boolean, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(done) {
        if (done) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onClose()
        }
    }
}
