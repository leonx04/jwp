package com.jwp.app.feature.backup.screen

import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.jwp.app.feature.backup.files.readText
import com.jwp.app.feature.backup.files.writeText
import kotlinx.coroutines.launch

/** Hộp chọn file để đọc: đọc chữ ở luồng IO rồi trao cho [onText]. */
@Composable
internal fun rememberOpenTextLauncher(
    onText: (String) -> Unit,
    onFailure: (Throwable) -> Unit,
): ManagedActivityResultLauncher<Array<String>, Uri?> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.readText(uri) }.onSuccess(onText).onFailure(onFailure)
        }
    }
}

/** Hộp chọn nơi lưu file: dựng nội dung bằng [content] rồi ghi ở luồng IO. */
@Composable
internal fun rememberSaveLauncher(
    mime: String,
    content: suspend () -> String,
    onSaved: () -> Unit,
    onFailure: (Throwable) -> Unit,
): ManagedActivityResultLauncher<String, Uri?> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.writeText(uri, content()) }.onSuccess { onSaved() }.onFailure(onFailure)
        }
    }
}

