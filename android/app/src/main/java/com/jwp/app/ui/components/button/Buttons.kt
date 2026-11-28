package com.jwp.app.ui.components.button

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme

/** Kiểu nút. */
enum class ButtonKind { PRIMARY, TONAL, DANGER }

/** Nút bấm có hiệu ứng co nhẹ khi nhấn (chỉ dùng transform nên không gây đo lại bố cục). */
@Composable
fun JwpButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    enabled: Boolean = true,
) {
    val colors = JwpTheme.colors
    val (background, content) = when (kind) {
        ButtonKind.PRIMARY -> colors.accent to colors.onAccent
        ButtonKind.TONAL -> colors.surface to colors.text
        ButtonKind.DANGER -> colors.expense.copy(alpha = 0.14f) to colors.expense
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "buttonScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.55f)
            .background(background, RoundedCornerShape(Dimens.RadiusMedium))
            // Nút phụ cùng màu thẻ: có viền thì nằm trên thẻ vẫn thấy là nút
            .then(
                if (kind == ButtonKind.TONAL) Modifier.border(1.dp, colors.border, RoundedCornerShape(Dimens.RadiusMedium))
                else Modifier,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .defaultMinSize(minHeight = Dimens.MinTouchTarget)
            .padding(PaddingValues(horizontal = 20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        JwpText(text = text, style = JwpTheme.type.bodyStrong, color = content)
    }
}

/** Chữ bấm được, không nền (vd. "Xem tất cả"). */
@Composable
fun JwpTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    JwpText(
        text = text,
        style = JwpTheme.type.bodyMedium,
        color = JwpTheme.colors.accent,
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
    )
}

/** Chip chọn một giá trị. */
@Composable
fun JwpChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = JwpTheme.colors
    val background: Color = if (selected) colors.accent else colors.surfaceAlt
    val content: Color = if (selected) colors.onAccent else colors.text
    Box(
        modifier = modifier
            .background(background, RoundedCornerShape(percent = 50))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        JwpText(
            text = text,
            style = if (selected) JwpTheme.type.bodyStrong else JwpTheme.type.body,
            color = content,
        )
    }
}
