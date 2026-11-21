package com.jwp.app.feature.reminders.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext

private const val PREFS = "reminders"
private const val PREF_ASKED = "permission_asked"

/**
 * Xin quyền gửi thông báo đúng một lần khi người dùng vào màn Kế hoạch (nơi nhắc hạn có ý nghĩa),
 * thay vì chặn ngay lúc mở app. Từ chối thì không hỏi lại; vẫn dùng được app bình thường.
 */
@Composable
fun AskNotificationPermissionOnce() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (!hasPermission(context) && !wasAsked(context)) {
            markAsked(context)
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun hasPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun wasAsked(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_ASKED, false)

private fun markAsked(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_ASKED, true).apply()
}
