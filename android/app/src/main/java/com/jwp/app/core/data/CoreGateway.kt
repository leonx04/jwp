package com.jwp.app.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.jwp_core.JwpCore

/**
 * Cổng duy nhất gọi vào lõi Rust. Mọi lệnh chạy ở luồng nền (IO) nên không bao giờ
 * chặn luồng giao diện, kể cả khi người dùng đổi tab liên tục.
 *
 * Lõi được mở bất đồng bộ lúc khởi động (chạy migration); lệnh đến sớm sẽ chờ lõi sẵn sàng.
 */
class CoreGateway(
    private val core: Deferred<JwpCore>,
    private val changes: DataChanges,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Đọc dữ liệu: không báo thay đổi. */
    suspend fun <T> query(block: (JwpCore) -> T): T =
        withContext(dispatcher) { block(core.await()) }

    /**
     * Ghi dữ liệu. Mặc định báo cho các màn hình tải lại sau khi ghi xong;
     * `notify = false` cho cài đặt giao diện (không ảnh hưởng số liệu).
     */
    suspend fun <T> mutate(notify: Boolean = true, block: (JwpCore) -> T): T {
        val result = withContext(dispatcher) { block(core.await()) }
        if (notify) changes.notifyChanged()
        return result
    }
}
