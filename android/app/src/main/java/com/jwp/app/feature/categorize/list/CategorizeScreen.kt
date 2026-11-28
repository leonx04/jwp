package com.jwp.app.feature.categorize.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.categorize.row.GroupCard
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.CategoryAssignment
import uniffi.jwp_core.Flow
import uniffi.jwp_core.MixedGroup
import uniffi.jwp_core.UncategorizedGroup

/**
 * Phân loại giao dịch: gán hàng loạt các khoản chưa có danh mục (theo đề xuất học từ lịch sử) và gộp những tiêu
 * đề đang bị xếp vào nhiều danh mục. Mọi lần gán đều hoàn tác được.
 */
@Composable
fun CategorizeScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "categorize") { CategorizeViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val action by viewModel.action.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors

    OverlayScaffold(title = stringResource(R.string.categorize_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            action.errorRes?.let { error ->
                item(key = "action-error") { JwpText(text = stringResource(error), color = colors.expense) }
            }
            if (action.undo.isNotEmpty()) {
                item(key = "undo") {
                    JwpButton(
                        text = pluralStringResource(R.plurals.categorize_undo, action.undo.size, action.undo.size),
                        onClick = viewModel::undo,
                        kind = ButtonKind.TONAL,
                        enabled = !action.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            when (val current = state) {
                CategorizeUiState.Loading -> item(key = "loading") { LoadingState() }
                is CategorizeUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is CategorizeUiState.Ready -> ready(current, !action.busy, viewModel::assign)
            }
        }
    }
}

private fun LazyListScope.ready(state: CategorizeUiState.Ready, enabled: Boolean, onAssign: (List<CategoryAssignment>) -> Unit) {
    if (state.uncategorized.isEmpty() && state.mixed.isEmpty()) {
        item(key = "empty") { EmptyState(title = stringResource(R.string.categorize_empty)) }
        return
    }
    val applicable = suggestedCount(state.uncategorized)
    if (state.uncategorized.isNotEmpty()) {
        item(key = "head-none") { SectionTitle(stringResource(R.string.categorize_section_none)) }
        if (applicable > 0) {
            item(key = "apply-all") {
                JwpButton(
                    text = pluralStringResource(R.plurals.categorize_apply_all, applicable, applicable),
                    onClick = { onAssign(suggestedAssignments(state.uncategorized)) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(state.uncategorized, key = { "none-${it.kind}-${it.titleKey}" }) { group ->
            UncategorizedCard(group, state, enabled, onAssign)
        }
    }
    if (state.mixed.isNotEmpty()) {
        item(key = "head-mixed") { SectionTitle(stringResource(R.string.categorize_section_mixed)) }
        items(state.mixed, key = { "mixed-${it.kind}-${it.titleKey}" }) { group -> MixedCard(group, state, enabled, onAssign) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    JwpText(text = text, style = JwpTheme.type.heading, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
}

@Composable
private fun UncategorizedCard(
    group: UncategorizedGroup,
    state: CategorizeUiState.Ready,
    enabled: Boolean,
    onAssign: (List<CategoryAssignment>) -> Unit,
) {
    val count = group.count.toInt()
    val detail = pluralStringResource(R.plurals.categorize_count, count, count) + " · " + moneyString(group.total)
    // Khoản không tiêu đề mỗi cái một nội dung: không gán gộp, chỉ nhắc sửa từng khoản
    if (group.titleKey.isEmpty()) {
        JwpText(
            text = stringResource(
                if (group.kind == Flow.INCOME) R.string.categorize_untitled_income else R.string.categorize_untitled_expense,
                detail,
            ),
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        return
    }
    val choices = state.categories.filter { it.kind == group.kind }
    val suggested = group.suggestion?.let { s -> choices.firstOrNull { it.id == s.categoryId } }
    GroupCard(
        title = group.title,
        detail = detail,
        suggested = suggested,
        suggestedLabel = suggested?.let { stringResource(R.string.categorize_put_into, it.displayName()) },
        choices = choices,
        enabled = enabled,
        onPick = { onAssign(listOf(CategoryAssignment(group.titleKey, group.kind, it, onlyUncategorized = true))) },
    )
}

@Composable
private fun MixedCard(
    group: MixedGroup,
    state: CategorizeUiState.Ready,
    enabled: Boolean,
    onAssign: (List<CategoryAssignment>) -> Unit,
) {
    val choices = state.categories.filter { it.kind == group.kind }
    val parts = group.shares.mapNotNull { share ->
        choices.firstOrNull { it.id == share.categoryId }?.let { "${it.displayName()} ${share.uses}" }
    }
    val major = group.shares.firstOrNull()?.let { share -> choices.firstOrNull { it.id == share.categoryId } }
    GroupCard(
        title = group.title,
        detail = parts.joinToString(" · "),
        suggested = major,
        suggestedLabel = major?.let { stringResource(R.string.categorize_merge_into, it.displayName()) },
        choices = choices,
        enabled = enabled,
        onPick = { onAssign(listOf(CategoryAssignment(group.titleKey, group.kind, it, onlyUncategorized = false))) },
    )
}
