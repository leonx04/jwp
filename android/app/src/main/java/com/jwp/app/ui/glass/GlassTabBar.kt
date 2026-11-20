package com.jwp.app.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jwp.app.feature.shell.AppTab
import com.jwp.app.ui.components.JwpIconView
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.theme.Dimens
import com.jwp.app.ui.theme.JwpTheme
import kotlin.math.roundToInt

private val INNER_PADDING = 6.dp

/**
 * Thanh tab nổi bằng kính. Viên chọn trượt bằng spring và chỉ dùng offset ở bước bố trí
 * (không làm compose lại), nên đổi tab liên tục vẫn mượt: mỗi lần bấm chỉ đổi đích của spring
 * và viên chọn giữ nguyên đà.
 */
@Composable
fun GlassTabBar(
    tabs: List<AppTab>,
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = JwpTheme.colors
    val shape = RoundedCornerShape(Dimens.TabBarHeight / 2)
    val position by animateFloatAsState(
        targetValue = tabs.indexOf(selected).toFloat(),
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "tabLens",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.TabBarHeight)
            .glass(shape, GlassStyles.Floating),
    ) {
        val tabWidth = (maxWidth - INNER_PADDING * 2) / tabs.size
        Box(
            Modifier
                .padding(INNER_PADDING)
                .offset { IntOffset((position * tabWidth.roundToPx()).roundToInt(), 0) }
                .width(tabWidth)
                .fillMaxHeight()
                .background(colors.glassLens, RoundedCornerShape((Dimens.TabBarHeight - INNER_PADDING * 2) / 2)),
        )
        Row(Modifier.padding(INNER_PADDING).fillMaxHeight()) {
            tabs.forEach { tab ->
                TabItem(
                    tab = tab,
                    isSelected = tab == selected,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.width(tabWidth),
                )
            }
        }
    }
}

@Composable
private fun TabItem(tab: AppTab, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = JwpTheme.colors
    val tint by animateColorAsState(
        targetValue = if (isSelected) colors.accent else colors.textMuted,
        label = "tabTint",
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = isSelected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        JwpIconView(icon = tab.icon, tint = tint)
        JwpText(
            text = stringResource(tab.titleRes),
            style = JwpTheme.type.label,
            color = tint,
            maxLines = 1,
        )
    }
}
