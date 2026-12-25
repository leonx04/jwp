package com.jwp.app.ui.components.icon

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

/** Bộ icon nét đơn (khung 24×24). Màu theo tham số `tint`. */
enum class JwpIcon(private val pathData: String) {
    HOME("M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"),
    LIST("M4 6h16M4 12h16M4 18h10"),
    WALLET(
        "M3 8.5A2.5 2.5 0 0 1 5.5 6H19a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5.5A2.5 2.5 0 0 1 3 17.5z" +
            "M3 10.5h18M16.5 15h.01",
    ),
    // Ba thanh trượt: rõ là "tuỳ chỉnh", không bị nhầm với dấu cộng ở nút thêm
    SETTINGS(
        "M4 6h9M17 6h3M13 6a2 2 0 1 0 4 0 2 2 0 1 0-4 0" +
            "M4 12h3M11 12h9M7 12a2 2 0 1 0 4 0 2 2 0 1 0-4 0" +
            "M4 18h11M19 18h1M15 18a2 2 0 1 0 4 0 2 2 0 1 0-4 0",
    ),
    EYE("M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"),
    EYE_OFF(
        "M3 3l18 18M10.6 6.1A10 10 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-3.2 4.1" +
            "M6.5 6.8A17 17 0 0 0 2 12s3.5 7 10 7c1.6 0 3-.4 4.3-1M9.9 9.9a3 3 0 0 0 4.2 4.2",
    ),
    PLUS("M12 5v14M5 12h14"),
    CLOSE("M6 6l12 12M18 6L6 18"),
    SWAP("M7 4v14M7 18l-3-3M7 18l3-3M17 20V6M17 6l-3 3M17 6l3 3"),
    BACK("M15 6l-6 6 6 6"),
    UP("M6 15l6-6 6 6"),
    DOWN("M6 9l6 6 6-6"),
    CHEVRON_RIGHT("M9 6l6 6-6 6"),
    EDIT("M4 20h4L19 9a2.1 2.1 0 0 0-3-3L5 17zM14 7l3 3"),
    CHART("M5 20v-7M12 20V5M19 20v-10"),
    CALENDAR("M4 6h16v14H4zM4 10h16M8 3v4M16 3v4");

    /** Vector được dựng một lần cho mỗi icon rồi dùng lại. */
    val vector: ImageVector by lazy {
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}

@Composable
fun JwpIconView(
    icon: JwpIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    contentDescription: String? = null,
) {
    Image(
        imageVector = icon.vector,
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}
