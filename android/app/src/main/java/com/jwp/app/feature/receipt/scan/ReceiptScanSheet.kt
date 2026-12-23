package com.jwp.app.feature.receipt.scan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.launch.MAX_BATCH_IMAGES
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.receipt.clipboard.readClipboardImage
import com.jwp.app.feature.receipt.paste.ImagePasteField
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.receipt.recent.data.RecentScreenshots
import com.jwp.app.feature.receipt.recent.ui.EnableSuggestionPrompt
import com.jwp.app.feature.receipt.recent.ui.ScreenshotSuggestionCard
import com.jwp.app.feature.receipt.recent.ui.rememberScreenshotSuggestion
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import java.io.File
import kotlinx.coroutines.delay

private const val SHARE_DIR = "share"
private const val CAPTURE_FILE = "receipt-capture.jpg"

/** Thời gian chờ bảng trượt hiện xong trước khi dán tự động. */
private const val SHEET_SETTLE_MS = 350L

/**
 * Quét biên lai: chụp ảnh hoặc chọn ảnh có sẵn (ảnh chụp màn hình app ngân hàng / ví điện tử, hoá đơn giấy),
 * đọc chữ trên máy rồi mở form nhập với số tiền, người nhận, ngày, nội dung đã điền sẵn. Người dùng soát lại
 * rồi mới lưu. `onResult` nhận dữ liệu điền sẵn.
 */
@Composable
fun ReceiptScanSheet(
    onClose: () -> Unit,
    onResult: (EntryPrefill) -> Unit,
    pasteNow: Boolean = false,
    imageUri: String? = null,
    onBatch: (List<String>) -> Unit = {},
) {
    val viewModel = appViewModel(key = "receipt-scan") { ReceiptScanViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = JwpTheme.colors

    // Ảnh chụp ghi vào thư mục cache dùng chung với chia sẻ (xem share_paths.xml), hệ thống tự dọn
    val captureUri: Uri = remember {
        val file = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }.let { File(it, CAPTURE_FILE) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) viewModel.scan(context, captureUri, onResult)
    }
    // Chọn một ảnh thì đọc luôn; chọn nhiều ảnh thì sang màn duyệt cả lô
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH_IMAGES)) { uris ->
        when {
            uris.size == 1 -> viewModel.scan(context, uris.first(), onResult)
            uris.size > 1 -> onBatch(uris.take(MAX_BATCH_IMAGES).map(Uri::toString))
        }
    }

    val pasteFocus = remember { FocusRequester() }
    var photoAccess by remember { mutableStateOf(RecentScreenshots.hasAccess(context)) }
    val screenshot = rememberScreenshotSuggestion(refreshKey = photoAccess)
    LifecycleResumeEffect(Unit) {
        // Có thể vừa đổi quyền trong cài đặt hệ thống
        photoAccess = RecentScreenshots.hasAccess(context)
        onPauseOrDispose { }
    }

    // Có ảnh trong bộ nhớ tạm thì đọc ngay; không thì đưa con trỏ vào ô dán để bàn phím hiện lên cùng ảnh nó đang giữ
    fun pasteFromClipboard() {
        val pasted = readClipboardImage(context)
        if (pasted != null) {
            viewModel.scan(context, pasted, onResult)
        } else {
            viewModel.clear()
            runCatching { pasteFocus.requestFocus() }
        }
    }

    // Mở từ menu "Dán ảnh biên lai": dán luôn, khỏi bấm thêm. Chờ bảng trượt dựng xong thì mới đặt con trỏ được.
    // Đang có ảnh vừa chụp để gợi ý thì không bật bàn phím, kẻo che mất thẻ gợi ý
    LaunchedEffect(pasteNow) {
        if (pasteNow) {
            delay(SHEET_SETTLE_MS)
            if (readClipboardImage(context) != null || RecentScreenshots.suggestion(context) == null) pasteFromClipboard()
        }
    }

    // Mở từ thẻ gợi ý ảnh vừa chụp: đọc luôn ảnh đó
    LaunchedEffect(imageUri) {
        if (imageUri != null) viewModel.scan(context, Uri.parse(imageUri), onResult)
    }

    JwpSheet(title = stringResource(R.string.receipt_title), onClose = onClose) {
        JwpText(text = stringResource(R.string.receipt_hint), style = JwpTheme.type.caption, color = colors.textMuted)
        screenshot.suggestion?.let { shot ->
            ScreenshotSuggestionCard(
                screenshot = shot,
                onUse = {
                    screenshot.consume()
                    viewModel.scan(context, RecentScreenshots.uriOf(shot.id), onResult)
                },
                onDismiss = screenshot.consume,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(
                text = stringResource(R.string.receipt_take_photo),
                onClick = { camera.launch(captureUri) },
                enabled = !state.working,
                modifier = Modifier.weight(1f),
            )
            JwpButton(
                text = stringResource(R.string.receipt_pick_image),
                onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                kind = ButtonKind.TONAL,
                enabled = !state.working,
                modifier = Modifier.weight(1f),
            )
        }
        JwpButton(
            text = stringResource(R.string.receipt_paste_image),
            onClick = { pasteFromClipboard() },
            kind = ButtonKind.TONAL,
            enabled = !state.working,
            modifier = Modifier.fillMaxWidth(),
        )
        ImagePasteField(focusRequester = pasteFocus, onImage = { viewModel.scan(context, it, onResult) })
        if (state.working) {
            JwpText(text = stringResource(R.string.receipt_reading), color = colors.textMuted)
        }
        state.errorRes?.let {
            JwpText(text = stringResource(it), color = colors.expense)
            // Không đọc được ảnh thì vẫn nhập tay được, không bắt người dùng chụp lại
            JwpButton(
                text = stringResource(R.string.receipt_enter_manually),
                onClick = { viewModel.clear(); onResult(EntryPrefill(kind = EntryKind.EXPENSE)) },
                kind = ButtonKind.TONAL,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        state.duplicateRef?.let { ref ->
            JwpText(text = stringResource(R.string.receipt_duplicate, ref), color = colors.expense)
            JwpButton(
                text = stringResource(R.string.receipt_duplicate_continue),
                onClick = { viewModel.confirmDuplicate(onResult) },
                kind = ButtonKind.TONAL,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!photoAccess) EnableSuggestionPrompt(onGranted = { photoAccess = true })
        JwpText(text = stringResource(R.string.receipt_privacy), style = JwpTheme.type.caption, color = colors.textMuted)
    }
}
