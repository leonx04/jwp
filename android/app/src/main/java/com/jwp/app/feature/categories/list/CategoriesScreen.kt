package com.jwp.app.feature.categories.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.palette.parseHexColor
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow

/** Quản lý danh mục: thêm, sửa tên và màu, ẩn/hiện. Danh mục mặc định chỉ ẩn/hiện được. */
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onOpenCategory: (id: Long, kind: Flow) -> Unit,
    onAddCategory: (Flow) -> Unit,
) {
    val viewModel = appViewModel(key = "categories") { CategoriesViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.categories_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                CategoriesUiState.Loading -> item(key = "loading") { LoadingState() }
                is CategoriesUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is CategoriesUiState.Ready -> {
                    section(R.string.flow_expense, Flow.EXPENSE, current.expense, onOpenCategory, onAddCategory)
                    section(R.string.flow_income, Flow.INCOME, current.income, onOpenCategory, onAddCategory)
                }
            }
        }
    }
}

private fun LazyListScope.section(
    titleRes: Int,
    kind: Flow,
    categories: List<Category>,
    onOpen: (Long, Flow) -> Unit,
    onAdd: (Flow) -> Unit,
) {
    item(key = "head-${kind.name}") {
        JwpText(
            text = stringResource(titleRes),
            style = JwpTheme.type.heading,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }
    items(count = categories.size, key = { categories[it].id }) { index ->
        val category = categories[index]
        CategoryRow(category, onClick = { onOpen(category.id, kind) })
    }
    item(key = "add-${kind.name}") {
        JwpButton(
            text = stringResource(R.string.categories_add),
            onClick = { onAdd(kind) },
            kind = ButtonKind.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CategoryRow(category: Category, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val dot: Color = parseHexColor(category.color) ?: colors.accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(14.dp).background(dot, CircleShape))
        JwpText(
            text = category.displayName(),
            style = JwpTheme.type.bodyMedium,
            color = if (category.archived) colors.textMuted else colors.text,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (category.archived) {
            JwpText(
                text = stringResource(R.string.accounts_archived_badge),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
    }
}
