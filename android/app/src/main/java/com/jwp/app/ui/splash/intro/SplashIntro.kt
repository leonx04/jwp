package com.jwp.app.ui.splash.intro

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.jwp.app.R
import com.jwp.app.ui.splash.logo.LogoPalette
import com.jwp.app.ui.splash.logo.OrbPose
import com.jwp.app.ui.splash.logo.drawGlassRibbonLogo
import com.jwp.app.ui.splash.timeline.EaseGravity
import com.jwp.app.ui.splash.timeline.EaseOutExpo
import com.jwp.app.ui.splash.timeline.EaseRipple
import com.jwp.app.ui.splash.timeline.EaseStd
import com.jwp.app.ui.splash.timeline.SplashTimes
import com.jwp.app.ui.splash.timeline.clamp01
import com.jwp.app.ui.splash.timeline.dampedSpring
import com.jwp.app.ui.splash.timeline.easeOutQuart
import com.jwp.app.ui.splash.timeline.mix
import com.jwp.app.ui.splash.timeline.progress
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.typography.BeVietnamPro
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Bề rộng chuẩn (px logic) mà bản demo thiết kế; mọi kích thước dưới đây nhân theo `width / DESIGN_WIDTH`. */
private const val DESIGN_WIDTH = 330f
private const val LOGO_SCALE = 1.28f
private const val CENTER_Y = 0.445f
private const val ORB_LOCAL_X = -4f
private const val ORB_LOCAL_Y = 12f
private const val DROP_HEIGHT = 175f
private const val WORDMARK_SIZE = 0.086f
private const val WORDMARK_OFFSET = 0.275f
private const val DOCK_X = 0.14f
private const val DOCK_Y = 0.075f
private const val DOCK_SCALE = 0.28f
private const val HAPTIC_MS = 300f

/**
 * Hiệu ứng mở app (~1,6 giây): viên ngọc rơi, chạm kính gợn sóng, chữ J tự vẽ, chữ JWP hiện ra,
 * rồi logo bay lên góc và aurora tan vào màn Hôm nay. Chạm để bỏ qua; bật "giảm chuyển động"
 * thì chỉ hiện logo tĩnh 0,35 giây. Vẽ hoàn toàn ở bước draw: thời gian chỉ đọc trong Canvas
 * nên không compose lại.
 */
