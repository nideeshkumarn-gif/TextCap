package com.textcap.app

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device text recognition using Google ML Kit. Works offline. */
object OcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /** @param joinLines re-join printed lines into flowing paragraphs (see [TextReflow]). */
    suspend fun recognize(context: Context, uri: Uri, joinLines: Boolean = true): String {
        // fromFilePath also applies the photo's EXIF rotation
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        return recognize(image, joinLines)
    }

    /** Reads text from an (already cropped / rotated) bitmap. */
    suspend fun recognize(bitmap: Bitmap, joinLines: Boolean = true): String =
        recognize(InputImage.fromBitmap(bitmap, 0), joinLines)

    private suspend fun recognize(image: InputImage, joinLines: Boolean): String {
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val text = if (joinLines) {
                        val lines = result.textBlocks.flatMapIndexed { bi, block ->
                            block.lines.map { l ->
                                val r = l.boundingBox
                                OcrLine(l.text, r?.left ?: 0, r?.top ?: 0, r?.right ?: 0, r?.bottom ?: 0, bi)
                            }
                        }
                        TextReflow.reflow(lines)
                    } else {
                        // One printed line per line, no blank lines
                        result.textBlocks.joinToString("\n") { it.text.trim() }
                    }
                    cont.resume(text)
                }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
    }
}
