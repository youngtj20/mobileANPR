package com.platescan.anpr.anpr

import android.graphics.Rect
import kotlin.math.max

/** One recognised text line (with optional bounding box and confidence). */
data class OcrLine(
    val text: String,
    val box: Rect?,
    val confidence: Float?,
)

data class OcrResult(
    val lines: List<OcrLine>,
    val fullText: String,
)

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
