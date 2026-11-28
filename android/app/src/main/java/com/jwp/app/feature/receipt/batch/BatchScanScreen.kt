package com.jwp.app.feature.receipt.batch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/**
 * Quét nhiều biên lai một lần: đọc lần lượt, soát và sửa từng khoản tại chỗ, rồi lưu mọi khoản đã chọn bằng một
 * nút. `batchId` phân biệt các lô để lô mới không dùng lại trạng thái lô cũ.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchScanScreen(batchId: Long, uris: List<String>, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "batch-scan-$batchId") { BatchScanViewModel(it.gateway, it.notices) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = JwpTheme.colors
    LaunchedEffect(batchId) { viewModel.start(context, uris) }

    OverlayScaffold(title = stringResource(R.string.batch_title), onBack = onBack) {
        LazyColumn(
            modifier = Modifier.imePadding(),
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "progress") {
                JwpText(
                    text = if (state.reading) {
                        stringResource(R.string.batch_progress, state.readCount, state.rows.size)
                    } else {
                        stringResource(R.string.batch_review_hint)
                    },
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
            }
            // Chỉ hỏi ví mặc định khi có ảnh không nhận ra nguồn tiền
            if (state.rows.any { it.status == BatchStatus.READY && it.accountId == null }) {
                item(key = "default-wallet") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        JwpText(text = stringResource(R.string.batch_default_label), style = JwpTheme.type.caption, color = colors.textMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.accounts.forEach {
                                JwpChip(text = it.name, selected = it.id == state.defaultAccountId, onClick = { viewModel.setDefaultAccount(it.id) })
                            }
                        }
                    }
                }
            }
            items(state.rows, key = { it.index }) { row ->
                BatchRowCard(
                    row = row,
                    accounts = state.accounts,
                    defaultAccountId = state.defaultAccountId,
                    enabled = !state.saving,
                    actions = BatchRowActions(
                        onSelected = { viewModel.setSelected(row.index, it) },
                        onAmount = { viewModel.setAmount(row.index, it) },
                        onTitle = { viewModel.setTitle(row.index, it) },
                        onKind = { viewModel.setKind(row.index, it) },
                        onAccount = { viewModel.setAccount(row.index, it) },
                    ),
                )
            }
            state.errorRes?.let { error -> item(key = "error") { JwpText(text = stringResource(error), color = colors.expense) } }
            if (state.savedCount > 0) {
                item(key = "saved") {
                    JwpText(
                        text = pluralStringResource(R.plurals.batch_saved_total, state.savedCount, state.savedCount),
                        style = JwpTheme.type.bodyStrong,
                        color = colors.income,
                    )
                }
            }
            item(key = "save") {
                val count = state.savable.size
                if (count == 0 && state.savedCount > 0 && !state.reading) {
                    JwpButton(text = stringResource(R.string.action_done), onClick = onBack, kind = ButtonKind.TONAL, modifier = Modifier.fillMaxWidth())
                } else {
                    JwpButton(
                        text = pluralStringResource(R.plurals.batch_save, count, count),
                        onClick = viewModel::saveSelected,
                        enabled = count > 0 && !state.reading && !state.saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
