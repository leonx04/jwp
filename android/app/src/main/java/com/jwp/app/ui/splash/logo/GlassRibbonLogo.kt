package com.jwp.app.ui.splash.logo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.sin

/** Tham số viên ngọc theo từng khung hình: dịch dọc, độ mờ, độ bẹp khi chạm. */
class OrbPose(val offsetY: Float = 0f, val alpha: Float = 1f, val scaleX: Float = 1f, val scaleY: Float = 1f)

private const val SPLINE_STEPS = 34
private const val ORB_X = -4f
private const val ORB_Y = 12f
private const val ORB_R = 11.2f
private const val RIM_STROKE = 2.0f
private const val SPINE_STROKE = 2.3f
private const val SPINE_OFFSET = 3.1f
private const val TIP_EXTEND = 7f

/** Đường chữ J: cuộn ở trên, thân dọc, bụng cong dưới, móc hất lên ôm viên ngọc. Toạ độ cục bộ (~±45). */
private val RIBBON = RibbonSpline.fromCubics(
    listOf(
        listOf(Offset(4f, -39f), Offset(24f, -44f), Offset(32f, -28f), Offset(26f, -8f)),
        listOf(Offset(26f, -8f), Offset(22f, 18f), Offset(14f, 40f), Offset(-6f, 40f)),
        listOf(Offset(-6f, 40f), Offset(-27f, 40f), Offset(-35f, 20f), Offset(-24f, 6f)),
    ),
    SPLINE_STEPS,
)

private fun ribbonWidth(u: Float): Float =
    6.2f + 5.2f * sin(u * PI.toFloat()) + 1.6f * sin(u * PI.toFloat() * 2.5f)

/**
 * Logo "Dải Kính Vô Cực" ở toạ độ cục bộ (gốc ở giữa, cỡ khoảng 90 đơn vị). `progress` 0..1 là mức
 * đã vẽ của dải chữ J; viên ngọc vẽ riêng theo `orb`. Gọi trong `withTransform` để phóng to/dịch.
 */
fun DrawScope.drawGlassRibbonLogo(progress: Float, palette: LogoPalette, orb: OrbPose) {
    val p = progress.coerceIn(0f, 1f)
    if (p > 0.02f) drawLogoHalo(p, palette)
    if (p > 0.015f) drawRibbon(p, palette)
    drawGlassOrb(Offset(ORB_X, ORB_Y + orb.offsetY), ORB_R, palette, orb.alpha, orb.scaleX, orb.scaleY)
}

private fun DrawScope.drawLogoHalo(p: Float, palette: LogoPalette) {
    val a = minOf(1f, p * 1.4f)
    val inner = if (palette.isLight) palette.indigo.copy(alpha = 0.20f * a) else palette.indigo.copy(alpha = 0.24f * a)
    val mid = palette.sky.copy(alpha = (if (palette.isLight) 0.10f else 0.12f) * a)
    drawCircle(
        Brush.radialGradient(0f to inner, 0.55f to mid, 1f to Color.Transparent, center = Offset(0f, 4f), radius = 58f),
        radius = 58f, center = Offset(0f, 4f),
    )
}

