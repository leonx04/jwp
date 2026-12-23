package com.jwp.app.feature.plan.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.parseIso
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.plan.schedule.weekdayLabelRes
import com.jwp.app.ui.components.form.ListRow
import com.jwp.app.ui.components.form.SectionHeader
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.money.MoneySign
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.monthswitcher.MonthSwitcher
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.Flow
import uniffi.jwp_core.ItemState
import uniffi.jwp_core.ScheduledItem
import java.time.LocalDate
import java.time.YearMonth

private const val DAYS_IN_WEEK = 7
private const val SWIPE_THRESHOLD_PX = 80f

/** Số ô trống đầu tháng (Thứ Hai là cột đầu) và số hàng của lưới. */
internal fun monthGridShape(month: YearMonth): Pair<Int, Int> {
    val offset = month.atDay(1).dayOfWeek.value - 1
    return offset to (offset + month.lengthOfMonth() + DAYS_IN_WEEK - 1) / DAYS_IN_WEEK
}

/** Tổng cần chi và tổng sẽ thu của các khoản còn chờ trong một ngày. */
internal fun pendingTotals(items: List<ScheduledItem>): Pair<Long, Long> {
    val pending = items.filter { it.state == ItemState.PENDING }
    return pending.filter { it.flow != Flow.INCOME }.sumOf { it.amount } to pending.filter { it.flow == Flow.INCOME }.sumOf { it.amount }
}
private const val MAX_DOTS = 3

/** Chế độ Lịch của tab Sắp tới: lưới tháng có chấm, bên dưới là các khoản của ngày đang chọn. */
fun LazyListScope.calendarMode(
    onOpenItem: (scheduleId: Long, dueDate: String) -> Unit,
    onOpenCredit: (accountId: Long) -> Unit,
    viewModel: CalendarViewModel,
    data: CalendarData?,
    selected: LocalDate?,
) {
    if (data == null) {
        item(key = "cal-loading") { LoadingState() }
        return
    }
    val creditsByDate = data.credits.groupBy { it.dueDate.orEmpty() }
    val month = data.month
    item(key = "cal-switch") {
        MonthSwitcher(
            label = stringResource(R.string.stats_month, month.monthValue, month.year),
            canGoNext = true,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
        )
    }
    item(key = "cal-grid") {
        MonthGrid(month, data.byDate, creditsByDate, selected, viewModel::select, viewModel::previous, viewModel::next)
    }

    val day = selected?.takeIf { YearMonth.from(it) == month } ?: return
    val iso = day.toIso()
    val items = data.byDate[iso].orEmpty()
    val credits = creditsByDate[iso].orEmpty()
    val (expense, income) = pendingTotals(items)
    item(key = "cal-day-head") {
        SectionHeader(LocalDateFormatter.current.day(day)) {
            if (expense > 0) MoneyText(amount = expense, sign = MoneySign.MINUS, style = JwpTheme.type.bodyStrong, color = JwpTheme.colors.expense)
            else if (income > 0) MoneyText(amount = income, sign = MoneySign.PLUS, style = JwpTheme.type.bodyStrong, color = JwpTheme.colors.income)
        }
    }
    if (items.isEmpty() && credits.isEmpty()) {
        item(key = "cal-day-empty") { EmptyState(title = stringResource(R.string.calendar_day_empty)) }
    }
    items(credits, key = { "cal-c-${it.accountId}" }) { credit ->
        ListRow(
            title = stringResource(R.string.plan_credit_row, credit.accountName),
            onClick = { onOpenCredit(credit.accountId) },
        ) {
            MoneyText(amount = credit.remainingDue, sign = MoneySign.MINUS, style = JwpTheme.type.bodyStrong, color = JwpTheme.colors.expense)
        }
    }
    items(items, key = { "cal-s-${it.scheduleId}-${it.dueDate}" }) { item ->
        DayRow(item, data) { onOpenItem(item.scheduleId, item.dueDate) }
    }
}

@Composable
private fun DayRow(item: ScheduledItem, data: CalendarData, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val category = item.categoryId?.let(data.lookups.categories::get)
    val title = item.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.tx_uncategorized) }
    val status = when (item.state) {
        ItemState.PAID -> stringResource(R.string.item_state_paid)
        ItemState.SKIPPED -> stringResource(R.string.item_state_skipped)
        else -> if (item.isEstimate) stringResource(R.string.item_estimate_badge) else null
    }
    val done = item.state != ItemState.PENDING
    val income = item.flow == Flow.INCOME
    ListRow(title = title, subtitle = status, onClick = onClick) {
        MoneyText(
            amount = item.amount,
            sign = if (income) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = if (done) colors.textMuted else if (income) colors.income else colors.expense,
        )
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    byDate: Map<String, List<ScheduledItem>>,
    creditsByDate: Map<String, List<uniffi.jwp_core.CreditStatus>>,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = JwpTheme.colors
    val today = todayVn()
    val (firstOffset, rows) = monthGridShape(month)
    var drag by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(month) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (drag > SWIPE_THRESHOLD_PX) onPrevious() else if (drag < -SWIPE_THRESHOLD_PX) onNext()
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                ) { _, delta -> drag += delta }
            }
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            (1..DAYS_IN_WEEK).forEach { d ->
                JwpText(
                    text = stringResource(weekdayLabelRes(d)),
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(DAYS_IN_WEEK) { col ->
                    val dayNumber = row * DAYS_IN_WEEK + col - firstOffset + 1
                    if (dayNumber < 1 || dayNumber > month.lengthOfMonth()) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val date = month.atDay(dayNumber)
                        val iso = date.toIso()
                        DayCell(
                            number = dayNumber,
                            items = byDate[iso].orEmpty(),
                            hasCredit = creditsByDate[iso].orEmpty().isNotEmpty(),
                            isToday = date == today,
                            isSelected = date == selected,
                            onClick = { onSelect(date) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    number: Int,
    items: List<ScheduledItem>,
    hasCredit: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = JwpTheme.colors
    val dots = buildList {
        items.forEach { add(if (it.state != ItemState.PENDING) colors.textMuted else if (it.flow == Flow.INCOME) colors.income else colors.expense) }
        if (hasCredit) add(colors.expense)
    }.take(MAX_DOTS)
    Column(
        modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .background(
                if (isSelected) colors.accent else if (isToday) colors.accent.copy(alpha = 0.16f) else colors.surface,
                RoundedCornerShape(Dimens.RadiusSmall),
            )
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        JwpText(
            text = number.toString(),
            style = if (isToday || isSelected) JwpTheme.type.bodyStrong else JwpTheme.type.body,
            color = if (isSelected) colors.onAccent else colors.text,
        )
        Row(Modifier.padding(top = 3.dp).size(width = 24.dp, height = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
            dots.forEach { Box(Modifier.size(5.dp).background(if (isSelected) colors.onAccent else it, CircleShape)) }
        }
    }
}
