/*
 * Cấu trúc ba lớp (thanh nền kính, lớp biểu tượng ẩn, viên thấu kính) dựa trên "LiquidBottomTabs.kt"
 * của dự án AndroidLiquidGlass (Kyant0), Apache License 2.0.
 * https://github.com/Kyant0/AndroidLiquidGlass
 */
package com.jwp.app.ui.glass.tabbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.jwp.app.feature.shell.navigation.AppTab
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.glass.gesture.DampedDragAnimation
import com.jwp.app.ui.glass.gesture.InteractiveHighlight
import com.jwp.app.ui.glass.surface.currentBackdrop
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private val INNER_PADDING = 4.dp
private val INDICATOR_HEIGHT = 56.dp

/** Viên chọn phồng lên bao nhiêu lần khi chạm (78dp / 56dp). */
private const val PRESSED_SCALE = 78f / 56f

/** Biểu tượng phóng to thêm bao nhiêu khi viên chọn đang bị nhấn. */
private const val PRESSED_ICON_SCALE = 1.2f

/** Cả thanh dịch tối đa bao nhiêu dp theo hướng kéo (hiệu ứng "kéo giãn" nhẹ). */
private val PANEL_STRETCH = 4.dp

private const val LENS_HEIGHT_DP = 24f
private const val LENS_AMOUNT_DP = 24f
private const val INDICATOR_LENS_HEIGHT_DP = 10f
private const val INDICATOR_LENS_AMOUNT_DP = 14f
private const val INDICATOR_SURFACE_ALPHA = 0.1f
private const val INDICATOR_PRESSED_DARKEN = 0.03f
private const val VELOCITY_DIVISOR = 10f
private const val VELOCITY_X_STRETCH = 0.75f
private const val VELOCITY_Y_STRETCH = 0.25f
private const val VELOCITY_LIMIT = 0.2f

/** Hệ số phóng biểu tượng trong tab, đổi theo độ nhấn của viên chọn. */
private val LocalTabIconScale = staticCompositionLocalOf { { 1f } }

/**
 * Thanh tab kính lỏng. Ba lớp chồng lên nhau:
 * 1. Thanh kính nền (làm mờ + khúc xạ) chứa các tab thường.
 * 2. Một bản sao của các tab tô màu nhấn, ẩn đi, chỉ để viên chọn "nhìn xuyên qua".
 * 3. Viên thấu kính: khi chạm hoặc kéo, nó phồng lên, bẻ cong và phóng đại các biểu tượng
 *    màu nhấn bên dưới, co giãn theo vận tốc kéo. Thả ra thì spring kéo về đúng tab.
 */
