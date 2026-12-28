package com.platescan.anpr.anpr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.platescan.anpr.data.NormRect
import com.platescan.anpr.domain.MatchTier
import com.platescan.anpr.domain.PlateCountry
import com.platescan.anpr.domain.PlateMatch
import com.platescan.anpr.domain.PlateParser
import com.platescan.anpr.domain.TextHypothesis
import com.platescan.anpr.domain.TextSource
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class LiveDetection(
    val plate: String,
    val countryCode: String,
    val countryName: String,
    val confidence: Int,
    val patternMatched: Boolean,
    val badge: String,
    val box: NormRect,
    val frameWidth: Int,
    val frameHeight: Int,
) {
    val country: PlateCountry get() = PlateCountry.fromCode(countryCode)
}

data class PhotoAnalysis(
    val match: PlateMatch?,
    val alternatives: List<String>,
    val rawText: String,
    val plateBox: NormRect?,
    val plateCropSaved: Boolean,
    val vehicleCropSaved: Boolean,
    val photoWidth: Int,
    val photoHeight: Int,
    val ocrFailures: Int = 0,
)

/** Minimum fast-plate-ocr confidence accepted without consulting ML Kit as a second opinion. */
private const val FAST_OCR_CONFIDENT_CONFIDENCE = 0.75f

/**
 * Orchestrates plate localisation, OCR on candidate crops, and country-aware parsing.
 *
 * Primary pipeline: YOLOv9 ONNX detector (open-image-models) -> fast-plate-ocr CCT ONNX OCR ->
 * [PlateParser]. The classical OpenCV detector and ML Kit Latin OCR remain as automatic fallbacks
 * (and for whole-frame text fallback), so recognition still works if an ONNX model fails to load.
 * The heavy work happens on a background dispatcher; only the ML Kit await suspends.
 */
class AnprEngine(context: Context) {

    private val appContext = context.applicationContext
    private val ocrEngine = PlateOcrEngine()

    /** YOLOv9 ONNX plate detector; null when the model or native runtime cannot load. */
    private val onnxDetector: OnnxPlateDetector? by lazy {
        runCatching { OnnxPlateDetector(appContext) }.getOrNull()
    }

    /** fast-plate-ocr CCT ONNX recogniser; null when the model or native runtime cannot load. */
    private val fastOcr: FastPlateOcr? by lazy {
        runCatching { FastPlateOcr(appContext) }.getOrNull()
    }

