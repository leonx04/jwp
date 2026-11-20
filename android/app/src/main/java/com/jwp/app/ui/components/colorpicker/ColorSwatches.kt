package com.jwp.app.ui.components.colorpicker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.palette.ENTITY_COLORS
import com.jwp.app.ui.theme.palette.parseHexColor

private val SWATCH_SIZE = 36.dp
private val SELECTED_RING = 3.dp

/** Hàng ô màu để chọn màu cho ví / danh mục. `selected` là `#rrggbb` hoặc `null` (chưa chọn). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSwatches(
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ENTITY_COLORS.forEach { hex ->
            val color = parseHexColor(hex) ?: return@forEach
            val isSelected = hex.equals(selected, ignoreCase = true)
            Box(
                Modifier
                    .size(SWATCH_SIZE)
                    .background(color, CircleShape)
                    .then(
                        if (isSelected) {
                            Modifier.border(BorderStroke(SELECTED_RING, JwpTheme.colors.text), CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(role = Role.RadioButton) { onSelect(hex) },
            )
        }
    }
}
