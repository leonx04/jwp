package com.jwp.app.feature.plan.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.paycycle.overview.PayCycleActions
import com.jwp.app.feature.plan.calendar.CalendarViewModel
import com.jwp.app.feature.plan.calendar.calendarMode
import com.jwp.app.feature.paycycle.overview.PayCycleUiState
import com.jwp.app.feature.paycycle.overview.PayCycleViewModel
import com.jwp.app.feature.paycycle.overview.cycleReady
import com.jwp.app.feature.plan.schedule.SchedulePrefill
import com.jwp.app.feature.reminders.permission.AskNotificationPermissionOnce
import com.jwp.app.ui.components.form.SegmentedModes
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.theme.dimension.Dimens

/** Hai cách xem phần "Sắp tới". */
enum class UpcomingMode { LIST, CALENDAR, CYCLE }

/** Callback của tab Sắp tới. */
class UpcomingActions(
    val onOpenItem: (scheduleId: Long, dueDate: String) -> Unit,
    val onOpenCredit: (accountId: Long) -> Unit,
    val onOpenSchedule: (Long) -> Unit,
    val onAddSchedule: (SchedulePrefill?) -> Unit,
    val cycle: PayCycleActions,
)

/**
 * Tab Sắp tới: một chỗ trả lời "sắp tới tôi phải trả gì". Chế độ Danh sách (lịch + sao kê trả sau theo mốc thời gian)
 * và chế độ Kỳ lương (từ lương đến tiền còn tiêu, khoản bắt buộc, phong bì).
 */
@Composable
fun UpcomingTab(mode: UpcomingMode, onModeChange: (UpcomingMode) -> Unit, actions: UpcomingActions) {
    val planViewModel = appViewModel(key = "plan") { PlanViewModel(it.gateway, it.changes) }
    val calendarViewModel = appViewModel(key = "plan-calendar") { CalendarViewModel(it.gateway, it.changes) }
    val calendarData by calendarViewModel.data.collectAsStateWithLifecycle()
    val calendarSelected by calendarViewModel.selected.collectAsStateWithLifecycle()
    val cycleViewModel = appViewModel(key = "pay-cycle") { PayCycleViewModel(it.gateway, it.changes) }
    val planState by planViewModel.state.collectAsStateWithLifecycle()
    val cycleState by cycleViewModel.state.collectAsStateWithLifecycle()

    AskNotificationPermissionOnce()

    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        item(key = "mode") {
            SegmentedModes(
                labels = listOf(
                    stringResource(R.string.upcoming_mode_list),
                    stringResource(R.string.upcoming_mode_calendar),
                    stringResource(R.string.cycle_title),
                ),
                selected = mode.ordinal,
                onSelect = { onModeChange(UpcomingMode.entries[it]) },
            )
        }
        when (mode) {
            UpcomingMode.LIST -> when (val current = planState) {
                PlanUiState.Loading -> item(key = "loading") { LoadingState() }
                is PlanUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = planViewModel::retry)
                }
                is PlanUiState.Ready -> planReady(
                    current, actions.onOpenItem, actions.onOpenCredit, actions.onOpenSchedule, actions.onAddSchedule,
                )
            }
            UpcomingMode.CALENDAR -> calendarMode(
                actions.onOpenItem, actions.onOpenCredit, calendarViewModel, calendarData, calendarSelected,
            )
            UpcomingMode.CYCLE -> when (val current = cycleState) {
                PayCycleUiState.Loading -> item(key = "loading") { LoadingState() }
                is PayCycleUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = cycleViewModel::retry)
                }
                is PayCycleUiState.Ready -> cycleReady(current, cycleViewModel, actions.cycle)
            }
        }
    }
}
