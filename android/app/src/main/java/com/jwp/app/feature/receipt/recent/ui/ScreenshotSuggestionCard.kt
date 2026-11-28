package com.jwp.app.feature.receipt.recent.ui

import android.graphics.Bitmap
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.feature.receipt.recent.model.ScreenshotCandidate
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Kích thước (px) xin hệ thống khi lấy ảnh thu nhỏ. */
private val THUMBNAIL_REQUEST = Size(240, 480)

/**
 * Thẻ "Bạn vừa chụp màn hình": ảnh thu nhỏ, chạm để quét ngay, nút đóng để bỏ qua. Nền đặc để đọc rõ khi nổi
 * trên nội dung khác.
 */
@Composable
fun ScreenshotSuggestionCard(
    screenshot: ScreenshotCandidate,
    onUse: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = JwpTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, shape)
            .background(colors.surface, shape)
            .clickable(role = Role.Button, onClick = onUse)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Thumbnail(screenshot.id)
        Column(Modifier.weight(1f)) {
            JwpText(text = stringResource(R.string.screenshot_suggest_title), style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(
                text = stringResource(R.string.screenshot_suggest_action),
                style = JwpTheme.type.caption,
                color = colors.accent,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            JwpIconView(
                icon = JwpIcon.CLOSE,
                tint = colors.textMuted,
                size = 18.dp,
                contentDescription = stringResource(R.string.screenshot_suggest_dismiss),
            )
        }
    }
}

@Composable
private fun Thumbnail(id: Long) {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val bitmap by produceState<ImageBitmap?>(initialValue = null, id) {
        value = withContext(Dispatchers.IO) {
            runCatching { resolver.loadThumbnail(RecentScreenshots.uriOf(id), THUMBNAIL_REQUEST, null) }
                .map(Bitmap::asImageBitmap)
                .getOrNull()
        }
    }
    val modifier = Modifier
        .size(width = 44.dp, height = 60.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(JwpTheme.colors.surfaceAlt)
    val loaded = bitmap
    if (loaded == null) {
        Box(modifier)
    } else {
        Image(bitmap = loaded, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    }
}
