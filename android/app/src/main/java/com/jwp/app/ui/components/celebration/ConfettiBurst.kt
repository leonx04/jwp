package com.jwp.app.ui.components.celebration

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin
import kotlin.random.Random

/** Số mảnh giấy. */
private const val PARTICLES = 48

/** Thời gian hiệu ứng (mili-giây). */
private const val DURATION_MS = 2_600

private val COLORS = listOf(
    Color(0xFFFF5D73),
    Color(0xFFFFB02E),
    Color(0xFF2FBF8F),
    Color(0xFF4F7CFF),
    Color(0xFFB36BFF),
)

/** Một mảnh giấy: vị trí xuất phát và tốc độ tính theo tỉ lệ khung hình, nên không phụ thuộc kích thước màn hình. */
data class Confetti(
    val x: Float,
    val drift: Float,
    val fall: Float,
    val spin: Float,
    val size: Float,
    val color: Color,
)

/** Sinh các mảnh giấy cố định theo `seed` để hiệu ứng lặp lại được và test được. */
fun makeConfetti(seed: Int, count: Int = PARTICLES): List<Confetti> {
    val random = Random(seed)
    return List(count) {
        Confetti(
            x = random.nextFloat(),
            drift = random.nextFloat() * 0.2f - 0.1f,
            fall = 0.7f + random.nextFloat() * 0.6f,
            spin = random.nextFloat() * 360f,
            size = 0.012f + random.nextFloat() * 0.012f,
            color = COLORS[random.nextInt(COLORS.size)],
        )
    }
}

/** Vị trí (tỉ lệ 0–1) của một mảnh tại thời điểm `t` (0–1): rơi từ phía trên khung hình xuống và đung đưa. */
fun confettiPosition(piece: Confetti, t: Float): Offset {
    val y = -0.05f + piece.fall * t * FALL_RANGE
    val x = piece.x + piece.drift * t + sin(t * SWAY_SPEED + piece.spin) * SWAY
    return Offset(x, y)
}

/** Quãng rơi tối đa (tỉ lệ chiều cao khung) ứng với `fall` = 1: mảnh chậm nhất vẫn rơi khỏi khung hình. */
private const val FALL_RANGE = 1.6f
private const val SWAY_SPEED = 9f
private const val SWAY = 0.015f

/**
 * Hiệu ứng ăn mừng: mưa giấy màu rơi trong vài giây rồi tự hết. Chạy lại mỗi khi `trigger` đổi
 * sang giá trị khác `null`; không chặn thao tác phía dưới.
 */
@Composable
fun ConfettiBurst(trigger: Any?, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(1f) }
    val pieces = remember(trigger) { makeConfetti(trigger.hashCode()) }
    LaunchedEffect(trigger) {
        if (trigger != null) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(DURATION_MS, easing = LinearEasing))
        }
    }
    if (trigger == null || progress.value >= 1f) return
    val t = progress.value
    Canvas(modifier.fillMaxSize()) {
        pieces.forEach { piece ->
            val p = confettiPosition(piece, t)
            val side = piece.size * size.width
            val center = Offset(p.x * size.width, p.y * size.height)
            rotate(degrees = piece.spin + t * SPIN_PER_UNIT, pivot = center) {
                drawRect(
                    color = piece.color.copy(alpha = 1f - t * FADE),
                    topLeft = Offset(center.x - side / 2, center.y - side),
                    size = Size(side, side * 2),
                )
            }
        }
    }
}

private const val SPIN_PER_UNIT = 540f
private const val FADE = 0.6f
