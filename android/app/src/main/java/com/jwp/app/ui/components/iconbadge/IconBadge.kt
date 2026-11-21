package com.jwp.app.ui.components.iconbadge

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Tỉ lệ biểu tượng so với vòng tròn nền. */
private const val ICON_RATIO = 0.56f

/** Độ đậm của nền tròn so với màu biểu tượng. */
private const val BACKGROUND_ALPHA = 0.16f

/** Biểu tượng nằm trong vòng tròn nền cùng tông màu (ví, danh mục, dòng giao dịch). */
@Composable
fun IconBadge(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier.size(size).background(color.copy(alpha = BACKGROUND_ALPHA), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(color),
            modifier = Modifier.size(size * ICON_RATIO),
        )
    }
}
