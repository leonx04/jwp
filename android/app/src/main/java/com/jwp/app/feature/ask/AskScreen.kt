package com.jwp.app.feature.ask

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/** Màn Hỏi đáp: gõ câu hỏi tiếng Việt về chi tiêu, số dư, nợ; trả lời ngay từ dữ liệu trên máy. */
@Composable
fun AskScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "ask") { AskViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors
    val examples = listOf(
        stringResource(R.string.ask_example_1),
        stringResource(R.string.ask_example_2),
        stringResource(R.string.ask_example_3),
        stringResource(R.string.ask_example_4),
    )

    OverlayScaffold(title = stringResource(R.string.ask_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "input") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JwpTextField(
                        label = stringResource(R.string.ask_label),
                        value = state.input,
                        onValueChange = viewModel::setInput,
                        placeholder = stringResource(R.string.ask_placeholder),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.ask() }),
                    )
                    state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
                    JwpButton(
                        text = stringResource(R.string.ask_button),
                        onClick = viewModel::ask,
                        enabled = state.input.isNotBlank() && !state.working,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(state.history, key = { "h-${it.question}-${it.hashCode()}" }, contentType = { "answer" }) { entry ->
                ReportCard {
                    JwpText(text = entry.question, style = JwpTheme.type.caption, color = colors.textMuted)
                    JwpText(text = answerSentence(entry.answer, state.lookups), style = JwpTheme.type.bodyStrong)
                }
            }
            item(key = "examples-head") {
                JwpText(
                    text = stringResource(R.string.ask_examples),
                    style = JwpTheme.type.heading,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
            items(examples, key = { "e-$it" }, contentType = { "example" }) { example ->
                JwpButton(
                    text = example,
                    onClick = { viewModel.askExample(example) },
                    kind = ButtonKind.TONAL,
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
