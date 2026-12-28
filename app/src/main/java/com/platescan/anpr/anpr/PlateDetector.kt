package com.platescan.anpr.anpr

import android.graphics.Bitmap
import android.graphics.Rect
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Rect as CvRect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Loads the native OpenCV runtime once. Recognition degrades gracefully to full-frame OCR if it fails. */
object OpenCvRuntime {
    val available: Boolean by lazy {
        runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
    }
}

/**
 * Classical computer-vision plate localiser.
 *
 * It builds several binary maps (horizontal edges, black-hat, top-hat), joins character strokes
 * with directional morphological closing, then scores wide rectangular contours by aspect ratio,
 * size and rectangularity. It intentionally produces multiple candidates; OCR and the country
 * pattern parser make the final decision.
 */
object PlateDetector {

    data class Detection(
        val rect: Rect,
        val score: Float,
    )

    private const val MAX_WORK_DIM = 1100.0

    fun detect(bitmap: Bitmap, maxCandidates: Int = 4): List<Detection> {
        if (!OpenCvRuntime.available) return emptyList()
        if (bitmap.width < 120 || bitmap.height < 80) return emptyList()

        return runCatching { detectInternal(bitmap, maxCandidates) }.getOrDefault(emptyList())
    }

    private fun detectInternal(bitmap: Bitmap, maxCandidates: Int): List<Detection> {
        val origW = bitmap.width
        val origH = bitmap.height
        val scale = min(1.0, MAX_WORK_DIM / max(origW, origH).toDouble())
        val workW = max(1, (origW * scale).roundToInt())
        val workH = max(1, (origH * scale).roundToInt())

        val workBitmap = if (workW != origW || workH != origH) {
            Bitmap.createScaledBitmap(bitmap, workW, workH, true)
        } else bitmap

        val rgba = Mat()
        val gray = Mat()
        val grayEq = Mat()
        val resources = ArrayList<Mat>()
        try {
            resources += rgba
            resources += gray
            resources += grayEq
            Utils.bitmapToMat(workBitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            // Mild local contrast normalisation helps low-contrast plates at dusk / in shade.
            val clahe = Imgproc.createCLAHE(1.6, Size(8.0, 8.0))
            clahe.apply(gray, grayEq)

            val workArea = workW.toDouble() * workH.toDouble()
            val candidates = HashMap<Int, WorkingCandidate>()

            fun considerContours(mask: Mat) {
                val contours = ArrayList<MatOfPoint>()
                val hierarchy = Mat()
                resources += hierarchy
                Imgproc.findContours(mask, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                for (contour in contours) {
                    val area = Imgproc.contourArea(contour)
                    if (area < 300.0) continue
                    val bbox = Imgproc.boundingRect(contour)
                    evaluate(contour, bbox, area, workW, workH, workArea, scale, origW, origH, candidates)
                }
                contours.forEach { it.release() }
            }

            fun pass(binary: Mat, closeW: Int, closeH: Int) {
                val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(closeW.toDouble(), closeH.toDouble()))
                val closed = Mat()
                resources += kernel
                resources += closed
                Imgproc.morphologyEx(binary, closed, Imgproc.MORPH_CLOSE, kernel)
                considerContours(closed)
            }

            val baseKernelW = oddClamp((workW / 55.0).roundToInt(), 15, 43)
            val mediumKernelW = oddClamp((baseKernelW * 0.62).roundToInt(), 9, 27)
            val kernelH = oddClamp((workH / 180.0).roundToInt(), 3, 9)

            // 1) Vertical-edge energy (Sobel X), Otsu threshold, directional closing.
            val absX = gradientX(grayEq, resources)
            pass(absX, baseKernelW, kernelH)
            pass(absX, mediumKernelW, max(3, kernelH - 2))

            // 2) Dark text on a bright plate -> black-hat response.
            val blackHat = Mat()
            resources += blackHat
            val hatKernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_RECT,
                Size(oddClamp((workW / 90.0).roundToInt(), 9, 21).toDouble(), oddClamp((workH / 240.0).roundToInt(), 3, 9).toDouble()),
            )
            resources += hatKernel
            Imgproc.morphologyEx(grayEq, blackHat, Imgproc.MORPH_BLACKHAT, hatKernel)
            val blackHatBin = Mat()
            resources += blackHatBin
            Imgproc.threshold(blackHat, blackHatBin, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            pass(blackHatBin, baseKernelW, kernelH)

            // 3) Light text on a dark plate -> top-hat response.
            val topHat = Mat()
            resources += topHat
            Imgproc.morphologyEx(grayEq, topHat, Imgproc.MORPH_TOPHAT, hatKernel)
            val topHatBin = Mat()
            resources += topHatBin
            Imgproc.threshold(topHat, topHatBin, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            pass(topHatBin, baseKernelW, kernelH)

            // 4) Softer edge threshold catches plates with faint or thin characters.
            val softBin = Mat()
            resources += softBin
            val blurredX = Mat()
            resources += blurredX
            Imgproc.GaussianBlur(absX, blurredX, Size(5.0, 5.0), 0.0)
            Imgproc.threshold(blurredX, softBin, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            pass(softBin, baseKernelW, kernelH)

            // Rank, remove near-duplicates, then keep the best candidates.
            val sorted = candidates.values.sortedByDescending { it.score }
            val kept = ArrayList<Detection>()
            for (cand in sorted) {
                if (kept.size >= maxCandidates) break
                val duplicate = kept.any { existing -> overlapRatio(cand.rect, existing.rect) > 0.55f }
                if (!duplicate) kept += Detection(cand.rect, cand.score)
            }
            return kept
        } finally {
            resources.forEach { runCatching { it.release() } }
            if (workBitmap !== bitmap) workBitmap.recycle()
        }
    }

    private fun gradientX(gray: Mat, resources: MutableList<Mat>): Mat {
        val blurred = Mat()
        val grad = Mat()
        val abs = Mat()
        val smooth = Mat()
        resources += blurred
        resources += grad
        resources += abs
        resources += smooth
        Imgproc.GaussianBlur(gray, blurred, Size(3.0, 3.0), 0.0)
        Imgproc.Sobel(blurred, grad, CvType.CV_16S, 1, 0, 3)
        Core.convertScaleAbs(grad, abs)
        Imgproc.GaussianBlur(abs, smooth, Size(5.0, 5.0), 0.0)
        val binary = Mat()
        resources += binary
        Imgproc.threshold(smooth, binary, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
        return binary
    }

    private data class WorkingCandidate(val rect: Rect, val score: Float)

    private fun evaluate(
        contour: MatOfPoint,
        bbox: CvRect,
        contourArea: Double,
        workW: Int,
        workH: Int,
        workArea: Double,
        scale: Double,
        origW: Int,
        origH: Int,
        out: MutableMap<Int, WorkingCandidate>,
    ) {
        val w = bbox.width.toDouble()
        val h = bbox.height.toDouble()
        if (h < 8.0 || w < 36.0) return

        val minWidth = max(44.0, workW * 0.036)
        if (w < minWidth) return
        if (w > workW * 0.93) return

        // Exclude blobs that wrap around the frame edge (road markings, vignette borders).
        val touchesTopOrBottom = bbox.y <= 1 || bbox.y + bbox.height >= workH - 1
        if (touchesTopOrBottom && h > workH * 0.25) return

        val bboxArea = w * h
        if (bboxArea > workArea * 0.28) return

        val aspect = w / h
        if (aspect < 1.5 || aspect > 7.2) return

        val fill = contourArea / bboxArea
        if (fill < 0.42) return

        // Verify the rotated bounding rectangle is also plate-shaped and reasonably tight.
        val points2f = MatOfPoint2f(*contour.toArray())
        val rotated = Imgproc.minAreaRect(points2f)
        points2f.release()
        val rw = max(rotated.size.width, rotated.size.height)
        val rh = min(rotated.size.width, rotated.size.height)
        if (rh < 1.0) return
        val rotatedAspect = rw / rh
        if (rotatedAspect < 1.5 || rotatedAspect > 7.9) return
        val rotatedArea = rotated.size.width * rotated.size.height
        val rectangularity = contourArea / rotatedArea
        if (rectangularity < 0.50) return

        // Avoid candidates that are essentially several stacked rows (text paragraphs, grilles).
        if (h > w * 0.78) return

        val aspectScore = exp(-((aspect - 3.15) / 1.85) * ((aspect - 3.15) / 1.85))
        val sizeScore = min(1.0, sqrt(bboxArea / workArea) / 0.27)
        val fillScore = min(1.0, fill / 0.82)
        val rectScore = min(1.0, rectangularity / 0.85)
        val score = (0.46 * aspectScore + 0.27 * sizeScore + 0.15 * fillScore + 0.12 * rectScore).toFloat()
        if (score < 0.46f) return

        // Expand generously around the tightly fitted contour to include the plate border.
        val padX = w * 0.06
        val padY = h * 0.22
        val invScale = 1.0 / scale
        val left = floor((bbox.x - padX) * invScale).toInt().coerceIn(0, origW - 1)
        val top = floor((bbox.y - padY) * invScale).toInt().coerceIn(0, origH - 1)
        val right = ((bbox.x + w + padX) * invScale).toInt().coerceIn(left + 1, origW)
        val bottom = ((bbox.y + h + padY) * invScale).toInt().coerceIn(top + 1, origH)
        val original = Rect(left, top, right, bottom)

        val key = (left / 18) * 73856093 xor (top / 14) * 19349663 xor (right / 18) * 83492791 xor (bottom / 14) * 297121507
        val existing = out[key]
        if (existing == null || score > existing.score) {
            out[key] = WorkingCandidate(original, score)
        }
    }

    private fun overlapRatio(a: Rect, b: Rect): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        if (interRight <= interLeft || interBottom <= interTop) return 0f
        val inter = (interRight - interLeft).toFloat() * (interBottom - interTop).toFloat()
        val areaA = a.width().toFloat() * a.height().toFloat()
        val areaB = b.width().toFloat() * b.height().toFloat()
        return inter / min(areaA, areaB)
    }

    private fun oddClamp(value: Int, minValue: Int, maxValue: Int): Int {
        val clamped = value.coerceIn(minValue, maxValue)
        return if (clamped % 2 == 0) clamped + 1 else clamped
    }
}
