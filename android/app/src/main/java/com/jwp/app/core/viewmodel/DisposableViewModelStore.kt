package com.jwp.app.core.viewmodel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/**
 * Cấp một kho ViewModel riêng cho phần giao diện bên trong; kho bị xoá khi phần này rời khỏi màn hình.
 *
 * Dùng cho bảng trượt / form: ViewModel của chúng phải bắt đầu mới mỗi lần mở. Nếu dùng kho cấp Activity
 * thì ViewModel cũ (đã `done = true`) bị dùng lại và form tự đóng ngay khi mở lần sau.
 */
@Composable
fun ProvideDisposableViewModelStore(content: @Composable () -> Unit) {
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
