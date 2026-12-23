package com.jwp.app.feature.goals.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.celebration.ConfettiBurst
import com.jwp.app.ui.components.chart.progress.ProgressBar
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import com.jwp.app.ui.theme.palette.parseHexColor
import uniffi.jwp_core.GoalView

/** Màn Mục tiêu tiết kiệm: tiến độ từng mục tiêu, số cần góp mỗi tháng. */
@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onAddGoal: () -> Unit,
    embedded: Boolean = false,
    header: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
) {
    val viewModel = appViewModel(key = "goals") { GoalsViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val body: @Composable () -> Unit = {
        val celebrate = (state as? GoalsUiState.Ready)?.justCompleted
        ConfettiBurst(trigger = celebrate)
        LazyColumn(
            contentPadding = rememberContentPadding(if (embedded) Dimens.ContentBottomInset else OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            header()
            when (val current = state) {
                GoalsUiState.Loading -> item(key = "loading") { LoadingState() }
                is GoalsUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is GoalsUiState.Ready -> {
                    current.justCompleted?.let { name ->
                        item(key = "congrats") {
                            JwpText(
                                text = stringResource(R.string.goals_congrats, name),
                                style = JwpTheme.type.heading,
                                color = JwpTheme.colors.income,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    if (current.goals.isEmpty()) {
                        item(key = "empty") { EmptyState(title = stringResource(R.string.goals_empty)) }
                    }
                    items(current.goals, key = { it.goal.id }, contentType = { "goal" }) { view ->
                        GoalCard(view) { onOpenGoal(view.goal.id) }
                    }
                    item(key = "add") {
                        JwpButton(
                            text = stringResource(R.string.goals_add),
                            onClick = onAddGoal,
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
    if (embedded) body() else OverlayScaffold(title = stringResource(R.string.goals_title), onBack = onBack) { body() }
}

@Composable
private fun GoalCard(view: GoalView, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val goal = view.goal
    val p = view.progress
    val accent = parseHexColor(goal.color) ?: colors.accent
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(text = goal.name, style = JwpTheme.type.bodyStrong, maxLines = 1)
        ProgressBar(
            fraction = p.percent.toInt() / 100f,
            color = if (p.done) colors.income else accent,
            trackColor = colors.surfaceAlt,
        )
        JwpText(
            text = stringResource(R.string.goal_progress, moneyString(p.saved), moneyString(p.target), p.percent.toInt()),
        )
        val note = when {
            p.done -> stringResource(R.string.goal_done) to colors.income
            p.overdue -> stringResource(R.string.goal_overdue, moneyString(p.remaining)) to colors.expense
            p.perMonth != null && p.monthsLeft != null ->
                stringResource(R.string.goal_per_month, moneyString(p.perMonth!!), p.monthsLeft!!.toInt()) to colors.textMuted
            else -> null
        }
        note?.let { (text, color) -> JwpText(text = text, style = JwpTheme.type.caption, color = color) }
    }
}
