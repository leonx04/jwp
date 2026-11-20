package com.jwp.app.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.jwp.app.R
import com.jwp.app.feature.timeline.timelineSection
import com.jwp.app.ui.components.ButtonKind
import com.jwp.app.ui.components.EmptyState
import com.jwp.app.ui.components.ErrorState
import com.jwp.app.ui.components.JwpButton
import com.jwp.app.ui.components.JwpChip
import com.jwp.app.ui.components.JwpTextField
import com.jwp.app.ui.components.LoadingState
import com.jwp.app.ui.components.rememberContentPadding
import com.jwp.app.ui.theme.Dimens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionsScreen(viewModel: TransactionsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()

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
        item(key = "search", contentType = "search") {
            JwpTextField(
                label = stringResource(R.string.field_note),
                value = search,
                onValueChange = viewModel::setSearch,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        content(state, viewModel)
    }
}

private fun LazyListScope.content(state: TransactionsUiState, viewModel: TransactionsViewModel) {
    when (state) {
        TransactionsUiState.Loading -> item(key = "loading") { LoadingState() }
        is TransactionsUiState.Failure -> item(key = "error") {
            ErrorState(messageRes = state.messageRes, onRetry = viewModel::retry)
        }
        is TransactionsUiState.Ready -> {
            if (state.groups.isEmpty()) {
                item(key = "empty") { EmptyState(title = stringResource(R.string.tx_empty)) }
            } else {
                timelineSection(groups = state.groups, lookups = state.lookups, onClick = {})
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
