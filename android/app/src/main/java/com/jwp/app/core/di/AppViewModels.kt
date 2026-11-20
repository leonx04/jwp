package com.jwp.app.core.di

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/** Các đối tượng dùng chung của app, cấp cho cả cây giao diện. */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("Thiếu LocalAppContainer: bọc giao diện trong CompositionLocalProvider")
}

/**
 * Lấy ViewModel gắn với vòng đời của màn hình; `create` nhận [AppContainer] để dựng.
 * ViewModel sống qua việc xoay màn hình và đổi tab nên không tải lại dữ liệu vô ích.
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(
        key = key,
        factory = viewModelFactory { initializer { create(container) } },
    )
}
