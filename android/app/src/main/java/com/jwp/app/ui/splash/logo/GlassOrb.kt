package com.jwp.app.ui.splash.logo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform

/** Bảng màu của logo, lấy từ chủ đề đang dùng để khớp aurora của app. */
class LogoPalette(
    val isLight: Boolean,
    val indigo: Color,
    val sky: Color,
    val pink: Color = AURORA_PINK,
) {
    companion object {
        val AURORA_PINK = Color(0xFFEC4899)
    }
}

private val ORB_BODY_STOPS = arrayOf(
    0.00f to Color(0xFFFFFFFF),
    0.32f to Color(0xFFFDF2F8),
    0.62f to Color(0xFFF472B6),
    0.88f to Color(0xFFEC4899),
    1.00f to Color(0xFF6366F1),
)
private val SPARK_CORE = Color(0xFFBAE6FD)
private const val RIM_ARC_START = -153f
private const val RIM_ARC_SWEEP = 180f

/** Viên ngọc (đồng xu kính) phát sáng, nằm trong móc chữ J. Toạ độ cục bộ, gốc ở tâm viên ngọc. */
fun DrawScope.drawGlassOrb(center: Offset, r: Float, palette: LogoPalette, alpha: Float, sx: Float, sy: Float) {
    if (alpha <= 0.005f) return
    withTransform({
        translate(center.x, center.y)
        scale(sx, sy, Offset.Zero)
    }) {
        val halo = Brush.radialGradient(
            0f to palette.pink.copy(alpha = (if (palette.isLight) 0.50f else 0.68f) * alpha),
            0.45f to palette.sky.copy(alpha = (if (palette.isLight) 0.18f else 0.24f) * alpha),
            1f to palette.pink.copy(alpha = 0f),
            center = Offset.Zero, radius = r * 2.55f,
        )
        drawCircle(halo, radius = r * 2.55f)

        drawCircle(
            Brush.radialGradient(
                colorStops = Array(ORB_BODY_STOPS.size) { ORB_BODY_STOPS[it].first to ORB_BODY_STOPS[it].second.copy(alpha = alpha) },
                center = Offset(-r * 0.34f, -r * 0.36f), radius = r * 1.15f,
            ),
            radius = r,
        )
        drawCircle(
            Brush.radialGradient(
                0f to palette.sky.copy(alpha = 0.85f * alpha), 1f to palette.sky.copy(alpha = 0f),
                center = Offset(r * 0.32f, r * 0.35f), radius = r * 0.72f,
            ),
            radius = r * 0.96f,
        )
        // Viền kim loại mảnh bên trong
        val rimR = r * 0.68f
        drawArc(
            Color.White.copy(alpha = 0.55f * alpha), RIM_ARC_START, RIM_ARC_SWEEP, false,
            topLeft = Offset(-rimR, -rimR), size = Size(rimR * 2, rimR * 2),
            style = Stroke(maxOf(0.7f, r * 0.11f)),
        )
        // Điểm sáng phản chiếu góc trên trái
        rotate(-45f, Offset(-r * 0.32f, -r * 0.34f)) {
            drawOval(
                Color.White.copy(alpha = 0.92f * alpha),
                topLeft = Offset(-r * 0.32f - r * 0.28f, -r * 0.34f - r * 0.15f),
                size = Size(r * 0.56f, r * 0.30f),
            )
        }
        drawCircle(Color.White.copy(alpha = 0.72f * alpha), radius = r - 0.3f, style = Stroke(maxOf(0.6f, r * 0.08f)))
    }
}

/** Tia sao bốn cánh ở đầu nét vẽ, như sao chổi đang vẽ chữ J. */
fun DrawScope.drawCometSpark(at: Offset, radius: Float, alpha: Float) {
    if (alpha <= 0.01f) return
    drawCircle(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = alpha),
            0.28f to SPARK_CORE.copy(alpha = 0.95f * alpha),
            0.62f to LogoPalette.AURORA_PINK.copy(alpha = 0.45f * alpha),
            1f to Color(0x0038BDF8),
            center = at, radius = radius * 2.6f,
        ),
        radius = radius * 2.6f, center = at,
    )
    val len = radius * 1.9f
    val thick = radius * 0.26f
    val star = Path().apply {
        moveTo(at.x, at.y - len)
        quadraticTo(at.x + thick, at.y - thick, at.x + len, at.y)
        quadraticTo(at.x + thick, at.y + thick, at.x, at.y + len)
        quadraticTo(at.x - thick, at.y + thick, at.x - len, at.y)
        quadraticTo(at.x - thick, at.y - thick, at.x, at.y - len)
        close()
    }
    drawPath(star, Color.White.copy(alpha = alpha))
}
