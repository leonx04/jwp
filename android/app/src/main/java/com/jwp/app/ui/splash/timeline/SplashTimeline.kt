package com.jwp.app.ui.splash.timeline

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.util.lerp
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Các mốc thời gian (ms) của hiệu ứng mở app, khớp bản demo Motion Studio. */
object SplashTimes {
    /** Tổng thời lượng đầy đủ. */
    const val TOTAL = 1600f

    /** Tổng thời lượng khi người dùng bật "giảm chuyển động": chỉ hiện logo tĩnh rồi mờ đi. */
    const val REDUCED_TOTAL = 350f

    /** Thời gian mờ nhanh khi chạm để bỏ qua. */
    const val SKIP_FADE = 180f

    const val DROP_END = 300f
    const val DRAW_START = 420f
    const val DRAW_END = 920f
    const val WORD_START = 720f
    const val WORD_IN = 400f
    const val WORD_OUT_START = 1180f
    const val WORD_OUT = 140f
    const val RIPPLE1_START = 300f
    const val RIPPLE1_LEN = 580f
    const val RIPPLE2_START = 350f
    const val RIPPLE2_LEN = 600f
    const val DOCK_START = 1180f
    const val DOCK_LEN = 420f
    const val BG_FADE_START = 1220f
    const val BG_FADE_LEN = 360f
    const val LOGO_FADE_START = 1450f
    const val LOGO_FADE_LEN = 150f
}

val EaseGravity = CubicBezierEasing(0.55f, 0.055f, 0.675f, 0.19f)
val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
val EaseRipple = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)
val EaseStd = CubicBezierEasing(0.40f, 0f, 0.20f, 1f)

/** Đưa `v` về đoạn 0..1. */
fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

/** Tiến độ 0..1 của `t` trong đoạn bắt đầu ở `start`, dài `len` (ms). */
fun progress(t: Float, start: Float, len: Float): Float = clamp01((t - start) / len)

/** Ease-out bậc bốn, dùng cho quầng aurora nở ra. */
fun easeOutQuart(t: Float): Float {
    val u = 1f - clamp01(t)
    return 1f - u * u * u * u
}

/**
 * Dao động lò xo tắt dần ở dạng công thức đóng (không giữ trạng thái), nên kéo thời gian tới đâu
 * cũng ra đúng một giá trị. 1 lúc chạm, rồi dao động quanh 0.
 */
fun dampedSpring(elapsedSec: Float, dampingRatio: Float = 0.42f, stiffness: Float = 420f): Float {
    if (elapsedSec <= 0f) return 1f
    val omega = sqrt(stiffness)
    val omegaD = omega * sqrt(1f - dampingRatio * dampingRatio)
    val decay = exp(-dampingRatio * omega * elapsedSec)
    return decay * (cos(omegaD * elapsedSec) + dampingRatio * omega / omegaD * sin(omegaD * elapsedSec))
}

/** Nội suy tuyến tính, đặt ở đây để các file hoạt ảnh không phải import `androidx.compose.ui.util`. */
fun mix(a: Float, b: Float, t: Float): Float = lerp(a, b, t)
