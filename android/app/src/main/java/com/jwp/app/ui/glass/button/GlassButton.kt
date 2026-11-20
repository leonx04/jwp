/*
 * Phản hồi khi chạm (phồng lên + quầng sáng theo ngón tay) dựa trên "LiquidButton.kt" của dự án
 * AndroidLiquidGlass (Kyant0), Apache License 2.0. https://github.com/Kyant0/AndroidLiquidGlass
 */
package com.jwp.app.ui.glass.button

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.jwp.app.ui.glass.gesture.InteractiveHighlight
import com.jwp.app.ui.glass.surface.currentBackdrop
import com.jwp.app.ui.glass.surface.glass
import com.jwp.app.ui.theme.JwpTheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

private const val BUTTON_BLUR_DP = 2f
private const val BUTTON_LENS_HEIGHT_DP = 12f
private const val BUTTON_LENS_AMOUNT_DP = 24f

/** Nút kính phồng thêm bấy nhiêu dp mỗi chiều khi nhấn. */
private const val PRESS_GROW_DP = 6f

/**
 * Nút bằng kính lỏng: mép khúc xạ, khi nhấn thì phồng lên bằng spring và có quầng sáng
 * chạy theo ngón tay. Dùng cho nút tròn nổi (thêm giao dịch, ẩn số dư...).
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = currentBackdrop
    val colors = JwpTheme.colors
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }
    val tint = colors.glassTint

    val glass = if (backdrop == null) {
        modifier.background(colors.surface, shape)
    } else {
        modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(BUTTON_BLUR_DP.dp.toPx())
                lens(BUTTON_LENS_HEIGHT_DP.dp.toPx(), BUTTON_LENS_AMOUNT_DP.dp.toPx())
            },
            layerBlock = {
                val scale = lerp(1f, 1f + PRESS_GROW_DP.dp.toPx() / size.minDimension, highlight.pressProgress)
                scaleX = scale
                scaleY = scale
            },
            onDrawSurface = { drawRect(tint) },
        )
    }

    Box(
        modifier = glass
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .then(highlight.modifier)
            .then(highlight.gestureModifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
