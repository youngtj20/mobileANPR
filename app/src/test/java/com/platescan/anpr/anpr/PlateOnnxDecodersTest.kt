package com.platescan.anpr.anpr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

class PlateOnnxDecodersTest {

    private val alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_"

    private fun probsFor(text: String, maxSlots: Int = 10, padChar: Char = '_'): FloatArray {
        val vocab = alphabet.length
        val raw = FloatArray(maxSlots * vocab)
        for (slot in 0 until maxSlots) {
            val base = slot * vocab
            for (c in 0 until vocab) raw[base + c] = 0.01f
            val ch = if (slot < text.length) text[slot] else padChar
            val idx = alphabet.indexOf(ch)
            raw[base + idx] = if (slot < text.length) 0.92f else 0.99f
        }
        return raw
    }

    @Test
    fun ocrDecodesDanishExample() {
        val result = PlateOcrDecoder.decode(probsFor("CU22069"), alphabet, 10, '_')
        assertNotNull(result)
        assertEquals("CU22069", result!!.text)
        assertEquals(0.92f, result.confidence, 0.001f)
    }

    @Test
    fun ocrDecodesNigerianPlate() {
        val result = PlateOcrDecoder.decode(probsFor("GWA277BR"), alphabet, 10, '_')
        assertNotNull(result)
        assertEquals("GWA277BR", result!!.text)
    }

    @Test
    fun ocrReturnsNullForOnlyPadding() {
        val raw = FloatArray(10 * alphabet.length)
        val padIdx = alphabet.indexOf('_')
        for (slot in 0 until 10) raw[slot * alphabet.length + padIdx] = 1f
        assertNull(PlateOcrDecoder.decode(raw, alphabet, 10, '_'))
    }

    @Test
    fun detectorMapsLetterboxedBoxesBackToSourcePixels() {
        val srcW = 840
        val srcH = 560
        val size = 416f
        val ratio = min(size / srcH, size / srcW)
        val newH = Math.round(srcH * ratio)
        val padY = (size - newH) / 2f
        val padX = 0f

        fun row(x1: Int, y1: Int, x2: Int, y2: Int, score: Float): FloatArray = floatArrayOf(
            0f,
            x1 * ratio + padX,
            y1 * ratio + padY,
            x2 * ratio + padX,
            y2 * ratio + padY,
            0f,
            score,
        )

        val raw = row(372, 316, 415, 328, 0.657f) + row(10, 10, 30, 16, 0.10f)
        val results = PlateBoxDecoder.decode(
            raw = raw,
            ratio = ratio,
            padX = padX,
            padY = padY,
            srcWidth = srcW,
            srcHeight = srcH,
            scoreThreshold = 0.25f,
            maxCandidates = 3,
        )
        assertEquals(1, results.size)
        val box = results[0]
        assertTrue(abs(box.left - 372) <= 1)
        assertTrue(abs(box.top - 316) <= 1)
        assertTrue(abs(box.right - 415) <= 1)
        assertTrue(abs(box.bottom - 328) <= 1)
        assertEquals(0.657f, box.score, 0.001f)
    }

    @Test
    fun detectorSuppressesOverlapsAndRespectsCandidateLimit() {
        val srcW = 1000
        val srcH = 1000
        val size = 416f
        val ratio = min(size / srcW, size / srcH)

        fun row(x1: Int, y1: Int, x2: Int, y2: Int, score: Float): FloatArray = floatArrayOf(
            0f, x1 * ratio, y1 * ratio, x2 * ratio, y2 * ratio, 0f, score,
        )

        // A and B overlap heavily (B should be suppressed); C and D are distinct plates and the
        // two-candidate limit must keep the highest-scoring boxes A and C.
        val raw = row(100, 100, 160, 120, 0.80f) +
            row(102, 101, 158, 119, 0.50f) +
            row(400, 400, 480, 430, 0.70f) +
            row(600, 600, 680, 630, 0.60f)

        val results = PlateBoxDecoder.decode(
            raw = raw,
            ratio = ratio,
            padX = 0f,
            padY = 0f,
            srcWidth = srcW,
            srcHeight = srcH,
            scoreThreshold = 0.25f,
            maxCandidates = 2,
        )
        assertEquals(2, results.size)
        assertEquals(0.80f, results[0].score, 0.001f)
        assertEquals(0.70f, results[1].score, 0.001f)
        assertEquals(100, results[0].left)
        assertEquals(100, results[0].top)
        assertEquals(160, results[0].right)
        assertEquals(120, results[0].bottom)
    }

    @Test
    fun detectorRejectsNonPlateAspectRatios() {
        val srcW = 1000
        val srcH = 1000
        val ratio = 0.416f
        // Tall box: 100x300 -> aspect 0.33, should be rejected.
        val raw = floatArrayOf(0f, 100f, 100f, 200f, 400f, 0f, 0.9f)
        val results = PlateBoxDecoder.decode(raw, ratio, 0f, 0f, srcW, srcH, 0.25f, 3)
        assertTrue(results.isEmpty())
    }
}
