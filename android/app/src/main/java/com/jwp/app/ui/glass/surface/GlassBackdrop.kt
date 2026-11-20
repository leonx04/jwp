package com.jwp.app.ui.glass.surface

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Lớp nền để kính làm mờ và khúc xạ. Mọi thứ nằm bên dưới kính (nền loang, nội dung)
 * phải được vẽ trong [GlassHost]; các phần tử kính ở ngoài lấy ảnh nền từ đây.
 */
private val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Backdrop hiện tại; `null` nếu đang ở ngoài [GlassHost] (khi đó kính rơi về nền đặc). */
val currentBackdrop: Backdrop?
    @Composable get() = LocalBackdrop.current

@Composable
fun GlassHost(
    modifier: Modifier = Modifier,
    content: @Composable (backdropModifier: Modifier) -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        content(modifier.layerBackdrop(backdrop))
    }
}
