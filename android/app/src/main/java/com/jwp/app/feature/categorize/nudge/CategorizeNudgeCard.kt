package com.jwp.app.feature.categorize.nudge

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/** Chỉ nhắc khi app đoán được từng này giao dịch trở lên: ít hơn thì chưa đáng chiếm chỗ ở màn Hôm nay. */
const val CATEGORIZE_NUDGE_MIN = 3

/** Thẻ ở Hôm nay: có khoản chưa phân loại mà app đoán được danh mục, chạm để duyệt. */
@Composable
fun CategorizeNudgeCard(count: Int, onOpen: () -> Unit) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(16.dp),
    ) {
        JwpText(text = pluralStringResource(R.plurals.categorize_nudge_title, count, count), style = JwpTheme.type.bodyStrong)
        JwpText(text = stringResource(R.string.categorize_nudge_action), style = JwpTheme.type.caption, color = colors.accent)
    }
}
