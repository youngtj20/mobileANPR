package com.platescan.anpr.anpr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlin.math.max

data class OcrLine(
    val text: String,
    val box: Rect?,
    val confidence: Float?,
)

data class OcrResult(
    val lines: List<OcrLine>,
    val fullText: String,
)

/**
 * Thin coroutine wrapper around ML Kit's bundled on-device Latin text recogniser.
 * Calls are serialised because the recogniser is shared by live analysis and photo capture.
 */
class PlateOcrEngine {

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val mutex = Mutex()

    suspend fun recognize(bitmap: Bitmap): OcrResult = mutex.withLock {
        val input = InputImage.fromBitmap(bitmap, 0)
        val recognised = recognizer.process(input).await()
        val lines = ArrayList<OcrLine>()
        for (block in recognised.textBlocks) {
            for (line in block.lines) {
                val text = line.text.trim()
                if (text.isEmpty()) continue
                val confidence = runCatching { line.confidence }.getOrNull()
                    ?.takeIf { it.isFinite() && it > 0f }
                    ?.coerceAtMost(1f)
                lines += OcrLine(text = text, box = line.boundingBox, confidence = confidence)
            }
        }
        lines.sortWith(compareBy({ it.box?.top ?: 0 }, { it.box?.left ?: 0 }))
        OcrResult(lines = lines, fullText = recognised.text)
    }
}

internal fun unionRects(rects: List<Rect?>): Rect? {
    val present = rects.filterNotNull()
    if (present.isEmpty()) return null
    var left = present.first().left
    var top = present.first().top
    var right = present.first().right
    var bottom = present.first().bottom
    for (r in present.drop(1)) {
        left = minOf(left, r.left)
        top = minOf(top, r.top)
        right = maxOf(right, r.right)
        bottom = maxOf(bottom, r.bottom)
    }
    return Rect(left, top, right, bottom)
}

internal fun averageConfidence(lines: List<OcrLine>): Float? {
    val values = lines.mapNotNull { it.confidence }
    if (values.isEmpty()) return null
    return values.average().toFloat().coerceIn(0f, 1f)
}

internal fun rectGap(a: Rect?, b: Rect?): Int {
    if (a == null || b == null) return Int.MAX_VALUE
    val vertical = max(0, max(a.top, b.top) - minOf(a.bottom, b.bottom))
    val horizontalOverlap = minOf(a.right, b.right) - max(a.left, b.left)
    return if (horizontalOverlap > 0) vertical else Int.MAX_VALUE
}