private fun DrawScope.drawRibbon(p: Float, palette: LogoPalette) {
    val s = RIBBON.sample(p)
    if (s.size < 2) return
    val left = ArrayList<Offset>(s.size)
    val right = ArrayList<Offset>(s.size)
    for ((i, pt) in s.withIndex()) {
        val tip = if (i == s.lastIndex && p < 0.99f) 0.55f else 1f
        val w = ribbonWidth(pt.u) * tip
        left += Offset(pt.x + pt.nx * w, pt.y + pt.ny * w)
        right += Offset(pt.x - pt.nx * w, pt.y - pt.ny * w)
    }
    val body = Path().apply {
        moveTo(left[0].x, left[0].y)
        for (i in 1 until left.size) lineTo(left[i].x, left[i].y)
        val tip = s.last()
        quadraticTo(tip.x + tip.tx * TIP_EXTEND, tip.y + tip.ty * TIP_EXTEND, right.last().x, right.last().y)
        for (i in right.size - 2 downTo 0) lineTo(right[i].x, right[i].y)
        val start = s.first()
        quadraticTo(start.x - start.tx * TIP_EXTEND, start.y - start.ty * TIP_EXTEND, left[0].x, left[0].y)
        close()
    }

    // Bóng đổ mềm bên dưới
    translate(0f, 5f) {
        drawPath(body, if (palette.isLight) Color(0x2E4F46E5) else Color(0x7A020617))
    }

    // Thân kính trong mờ
    val fill = if (palette.isLight) {
        Brush.linearGradient(
            0f to Color(0xEBFFFFFF), 0.32f to Color(0x8F818CF8), 0.68f to Color(0x850EA5E9), 1f to Color(0x94EC4899),
            start = Offset(-28f, -42f), end = Offset(32f, 44f),
        )
    } else {
        Brush.linearGradient(
            0f to Color(0x70FFFFFF), 0.35f to Color(0x4D8B93FF), 0.72f to Color(0x4738BDF8), 1f to Color(0x5CEC4899),
            start = Offset(-28f, -42f), end = Offset(32f, 44f),
        )
    }
    drawPath(body, fill)

    // Vệt sáng chéo bên trong (caustic)
    clipPath(body) {
        drawRect(
            Brush.linearGradient(
                0f to Color(0x00FFFFFF), 0.45f to Color(0x5CFFFFFF), 0.55f to Color(0x4D38BDF8), 1f to Color(0x00EC4899),
                start = Offset(-34f, -14f), end = Offset(34f, 24f),
            ),
            topLeft = Offset(-50f, -50f), size = androidx.compose.ui.geometry.Size(100f, 100f),
        )
    }

    // Hai mép tán sắc: trái trắng→xanh trời→chàm, phải trắng→hồng→trắng
    drawEdge(left, Brush.linearGradient(0f to Color.White, 0.5f to palette.sky, 1f to palette.indigo, start = Offset(-30f, -40f), end = Offset(25f, 42f)))
    drawEdge(right, Brush.linearGradient(0f to Color(0xEBFFFFFF), 0.55f to palette.pink, 1f to Color.White, start = Offset(25f, -40f), end = Offset(-28f, 38f)))

    // Sống phản chiếu lệch tâm
    val spine = Path()
    for ((i, pt) in s.withIndex()) {
        val x = pt.x + pt.nx * SPINE_OFFSET
        val y = pt.y + pt.ny * SPINE_OFFSET
        if (i == 0) spine.moveTo(x, y) else spine.lineTo(x, y)
    }
    drawPath(
        spine,
        Brush.linearGradient(0f to Color(0xEBFFFFFF), 0.5f to Color(0x8CE0F2FE), 1f to Color(0x1FFFFFFF), start = Offset(24f, -40f), end = Offset(-24f, 34f)),
        style = Stroke(SPINE_STROKE, cap = StrokeCap.Round),
    )

    if (p > 0.15f) drawTwistLoop(minOf(1f, (p - 0.15f) / 0.35f))
    if (p in 0.02f..0.985f) {
        val tip = s.last()
        drawCometSpark(Offset(tip.x, tip.y), 7.5f, sin(p * PI.toFloat()) * 0.95f + 0.15f)
    }
}

private fun DrawScope.drawEdge(points: List<Offset>, brush: Brush) {
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
    }
    drawPath(path, brush, style = Stroke(RIM_STROKE, cap = StrokeCap.Round))
}

/** Vòng xoắn nhỏ phía trên, tạo cảm giác dải kính xoắn 3D. */
private fun DrawScope.drawTwistLoop(alpha: Float) {
    val loop = Path().apply {
        moveTo(-8f, -32f)
        cubicTo(6f, -46f, 30f, -42f, 32f, -22f)
        cubicTo(22f, -32f, 6f, -34f, -8f, -32f)
        close()
    }
    drawPath(
        loop,
        Brush.linearGradient(0f to Color(0x8CFFFFFF), 1f to Color(0x3838BDF8), start = Offset(-8f, -44f), end = Offset(32f, -20f)),
        alpha = alpha,
    )
    drawPath(loop, Color(0xBFFFFFFF), alpha = alpha, style = Stroke(1.1f))
}
