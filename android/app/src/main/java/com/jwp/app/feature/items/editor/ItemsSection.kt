package com.jwp.app.feature.items.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.parseAmount

/** Số món hiện sẵn; nhiều hơn thì thu gọn để form không dài lê thê. */
private const val COLLAPSED_COUNT = 5

/**
 * Chi tiết mua hàng của một khoản chi: danh sách món (chạm để sửa), tổng và độ lệch so với số tiền thực trả.
 * `amount` là số tiền của khoản chi (`null` nếu chưa nhập); `onUseTotal` lấy tổng các món làm số tiền.
 */
@Composable
fun ItemsSection(
    items: List<ItemDraft>,
    amount: Long?,
    onChange: (ItemDraft) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
    onUseTotal: (Long) -> Unit,
) {
    val colors = JwpTheme.colors
    if (items.isEmpty()) {
        JwpButton(text = stringResource(R.string.items_add_first), onClick = onAdd, kind = ButtonKind.TONAL, modifier = Modifier.fillMaxWidth())
        return
    }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var editingKey by rememberSaveable { mutableStateOf<Long?>(null) }
    val total = items.total(::parseAmount)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JwpText(
            text = pluralStringResource(R.plurals.items_header, items.size, items.size, moneyString(total)),
            style = JwpTheme.type.bodyStrong,
        )
        if (amount != null && total > 0 && total != amount) {
            JwpText(
                text = stringResource(
                    if (total > amount) R.string.items_over else R.string.items_under,
                    moneyString(kotlin.math.abs(total - amount)),
                ),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        if (total > 0 && total != amount) {
            JwpButton(text = stringResource(R.string.items_use_total), onClick = { onUseTotal(total) }, kind = ButtonKind.TONAL)
        }
        // Dòng mới thêm hoặc đang sửa luôn được hiện dù danh sách đang thu gọn
        val visible = if (showAll) items else items.filterIndexed { i, item -> i < COLLAPSED_COUNT || item.isBlank || item.key == editingKey }
        visible.forEach { item ->
            key(item.key) {
                val editing = editingKey == item.key || item.isBlank
                if (editing) {
                    ItemEditor(
                        item = item,
                        onChange = {
                            editingKey = item.key
                            onChange(it)
                        },
                        onRemove = {
                            editingKey = null
                            onRemove(item.key)
                        },
                        onDone = { editingKey = null },
                    )
                } else {
                    ItemRow(item) { editingKey = item.key }
                }
            }
        }
        if (items.size > COLLAPSED_COUNT) {
            JwpButton(
                text = if (showAll) stringResource(R.string.items_collapse) else stringResource(R.string.items_show_all, items.size),
                onClick = { showAll = !showAll },
                kind = ButtonKind.TONAL,
            )
        }
        JwpButton(text = stringResource(R.string.items_add), onClick = onAdd, kind = ButtonKind.TONAL, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ItemRow(item: ItemDraft, onEdit: () -> Unit) {
    val colors = JwpTheme.colors
    val amount = item.readAmount(::parseAmount)
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceAlt, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.items_edit_label), onClick = onEdit)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(text = item.name, style = JwpTheme.type.body, maxLines = 2, modifier = Modifier.weight(1f))
        if (item.quantityText != "1") {
            JwpText(text = "×${item.quantityText}", style = JwpTheme.type.caption, color = colors.textMuted)
        }
        JwpText(
            text = amount?.let { moneyString(it) } ?: item.amountText,
            style = JwpTheme.type.bodyMedium,
            color = if (amount == null) colors.expense else colors.text,
        )
    }
}

@Composable
private fun ItemEditor(item: ItemDraft, onChange: (ItemDraft) -> Unit, onRemove: () -> Unit, onDone: () -> Unit) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpTextField(label = stringResource(R.string.items_name), value = item.name, onValueChange = { onChange(item.copy(name = it)) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpTextField(
                label = stringResource(R.string.items_quantity),
                value = item.quantityText,
                onValueChange = { onChange(item.copy(quantityText = it)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            JwpTextField(
                label = stringResource(R.string.items_amount),
                value = item.amountText,
                onValueChange = { onChange(item.copy(amountText = it)) },
                isAmount = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.weight(2f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(
                text = stringResource(R.string.action_done),
                onClick = onDone,
                kind = ButtonKind.TONAL,
                enabled = item.toLine(::parseAmount) != null,
            )
            JwpButton(text = stringResource(R.string.items_remove), onClick = onRemove, kind = ButtonKind.DANGER)
        }
    }
}
