package com.jwp.app.feature.salary

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.NetBreakdown
import uniffi.jwp_core.Projection

/** Số phần trăm = 100 * tỉ lệ. */
private const val PERCENT = 100

/** Màn Lương và tăng lương: đổi lương gộp ⇄ thực nhận và mô phỏng tăng lương. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalaryScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "salary") { SalaryViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors

    OverlayScaffold(title = stringResource(R.string.salary_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "convert") {
                Card {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JwpChip(
                            text = stringResource(R.string.salary_mode_gross),
                            selected = state.mode == SalaryMode.FROM_GROSS,
                            onClick = { viewModel.setMode(SalaryMode.FROM_GROSS) },
                        )
                        JwpChip(
                            text = stringResource(R.string.salary_mode_net),
                            selected = state.mode == SalaryMode.FROM_NET,
                            onClick = { viewModel.setMode(SalaryMode.FROM_NET) },
                        )
                    }
                    JwpTextField(
                        label = stringResource(if (state.mode == SalaryMode.FROM_GROSS) R.string.salary_gross else R.string.salary_net),
                        value = state.amountText,
                        onValueChange = viewModel::setAmount,
                        placeholder = stringResource(R.string.tx_amount_hint),
                        isAmount = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    JwpTextField(
                        label = stringResource(R.string.salary_dependents),
                        value = state.dependentsText,
                        onValueChange = viewModel::setDependents,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    JwpButton(
                        text = stringResource(R.string.loan_calculate),
                        onClick = viewModel::convert,
                        enabled = !state.working && state.amountText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.breakdown?.let { Breakdown(it, state.mode) }
                    JwpText(text = stringResource(R.string.salary_estimate_note), style = JwpTheme.type.caption, color = colors.textMuted)
                }
            }

            item(key = "simulate") {
                Card {
                    JwpText(text = stringResource(R.string.salary_sim_title), style = JwpTheme.type.heading)
                    MoneyField(R.string.salary_current_income, state.currentIncomeText, viewModel::setCurrentIncome)
                    MoneyField(R.string.salary_new_income, state.newIncomeText, viewModel::setNewIncome)
                    DateField(
                        label = stringResource(R.string.salary_effective),
                        isoDate = state.effectiveFrom,
                        onChange = viewModel::setEffective,
                    )
                    MoneyField(R.string.salary_current_expense, state.currentExpenseText, viewModel::setCurrentExpense)
                    JwpTextField(
                        label = stringResource(R.string.salary_extra_spend),
                        value = state.extraSpendPercentText,
                        onValueChange = viewModel::setExtraSpend,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
                    JwpButton(
                        text = stringResource(R.string.salary_simulate),
                        onClick = viewModel::simulate,
                        enabled = !state.working && state.currentIncomeText.isNotBlank() &&
                            state.newIncomeText.isNotBlank() && state.currentExpenseText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.projection?.let { ProjectionResult(it) }
                }
            }
        }
    }
}

@Composable
private fun MoneyField(labelRes: Int, value: String, onChange: (String) -> Unit) {
    JwpTextField(
        label = stringResource(labelRes),
        value = value,
        onValueChange = onChange,
        placeholder = stringResource(R.string.tx_amount_hint),
        isAmount = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
    )
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(JwpTheme.colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun Breakdown(result: NetBreakdown, mode: SalaryMode) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        JwpText(
            text = if (mode == SalaryMode.FROM_GROSS) {
                stringResource(R.string.salary_result_net, moneyString(result.net))
            } else {
                stringResource(R.string.salary_result_gross, moneyString(result.gross))
            },
            style = JwpTheme.type.bodyStrong,
        )
        JwpText(text = stringResource(R.string.salary_insurance, moneyString(result.insurance)), style = JwpTheme.type.caption)
        JwpText(text = stringResource(R.string.salary_pit, moneyString(result.pit)), style = JwpTheme.type.caption)
    }
}

@Composable
private fun ProjectionResult(projection: Projection) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        JwpText(
            text = stringResource(R.string.salary_extra_per_month, moneyString(projection.extraSurplusPerMonth)),
            style = JwpTheme.type.bodyStrong,
        )
        JwpText(text = stringResource(R.string.salary_total_extra, moneyString(projection.totalExtraSaved)))
        JwpText(
            text = stringResource(
                R.string.salary_saving_rate,
                (projection.baseSavingRate * PERCENT).toInt(),
                (projection.savingRate * PERCENT).toInt(),
            ),
            style = JwpTheme.type.caption,
            color = JwpTheme.colors.textMuted,
        )
        projection.goals.forEach { eta ->
            val earlier = eta.monthsEarlier
            if (earlier != null && earlier > 0) {
                Row { JwpText(text = stringResource(R.string.salary_goal_eta, eta.name, earlier.toInt()), style = JwpTheme.type.caption) }
            }
        }
    }
}