@Composable
fun GlassTabBar(
    tabs: List<AppTab>,
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = currentBackdrop
    val colors = JwpTheme.colors
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestTabs by rememberUpdatedState(tabs)

    if (backdrop == null) {
        // Chưa có lớp nền để làm mờ: vẽ thanh phẳng dùng được.
        Row(modifier.fillMaxWidth().height(Dimens.TabBarHeight).padding(INNER_PADDING)) {
            tabs.forEachIndexed { index, tab ->
                TabItem(
                    tab = tab,
                    tint = if (index == selectedIndex) colors.accent else colors.textMuted,
                    onClick = { onSelect(tab) },
                )
            }
        }
        return
    }

    val containerColor = colors.glassTint
    val accentColor = colors.accent
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val tabsCount = tabs.size
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - INNER_PADDING.toPx() * 2) / tabsCount
        }
        val latestTabWidth by rememberUpdatedState(tabWidth)

        // Cả thanh nhích nhẹ theo hướng kéo rồi bật về
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) { PANEL_STRETCH.toPx() * fraction.sign * EaseOut.transform(abs(fraction)) }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val scope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(selectedIndex) }
        LaunchedEffect(selectedIndex) { currentIndex = selectedIndex }

        val drag = remember(scope, tabsCount) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = PRESSED_SCALE,
                onDragStarted = {},
                onDragStopped = {
                    val target = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = target
                    animateToValue(target.toFloat())
                    scope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / latestTabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat()),
                    )
                    scope.launch { offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x) }
                },
            )
        }
        LaunchedEffect(drag) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    drag.animateToValue(index.toFloat())
                    latestTabs.getOrNull(index)?.let { latestOnSelect(it) }
                }
        }

        val highlight = remember(scope) {
            InteractiveHighlight(
                animationScope = scope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (drag.value + 0.5f) * latestTabWidth + panelOffset
                        else size.width - (drag.value + 0.5f) * latestTabWidth + panelOffset,
                        size.height / 2f,
                    )
                },
            )
        }

        // Lớp 1: thanh kính nền
        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(LENS_HEIGHT_DP.dp.toPx(), LENS_AMOUNT_DP.dp.toPx())
                    },
                    layerBlock = {
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, drag.pressProgress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
                .then(highlight.modifier)
                .height(Dimens.TabBarHeight)
                .fillMaxWidth()
                .padding(INNER_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalTabIconScale provides { lerp(1f, PRESSED_ICON_SCALE, drag.pressProgress) },
            ) {
                tabs.forEachIndexed { index, tab ->
                    TabItem(
                        tab = tab,
                        tint = if (index == selectedIndex) accentColor else colors.textMuted,
                        onClick = { currentIndex = index },
                    )
                }
            }
        }

        // Lớp 2: bản sao tô màu nhấn, ẩn đi; viên thấu kính sẽ "nhìn xuyên" qua nó
        CompositionLocalProvider(
            LocalTabIconScale provides { lerp(1f, PRESSED_ICON_SCALE, drag.pressProgress) },
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = drag.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(LENS_HEIGHT_DP.dp.toPx() * progress, LENS_AMOUNT_DP.dp.toPx() * progress)
                        },
                        highlight = { Highlight.Default.copy(alpha = drag.pressProgress) },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .then(highlight.modifier)
                    .height(INDICATOR_HEIGHT)
                    .fillMaxWidth()
                    .padding(horizontal = INNER_PADDING)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab -> TabItem(tab = tab, tint = accentColor, onClick = null) }
            }
        }

        // Lớp 3: viên thấu kính
        androidx.compose.foundation.layout.Box(
            Modifier
                .padding(horizontal = INNER_PADDING)
                .graphicsLayer {
                    translationX =
                        if (isLtr) drag.value * tabWidth + panelOffset
                        else size.width - (drag.value + 1f) * tabWidth + panelOffset
                }
                .then(highlight.gestureModifier)
                .then(drag.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = drag.pressProgress
                        lens(
                            INDICATOR_LENS_HEIGHT_DP.dp.toPx() * progress,
                            INDICATOR_LENS_AMOUNT_DP.dp.toPx() * progress,
                            chromaticAberration = true,
                        )
                    },
                    highlight = { Highlight.Default.copy(alpha = drag.pressProgress) },
                    shadow = { Shadow(alpha = drag.pressProgress) },
                    innerShadow = {
                        val progress = drag.pressProgress
                        InnerShadow(radius = 8f.dp * progress, alpha = progress)
                    },
                    layerBlock = {
                        scaleX = drag.scaleX
                        scaleY = drag.scaleY
                        val velocity = drag.velocity / VELOCITY_DIVISOR
                        scaleX /= 1f - (velocity * VELOCITY_X_STRETCH).fastCoerceIn(-VELOCITY_LIMIT, VELOCITY_LIMIT)
                        scaleY *= 1f - (velocity * VELOCITY_Y_STRETCH).fastCoerceIn(-VELOCITY_LIMIT, VELOCITY_LIMIT)
                    },
                    onDrawSurface = {
                        val progress = drag.pressProgress
                        val tint = if (colors.isDark) Color.White else Color.Black
                        drawRect(tint.copy(INDICATOR_SURFACE_ALPHA), alpha = 1f - progress)
                        drawRect(Color.Black.copy(alpha = INDICATOR_PRESSED_DARKEN * progress))
                    },
                )
                .height(INDICATOR_HEIGHT)
                .fillMaxWidth(1f / tabsCount),
        )
    }
}

/** Một tab: biểu tượng + nhãn. `onClick = null` cho bản sao ẩn (không nhận chạm). */
@Composable
private fun RowScope.TabItem(tab: AppTab, tint: Color, onClick: (() -> Unit)?) {
    val scale = LocalTabIconScale.current
    Column(
        modifier = Modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        JwpIconView(icon = tab.icon, tint = tint)
        JwpText(text = stringResource(tab.titleRes), style = JwpTheme.type.label, color = tint, maxLines = 1)
    }
}
