package com.jwp.app.core.data

import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Phiên bản dữ liệu dùng chung. Mỗi lần ghi (tạo/sửa/xoá) tăng phiên bản,
 * các màn hình đang hiển thị lắng nghe và tự tải lại.
 */
class DataChanges {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun notifyChanged() {
        _version.update { it + 1 }
    }
}
