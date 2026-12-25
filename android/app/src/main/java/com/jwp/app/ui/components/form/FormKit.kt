package com.jwp.app.ui.components.form

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/*
 * Bộ thành phần chung cho form và danh sách. Quy ước dùng:
 * - chọn một trong nhiều → [ChoiceField]; bật / tắt → [SwitchRow]; vài lựa chọn ngắn → JwpChip;
 * - tuỳ chọn hiếm dùng → [CollapsibleSection]; kết quả cấu hình → [SummaryLine].
 */

/** Tiêu đề nhóm trong form hoặc trong danh sách; `action` là chữ bấm được ở bên phải. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, danger: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        JwpText(
            text = title,
            style = JwpTheme.type.heading,
            color = if (danger) JwpTheme.colors.expense else JwpTheme.colors.text,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** Nhãn nhỏ phía trên một nhóm điều khiển. */
@Composable
fun FieldLabel(text: String) {
    JwpText(text = text, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
}

/** Dòng tóm tắt kết quả cấu hình ("Mỗi tháng, ngày 5 · 800.000đ"). */
@Composable
fun SummaryLine(text: String, modifier: Modifier = Modifier) {
    val colors = JwpTheme.colors
    JwpText(
        text = text,
        style = JwpTheme.type.caption,
        color = colors.accent,
        modifier = modifier
            .fillMaxWidth()
            .background(colors.accent.copy(alpha = 0.10f), RoundedCornerShape(Dimens.RadiusSmall))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** Hàng bật / tắt có mô tả ngắn. Thay cho chip dùng làm công tắc. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, hint: String? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(JwpTheme.colors.surfaceAlt, RoundedCornerShape(Dimens.RadiusSmall))
            .clickable(role = Role.Switch) { onChange(!checked) }
            .defaultMinSize(minHeight = Dimens.MinTouchTarget)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium)
            hint?.let { JwpText(text = it, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted) }
        }
        SwitchKnob(checked)
    }
}

/** Rãnh + nút tròn; chỉ hiển thị, bấm xử lý ở hàng cha. */
@Composable
fun SwitchKnob(checked: Boolean) {
    val colors = JwpTheme.colors
    Box(
        Modifier
            .size(width = 52.dp, height = 32.dp)
            .background(if (checked) colors.accent else colors.border, CircleShape)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(26.dp).background(colors.onAccent, CircleShape))
    }
}

/** Nhóm gập lại, mặc định đóng. Dùng cho các tuỳ chọn kỹ thuật hiếm khi đổi. */
@Composable
fun CollapsibleSection(
    title: String,
    modifier: Modifier = Modifier,
    startOpen: Boolean = false,
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .defaultMinSize(minHeight = Dimens.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium, color = JwpTheme.colors.accent, modifier = Modifier.weight(1f))
            JwpIconView(icon = if (open) JwpIcon.UP else JwpIcon.DOWN, tint = JwpTheme.colors.accent, contentDescription = null)
        }
        AnimatedVisibility(visible = open) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

/**
 * Ô chọn một giá trị trong danh sách dài (ví, danh mục): gập lại chỉ hiện giá trị đang chọn,
 * chạm để mở ra các lựa chọn. Chọn xong tự gập lại.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceField(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = JwpTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surfaceAlt, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { open = !open }
                .defaultMinSize(minHeight = Dimens.MinTouchTarget)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JwpText(text = selectedText, style = JwpTheme.type.body, modifier = Modifier.weight(1f), maxLines = 1)
            JwpIconView(icon = if (open) JwpIcon.UP else JwpIcon.DOWN, tint = colors.textMuted, contentDescription = null)
        }
        AnimatedVisibility(visible = open) {
            ChipRow(
                items = options,
                isSelected = { it.first == selected },
                text = { it.second },
                onClick = { onSelect(it.first); open = false },
            )
        }
    }
}

/** Hàng chip chọn một: xuống dòng khi hết chỗ. Mỗi chip lấy chữ từ [text]; chip đang chọn theo [isSelected]. */
@Composable
fun <T> ChipRow(
    items: List<T>,
    isSelected: (T) -> Boolean,
    text: @Composable (T) -> String,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            JwpChip(text = text(item), selected = isSelected(item), onClick = { onClick(item) })
        }
    }
}

/** Hàng danh sách chuẩn: tên + dòng phụ bên trái, giá trị bên phải. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleDanger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val colors = JwpTheme.colors
    val base = modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
    Row(
        modifier = (if (onClick != null) base.clickable(role = Role.Button, onClick = onClick) else base)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium, maxLines = 1)
            subtitle?.let {
                JwpText(
                    text = it,
                    style = JwpTheme.type.caption,
                    color = if (subtitleDanger) colors.expense else colors.textMuted,
                    maxLines = 1,
                )
            }
        }
        trailing()
    }
}

/** Chọn một trong hai ba chế độ xem bằng nhãn; gọn hơn [com.jwp.app.ui.components.segmented.SegmentedControl] khi không cần màu riêng. */
@Composable
fun SegmentedModes(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    com.jwp.app.ui.components.segmented.SegmentedControl(
        options = labels.mapIndexed { index, label -> com.jwp.app.ui.components.segmented.SegmentOption(index, label) },
        selected = selected,
        onSelect = onSelect,
        modifier = modifier,
    )
}