@Composable
fun SplashIntro(onFinished: () -> Unit) {
    val reduced = rememberReducedMotion()
    val total = if (reduced) SplashTimes.REDUCED_TOTAL else SplashTimes.TOTAL
    val time = remember { Animatable(0f) }
    val skip = remember { Animatable(1f) }
    var skipping by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(reduced) {
        time.animateTo(total, tween(total.toInt(), easing = LinearEasing))
        onFinished()
    }
    if (!reduced) {
        LaunchedEffect(Unit) {
            delay(HAPTIC_MS.toLong())
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    LaunchedEffect(skipping) {
        if (skipping) {
            skip.animateTo(0f, tween(SplashTimes.SKIP_FADE.toInt(), easing = LinearEasing))
            onFinished()
        }
    }

    val colors = JwpTheme.colors
    val palette = remember(colors.isDark) {
        if (colors.isDark) LogoPalette(false, Color(0xFF8B93FF), Color(0xFF38BDF8))
        else LogoPalette(true, Color(0xFF4F46E5), Color(0xFF0EA5E9))
    }
    val measurer = rememberTextMeasurer()
    val word = stringResource(R.string.app_name)
    val textColor = colors.text
    val base = colors.background

    Box(
        Modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { skipping = true },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            val master = skip.value
            if (reduced) drawReduced(t, master, base, palette, measurer, word, textColor)
            else drawFull(t, master, base, palette, measurer, word, textColor)
        }
    }
}

/** Kiểm tra người dùng đã tắt hoạt ảnh hệ thống (scale = 0) hay chưa. */
@Composable
private fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

private fun DrawScope.drawReduced(
    t: Float, master: Float, base: Color, palette: LogoPalette,
    measurer: TextMeasurer, word: String, textColor: Color,
) {
    val fadeIn = clamp01(t / 160f)
    val fadeOut = if (t > 230f) 1f - clamp01((t - 230f) / 120f) else 1f
    val alpha = fadeIn * fadeOut * master
    if (alpha <= 0.005f) return
    drawRect(base, alpha = fadeOut * master)
    drawAurora(alpha * 0.85f, palette, base, 0f)
    val k = size.width / DESIGN_WIDTH
    withTransform({
        translate(size.width * 0.5f, size.height * CENTER_Y)
        scale(k * LOGO_SCALE, k * LOGO_SCALE, Offset.Zero)
    }) { drawGlassRibbonLogo(1f, palette, OrbPose(alpha = alpha)) }
    drawWordmark(measurer, word, textColor, alpha, size.width * 0.01f, size.height * CENTER_Y + size.width * WORDMARK_OFFSET)
}

private fun DrawScope.drawFull(
    t: Float, master: Float, base: Color, palette: LogoPalette,
    measurer: TextMeasurer, word: String, textColor: Color,
) {
    val w = size.width
    val k = w / DESIGN_WIDTH
    val baseScale = k * LOGO_SCALE
    val cx = w * 0.5f
    val cy = size.height * CENTER_Y
    val impact = Offset(cx + ORB_LOCAL_X * baseScale, cy + ORB_LOCAL_Y * baseScale)

    val dockT = EaseStd.transform(progress(t, SplashTimes.DOCK_START, SplashTimes.DOCK_LEN))
    val bgFade = (1f - EaseStd.transform(progress(t, SplashTimes.BG_FADE_START, SplashTimes.BG_FADE_LEN))) * master

    if (bgFade > 0.004f) {
        drawRect(base, alpha = bgFade)
        drawAurora(easeOutQuart(t / 340f) * bgFade, palette, base, t * 0.0012f)
    }
    if (t >= SplashTimes.RIPPLE1_START && bgFade > 0.01f) {
        drawRipple(progress(t, SplashTimes.RIPPLE1_START, SplashTimes.RIPPLE1_LEN), impact, k, 0.78f, bgFade, palette.sky, Color.White, 8f, 2.2f, 0.62f, 1.5f)
        drawRipple(progress(t, SplashTimes.RIPPLE2_START, SplashTimes.RIPPLE2_LEN), impact, k, 0.72f, bgFade, palette.pink, Color(0xFFFBCFE8), 6.5f, 1.6f, 0.56f, 1f)
    }

    // Viên ngọc rơi (0–300ms) rồi bẹt và nảy lên (từ 300ms)
    var offsetY = 0f
    var sx = 1f
    var sy = 1f
    var orbAlpha = 1f
    var dip = 0f
    if (t < SplashTimes.DROP_END) {
        val f = clamp01(t / SplashTimes.DROP_END)
        offsetY = mix(-DROP_HEIGHT, 0f, EaseGravity.transform(f))
        val v = f.pow(1.25f)
        sx = mix(0.96f, 0.84f, v)
        sy = mix(1.04f, 1.24f, v)
        orbAlpha = clamp01(t / 95f)
        drawFallTrail(impact, offsetY * baseScale, v, k, orbAlpha * 0.65f * master)
    } else {
        val sp = dampedSpring((t - SplashTimes.DROP_END) / 1000f)
        sx = 1f + 0.28f * sp
        sy = 1f - 0.26f * sp
        dip = 5.5f * sp * k
    }

    // Logo bay theo cung bậc hai lên góc trên trái
    val drawP = if (t < SplashTimes.DRAW_START) 0f
    else EaseOutExpo.transform(progress(t, SplashTimes.DRAW_START, SplashTimes.DRAW_END - SplashTimes.DRAW_START))
    val dockX = w * DOCK_X
    val dockY = size.height * DOCK_Y
    val ctrlX = mix(cx, dockX, 0.25f) - w * 0.16f
    val ctrlY = mix(cy, dockY, 0.68f)
    val u = 1f - dockT
    val curX = u * u * cx + 2f * u * dockT * ctrlX + dockT * dockT * dockX
    val curY = u * u * (cy + dip) + 2f * u * dockT * ctrlY + dockT * dockT * dockY
    val curScale = mix(baseScale, DOCK_SCALE * k, dockT)
    val logoAlpha = (1f - progress(t, SplashTimes.LOGO_FADE_START, SplashTimes.LOGO_FADE_LEN)) * master
    if (logoAlpha > 0.005f) {
        withTransform({
            translate(curX, curY)
            scale(curScale, curScale, Offset.Zero)
        }) {
            drawGlassRibbonLogo(drawP, palette, OrbPose(offsetY, orbAlpha * logoAlpha, sx, sy))
        }
    }

    // Chữ JWP: hiện 720–1120ms (rơi lên, giãn chữ co lại), tan đi 1180–1320ms
    if (t in SplashTimes.WORD_START..(SplashTimes.WORD_OUT_START + SplashTimes.WORD_OUT)) {
        val wIn = EaseOutExpo.transform(progress(t, SplashTimes.WORD_START, SplashTimes.WORD_IN))
        val wOut = 1f - progress(t, SplashTimes.WORD_OUT_START, SplashTimes.WORD_OUT)
        val tracking = mix(12f, 3f, wIn) * k
        val rise = mix(12f, 0f, wIn) * k
        drawWordmark(measurer, word, textColor, wIn * wOut * master, tracking, cy + w * WORDMARK_OFFSET + rise)
    }
}

/** Ba quầng aurora (chàm, xanh trời, hồng) trôi nhẹ theo `phase`. */
private fun DrawScope.drawAurora(alpha: Float, palette: LogoPalette, base: Color, phase: Float) {
    if (alpha <= 0.005f) return
    val w = size.width
    val h = size.height
    val maxD = maxOf(w, h)
    val dx = sin(phase) * w * 0.04f
    val dy = cos(phase * 0.8f) * h * 0.03f
    val a = alpha * (if (palette.isLight) 0.72f else 0.92f)
    fun blob(color: Color, at: Offset, radius: Float) {
        drawRect(
            Brush.radialGradient(
                listOf(color.copy(alpha = color.alpha * a), color.copy(alpha = 0f)), center = at, radius = radius,
            ),
        )
    }
    blob(palette.indigo.copy(alpha = if (palette.isLight) 0.34f else 0.44f), Offset(w * 0.28f + dx, h * 0.25f + dy), maxD * 0.62f)
    blob(palette.sky.copy(alpha = if (palette.isLight) 0.30f else 0.36f), Offset(w * 0.84f - dx, h * 0.50f - dy), maxD * 0.56f)
    blob(palette.pink.copy(alpha = if (palette.isLight) 0.24f else 0.34f), Offset(w * 0.20f + dy, h * 0.78f - dx), maxD * 0.52f)
}

/** Vòng sóng kính toả ra từ chỗ viên ngọc chạm: một vòng màu dày mờ + một vòng trắng mảnh sắc nét. */
private fun DrawScope.drawRipple(
    raw: Float, at: Offset, k: Float, strength: Float, fade: Float,
    glow: Color, rim: Color, glowW: Float, rimW: Float, glowShare: Float, rimInset: Float,
) {
    if (raw <= 0f || raw >= 1f) return
    val e = EaseRipple.transform(raw)
    val radius = mix(12f, size.width * 0.62f, e)
    val a = (1f - raw).pow(1.8f) * strength * fade
    drawCircle(glow, radius, at, alpha = a * glowShare, style = Stroke(mix(glowW, 1.5f, e) * k))
    drawCircle(rim, radius - rimInset, at, alpha = a * 0.85f, style = Stroke(mix(rimW, 0.6f, e) * k))
}

/** Vệt sáng phía sau viên ngọc đang rơi, dài ra theo vận tốc. */
private fun DrawScope.drawFallTrail(impact: Offset, headOffset: Float, v: Float, k: Float, alpha: Float) {
    val head = impact.y + headOffset
    val len = mix(16f, 78f, v) * k
    drawLine(
        Brush.verticalGradient(
            0f to Color(0x00EC4899), 0.55f to Color(0x5938BDF8), 1f to Color(0xD9FFFFFF),
            startY = head - len, endY = head,
        ),
        Offset(impact.x, head - len), Offset(impact.x, head - 4f * k),
        strokeWidth = 7.5f * k, cap = StrokeCap.Round, alpha = alpha,
    )
}

/** Vẽ chữ JWP ở giữa ngang, đường chữ `centerY`, giãn chữ `tracking` px. */
private fun DrawScope.drawWordmark(
    measurer: TextMeasurer, word: String, color: Color, alpha: Float, tracking: Float, centerY: Float,
) {
    if (alpha <= 0.01f) return
    val style = TextStyle(
        fontFamily = BeVietnamPro,
        fontWeight = FontWeight.ExtraBold,
        fontSize = (size.width * WORDMARK_SIZE / fontScale / density).sp,
        letterSpacing = (tracking / fontScale / density).sp,
        color = color.copy(alpha = alpha),
    )
    val layout = measurer.measure(word, style)
    drawText(layout, topLeft = Offset((size.width - layout.size.width) / 2f, centerY - layout.size.height / 2f))
}
