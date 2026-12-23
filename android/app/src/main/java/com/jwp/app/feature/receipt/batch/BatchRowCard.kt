package com.jwp.app.feature.receipt.batch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.segmented.SegmentedControl
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.Account
import uniffi.jwp_core.parseAmount

/** Thay đổi người dùng làm trên một dòng của lô. */
class BatchRowActions(
    val onSelected: (Boolean) -> Unit,
    val onAmount: (String) -> Unit,
    val onTitle: (String) -> Unit,
    val onKind: (EntryKind) -> Unit,
    val onAccount: (Long) -> Unit,
)

/**
 * Một ảnh trong lô: số tiền, tiêu đề, ví, cảnh báo trùng; chạm "Sửa" để chỉnh ngay tại chỗ. Chỉ những thẻ đang
 * chọn mới được lưu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchRowCard(row: BatchRow, accounts: List<Account>, defaultAccountId: Long?, enabled: Boolean, actions: BatchRowActions) {
    val colors = JwpTheme.colors
    var editing by rememberSaveable { mutableStateOf(row.unread) }
    val number = stringResource(R.string.batch_image_number, row.index + 1)

    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (row.status) {
            BatchStatus.READING -> JwpText(text = "$number · ${stringResource(R.string.batch_reading_one)}", color = colors.textMuted)
            BatchStatus.FAILED -> JwpText(text = "$number · ${stringResource(R.string.batch_failed_one)}", color = colors.expense)
            BatchStatus.READY, BatchStatus.SAVED -> {
                val amount = runCatching { parseAmount(row.amountText) }.getOrNull()
                val account = accounts.firstOrNull { it.id == (row.accountId ?: defaultAccountId) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        JwpText(
                            text = row.title.ifBlank { stringResource(R.string.batch_no_title) },
                            style = JwpTheme.type.bodyMedium,
                            maxLines = 1,
                        )
                        val facts = buildList {
                            add(number)
                            row.prefill?.occurredAt?.let { add(LocalDateFormatter.current.dateTime(it)) }
                            account?.let {
                                add(if (row.accountId == null) stringResource(R.string.batch_default_wallet, it.name) else it.name)
                            }
                            val items = row.prefill?.items?.size ?: 0
                            if (items > 0) add(pluralStringResource(R.plurals.batch_items, items, items))
                        }
                        JwpText(text = facts.joinToString(" · "), style = JwpTheme.type.caption, color = colors.textMuted)
                    }
                    JwpText(
                        text = amount?.let { (if (row.kind == EntryKind.INCOME) "+" else "−") + moneyString(it) }
                            ?: stringResource(R.string.batch_missing_amount),
                        style = JwpTheme.type.bodyStrong,
                        color = if (amount == null) colors.expense else if (row.kind == EntryKind.INCOME) colors.income else colors.text,
                    )
                }
                if (row.unread && row.status == BatchStatus.READY) {
                    JwpText(text = stringResource(R.string.batch_failed_one), style = JwpTheme.type.caption, color = colors.textMuted)
                }
                if (row.status == BatchStatus.SAVED) {
                    JwpText(text = stringResource(R.string.batch_saved_one), style = JwpTheme.type.caption, color = colors.income)
                    return@Column
                }
                row.duplicate?.let {
                    JwpText(
                        text = stringResource(if (it == DuplicateReason.IN_BOOK) R.string.batch_duplicate_book else R.string.batch_duplicate_batch),
                        style = JwpTheme.type.caption,
                        color = colors.expense,
                    )
                }
                if (editing) {
                    SegmentedControl(
                        options = listOf(
                            SegmentOption(EntryKind.EXPENSE, stringResource(R.string.flow_expense), colors.expense),
                            SegmentOption(EntryKind.INCOME, stringResource(R.string.flow_income), colors.income),
                        ),
                        selected = row.kind,
                        onSelect = actions.onKind,
                    )
                    JwpTextField(
                        label = stringResource(R.string.field_amount),
                        value = row.amountText,
                        onValueChange = actions.onAmount,
                        isAmount = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    JwpTextField(label = stringResource(R.string.field_title), value = row.title, onValueChange = actions.onTitle)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        accounts.forEach {
                            JwpChip(text = it.name, selected = it.id == account?.id, onClick = { actions.onAccount(it.id) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JwpChip(
                        text = stringResource(if (row.selected) R.string.batch_will_save else R.string.batch_skipped),
                        selected = row.selected,
                        onClick = { if (enabled) actions.onSelected(!row.selected) },
                    )
                    JwpButton(
                        text = stringResource(if (editing) R.string.action_done else R.string.batch_edit),
                        onClick = { editing = !editing },
                        kind = ButtonKind.TONAL,
                        enabled = enabled,
                    )
                }
            }
        }
    }
}
