package com.jwp.app.ui.components.iconbadge

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.jwp.app.core.images.CustomIconKey
import com.jwp.app.core.images.CustomIconStore
import com.jwp.app.ui.theme.JwpTheme

/**
 * Ảnh của khoá biểu tượng tự nhập, tải nền (không chặn giao diện) và nhớ trong bộ nhớ đệm.
 * Trả về `null` khi khoá không phải ảnh hoặc file đã mất: nơi gọi dùng biểu tượng mặc định.
 */
@Composable
fun rememberCustomIcon(icon: String?): ImageBitmap? {
    if (!CustomIconKey.isCustom(icon)) return null
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(initialValue = null, icon) { value = CustomIconStore.load(context, icon) }
    return bitmap
}

/** Ảnh biểu tượng cắt theo `shape`, nền nhẹ để ảnh trong suốt vẫn đọc được. */
@Composable
fun CustomIconImage(
    bitmap: ImageBitmap,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    contentDescription: String? = null,
) {
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(JwpTheme.colors.surfaceAlt, shape),
    )
}
