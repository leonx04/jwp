package com.jwp.app.feature.items.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.items.editor.formatQuantity
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.segmented.SegmentedControl
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.ItemSort
import uniffi.jwp_core.PurchasedItem

private fun ItemPeriod.labelRes(): Int = when (this) {
    ItemPeriod.MONTH -> R.string.items_period_month
    ItemPeriod.QUARTER -> R.string.items_period_quarter
    ItemPeriod.YEAR -> R.string.items_period_year
    ItemPeriod.ALL -> R.string.items_period_all
}

/** "Món đã mua": những thứ mua nhiều nhất hoặc tốn nhất, lọc theo thời gian và tên. Chạm một món xem từng lần mua. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurchasedItemsScreen(onBack: () -> Unit, onOpenItem: (PurchasedItem) -> Unit) {
    val viewModel = appViewModel(key = "purchased-items") { PurchasedItemsViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.items_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "period") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ItemPeriod.entries.forEach { period ->
                        JwpChip(text = stringResource(period.labelRes()), selected = filter.period == period, onClick = { viewModel.setPeriod(period) })
                    }
                }
            }
            item(key = "sort") {
                SegmentedControl(
                    options = listOf(
                        SegmentOption(ItemSort.TIMES, stringResource(R.string.items_sort_times)),
                        SegmentOption(ItemSort.MONEY, stringResource(R.string.items_sort_money)),
                    ),
                    selected = filter.sort,
                    onSelect = viewModel::setSort,
                )
            }
            item(key = "search") {
                JwpTextField(label = stringResource(R.string.items_search), value = filter.search, onValueChange = viewModel::setSearch)
            }
            when (val current = state) {
                PurchasedItemsUiState.Loading -> item(key = "loading") { LoadingState() }
                is PurchasedItemsUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is PurchasedItemsUiState.Ready -> {
                    if (current.items.isEmpty()) {
                        item(key = "empty") {
                            EmptyState(title = stringResource(R.string.items_empty), hint = stringResource(R.string.items_empty_hint))
                        }
                    }
                    itemsIndexed(current.items, key = { _, item -> item.nameKey }) { index, item ->
                        PurchasedRow(index + 1, item) { onOpenItem(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchasedRow(rank: Int, item: PurchasedItem, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val times = item.times.toInt()
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        JwpText(text = rank.toString(), style = JwpTheme.type.caption, color = colors.textMuted)
        Column(Modifier.weight(1f)) {
            JwpText(text = item.name, style = JwpTheme.type.bodyMedium, maxLines = 2)
            JwpText(
                text = pluralStringResource(R.plurals.items_times, times, times) + " · " +
                    stringResource(R.string.items_row_detail, formatQuantity(item.quantityMilli), moneyString(item.lastUnitPrice)),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        MoneyText(amount = item.total, style = JwpTheme.type.bodyStrong, color = colors.text)
    }
}
