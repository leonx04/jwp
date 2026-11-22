package com.jwp.app.feature.accounts.form

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.jwp.app.core.images.CustomIconStore
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.accounts.common.ACCOUNT_KINDS
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.colorpicker.ColorSwatches
import com.jwp.app.ui.components.iconcatalog.iconForAccount
import com.jwp.app.ui.components.iconpicker.IconPicker
import com.jwp.app.ui.theme.palette.parseHexColor
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.feature.accounts.common.labelRes

/** Form tạo ví (`accountId == null`) hoặc sửa ví. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountFormSheet(accountId: Long?, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "account-form-${accountId ?: 0}") {
        AccountFormViewModel(it.gateway, accountId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    // Ảnh biểu tượng tự chọn (logo ngân hàng, ví điện tử...): xử lý nền rồi gán khoá `img:<mã>` cho ví
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch { runCatching { CustomIconStore.save(context, uri) }.onSuccess(viewModel::setIcon) }
        }
    }

    val colors = JwpTheme.colors
    JwpSheet(
        title = stringResource(if (state.editing) R.string.accounts_edit else R.string.accounts_new),
        onClose = onClose,
    ) {
        JwpTextField(
            label = stringResource(R.string.field_name),
            value = state.name,
            onValueChange = viewModel::setName,
        )
        JwpText(text = stringResource(R.string.accounts_kind), style = JwpTheme.type.caption, color = colors.textMuted)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ACCOUNT_KINDS.forEach { kind ->
                JwpChip(
                    text = stringResource(kind.labelRes()),
                    selected = state.kind == kind,
                    onClick = { viewModel.setKind(kind) },
                )
            }
        }
        JwpTextField(
            label = stringResource(R.string.accounts_initial_balance),
            value = state.balanceText,
            onValueChange = viewModel::setBalance,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )

        if (state.isCredit) {
            CreditFields(state, viewModel)
        }

        JwpText(text = stringResource(R.string.accounts_color), style = JwpTheme.type.caption, color = colors.textMuted)
        ColorSwatches(selected = state.color, onSelect = viewModel::setColor)

        JwpText(text = stringResource(R.string.icon_title), style = JwpTheme.type.caption, color = colors.textMuted)
        IconPicker(
            selected = state.icon,
            preview = iconForAccount(state.icon, state.kind),
            accent = parseHexColor(state.color) ?: colors.accent,
            onSelect = viewModel::setIcon,
            onPickImage = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )

        JwpChip(
            text = stringResource(R.string.accounts_include_in_total),
            selected = state.includeInTotal,
            onClick = { viewModel.setIncludeInTotal(!state.includeInTotal) },
        )

        state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
        JwpButton(
            text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
            onClick = viewModel::save,
            enabled = !state.saving && state.name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.editing) {
            JwpButton(
                text = stringResource(if (state.archived) R.string.accounts_unarchive else R.string.accounts_archive),
                onClick = viewModel::toggleArchive,
                kind = ButtonKind.TONAL,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Các trường riêng của ví trả sau / thẻ tín dụng. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreditFields(state: AccountFormState, viewModel: AccountFormViewModel) {
    val colors = JwpTheme.colors
    JwpTextField(
        label = stringResource(R.string.accounts_credit_limit),
        value = state.limitText,
        onValueChange = viewModel::setLimit,
        placeholder = stringResource(R.string.tx_amount_hint),
        isAmount = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
    )
    JwpTextField(
        label = stringResource(R.string.accounts_statement_day),
        value = state.statementDayText,
        onValueChange = viewModel::setStatementDay,
        placeholder = stringResource(R.string.accounts_day_hint),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    JwpTextField(
        label = stringResource(R.string.accounts_due_day),
        value = state.dueDayText,
        onValueChange = viewModel::setDueDay,
        placeholder = stringResource(R.string.accounts_day_hint),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    if (state.otherAccounts.isNotEmpty()) {
        JwpText(
            text = stringResource(R.string.accounts_payment_account),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            JwpChip(
                text = stringResource(R.string.accounts_payment_none),
                selected = state.paymentAccountId == null,
                onClick = { viewModel.setPaymentAccount(null) },
            )
            state.otherAccounts.forEach { account ->
                JwpChip(
                    text = account.name,
                    selected = state.paymentAccountId == account.id,
                    onClick = { viewModel.setPaymentAccount(account.id) },
                )
            }
        }
    }
}
