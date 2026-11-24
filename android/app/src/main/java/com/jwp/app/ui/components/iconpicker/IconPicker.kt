package com.jwp.app.ui.components.iconpicker

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.core.images.CustomIconKey
import com.jwp.app.ui.components.iconbadge.CustomIconImage
import com.jwp.app.ui.components.iconbadge.IconBadge
import com.jwp.app.ui.components.iconbadge.rememberCustomIcon
import com.jwp.app.ui.components.iconcatalog.IconEntry
import com.jwp.app.ui.components.iconcatalog.IconGroup
import com.jwp.app.ui.components.iconcatalog.searchIcons
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme

private val CELL = 48.dp

/**
 * Bảng chọn biểu tượng: ô tìm kiếm (không dấu) và lưới theo nhóm.
 * `selected == null` nghĩa là đang dùng biểu tượng mặc định; chạm lại biểu tượng đang chọn để bỏ chọn.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPicker(
    selected: String?,
    preview: ImageVector,
    accent: Color,
    onSelect: (String?) -> Unit,
    /** Có thì hiện nút "Chọn ảnh" (dùng cho ví: logo ngân hàng, ví điện tử...). */
    onPickImage: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = JwpTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val custom = rememberCustomIcon(selected)
        if (custom != null) {
            CustomIconImage(bitmap = custom, size = 48.dp)
        } else {
            IconBadge(icon = preview, color = accent, size = 48.dp)
        }
        JwpButton(
            text = stringResource(if (expanded) R.string.action_done else R.string.icon_change),
            onClick = { expanded = !expanded },
            kind = ButtonKind.TONAL,
        )
    }
    if (onPickImage != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(text = stringResource(R.string.icon_pick_image), onClick = onPickImage, kind = ButtonKind.TONAL)
            if (CustomIconKey.isCustom(selected)) {
                JwpButton(text = stringResource(R.string.icon_remove_image), onClick = { onSelect(null) }, kind = ButtonKind.TONAL)
            }
        }
    }
    if (!expanded) return
    JwpText(text = stringResource(R.string.icon_default_hint), style = JwpTheme.type.caption, color = colors.textMuted)
    var query by remember { mutableStateOf("") }
    // Ví: logo ngân hàng / ví điện tử đóng gói sẵn, lọc theo cùng ô tìm kiếm
    if (onPickImage != null) BankLogoGrid(query = query, selected = selected, onSelect = onSelect)
    val results = remember(query) { searchIcons(query) }

    JwpTextField(
        label = stringResource(R.string.icon_search),
        value = query,
        onValueChange = { query = it },
    )
    if (results.isEmpty()) {
        JwpText(text = stringResource(R.string.icon_none_found), color = colors.textMuted)
        return
    }
    val grouped = remember(results) { results.groupBy { it.group } }
    IconGroup.entries.forEach { group ->
        val entries = grouped[group] ?: return@forEach
        JwpText(
            text = stringResource(group.labelRes),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            entries.forEach { entry ->
                IconCell(
                    entry = entry,
                    selected = entry.key == selected,
                    accent = accent,
                    onClick = { onSelect(if (entry.key == selected) null else entry.key); expanded = false },
                )
            }
        }
    }
}

@Composable
private fun IconCell(entry: IconEntry, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    Box(
        modifier = Modifier
            .size(CELL)
            .background(if (selected) accent else colors.surfaceAlt, CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = entry.vector,
            contentDescription = entry.key,
            colorFilter = ColorFilter.tint(if (selected) colors.onAccent else colors.text),
            modifier = Modifier.size(24.dp),
        )
    }
}
