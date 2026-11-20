package com.jwp.app.feature.tags.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.palette.parseHexColor
import uniffi.jwp_core.Tag

/** Quản lý nhãn: xem, thêm, sửa, xoá. */
@Composable
fun TagsScreen(onBack: () -> Unit, onOpenTag: (Long) -> Unit, onAddTag: () -> Unit) {
    val viewModel = appViewModel(key = "tags") { TagsViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.tags_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                TagsUiState.Loading -> item(key = "loading") { LoadingState() }
                is TagsUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is TagsUiState.Ready -> {
                    if (current.tags.isEmpty()) {
                        item(key = "empty") { EmptyState(title = stringResource(R.string.tags_empty)) }
                    }
                    items(count = current.tags.size, key = { current.tags[it].id }) { index ->
                        val tag = current.tags[index]
                        TagRow(tag, onClick = { onOpenTag(tag.id) })
                    }
                    item(key = "add") {
                        JwpButton(
                            text = stringResource(R.string.tags_add),
                            onClick = onAddTag,
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagRow(tag: Tag, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(14.dp).background(parseHexColor(tag.color) ?: colors.accent, CircleShape))
        JwpText(
            text = tag.name,
            style = JwpTheme.type.bodyMedium,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        JwpText(
            text = stringResource(R.string.tags_usage, tag.usageCount),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
    }
}
