package com.jwp.app.feature.entry.tagpicker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Tag

/** Chọn nhiều nhãn cho một giao dịch. Không hiện gì nếu chưa có nhãn nào. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPicker(tags: List<Tag>, selected: Set<Long>, onToggle: (Long) -> Unit, suggested: List<Long> = emptyList()) {
    if (tags.isEmpty()) return
    // Gợi ý theo tiêu đề: chỉ các nhãn chưa chọn, chạm để gắn ngay
    val suggestions = tags.filter { it.id in suggested && it.id !in selected }
    if (suggestions.isNotEmpty()) {
        JwpText(
            text = stringResource(R.string.tags_suggested),
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEach { tag -> JwpChip(text = "+ ${tag.name}", selected = false, onClick = { onToggle(tag.id) }) }
        }
    }
    JwpText(
        text = stringResource(R.string.tags_title),
        style = JwpTheme.type.caption,
        color = JwpTheme.colors.textMuted,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            JwpChip(text = tag.name, selected = tag.id in selected, onClick = { onToggle(tag.id) })
        }
    }
}
