package com.jwp.app.feature.shell

import uniffi.jwp_core.Flow

/** Bảng trượt đang được yêu cầu mở. `null` nghĩa là không mở bảng nào. */
sealed interface SheetRequest {
    data class AddTransaction(val kind: Flow) : SheetRequest
    data object AddAccount : SheetRequest
}
