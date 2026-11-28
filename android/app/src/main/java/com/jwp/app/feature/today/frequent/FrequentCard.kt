package com.jwp.app.feature.today.frequent

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.FrequentEntry

/**
 * Thẻ "Ghi nhanh": các khoản chi hay dùng. Chạm là ghi ngay (rung nhẹ, hiện nút Hoàn tác), chạm giữ để mở form
 * sửa trước khi lưu. Chưa đủ lịch sử thì thẻ không hiện.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FrequentCard(viewModel: FrequentViewModel, onEdit: (FrequentEntry) -> Unit) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    if (entries.isEmpty() && action.recorded == null) return
    val colors = JwpTheme.colors

    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            JwpText(text = stringResource(R.string.frequent_title), style = JwpTheme.type.bodyStrong)
            JwpText(text = stringResource(R.string.frequent_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        }
        action.recorded?.let { recorded ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JwpText(
                    text = stringResource(R.string.frequent_recorded, recorded.title, moneyString(recorded.amount)),
                    style = JwpTheme.type.caption,
                    color = colors.accent,
                    modifier = Modifier.weight(1f),
                )
                JwpButton(
                    text = stringResource(R.string.frequent_undo),
                    onClick = viewModel::undo,
                    kind = ButtonKind.TONAL,
                    enabled = !action.busy,
                )
            }
        }
        action.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                FrequentChip(
                    entry = entry,
                    enabled = !action.busy,
                    onRecord = { viewModel.record(entry) },
                    onEdit = { onEdit(entry) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrequentChip(entry: FrequentEntry, enabled: Boolean, onRecord: () -> Unit, onEdit: () -> Unit) {
    val colors = JwpTheme.colors
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .background(colors.surfaceAlt, shape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(R.string.frequent_record_label),
                onLongClickLabel = stringResource(R.string.frequent_edit_label),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onEdit()
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onRecord()
                },
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // Khoản đã ghi hôm nay có dấu ✓ và mờ đi: vẫn ghi lại được nhưng khó ghi trùng vì vô ý
        JwpText(
            text = if (entry.doneToday) "✓ ${entry.title}" else entry.title,
            style = JwpTheme.type.bodyMedium,
            color = if (entry.doneToday) colors.textMuted else colors.text,
            maxLines = 1,
        )
        JwpText(text = moneyString(entry.amount), style = JwpTheme.type.caption, color = colors.textMuted)
    }
}
