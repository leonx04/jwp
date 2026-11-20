package com.jwp.app.core

import android.content.Context
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import uniffi.jwp_core.JwpCore
import java.io.File

/** Tên file dữ liệu SQLite trong thư mục riêng của app. */
private const val DATABASE_FILE_NAME = "jwp.db"

/** Các đối tượng sống suốt vòng đời app. Tạo một lần ở [com.jwp.app.JwpApplication]. */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val changes = DataChanges()

    val gateway = CoreGateway(
        core = scope.async(Dispatchers.IO) {
            JwpCore.open(File(context.filesDir, DATABASE_FILE_NAME).absolutePath)
        },
        changes = changes,
    )
}
