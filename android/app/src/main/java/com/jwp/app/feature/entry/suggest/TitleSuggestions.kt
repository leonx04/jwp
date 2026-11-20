package com.jwp.app.feature.entry.suggest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.button.JwpChip
import uniffi.jwp_core.TitleSuggestion

/** Các tiêu đề đã dùng trước đây; chạm để điền sẵn tiêu đề, số tiền, ví và danh mục. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleSuggestions(items: List<TitleSuggestion>, onPick: (TitleSuggestion) -> Unit) {
    if (items.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            JwpChip(text = item.title, selected = false, onClick = { onPick(item) })
        }
    }
}
