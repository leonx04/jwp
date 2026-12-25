package com.jwp.app.feature.settings.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

@Composable
internal fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JwpText(
            text = title,
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
            modifier = Modifier.padding(start = 4.dp),
        )
        JwpCard { content() }
    }
}

/** Hàng bấm để mở một màn hình khác, có mũi tên bên phải. */
@Composable
internal fun NavigationRow(title: String, hint: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium)
            JwpText(text = hint, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        }
        JwpIconView(icon = JwpIcon.CHEVRON_RIGHT, tint = JwpTheme.colors.textMuted)
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium)
            JwpText(text = hint, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        }
        JwpSwitch(checked = checked)
    }
}

/** Công tắc: nút tròn trượt trong rãnh; chỉ hiển thị, bấm xử lý ở hàng cha. */
@Composable
internal fun JwpSwitch(checked: Boolean) {
    val colors = JwpTheme.colors
    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 32.dp)
            .background(if (checked) colors.accent else colors.surfaceAlt, CircleShape)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(26.dp).background(androidx.compose.ui.graphics.Color.White, CircleShape))
    }
}

/** Nhãn nhỏ chia nhóm công tắc trong một khối cài đặt. */
@Composable
internal fun SubHeading(text: String) {
    JwpText(
        text = text,
        style = JwpTheme.type.label,
        color = JwpTheme.colors.textMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
    )
}
