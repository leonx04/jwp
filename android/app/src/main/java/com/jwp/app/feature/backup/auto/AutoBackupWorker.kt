package com.jwp.app.feature.backup.auto

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.jwp.app.JwpApplication
import com.jwp.app.core.time.todayVn
import com.jwp.app.feature.backup.files.writeText

private const val JSON_MIME = "application/json"

/**
 * Việc nền mỗi ngày: ghi một file sao lưu vào thư mục người dùng đã chọn, rồi xoá bớt bản cũ
 * (giữ [AUTO_BACKUP_KEEP] bản gần nhất, chỉ đụng file có tiền tố của app).
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as JwpApplication).container
        return try {
            val folder = container.gateway.query { it.getSetting(AutoBackupKeys.FOLDER) }
            if (folder.isNullOrEmpty()) return Result.success()
            val now = System.currentTimeMillis()
            val json = container.gateway.mutate(notify = false) { core ->
                val text = core.exportBackup()
                core.setSetting(AutoBackupKeys.LAST_BACKUP_AT, now.toString())
                text
            }
            val tree = Uri.parse(folder)
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val resolver = applicationContext.contentResolver
            val name = "$BACKUP_FILE_PREFIX${todayVn()}-$now.json"
            val file = DocumentsContract.createDocument(resolver, parent, JSON_MIME, name)
            if (file != null) resolver.writeText(file, json)
            prune(tree, parent)
            Result.success()
        } catch (e: Exception) {
            // Thư mục mất quyền hoặc đầy bộ nhớ: lần sau thử lại, không làm hỏng việc nền
            Result.success()
        }
    }

    /** Xoá các file sao lưu cũ vượt quá số lượng giữ lại. */
    private fun prune(tree: Uri, parent: Uri) {
        val resolver = applicationContext.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val files = mutableListOf<Pair<String, String>>() // (tên, mã tài liệu)
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1).orEmpty()
                if (name.startsWith(BACKUP_FILE_PREFIX)) files += name to cursor.getString(0)
            }
        }
        // Tên có dấu thời gian cuối nên sắp theo tên là sắp theo thời gian
        files.sortedByDescending { it.first }.drop(AUTO_BACKUP_KEEP).forEach { (_, id) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }
}
