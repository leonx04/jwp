package com.jwp.app.feature.items.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.items.editor.formatQuantity
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.ItemPurchase

/**
 * Từng lần mua của một món: ngày, nơi mua, số lượng, đơn giá. Chạm một lần mua để mở hoá đơn đó. Đổi tên ở đây
 * áp cho mọi hoá đơn, dùng để gộp các tên bị đọc lệch.
 */
@Composable
fun ItemHistorySheet(nameKey: String, name: String, onClose: () -> Unit, onOpenTransaction: (Long) -> Unit) {
    val viewModel = appViewModel(key = "item-history-$nameKey") { ItemHistoryViewModel(it.gateway, nameKey) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf(name) }
    val colors = JwpTheme.colors

    JwpSheet(title = name, onClose = onClose) {
        if (state.renamed) {
            JwpText(text = stringResource(R.string.items_renamed), color = colors.income)
            JwpButton(text = stringResource(R.string.action_done), onClick = onClose, modifier = Modifier.fillMaxWidth())
            return@JwpSheet
        }
        if (renaming) {
            JwpTextField(label = stringResource(R.string.items_new_name), value = newName, onValueChange = { newName = it })
            JwpText(text = stringResource(R.string.items_rename_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        }
        JwpButton(
            text = stringResource(if (renaming) R.string.items_rename_save else R.string.items_rename),
            onClick = { if (renaming) viewModel.rename(newName) else renaming = true },
            kind = ButtonKind.TONAL,
            enabled = !state.saving && (!renaming || newName.isNotBlank()),
        )
        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        state.purchases.forEach { purchase -> PurchaseRow(purchase) { onOpenTransaction(purchase.transactionId) } }
    }
}

@Composable
private fun PurchaseRow(purchase: ItemPurchase, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceAlt, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(
                text = purchase.store.ifBlank { stringResource(R.string.items_unknown_store) },
                style = JwpTheme.type.bodyMedium,
                maxLines = 1,
            )
            JwpText(
                text = LocalDateFormatter.current.dateTime(purchase.occurredAt) + " · " +
                    stringResource(R.string.items_row_detail, formatQuantity(purchase.quantityMilli), moneyString(purchase.unitPrice)),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        MoneyText(amount = purchase.amount, style = JwpTheme.type.bodyStrong, color = colors.text)
    }
}
