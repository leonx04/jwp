package com.jwp.app.feature.receipt.recent.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.feature.receipt.recent.logic.SUGGESTION_WINDOW_MS
import com.jwp.app.feature.receipt.recent.model.ScreenshotCandidate
import kotlinx.coroutines.delay

/** Ảnh đang được gợi ý và cách đóng gợi ý. */
class ScreenshotSuggestionState(
    val suggestion: ScreenshotCandidate?,
    /** Đã dùng hoặc bỏ qua ảnh đang gợi ý. */
    val consume: () -> Unit,
)

/**
 * Theo dõi ảnh chụp màn hình mới: xét lại mỗi khi quay về app (vừa chụp ở app ngân hàng rồi chuyển sang) và khi
 * thư viện ảnh thay đổi trong lúc app đang mở; gợi ý tự ẩn khi ảnh đã quá cũ. `refreshKey` đổi (vd vừa cấp quyền)
 * thì xét lại ngay.
 */
@Composable
fun rememberScreenshotSuggestion(refreshKey: Any? = null): ScreenshotSuggestionState {
    val context = LocalContext.current.applicationContext
    var tick by remember { mutableIntStateOf(0) }
    var suggestion by remember { mutableStateOf<ScreenshotCandidate?>(null) }

    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                tick++
            }
        }
        context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(tick, refreshKey) {
        val found = RecentScreenshots.suggestion(context)
        suggestion = found
        if (found != null) {
            delay((found.addedAtMs + SUGGESTION_WINDOW_MS - System.currentTimeMillis()).coerceAtLeast(0L))
            suggestion = null
        }
    }
    return ScreenshotSuggestionState(suggestion) {
        suggestion?.let { RecentScreenshots.markHandled(context, it.id) }
        suggestion = null
    }
}
