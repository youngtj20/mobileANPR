package com.platescan.anpr.anpr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One detected plate rectangle in source-image pixels with its detection confidence. */
data class PlateDetection(
    val rect: Rect,
    val score: Float,
)

/**
 * YOLOv9 "end2end" license-plate detector (open-image-models, `yolo-v9-t-416-license-plate-end2end`)
 * running on-device with ONNX Runtime.
 *
 * Input: RGB, letterboxed to [1, 3, S, S], float32 scaled 0..1 (BGR->RGB + HWC->CHW + /255, matching
 * the upstream Python pre-processing). Output: [N, 7] rows of
 * `[batchIndex, x1, y1, x2, y2, classId, score]` in input-letterbox pixels; NMS is baked into the
 * end2end model.
 */
class OnnxPlateDetector(context: Context) {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String
    private val outputName: String
    private val inputSize: Int
    private val lock = Any()

    init {
        val modelBytes = context.applicationContext.assets.open(MODEL_ASSET).use { it.readBytes() }
        session = OrtSession.SessionOptions().use { options ->
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            env.createSession(modelBytes, options)
        }
        inputName = session.inputNames.first()
        outputName = session.outputNames.first()
        val dim = runCatching {
            (session.inputInfo[inputName]?.info as? TensorInfo)?.shape?.getOrNull(2)?.toInt()
        }.getOrNull()
        inputSize = dim?.takeIf { it > 0 } ?: DEFAULT_INPUT_SIZE
    }

    /** Returns up to [maxCandidates] plate rectangles in [bitmap] pixel coordinates. */
    fun detect(
        bitmap: Bitmap,
        maxCandidates: Int = 3,
        scoreThreshold: Float = DEFAULT_SCORE_THRESHOLD,
    ): List<PlateDetection> {
        if (bitmap.isRecycled || bitmap.width < 8 || bitmap.height < 8 || maxCandidates <= 0) {
            return emptyList()
        }
        return synchronized(lock) { runDetection(bitmap, maxCandidates, scoreThreshold) }
    }

    /** Runs one inference on a blank frame so the native session and thread pool are ready. */
    fun warmUp() {
        val blank = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
        try {
            detect(blank, maxCandidates = 1)
        } finally {
            if (!blank.isRecycled) blank.recycle()
        }
    }

    private fun runDetection(
        bitmap: Bitmap,
        maxCandidates: Int,
        scoreThreshold: Float,
    ): List<PlateDetection> {
        val srcW = bitmap.width
        val srcH = bitmap.height
        val size = inputSize
        val ratio = min(size / srcH.toFloat(), size / srcW.toFloat())
        val newW = max(1, (srcW * ratio).roundToInt())
        val newH = max(1, (srcH * ratio).roundToInt())
        val padX = (size - newW) / 2f
        val padY = (size - newH) / 2f
        val left = (padX - 0.1f).roundToInt()
        val top = (padY - 0.1f).roundToInt()

        val pixels = IntArray(size * size)
        val scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        val canvasBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(canvasBitmap)
            canvas.drawColor(Color.rgb(114, 114, 114))
            canvas.drawBitmap(scaled, left.toFloat(), top.toFloat(), null)
            canvasBitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        } finally {
            if (scaled !== bitmap) scaled.recycle()
            canvasBitmap.recycle()
        }

        val planeSize = size * size
        val input = FloatArray(3 * planeSize)
        for (i in 0 until planeSize) {
            val c = pixels[i]
            input[i] = ((c shr 16) and 0xFF) * INV_255
            input[planeSize + i] = ((c shr 8) and 0xFF) * INV_255
            input[2 * planeSize + i] = (c and 0xFF) * INV_255
        }

