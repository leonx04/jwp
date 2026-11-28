package com.jwp.app.feature.receipt.recent.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.content.ContentResolver
import android.provider.MediaStore
import com.jwp.app.feature.receipt.recent.logic.pickSuggestion
import com.jwp.app.feature.receipt.recent.model.ScreenshotCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Số ảnh mới nhất đem ra xét: đủ để vượt qua vài ảnh không phải ảnh chụp màn hình. */
private const val QUERY_LIMIT = 15

private const val PREFS = "screenshot_suggestion"
private const val KEY_HANDLED_ID = "handled_id"

/** Đọc ảnh chụp màn hình gần đây từ thư viện máy. Chỉ đọc trên máy, không sao chép hay gửi đi. */
object RecentScreenshots {

    /**
     * Cần quyền đọc **mọi** ảnh: nếu người dùng chỉ cho chọn vài ảnh thì ảnh mới chụp không nằm trong số đó
     * nên không gợi ý được.
     */
    fun hasAccess(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED

    fun uriOf(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

    /** Ảnh nên gợi ý lúc này; `null` nếu chưa cấp quyền, không có ảnh mới, hoặc đã dùng / bỏ qua. */
    suspend fun suggestion(context: Context, nowMs: Long = System.currentTimeMillis()): ScreenshotCandidate? {
        if (!hasAccess(context)) return null
        return withContext(Dispatchers.IO) {
            val latest = runCatching { latestImages(context) }.getOrDefault(emptyList())
            pickSuggestion(latest, nowMs, handledId(context), context.packageName)
        }
    }

    /** Ghi nhớ ảnh đã dùng hoặc đã bỏ qua để không gợi ý lại. */
    fun markHandled(context: Context, id: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_HANDLED_ID, id).apply()
    }

    private fun handledId(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_HANDLED_ID, 0L)

    private fun latestImages(context: Context): List<ScreenshotCandidate> {
        val columns = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_ADDED,
        )
        val query = Bundle().apply {
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Images.Media.DATE_ADDED))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
            putInt(ContentResolver.QUERY_ARG_LIMIT, QUERY_LIMIT)
        }
        val result = mutableListOf<ScreenshotCandidate>()
        context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, columns, query, null)?.use { cursor ->
            while (cursor.moveToNext() && result.size < QUERY_LIMIT) {
                result += ScreenshotCandidate(
                    id = cursor.getLong(0),
                    name = cursor.getString(1).orEmpty(),
                    folder = cursor.getString(2).orEmpty(),
                    // DATE_ADDED tính bằng giây
                    addedAtMs = cursor.getLong(3) * 1000L,
                )
            }
        }
        return result
    }
}
