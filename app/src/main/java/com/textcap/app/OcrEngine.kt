package com.textcap.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device text recognition using Google ML Kit. Works offline; nothing leaves the phone.
 *
 * Accuracy helpers:
 *  - small images / crops are enlarged so letters are big enough to read reliably
 *  - two extra passes are tried: a high-contrast greyscale copy (faint print) and a
 *    cleaned black-and-white copy with grey shading and underlines removed ([ImageFilters]);
 *    the pass ML Kit is most confident about is kept
 *  - common mistakes ("/" read as "I") are corrected by [OcrFixes]
 */
object OcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognize(context: Context, uri: Uri, mode: LayoutMode = LayoutMode.Paragraphs): String =
        recognize(ImageUtils.load(context, uri), mode)

    /** Reads text from an (already cropped / rotated) bitmap. */
    suspend fun recognize(bitmap: Bitmap, mode: LayoutMode = LayoutMode.Paragraphs): String {
        val base = withContext(Dispatchers.Default) { enlarge(bitmap) }
        var best = process(InputImage.fromBitmap(base, 0))
        var bestScore = score(best)

        // Pass 2: high contrast (faint print, photocopies)
        runCatching {
            val enhanced = withContext(Dispatchers.Default) { highContrast(base) }
            val t = process(InputImage.fromBitmap(enhanced, 0))
            enhanced.recycle()
            val sc = score(t)
            if (sc > bestScore * 1.03) { best = t; bestScore = sc }
        }
        // Pass 3: cleaned page — grey shading, shadows, underlines and strike-throughs removed
        runCatching {
            val clean = withContext(Dispatchers.Default) { cleaned(base) }
            val t = process(InputImage.fromBitmap(clean, 0))
            clean.recycle()
            val sc = score(t)
            if (sc > bestScore * 1.03) { best = t; bestScore = sc }
        }
        if (base !== bitmap) base.recycle()

        val lines = best.textBlocks.flatMapIndexed { bi, block ->
            block.lines.map { l ->
                val r = l.boundingBox
                OcrLine(l.text, r?.left ?: 0, r?.top ?: 0, r?.right ?: 0, r?.bottom ?: 0, bi)
            }
        }
        val text = when (mode) {
            LayoutMode.Paragraphs -> TextReflow.reflow(lines)
            LayoutMode.Lines -> TextReflow.keepLines(lines)
            LayoutMode.Layout -> TextReflow.keepLayout(lines)
        }
        return OcrFixes.apply(text)
    }

    /** Confidence-weighted amount of text: rewards passes that read more, and read it more surely. */
    private fun score(t: Text): Double = t.textBlocks.sumOf { b ->
        b.lines.sumOf { l ->
            val n = l.text.count { it.isLetterOrDigit() }
            val c = l.confidence.toDouble().takeIf { it > 0 } ?: 0.5
            n * c * c
        }
    }

    /** Black-and-white copy with shading and lines removed (see [ImageFilters]). */
    private fun cleaned(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val out = ImageFilters.cleanDocument(px, w, h)
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private suspend fun process(image: InputImage): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    /** Enlarges small images (e.g. a tight crop) so the long side is at least ~2000 px. */
    private fun enlarge(b: Bitmap): Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest >= 2000) return b
        val s = (2000f / longest).coerceAtMost(3f)
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
    }

    /** Greyscale copy with stronger contrast — makes faint or grey print darker and crisper. */
    private fun highContrast(b: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val grey = ColorMatrix().apply { setSaturation(0f) }
        val c = 1.6f                       // contrast
        val t = (-0.5f * c + 0.5f) * 255f  // keep mid-grey in place
        val contrast = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        grey.postConcat(contrast)
        Canvas(out).drawBitmap(b, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(grey) })
        return out
    }
}