    init {
        // Load and warm up the ONNX models (and the ML Kit fallback) on a background thread so
        // the first capture is fast. Lazy access keeps all model loading off the main thread.
        Thread {
            runCatching { onnxDetector?.warmUp() }
            runCatching { fastOcr?.warmUp() }
            runCatching {
                val warm = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                kotlinx.coroutines.runBlocking { ocrEngine.recognize(warm) }
                if (!warm.isRecycled) warm.recycle()
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Prefers the YOLOv9 ONNX detector. When it finds nothing, [allowClassicalFallback] decides
     * whether to retry with the classical OpenCV detector (photo path yes, live path no for speed).
     * If the ONNX detector is unavailable, OpenCV is always used.
     */
    private fun detectPlates(
        bitmap: Bitmap,
        maxCandidates: Int,
        allowClassicalFallback: Boolean,
    ): List<PlateDetector.Detection> {
        val detector = onnxDetector
        if (detector != null) {
            val onnx = runCatching { detector.detect(bitmap, maxCandidates) }.getOrNull()
            if (!onnx.isNullOrEmpty()) return onnx
            if (!allowClassicalFallback) return emptyList()
            return PlateDetector.detect(bitmap, maxCandidates)
        }
        return PlateDetector.detect(bitmap, maxCandidates)
    }

    /**
     * Runs fast-plate-ocr on a cropped plate. A confident read is returned immediately (fast
     * ONNX-only path). If the model is unavailable, uncertain (`< 75%`) or decodes nothing, ML Kit
     * is consulted as well and both readings are offered to [PlateParser].
     */
    private suspend fun recognizeCrop(bitmap: Bitmap): OcrResult {
        val engine = fastOcr
        val fast = engine?.let { runCatching { it.recognize(bitmap) }.getOrNull() }
            ?.takeIf { it.text.isNotBlank() }
        if (fast != null && fast.confidence >= FAST_OCR_CONFIDENT_CONFIDENCE) {
            return fast.toOcrResult()
        }
        if (fast == null) {
            return ocrEngine.recognize(bitmap)
        }
        val mlKit = runCatching { ocrEngine.recognize(bitmap) }.getOrNull()
        if (mlKit == null || mlKit.lines.isEmpty()) return fast.toOcrResult()
        val lines = ArrayList<OcrLine>(mlKit.lines.size + 1)
        lines += OcrLine(fast.text, null, fast.confidence)
        lines += mlKit.lines
        return OcrResult(lines = lines, fullText = "${fast.text} ${mlKit.fullText}".trim())
    }

    private fun FastPlateOcr.Recognition.toOcrResult(): OcrResult =
        OcrResult(
            lines = listOf(OcrLine(text, null, confidence)),
            fullText = text,
        )

    /**
     * Full-quality analysis used when the user takes a photo or imports one from the gallery.
     * It writes the normalised JPEG and card crops to the supplied pending files.
     */
    suspend fun analyzePhoto(
        sourceBitmap: Bitmap,
        normalizedPhotoFile: File,
        plateCropFile: File,
        vehicleCropFile: File,
        selectedCountry: PlateCountry,
    ): PhotoAnalysis {
        val photoW = sourceBitmap.width
        val photoH = sourceBitmap.height
        ImageUtils.saveJpeg(sourceBitmap, normalizedPhotoFile, 93)

        val tasks = ArrayList<OcrTask>()
        val findings = ArrayList<TaskFinding>()
        val cropTexts = LinkedHashSet<String>()
        val fullTexts = LinkedHashSet<String>()
        var ocrFailures = 0

        try {
            val detections = detectPlates(sourceBitmap, maxCandidates = 3, allowClassicalFallback = true)
            val onFailure: () -> Unit = { ocrFailures++ }
            var confident = false

            // Primary pass: plain colour crops in detection-rank order. Stop as soon as a
            // high-confidence, pattern-matched read is found.
            for (detection in detections) {
                val colorCrop = buildOcrCrop(sourceBitmap, detection.rect, enhance = false) ?: continue
                val task = OcrTask(
                    bitmap = colorCrop,
                    source = TextSource.CROP,
                    quality = (0.79f + 0.12f * detection.score).coerceAtMost(0.91f),
                    boxInSource = detection.rect,
                    boxScaleX = 1f,
                    boxScaleY = 1f,
                    detectionScore = detection.score,
                )
                tasks += task
                val finding = runOcrTask(task, selectedCountry, cropTexts, fullTexts, onFailure)
                if (finding != null) {
                    findings += finding
                    if (isConfident(finding.match)) {
                        confident = true
                        break
                    }
                }
            }

            // Fallback 1: a contrast-enhanced greyscale crop for the best localisation.
            if (!confident) {
                detections.firstOrNull()?.let { top ->
                    val enhanced = buildOcrCrop(sourceBitmap, top.rect, enhance = true)
                    if (enhanced != null) {
                        val task = OcrTask(
                            bitmap = enhanced,
                            source = TextSource.CROP,
                            quality = (0.79f + 0.12f * top.score).coerceAtMost(0.91f) - 0.035f,
                            boxInSource = top.rect,
                            boxScaleX = 1f,
                            boxScaleY = 1f,
                            detectionScore = top.score,
                        )
                        tasks += task
                        val finding = runOcrTask(task, selectedCountry, cropTexts, fullTexts, onFailure)
                        if (finding != null) {
                            findings += finding
                            if (isConfident(finding.match)) confident = true
                        }
                    }
                }
            }

            // Fallback 2: whole-frame OCR safety net when localisation misses a plate.
            if (!confident) {
                val fullFrame = buildFullFrameBitmap(sourceBitmap)
                val task = OcrTask(
                    bitmap = fullFrame,
                    source = TextSource.FULL_FRAME,
                    quality = 0.62f,
                    boxInSource = null,
                    boxScaleX = photoW.toFloat() / fullFrame.width.toFloat(),
                    boxScaleY = photoH.toFloat() / fullFrame.height.toFloat(),
                    detectionScore = 0.35f,
                )
                tasks += task
                runOcrTask(task, selectedCountry, cropTexts, fullTexts, onFailure)?.let { findings += it }
            }
        } finally {
            tasks.forEach { it.recycle() }
        }

        findings.sortByDescending { it.selectionScore }
        val best = findings.firstOrNull()

        if (best != null) {
            val rawBox = best.rectInSource
            val displayRect = when {
                rawBox == null -> null
                best.source == TextSource.CROP -> ImageUtils.padRect(sourceBitmap, rawBox, 0.015f, 0.03f)
                else -> ImageUtils.padRect(sourceBitmap, rawBox, 0.12f, 0.70f)
            }
            val plateBox = displayRect?.let { toNormRect(it, photoW, photoH) }

            val plateSaved = displayRect?.let { rect ->
                ImageUtils.saveCrop(sourceBitmap, rect, plateCropFile, minWidth = 720, maxWidth = 1500, quality = 93)
            } ?: false

            val vehicleSaved = saveVehicleCrop(sourceBitmap, displayRect, vehicleCropFile)

            val alternatives = findings
                .filter { it.match.normalized != best.match.normalized }
                .map { it.match.plate }
                .distinct()
                .take(3)

            val rawText = best.match.rawText.ifBlank { cropTexts.firstOrNull() ?: "" }
            return PhotoAnalysis(
                match = best.match,
                alternatives = alternatives,
                rawText = rawText,
                plateBox = plateBox,
                plateCropSaved = plateSaved,
                vehicleCropSaved = vehicleSaved,
                photoWidth = photoW,
                photoHeight = photoH,
                ocrFailures = ocrFailures,
            )
        }

        // No plate: still provide a vehicle thumbnail for the manual-entry result panel.
        val vehicleSaved = saveVehicleCrop(sourceBitmap, null, vehicleCropFile)
        val snippets = (if (cropTexts.isNotEmpty()) cropTexts else fullTexts)
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
        return PhotoAnalysis(
            match = null,
            alternatives = emptyList(),
            rawText = snippets.joinToString(" · "),
            plateBox = null,
            plateCropSaved = false,
            vehicleCropSaved = vehicleSaved,
            photoWidth = photoW,
            photoHeight = photoH,
            ocrFailures = ocrFailures,
        )
    }

    /**
     * Fast live-frame pass. Only detected plate crops are OCR'd; whole-frame OCR is skipped so
     * the overlay can refresh several times per second.
     */
    suspend fun analyzeLive(bitmap: Bitmap, selectedCountry: PlateCountry): LiveDetection? {
        val tasks = ArrayList<OcrTask>()
        val findings = ArrayList<TaskFinding>()
        try {
            val detections = detectPlates(bitmap, maxCandidates = 2, allowClassicalFallback = false)
            for (detection in detections) {
                val crop = buildOcrCrop(bitmap, detection.rect, enhance = false) ?: continue
                tasks += OcrTask(
                    bitmap = crop,
                    source = TextSource.CROP,
                    quality = (0.77f + 0.11f * detection.score).coerceAtMost(0.88f),
                    boxInSource = detection.rect,
                    boxScaleX = 1f,
                    boxScaleY = 1f,
                    detectionScore = detection.score,
                )
            }
            if (tasks.isEmpty()) return null

            for (task in tasks) {
                val result = runCatching { recognizeCrop(task.bitmap) }.getOrNull() ?: continue
                val finding = evaluateTask(result, task, selectedCountry) ?: continue
                findings += finding
                if (isConfident(finding.match)) break
            }
        } finally {
            tasks.forEach { it.recycle() }
        }

        val best = findings.maxByOrNull { it.selectionScore } ?: return null
        // Generic (pattern-less) guesses are too noisy for a live overlay.
        if (best.match.tier == MatchTier.GENERIC) return null
        val rect = best.rectInSource ?: return null
        if (best.match.confidence < 0.50f) return null

        return LiveDetection(
            plate = best.match.plate,
            countryCode = best.match.country.code,
            countryName = best.match.countryLabel,
            confidence = (best.match.confidence * 100f).roundToInt().coerceIn(0, 100),
            patternMatched = best.match.patternMatched,
            badge = best.match.badge,
            box = toNormRect(rect, bitmap.width, bitmap.height),
            frameWidth = bitmap.width,
            frameHeight = bitmap.height,
        )
    }

    // ---------------------------------------------------------------------------------------

    /** A pattern-matched read with strong confidence — no need to try further passes. */
    private fun isConfident(match: PlateMatch): Boolean =
        match.patternMatched &&
            (match.tier == MatchTier.EXACT || match.tier == MatchTier.CORRECTED) &&
            match.confidence >= 0.80f

    private suspend fun runOcrTask(
        task: OcrTask,
        selectedCountry: PlateCountry,
        cropTexts: MutableSet<String>,
        fullTexts: MutableSet<String>,
        onFailure: () -> Unit,
    ): TaskFinding? {
        val result = try {
            if (task.source == TextSource.CROP) recognizeCrop(task.bitmap) else ocrEngine.recognize(task.bitmap)
        } catch (t: Throwable) {
            onFailure()
            return null
        }
        if (task.source == TextSource.CROP) {
            result.lines.forEach { if (it.text.isNotBlank()) cropTexts += PlateParser.cleanText(it.text) }
        } else {
            result.lines
                .sortedByDescending { line -> (line.box?.width() ?: 0) * (line.box?.height() ?: 0) }
                .forEach { if (it.text.isNotBlank()) fullTexts += PlateParser.cleanText(it.text) }
        }
        return evaluateTask(result, task, selectedCountry)
    }

    private data class OcrTask(
        val bitmap: Bitmap,
        val source: TextSource,
        val quality: Float,
        /** Detected plate rectangle in source-image pixels, or null for full-frame tasks. */
        val boxInSource: Rect?,
        val boxScaleX: Float,
        val boxScaleY: Float,
        val detectionScore: Float,
    ) {
        fun recycle() {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private data class TaskFinding(
        val match: PlateMatch,
        val rectInSource: Rect?,
        val selectionScore: Float,
        val source: TextSource,
    )

    private data class Hyp(
        val text: String,
        val box: Rect?,
        val confidence: Float?,
    )

    private fun evaluateTask(ocr: OcrResult, task: OcrTask, selected: PlateCountry): TaskFinding? {
        val lines = ocr.lines
        val hypotheses = ArrayList<Hyp>()
        lines.forEach { hypotheses += Hyp(it.text, it.box, it.confidence) }

        // ML Kit occasionally splits one plate into two visual lines; evaluate adjacent unions.
        if (lines.size in 2..6) {
            for (i in 0 until lines.size - 1) {
                val a = lines[i]
                val b = lines[i + 1]
                if (!canJoin(a, b, task.source)) continue
                hypotheses += Hyp(
                    text = "${a.text} ${b.text}",
                    box = unionRects(listOf(a.box, b.box)),
                    confidence = averageConfidence(listOf(a, b)),
                )
            }
        }
        if (lines.size in 2..3) {
            val joinedOk = when (task.source) {
                TextSource.CROP -> true
                else -> chainLooksLikeOneBlock(lines)
            }
            if (joinedOk) {
                hypotheses += Hyp(
                    text = lines.joinToString(" ") { it.text },
                    box = unionRects(lines.map { it.box }),
                    confidence = averageConfidence(lines),
                )
            }
        }
        if (hypotheses.isEmpty() && ocr.fullText.isNotBlank()) {
            hypotheses += Hyp(ocr.fullText, null, null)
        }

        var best: TaskFinding? = null
        for (hyp in hypotheses) {
            val quality = if (hyp.confidence != null) {
                (task.quality * 0.65f + hyp.confidence * 0.35f).coerceIn(0.2f, 0.97f)
            } else task.quality

            val match = PlateParser.parse(
                hypotheses = listOf(TextHypothesis(hyp.text, task.source)),
                selectedCountry = selected,
                ocrQuality = quality,
            ) ?: continue

            val rect = when {
                task.source == TextSource.CROP -> task.boxInSource
                hyp.box != null -> Rect(
                    (hyp.box.left * task.boxScaleX).roundToInt(),
                    (hyp.box.top * task.boxScaleY).roundToInt(),
                    (hyp.box.right * task.boxScaleX).roundToInt(),
                    (hyp.box.bottom * task.boxScaleY).roundToInt(),
                )
                else -> null
            }

            val selection = match.confidence +
                tierBonus(match.tier) +
                (if (task.source == TextSource.CROP) 0.04f else 0f) +
                0.02f * (task.detectionScore - 0.5f)
            val candidate = TaskFinding(match, rect, selection, task.source)
            if (best == null || candidate.selectionScore > best.selectionScore) best = candidate
        }
        return best
    }

    private fun canJoin(a: OcrLine, b: OcrLine, source: TextSource): Boolean {
        if (a.box == null || b.box == null) return source == TextSource.CROP && a.text.isNotBlank() && b.text.isNotBlank()
        val gap = rectGap(a.box, b.box)
        if (gap == Int.MAX_VALUE) return false
        val maxHeight = max(a.box.height(), b.box.height()).coerceAtLeast(1)
        val allowedGap = if (source == TextSource.CROP) maxHeight * 2.2f else max(10f, maxHeight * 0.9f)
        return gap.toFloat() <= allowedGap
    }

    private fun chainLooksLikeOneBlock(lines: List<OcrLine>): Boolean {
        if (lines.any { it.box == null }) return false
        val boxes = lines.mapNotNull { it.box }
        val union = unionRects(boxes) ?: return false
        val maxHeight = boxes.maxOf { it.height() }.coerceAtLeast(1)
        val minHeight = boxes.minOf { it.height() }.coerceAtLeast(1)
        if (maxHeight > minHeight * 4) return false
        return union.height() <= maxHeight * 3.6
    }

    private fun tierBonus(tier: MatchTier): Float = when (tier) {
        MatchTier.EXACT -> 0.065f
        MatchTier.CORRECTED -> 0.035f
        MatchTier.LOOSE -> 0.0f
        MatchTier.GENERIC -> -0.04f
    }

    private fun buildOcrCrop(bitmap: Bitmap, rect: Rect, enhance: Boolean): Bitmap? {
        return runCatching {
            val safe = ImageUtils.safeCropRect(bitmap, rect)
            val crop = Bitmap.createBitmap(bitmap, safe.left, safe.top, safe.width(), safe.height())
            val factor = when {
                crop.width < 640 -> 640f / crop.width.toFloat()
                crop.width > 1024 -> 1024f / crop.width.toFloat()
                else -> 1f
            }
            var working = if (factor != 1f) {
                val w = (crop.width * factor).roundToInt().coerceAtLeast(1)
                val h = (crop.height * factor).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(crop, w, h, true)
                crop.recycle()
                scaled
            } else crop
            if (working.config != Bitmap.Config.ARGB_8888) {
                val converted = working.copy(Bitmap.Config.ARGB_8888, false)
                if (working !== crop) working.recycle()
                working = converted
            }
            if (enhance) {
                working = enhanceForOcr(working)
            }
            working
        }.getOrNull()
    }

    private fun buildFullFrameBitmap(source: Bitmap): Bitmap {
        val maxDim = 1100
        val longEdge = max(source.width, source.height)
        return if (longEdge > maxDim) {
            val scale = maxDim.toFloat() / longEdge.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
    }

    /** CLAHE + unsharp mask on a greyscale copy; returns the input untouched on any failure. */
    private fun enhanceForOcr(input: Bitmap): Bitmap {
        if (!OpenCvRuntime.available) return input
        val rgba = Mat()
        val gray = Mat()
        val contrasted = Mat()
        val blurred = Mat()
        val sharpened = Mat()
        val outRgba = Mat()
        try {
            Utils.bitmapToMat(input, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.createCLAHE(2.2, Size(8.0, 8.0)).apply(gray, contrasted)
            Imgproc.GaussianBlur(contrasted, blurred, Size(0.0, 0.0), 1.25)
            Core.addWeighted(contrasted, 1.5, blurred, -0.5, 0.0, sharpened)
            Imgproc.cvtColor(sharpened, outRgba, Imgproc.COLOR_GRAY2RGBA)
            val output = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(outRgba, output)
            if (output !== input) input.recycle()
            return output
        } catch (t: Throwable) {
            return input
        } finally {
            listOf(rgba, gray, contrasted, blurred, sharpened, outRgba).forEach { runCatching { it.release() } }
        }
    }

    private fun saveVehicleCrop(source: Bitmap, plateRect: Rect?, outFile: File): Boolean {
        val rect = vehicleCropRect(source, plateRect)
        return ImageUtils.saveCrop(source, rect, outFile, minWidth = 720, maxWidth = 1400, quality = 90)
    }

    private fun vehicleCropRect(source: Bitmap, plateRect: Rect?): Rect {
        val imgW = source.width.toFloat()
        val imgH = source.height.toFloat()
        if (plateRect == null || plateRect.width() <= 0 || plateRect.height() <= 0) {
            var w = imgW * 0.86f
            var h = w * 0.78f
            if (h > imgH * 0.9f) {
                h = imgH * 0.9f
                w = h / 0.78f
            }
            val left = ((imgW - w) / 2f).roundToInt().coerceIn(0, max(0, source.width - 1))
            val top = ((imgH - h) / 2f).roundToInt().coerceIn(0, max(0, source.height - 1))
            return Rect(
                left,
                top,
                (left + w).roundToInt().coerceIn(left + 1, source.width),
                (top + h).roundToInt().coerceIn(top + 1, source.height),
            )
        }

        val pw = plateRect.width().toFloat()
        val cx = plateRect.exactCenterX()
        val cy = plateRect.exactCenterY()

        var cropW = max(pw * 3.25f, imgW * 0.26f).coerceAtMost(imgW)
        var cropH = cropW * 0.78f
        if (cropH > imgH) {
            cropH = imgH
            cropW = (cropH / 0.78f).coerceAtMost(imgW)
        }
        // Shift the framing upward so the grille, bonnet and windscreen are visible.
        var left = cx - cropW / 2f
        var top = cy - cropH * 0.62f
        left = left.coerceIn(0f, max(0f, imgW - cropW))
        top = top.coerceIn(0f, max(0f, imgH - cropH))

        val l = left.roundToInt().coerceIn(0, source.width - 1)
        val t = top.roundToInt().coerceIn(0, source.height - 1)
        val r = (left + cropW).roundToInt().coerceIn(l + 1, source.width)
        val b = (top + cropH).roundToInt().coerceIn(t + 1, source.height)
        return Rect(l, t, r, b)
    }

    private fun toNormRect(rect: Rect, width: Int, height: Int): NormRect {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        return NormRect(
            left = (rect.left.toFloat() / w).coerceIn(0f, 1f),
            top = (rect.top.toFloat() / h).coerceIn(0f, 1f),
            right = (rect.right.toFloat() / w).coerceIn(0f, 1f),
            bottom = (rect.bottom.toFloat() / h).coerceIn(0f, 1f),
        )
    }
}
