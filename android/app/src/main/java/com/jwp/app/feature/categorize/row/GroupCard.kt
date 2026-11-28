package com.jwp.app.feature.categorize.row

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.Category

/**
 * Thẻ một nhóm giao dịch cần phân loại: tên, dòng mô tả, nút làm theo đề xuất (nếu có) và nút mở bảng chọn danh
 * mục khác. Chạm một danh mục trong bảng là gán luôn.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupCard(
    title: String,
    detail: String,
    suggested: Category?,
    suggestedLabel: String?,
    choices: List<Category>,
    enabled: Boolean,
    onPick: (Long) -> Unit,
) {
    val colors = JwpTheme.colors
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column {
            JwpText(text = title, style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(text = detail, style = JwpTheme.type.caption, color = colors.textMuted)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (suggested != null && suggestedLabel != null) {
                JwpButton(text = suggestedLabel, onClick = { onPick(suggested.id) }, enabled = enabled)
            }
            JwpButton(
                text = stringResource(
                    when {
                        choosing -> R.string.action_done
                        suggested == null -> R.string.categorize_choose
                        else -> R.string.categorize_other
                    },
                ),
                onClick = { choosing = !choosing },
                kind = ButtonKind.TONAL,
                enabled = enabled,
            )
        }
        if (choosing) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { category ->
                    JwpChip(
                        text = category.displayName(),
                        selected = false,
                        onClick = {
                            choosing = false
                            onPick(category.id)
                        },
                    )
                }
            }
        }
    }
}
