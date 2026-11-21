package com.jwp.app.feature.plan.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.segmented.SegmentedControl
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.EndType
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Frequency
import uniffi.jwp_core.WeekendRule

private const val WEEKDAY_COUNT = 7

/** Form tạo / sửa / xoá lịch định kỳ. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleFormSheet(scheduleId: Long?, prefill: SchedulePrefill?, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "schedule-form-${scheduleId ?: 0}-${prefill?.title.orEmpty()}") {
        ScheduleFormViewModel(it.gateway, scheduleId, prefill)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(if (state.editing) R.string.schedule_edit else R.string.schedule_new),
        onClose = onClose,
    ) {
        if (!state.loading && state.accounts.isEmpty()) {
            JwpText(text = stringResource(R.string.tx_need_account), color = colors.textMuted)
            return@JwpSheet
        }

        SegmentedControl(
            options = listOf(EntryKind.EXPENSE, EntryKind.INCOME).map { kind ->
                SegmentOption(
                    value = if (kind == EntryKind.EXPENSE) Flow.EXPENSE else Flow.INCOME,
                    label = stringResource(kind.labelRes),
                    accent = if (kind == EntryKind.EXPENSE) colors.expense else colors.income,
                )
            },
            selected = state.flow,
            onSelect = viewModel::setFlow,
        )

        JwpTextField(
            label = stringResource(R.string.schedule_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpChip(
            text = stringResource(R.string.schedule_estimate),
            selected = state.isEstimate,
            onClick = { viewModel.setEstimate(!state.isEstimate) },
        )
        JwpTextField(
            label = stringResource(R.string.field_title),
            value = state.title,
            onValueChange = viewModel::setTitle,
        )

        JwpText(text = stringResource(R.string.field_account), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.accounts.forEach { account ->
                JwpChip(
                    text = account.name,
                    selected = state.effectiveAccountId == account.id,
                    onClick = { viewModel.setAccount(account.id) },
                )
            }
        }
        JwpText(text = stringResource(R.string.field_category), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpChip(
                text = stringResource(R.string.tx_no_category),
                selected = state.effectiveCategoryId == null,
                onClick = { viewModel.setCategory(null) },
            )
            state.categoriesForFlow.forEach { category ->
                JwpChip(
                    text = category.displayName(),
                    selected = state.effectiveCategoryId == category.id,
                    onClick = { viewModel.setCategory(category.id) },
                )
            }
        }

        DateField(
            label = stringResource(R.string.schedule_start),
            isoDate = state.startDate,
            onChange = viewModel::setStartDate,
        )

        JwpText(text = stringResource(R.string.schedule_frequency), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Frequency.entries.forEach { frequency ->
                JwpChip(
                    text = stringResource(frequency.labelRes()),
                    selected = state.frequency == frequency,
                    onClick = { viewModel.setFrequency(frequency) },
                )
            }
        }
        if (state.frequency != Frequency.ONCE) {
            JwpTextField(
                label = stringResource(R.string.schedule_interval),
                value = state.intervalText,
                onValueChange = viewModel::setInterval,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        if (state.frequency == Frequency.WEEKLY) {
            JwpText(text = stringResource(R.string.schedule_weekdays), style = JwpTheme.type.caption, color = colors.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..WEEKDAY_COUNT).forEach { day ->
                    JwpChip(
                        text = stringResource(weekdayLabelRes(day)),
                        selected = day in state.weekdays,
                        onClick = { viewModel.toggleWeekday(day) },
                    )
                }
            }
        }
        if (state.frequency == Frequency.MONTHLY) {
            JwpTextField(
                label = stringResource(R.string.schedule_month_day),
                value = state.monthDayText,
                onValueChange = viewModel::setMonthDay,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }

        if (state.frequency != Frequency.ONCE) {
            JwpText(text = stringResource(R.string.schedule_weekend), style = JwpTheme.type.caption, color = colors.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WeekendRule.entries.forEach { rule ->
                    JwpChip(
                        text = stringResource(rule.labelRes()),
                        selected = state.weekendRule == rule,
                        onClick = { viewModel.setWeekendRule(rule) },
                    )
                }
            }

            JwpText(text = stringResource(R.string.schedule_end), style = JwpTheme.type.caption, color = colors.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EndType.entries.forEach { type ->
                    JwpChip(
                        text = stringResource(type.labelRes()),
                        selected = state.endType == type,
                        onClick = { viewModel.setEndType(type) },
                    )
                }
            }
            when (state.endType) {
                EndType.UNTIL -> DateField(
                    label = stringResource(R.string.schedule_end_date),
                    isoDate = state.endDate,
                    onChange = viewModel::setEndDate,
                )
                EndType.COUNT -> JwpTextField(
                    label = stringResource(R.string.schedule_end_count),
                    value = state.endCountText,
                    onValueChange = viewModel::setEndCount,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                EndType.NEVER -> Unit
            }
        }

        JwpChip(
            text = stringResource(R.string.schedule_auto_post),
            selected = state.autoPost,
            onClick = { viewModel.setAutoPost(!state.autoPost) },
        )
        JwpTextField(
            label = stringResource(R.string.schedule_remind_days),
            value = state.remindDaysText,
            onValueChange = viewModel::setRemindDays,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        JwpTextField(
            label = stringResource(R.string.schedule_remind_time),
            value = state.remindTime,
            onValueChange = viewModel::setRemindTime,
        )
        if (state.editing) {
            JwpChip(
                text = stringResource(R.string.schedule_active),
                selected = state.active,
                onClick = { viewModel.setActive(!state.active) },
            )
        }

        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.amountText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.editing) {
            JwpText(text = stringResource(R.string.schedule_delete_hint), style = JwpTheme.type.caption, color = colors.textMuted)
            JwpButton(
                text = stringResource(
                    if (state.confirmingDelete) R.string.action_confirm_delete else R.string.action_delete,
                ),
                onClick = viewModel::delete,
                kind = ButtonKind.DANGER,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