        val raw: FloatArray
        val tensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(input),
            longArrayOf(1, 3, size.toLong(), size.toLong()),
        )
        try {
            session.run(mapOf(inputName to tensor)).use { result ->
                val output = result.get(0) as OnnxTensor
                val buffer = output.floatBuffer
                raw = FloatArray(buffer.remaining())
                buffer.get(raw)
            }
        } finally {
            runCatching { tensor.close() }
        }

        return PlateBoxDecoder.decode(
            raw = raw,
            ratio = ratio,
            padX = padX,
            padY = padY,
            srcWidth = srcW,
            srcHeight = srcH,
            scoreThreshold = scoreThreshold,
            maxCandidates = maxCandidates,
        ).map { box ->
            PlateDetection(
                rect = Rect(box.left, box.top, box.right, box.bottom),
                score = box.score,
            )
        }
    }

    companion object {
        const val MODEL_ASSET = "models/plate_detector_yolov9_416.onnx"
        const val DEFAULT_SCORE_THRESHOLD = 0.25f
        private const val DEFAULT_INPUT_SIZE = 416
        private const val INV_255 = 1f / 255f
    }
}

/**
 * Pure post-processing for the end2end YOLOv9 output: maps letterboxed rows back to source pixels,
 * filters weak/stray boxes and enforces simple non-max suppression.
 */
internal object PlateBoxDecoder {

    data class Box(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val score: Float,
    )

    private const val COLUMNS = 7
    private const val MIN_BOX_WIDTH = 8
    private const val MIN_BOX_HEIGHT = 3
    private const val MIN_ASPECT = 1.1f
    private const val MAX_ASPECT = 10f
    private const val MAX_OVERLAP = 0.55f

    fun decode(
        raw: FloatArray,
        ratio: Float,
        padX: Float,
        padY: Float,
        srcWidth: Int,
        srcHeight: Int,
        scoreThreshold: Float,
        maxCandidates: Int,
    ): List<Box> {
        if (raw.size < COLUMNS || ratio <= 0f || srcWidth <= 0 || srcHeight <= 0) return emptyList()
        val rowCount = raw.size / COLUMNS
        val candidates = ArrayList<Box>()
        for (row in 0 until rowCount) {
            val base = row * COLUMNS
            val score = raw[base + 6]
            if (!score.isFinite() || score < scoreThreshold) continue

            var x1 = ((raw[base + 1] - padX) / ratio).roundToInt()
            var y1 = ((raw[base + 2] - padY) / ratio).roundToInt()
            var x2 = ((raw[base + 3] - padX) / ratio).roundToInt()
            var y2 = ((raw[base + 4] - padY) / ratio).roundToInt()
            if (x2 < x1) {
                val t = x1
                x1 = x2
                x2 = t
            }
            if (y2 < y1) {
                val t = y1
                y1 = y2
                y2 = t
            }

            val left = x1.coerceIn(0, srcWidth - 1)
            val top = y1.coerceIn(0, srcHeight - 1)
            val right = x2.coerceIn(left + 1, srcWidth)
            val bottom = y2.coerceIn(top + 1, srcHeight)
            val width = right - left
            val height = bottom - top
            if (width < MIN_BOX_WIDTH || height < MIN_BOX_HEIGHT) continue
            val aspect = width.toFloat() / height.toFloat()
            if (aspect < MIN_ASPECT || aspect > MAX_ASPECT) continue

            candidates += Box(
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                score = score.coerceIn(0f, 1f),
            )
        }

        candidates.sortByDescending { it.score }
        val kept = ArrayList<Box>()
        for (candidate in candidates) {
            if (kept.size >= maxCandidates) break
            if (kept.none { overlapRatio(candidate, it) > MAX_OVERLAP }) {
                kept += candidate
            }
        }
        return kept
    }

    private fun overlapRatio(a: Box, b: Box): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        if (interRight <= interLeft || interBottom <= interTop) return 0f
        val intersection = (interRight - interLeft).toFloat() * (interBottom - interTop).toFloat()
        val areaA = (a.right - a.left).toFloat() * (a.bottom - a.top).toFloat()
        val areaB = (b.right - b.left).toFloat() * (b.bottom - b.top).toFloat()
        return intersection / min(areaA, areaB)
    }
}
