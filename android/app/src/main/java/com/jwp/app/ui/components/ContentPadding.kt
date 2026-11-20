package com.jwp.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import com.jwp.app.ui.theme.Dimens

/**
 * Khoảng đệm cho vùng cuộn: chừa chỗ cho thanh trạng thái, thanh tiêu đề kính ở trên
 * và thanh tab kính ở dưới, để nội dung cuộn được tới sát mà không bị che mất.
 */
@Composable
fun rememberContentPadding(): PaddingValues {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return PaddingValues(
        start = Dimens.ScreenPadding,
        end = Dimens.ScreenPadding,
        top = top + Dimens.ContentTopInset,
        bottom = bottom + Dimens.ContentBottomInset,
    )
}
