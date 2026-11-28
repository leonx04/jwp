package com.jwp.app.feature.receipt.recent.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jwp.app.R
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

/** Quyền cần xin; từ Android 14 phải xin kèm quyền "chọn một số ảnh" để hộp thoại hệ thống hoạt động đúng. */
private fun requiredPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    } else {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    }

/**
 * Nút bật gợi ý ảnh vừa chụp (xin quyền đọc ảnh). Chỉ hiện khi chưa có quyền. Nếu người dùng từ chối hoặc chỉ
 * cho chọn vài ảnh thì giải thích và mở trang cài đặt của app. `onGranted` gọi khi đã đủ quyền.
 */
@Composable
fun EnableSuggestionPrompt(onGranted: () -> Unit) {
    val context = LocalContext.current
    var declined by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (RecentScreenshots.hasAccess(context)) onGranted() else declined = true
    }

    JwpText(
        text = stringResource(if (declined) R.string.screenshot_enable_declined else R.string.screenshot_enable_hint),
        style = JwpTheme.type.caption,
        color = JwpTheme.colors.textMuted,
    )
    JwpButton(
        text = stringResource(if (declined) R.string.screenshot_open_settings else R.string.screenshot_enable),
        onClick = {
            if (declined) {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                context.startActivity(intent)
            } else {
                launcher.launch(requiredPermissions())
            }
        },
        kind = ButtonKind.TONAL,
        modifier = Modifier.fillMaxWidth(),
    )
}
