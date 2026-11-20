package com.jwp.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.jwp.app.ui.theme.JwpTheme

/**
 * Hai quầng màu loang tĩnh ở nền. Nền phẳng thì kính không có gì để làm mờ nên trông "chết";
 * quầng màu cho kính thứ để khúc xạ khi nội dung cuộn qua.
 */
@Composable
fun Aurora(modifier: Modifier = Modifier) {
    val colors = JwpTheme.colors
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(colors.accent.copy(alpha = colors.glow), Color.Transparent),
                        center = Offset(size.width * 0.2f, -size.height * 0.05f),
                        radius = size.width * 1.2f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(colors.accentSecondary.copy(alpha = colors.glow * 0.7f), Color.Transparent),
                        center = Offset(size.width, size.height * 0.55f),
                        radius = size.width * 0.9f,
                    ),
                )
            },
    )
}
