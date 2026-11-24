package com.jwp.app.feature.receipt.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Nhận dạng chữ trên ảnh bằng ML Kit (mô hình Latin đóng gói sẵn trong app, chạy hoàn toàn trên máy, không cần mạng).
 * Tiếng Việt viết bằng chữ Latin nên đọc được; dấu hay bị mất hoặc sai, phần lõi Rust đã chịu được điều đó.
 */
object ReceiptRecognizer {

    /** Đọc ảnh tại `uri` (tự xoay đúng chiều theo EXIF) và trả về các dòng chữ kèm toạ độ. */
    suspend fun recognize(context: Context, uri: Uri): List<OcrLine> {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { text ->
                        val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                            line.boundingBox?.let { box -> OcrLine(line.text, box.left, box.top, box.right, box.bottom) }
                        }
                        continuation.resume(lines)
                    }
                    .addOnFailureListener { continuation.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
    }
}
