package com.jwp.app.ui.components.segmented

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

/** Một lựa chọn trong [SegmentedControl]. `accent` đổi màu chữ khi đang chọn (vd. xanh cho thu). */
data class SegmentOption<T>(val value: T, val label: String, val accent: Color? = null)

/** Chọn một trong vài giá trị, các ô chia đều chiều ngang. */
@Composable
fun <T> SegmentedControl(
    options: List<SegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = JwpTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
            .padding(4.dp),
    ) {
        options.forEach { option ->
            Segment(
                option = option,
                isSelected = option.value == selected,
                onClick = { onSelect(option.value) },
            )
        }
    }
}

@Composable
private fun <T> RowScope.Segment(option: SegmentOption<T>, isSelected: Boolean, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val textColor = when {
        !isSelected -> colors.textMuted
        option.accent != null -> option.accent
        else -> colors.text
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .background(
                if (isSelected) colors.surface else Color.Transparent,
                RoundedCornerShape(11.dp),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        JwpText(
            text = option.label,
            style = if (isSelected) JwpTheme.type.bodyStrong else JwpTheme.type.bodyMedium,
            color = textColor,
        )
    }
}
