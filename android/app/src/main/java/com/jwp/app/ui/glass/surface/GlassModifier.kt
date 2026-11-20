package com.jwp.app.ui.glass.surface

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.Modifier
import com.jwp.app.ui.theme.JwpTheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * Biến một phần tử thành kính: làm mờ nền phía sau, tăng độ rực và bẻ cong ở mép (liquid glass).
 * Nếu chưa có [GlassHost] thì dùng nền đặc để vẫn dùng được.
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    style: GlassStyle = GlassStyles.Floating,
    tint: Color = JwpTheme.colors.glassTint,
): Modifier {
    val backdrop = currentBackdrop
    val fallback = JwpTheme.colors.surface
    return if (backdrop == null) {
        background(fallback, shape)
    } else {
        drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(style.blur.toPx())
                lens(style.lensHeight.toPx(), style.lensAmount.toPx())
            },
            onDrawSurface = { drawRect(tint) },
        )
    }
}
