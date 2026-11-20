package com.jwp.app.feature.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.timeline.DayGroup
import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.core.timeline.TransactionItem
import com.jwp.app.core.timeline.TransferItem
import com.jwp.app.feature.lookup.Lookups
import com.jwp.app.feature.lookup.displayName
import com.jwp.app.ui.components.JwpText
import com.jwp.app.ui.components.LocalDateFormatter
import com.jwp.app.ui.components.LocalMoneyFormatter
import com.jwp.app.ui.components.MoneySign
import com.jwp.app.ui.components.MoneyText
import com.jwp.app.ui.theme.Dimens
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Transaction
import uniffi.jwp_core.Transfer

/** Số ký tự tối đa của biểu tượng tròn. */
private const val MAX_INITIALS = 2

/** Biểu tượng tròn của dòng: màu theo thu/chi, chữ là chữ cái đầu của tiêu đề. */
private enum class RowTone { INCOME, EXPENSE, NEUTRAL }

/**
 * Thêm một ngày vào danh sách: tiêu đề ngày rồi các dòng trong thẻ bo góc.
 * Mỗi dòng có `key` ổn định nên cuộn và cập nhật không bị nhảy.
 */
fun LazyListScope.timelineSection(
    groups: List<DayGroup>,
    lookups: Lookups,
    onClick: (TimelineItem) -> Unit,
) {
    groups.forEach { group ->
        item(key = "day-${group.day}", contentType = "day") {
            DayHeader(group)
        }
        val last = group.items.lastIndex
        group.items.forEachIndexed { index, entry ->
            item(key = entry.key, contentType = "row") {
                TimelineRow(
                    item = entry,
                    lookups = lookups,
                    isFirst = index == 0,
                    isLast = index == last,
                    onClick = { onClick(entry) },
                )
            }
        }
    }
}

@Composable
private fun DayHeader(group: DayGroup) {
    JwpText(
        text = LocalDateFormatter.current.day(group.day),
        style = JwpTheme.type.caption,
        color = JwpTheme.colors.textMuted,
        modifier = Modifier.padding(start = 4.dp, top = Dimens.Gap),
    )
}

@Composable
private fun TimelineRow(
    item: TimelineItem,
    lookups: Lookups,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val corner = Dimens.RadiusLarge
    val shape = RoundedCornerShape(
        topStart = if (isFirst) corner else 0.dp,
        topEnd = if (isFirst) corner else 0.dp,
        bottomStart = if (isLast) corner else 0.dp,
        bottomEnd = if (isLast) corner else 0.dp,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(JwpTheme.colors.surface)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (!isFirst) {
            Box(
                Modifier
                    .padding(start = 66.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(JwpTheme.colors.border),
            )
        }
        when (item) {
            is TransactionItem -> TransactionRowContent(item.transaction, lookups)
            is TransferItem -> TransferRowContent(item.transfer, lookups)
        }
    }
}

@Composable
private fun TransactionRowContent(tx: Transaction, lookups: Lookups) {
    val category = tx.categoryId?.let(lookups.categories::get)
    val title = when {
        tx.isAdjustment -> stringResource(R.string.tx_adjustment)
        !tx.note.isNullOrBlank() -> tx.note.orEmpty()
        category != null -> category.displayName()
        else -> stringResource(R.string.tx_uncategorized)
    }
    val accountName = lookups.accounts[tx.accountId]?.name
    val time = LocalDateFormatter.current.time(tx.occurredAt)
    val isIncome = tx.kind == Flow.INCOME
    RowLayout(
        title = title,
        subtitle = listOfNotNull(accountName, time).joinToString(SEPARATOR),
        tone = if (isIncome) RowTone.INCOME else RowTone.EXPENSE,
        leading = if (tx.isAdjustment) "±" else null,
    ) {
        MoneyText(
            amount = tx.amount,
            sign = if (isIncome) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = if (isIncome) JwpTheme.colors.income else JwpTheme.colors.expense,
        )
    }
}

@Composable
private fun TransferRowContent(transfer: Transfer, lookups: Lookups) {
    val from = lookups.accounts[transfer.fromAccountId]?.name.orEmpty()
    val to = lookups.accounts[transfer.toAccountId]?.name.orEmpty()
    val time = LocalDateFormatter.current.time(transfer.occurredAt)
    val fee = if (transfer.fee > 0) {
        stringResource(R.string.tx_fee_note, LocalMoneyFormatter.current.full(transfer.fee))
    } else {
        null
    }
    RowLayout(
        title = stringResource(R.string.transfer_route, from, to),
        subtitle = listOfNotNull(fee, time).joinToString(SEPARATOR),
        tone = RowTone.NEUTRAL,
        leading = "→",
    ) {
        MoneyText(
            amount = transfer.amount,
            style = JwpTheme.type.bodyStrong,
            color = JwpTheme.colors.text,
        )
    }
}

@Composable
private fun RowLayout(
    title: String,
    subtitle: String,
    tone: RowTone,
    leading: String?,
    amount: @Composable () -> Unit,
) {
    val colors = JwpTheme.colors
    val toneColor: Color = when (tone) {
        RowTone.INCOME -> colors.income
        RowTone.EXPENSE -> colors.expense
        RowTone.NEUTRAL -> colors.textMuted
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .background(toneColor.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            JwpText(
                text = leading ?: initialsOf(title),
                style = JwpTheme.type.label,
                color = toneColor,
            )
        }
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(
                text = subtitle,
                style = JwpTheme.type.caption,
                color = colors.textMuted,
                maxLines = 1,
            )
        }
        amount()
    }
}

/** Chữ cái đầu của từ đầu và từ cuối (tối đa [MAX_INITIALS] ký tự). */
internal fun initialsOf(text: String): String {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return "·"
    val first = words.first().first()
    val second = if (words.size > 1) words.last().first() else null
    return listOfNotNull(first, second).take(MAX_INITIALS).joinToString("").uppercase()
}

private const val SEPARATOR = " · "
