package com.jwp.app.ui.glass.aurora

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.Modifier
import com.jwp.app.ui.theme.JwpTheme

/** Quầng thứ ba (hồng tím) để nền có nhiều màu hơn, kính khúc xạ mới thấy rõ. */
private val ROSE_GLOW = Color(0xFFEC4899)

/** Một quầng màu: tâm theo tỉ lệ màn hình, bán kính theo chiều rộng. */
private fun DrawScope.glow(color: Color, alpha: Float, centerX: Float, centerY: Float, radius: Float) {
    drawRect(
        Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = Offset(size.width * centerX, size.height * centerY),
            radius = size.width * radius,
        ),
    )
}

/**
 * Ba quầng màu loang tĩnh ở nền. Nền phẳng thì kính không có gì để khúc xạ nên trông "chết";
 * nhiều màu loang cho mép kính bẻ cong thấy rõ khi nội dung cuộn qua.
 */
@Composable
fun Aurora(modifier: Modifier = Modifier) {
    val colors = JwpTheme.colors
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                glow(colors.accent, colors.glow * 1.5f, 0.15f, -0.05f, 1.2f)
                glow(colors.accentSecondary, colors.glow * 1.2f, 1.0f, 0.5f, 0.9f)
                glow(ROSE_GLOW, colors.glow * 0.9f, 0.0f, 0.95f, 0.9f)
            },
    )
}
