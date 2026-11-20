package com.jwp.app.ui.theme.dimension

import androidx.compose.ui.unit.dp

/** Khoảng cách và bo góc dùng chung. Không viết số rải rác trong component. */
object Dimens {
    val ScreenPadding = 16.dp
    val Gap = 12.dp
    val GapLarge = 16.dp

    /** Bo góc "đồng tâm": góc trong = góc ngoài − khoảng đệm. */
    val RadiusSmall = 12.dp
    val RadiusMedium = 16.dp
    val RadiusLarge = 24.dp
    val RadiusXLarge = 28.dp

    val TopBarHeight = 56.dp
    val TopBarMargin = 12.dp
    val TabBarHeight = 68.dp
    val TabBarMargin = 14.dp

    /** Chừa chỗ cho thanh trên và thanh tab nổi ở đầu/cuối vùng cuộn. */
    val ContentTopInset = 84.dp
    val ContentBottomInset = 120.dp

    val MinTouchTarget = 48.dp
}
