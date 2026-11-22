package com.jwp.app.feature.transactions.list.filter

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.transactions.list.AdvancedFilter
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Tag

/** Hành động của bảng lọc, gom lại để không phải truyền cả ViewModel xuống. */
class FilterActions(
    val onAccount: (Long) -> Unit,
    val onCategory: (Long) -> Unit,
    val onTag: (Long) -> Unit,
    val onMinAmount: (String) -> Unit,
    val onMaxAmount: (String) -> Unit,
    val onClear: () -> Unit,
)

/**
 * Bảng lọc nâng cao: ví, danh mục, nhãn và khoảng số tiền. Chip chạm lần nữa để bỏ chọn.
 * Danh mục / ví đã lưu trữ không hiện trong danh sách chọn.
 */
@Composable
fun FilterPanel(
    filter: AdvancedFilter,
    lookups: Lookups,
    tags: List<Tag>,
    actions: FilterActions,
    modifier: Modifier = Modifier,
) {
    JwpCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val accounts = lookups.accounts.values.filter { !it.archived }.sortedBy { it.name }
            if (accounts.isNotEmpty()) {
                Section(R.string.filter_wallet) {
                    accounts.forEach { account ->
                        JwpChip(
                            text = account.name,
                            selected = filter.accountId == account.id,
                            onClick = { actions.onAccount(account.id) },
                        )
                    }
                }
            }
            val categories = lookups.categories.values.filter { !it.archived }
            if (categories.isNotEmpty()) {
                Section(R.string.filter_category) {
                    categories.forEach { category ->
                        JwpChip(
                            text = category.displayName(),
                            selected = filter.categoryId == category.id,
                            onClick = { actions.onCategory(category.id) },
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) {
                Section(R.string.filter_tag) {
                    tags.forEach { tag ->
                        JwpChip(
                            text = tag.name,
                            selected = filter.tagId == tag.id,
                            onClick = { actions.onTag(tag.id) },
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(R.string.filter_amount)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    JwpTextField(
                        label = stringResource(R.string.filter_amount_min),
                        value = filter.minAmountText,
                        onValueChange = actions.onMinAmount,
                        isAmount = true,
                        modifier = Modifier.weight(1f),
                    )
                    JwpTextField(
                        label = stringResource(R.string.filter_amount_max),
                        value = filter.maxAmountText,
                        onValueChange = actions.onMaxAmount,
                        isAmount = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (filter.isActive) {
                JwpButton(
                    text = stringResource(R.string.filter_clear),
                    onClick = actions.onClear,
                    kind = ButtonKind.TONAL,
                )
            }
        }
    }
}

@Composable
private fun Section(titleRes: Int, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(titleRes)
        // Một hàng cuộn ngang: danh sách dài (nhiều ví, danh mục, nhãn) không đẩy bảng lọc dài ra
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { chips() }
    }
}

@Composable
private fun SectionTitle(titleRes: Int) {
    JwpText(text = stringResource(titleRes), style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
}
