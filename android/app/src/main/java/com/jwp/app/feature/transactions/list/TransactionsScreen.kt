package com.jwp.app.feature.transactions.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.feature.timeline.timelineSection
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.dimension.Dimens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionsScreen(viewModel: TransactionsViewModel, onOpenItem: (TimelineItem) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val advanced by viewModel.advanced.collectAsStateWithLifecycle()

    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        item(key = "filters", contentType = "filters") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TimelineFilter.entries.forEach { option ->
                    JwpChip(
                        text = stringResource(option.labelRes),
                        selected = filter == option,
                        onClick = { viewModel.setFilter(option) },
                    )
                }
            }
        }
        val tags = (state as? TransactionsUiState.Ready)?.tags.orEmpty()
        if (tags.isNotEmpty()) {
            item(key = "tags", contentType = "tags") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { tag ->
                        JwpChip(
                            text = tag.name,
                            selected = advanced.tagId == tag.id,
                            onClick = { viewModel.setTag(tag.id) },
                        )
                    }
                }
            }
        }
        item(key = "amounts", contentType = "amounts") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                JwpTextField(
                    label = stringResource(R.string.filter_amount_min),
                    value = advanced.minAmountText,
                    onValueChange = viewModel::setMinAmount,
                    isAmount = true,
                    modifier = Modifier.weight(1f),
                )
                JwpTextField(
                    label = stringResource(R.string.filter_amount_max),
                    value = advanced.maxAmountText,
                    onValueChange = viewModel::setMaxAmount,
                    isAmount = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(key = "search", contentType = "search") {
            JwpTextField(
                label = stringResource(R.string.field_note),
                value = search,
                onValueChange = viewModel::setSearch,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        content(state, viewModel, onOpenItem)
    }
}

private fun LazyListScope.content(
    state: TransactionsUiState,
    viewModel: TransactionsViewModel,
    onOpenItem: (TimelineItem) -> Unit,
) {
    when (state) {
        TransactionsUiState.Loading -> item(key = "loading") { LoadingState() }
        is TransactionsUiState.Failure -> item(key = "error") {
            ErrorState(messageRes = state.messageRes, onRetry = viewModel::retry)
        }
        is TransactionsUiState.Ready -> {
            if (state.groups.isEmpty()) {
                item(key = "empty") { EmptyState(title = stringResource(R.string.tx_empty)) }
            } else {
                timelineSection(groups = state.groups, lookups = state.lookups, onClick = onOpenItem)
                if (state.canLoadMore) {
                    item(key = "more") {
                        JwpButton(
                            text = stringResource(R.string.action_add),
                            onClick = viewModel::loadMore,
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
