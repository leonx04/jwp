package com.jwp.app.feature.plan.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.Category
import uniffi.jwp_core.EndType
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Frequency
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.Schedule
import uniffi.jwp_core.ScheduleInput
import uniffi.jwp_core.WeekendRule
import uniffi.jwp_core.parseAmount

private class Loaded(
    val accounts: List<Account>,
    val categories: List<Category>,
    val schedule: Schedule?,
)

/** Tạo lịch mới (`scheduleId == null`, có thể điền sẵn từ gợi ý) hoặc sửa lịch có sẵn. */
class ScheduleFormViewModel(
    private val gateway: CoreGateway,
    private val scheduleId: Long?,
    private val prefill: SchedulePrefill?,
) : ViewModel() {

    private val _state = MutableStateFlow(ScheduleFormState(editing = scheduleId != null))
    val state: StateFlow<ScheduleFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val data = gateway.query { core ->
                    Loaded(
                        accounts = core.listAccounts(includeArchived = false),
                        categories = core.listCategories(includeArchived = false),
                        schedule = scheduleId?.let(core::getSchedule),
                    )
                }
                _state.update { it.fillFrom(data) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    private fun ScheduleFormState.fillFrom(data: Loaded): ScheduleFormState {
        val base = copy(accounts = data.accounts, categories = data.categories, loading = false)
        data.schedule?.let { s ->
            return base.copy(
                flow = s.flow,
                amountText = s.amount.toString(),
                isEstimate = s.isEstimate,
                title = s.title,
                accountId = s.accountId,
                categoryId = s.categoryId,
                startDate = s.startDate,
                frequency = s.frequency,
                intervalText = s.interval.toString(),
                weekdays = s.weekdays.map { it.toInt() }.toSet(),
                monthDayText = s.monthDay?.toString().orEmpty(),
                weekendRule = s.weekendRule,
                endType = s.endType,
                endDate = s.endDate ?: base.endDate,
                endCountText = s.endCount?.toString() ?: base.endCountText,
                autoPost = s.autoPost,
                remindDaysText = s.remindDaysBefore.toString(),
                remindTime = s.remindTime,
                active = s.active,
            )
        }
        prefill?.let { p ->
            return base.copy(
                flow = p.flow,
                amountText = p.amount.toString(),
                title = p.title,
                accountId = p.accountId,
                categoryId = p.categoryId,
                monthDayText = p.dayOfMonth.toString(),
                // Lần tới theo ngày đó: nếu hôm nay đã qua ngày thì lấy tháng sau
                startDate = nextDayOfMonth(p.dayOfMonth),
            )
        }
        return base
    }

    private fun nextDayOfMonth(day: Int): String {
        val today = todayVn()
        val thisMonth = today.withDayOfMonth(day.coerceAtMost(today.lengthOfMonth()))
        return (if (thisMonth.isBefore(today)) {
            val next = today.plusMonths(1)
            next.withDayOfMonth(day.coerceAtMost(next.lengthOfMonth()))
        } else {
            thisMonth
        }).toIso()
    }

    // ---- Chỉnh sửa trường ----

    fun setFlow(value: Flow) = _state.update { it.copy(flow = value, errorRes = null) }
    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }
    fun setEstimate(value: Boolean) = _state.update {
        it.copy(isEstimate = value, autoPost = if (value) false else it.autoPost)
    }
    fun setTitle(value: String) = _state.update { it.copy(title = value) }
    fun setAccount(id: Long) = _state.update { it.copy(accountId = id) }
    fun setCategory(id: Long?) = _state.update { it.copy(categoryId = id) }
    fun setStartDate(value: String) = _state.update { it.copy(startDate = value) }
    fun setFrequency(value: Frequency) = _state.update { it.copy(frequency = value) }
    fun setInterval(value: String) = _state.update { it.copy(intervalText = value, errorRes = null) }
    fun toggleWeekday(day: Int) = _state.update {
        it.copy(weekdays = if (day in it.weekdays) it.weekdays - day else it.weekdays + day)
    }
    fun setMonthDay(value: String) = _state.update { it.copy(monthDayText = value, errorRes = null) }
    fun setWeekendRule(value: WeekendRule) = _state.update { it.copy(weekendRule = value) }
    fun setEndType(value: EndType) = _state.update { it.copy(endType = value) }
    fun setEndDate(value: String) = _state.update { it.copy(endDate = value) }
    fun setEndCount(value: String) = _state.update { it.copy(endCountText = value, errorRes = null) }
    fun setAutoPost(value: Boolean) = _state.update { it.copy(autoPost = value && !it.isEstimate) }
    fun setRemindDays(value: String) = _state.update { it.copy(remindDaysText = value, errorRes = null) }
    fun setRemindTime(value: String) = _state.update { it.copy(remindTime = value, errorRes = null) }
    fun setActive(value: Boolean) = _state.update { it.copy(active = value) }

    // ---- Lưu / xoá ----

    fun save() {
        val s = _state.value
        val accountId = s.effectiveAccountId ?: return
        // Số nhập dở (chữ, rỗng) là lỗi đầu vào, báo ngay thay vì để Rust từ chối
        val interval = s.intervalText.trim().toUIntOrNull()
        val remindDays = s.remindDaysText.trim().toUIntOrNull()
        val monthDay = s.monthDayText.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: return invalid() }
        val endCount = s.endCountText.trim().toUIntOrNull()
        if (interval == null || remindDays == null) return invalid()
        write(s) { core ->
            val input = ScheduleInput(
                flow = s.flow,
                amount = parseAmount(s.amountText),
                isEstimate = s.isEstimate,
                accountId = accountId,
                categoryId = s.effectiveCategoryId,
                title = s.title,
                note = null,
                startDate = s.startDate,
                frequency = s.frequency,
                interval = interval,
                weekdays = if (s.frequency == Frequency.WEEKLY) s.weekdays.sorted().map { it.toUInt() } else emptyList(),
                monthDay = if (s.frequency == Frequency.MONTHLY) monthDay else null,
                weekendRule = s.weekendRule,
                endType = s.endType,
                endDate = if (s.endType == EndType.UNTIL) s.endDate else null,
                endCount = if (s.endType == EndType.COUNT) endCount else null,
                autoPost = s.autoPost,
                remindDaysBefore = remindDays,
                remindTime = s.remindTime,
                active = s.active,
            )
            if (scheduleId == null) core.createSchedule(input) else core.updateSchedule(scheduleId, input)
        }
    }

    private fun invalid() = _state.update { it.copy(errorRes = R.string.error_invalid_input) }

    /** Lần bấm đầu chỉ hỏi lại; lần hai mới xoá. */
    fun delete() {
        val id = scheduleId ?: return
        val s = _state.value
        if (s.saving) return
        if (!s.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        write(s) { it.deleteSchedule(id) }
    }

    private fun write(current: ScheduleFormState, block: (JwpCore) -> Unit) {
        if (current.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate(block = block)
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = R.string.error_invalid_input) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
