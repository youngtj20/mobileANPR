package com.platescan.anpr.anpr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Image loading, orientation, cropping and CameraX YUV helpers. */
object ImageUtils {

    /**
     * Decodes [file], applies its EXIF orientation, limits the long edge to [maxDim] and returns
     * an ARGB_8888 bitmap. Returns null for unreadable or corrupt images.
     */
    fun loadBitmap(file: File, maxDim: Int = 2560): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val longEdge = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longEdge / (sample * 2) >= (maxDim * 0.75).toInt()) sample *= 2

            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
            val oriented = applyExifOrientation(decoded, file)

            val currentLong = max(oriented.width, oriented.height)
            val finalBitmap = if (currentLong > maxDim) {
                val scale = maxDim.toFloat() / currentLong
                val w = max(1, (oriented.width * scale).roundToInt())
                val h = max(1, (oriented.height * scale).roundToInt())
                val scaled = Bitmap.createScaledBitmap(oriented, w, h, true)
                if (scaled !== oriented) oriented.recycle()
                scaled
            } else oriented

            if (finalBitmap.config != Bitmap.Config.ARGB_8888) {
                val converted = finalBitmap.copy(Bitmap.Config.ARGB_8888, false)
                finalBitmap.recycle()
                converted
            } else finalBitmap
        }.getOrNull()
    }

    private fun applyExifOrientation(source: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (rotated !== source) source.recycle()
            rotated
        }.getOrDefault(source)
    }

    /** Converts a CameraX Y plane into a rotated, downscaled greyscale ARGB bitmap for OCR. */
    fun yuvToGrayBitmap(image: ImageProxy, targetWidth: Int = 1100): Bitmap? {
        return runCatching {
            val plane = image.planes[0]
            val srcW = image.width
            val srcH = image.height
            if (srcW <= 0 || srcH <= 0) return null

            val scale = min(1f, targetWidth.toFloat() / srcW.toFloat())
            val outW = max(1, (srcW * scale).roundToInt())
            val outH = max(1, (srcH * scale).roundToInt())
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val pixels = IntArray(outW * outH)

            for (y in 0 until outH) {
                val srcY = min(srcH - 1, (y / scale).toInt())
                val rowBase = srcY * rowStride
                val destBase = y * outW
                for (x in 0 until outW) {
                    val srcX = min(srcW - 1, (x / scale).toInt())
                    val luma = buffer.get(rowBase + srcX * pixelStride).toInt() and 0xFF
                    pixels[destBase + x] = (0xFF shl 24) or (luma shl 16) or (luma shl 8) or luma
                }
            }

            val raw = Bitmap.createBitmap(pixels, outW, outH, Bitmap.Config.ARGB_8888)
            val rotation = image.imageInfo.rotationDegrees
            if (rotation == 0) {
                raw
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, false)
                raw.recycle()
                rotated
            }
        }.getOrNull()
    }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int = 92): Boolean = runCatching {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), out)
        }
    }.getOrDefault(false)

    fun safeCropRect(bitmap: Bitmap, rect: Rect): Rect {
        val left = rect.left.coerceIn(0, bitmap.width - 1)
        val top = rect.top.coerceIn(0, bitmap.height - 1)
        val right = rect.right.coerceIn(left + 1, bitmap.width)
        val bottom = rect.bottom.coerceIn(top + 1, bitmap.height)
        return Rect(left, top, right, bottom)
    }

    /**
     * Crops [rect] from [bitmap], upscales small crops for a crisp card/preview and stores a JPEG.
     */
    fun saveCrop(
        bitmap: Bitmap,
        rect: Rect,
        outFile: File,
        minWidth: Int = 640,
        maxWidth: Int = 1400,
        quality: Int = 92,
    ): Boolean {
        return runCatching {
            val safe = safeCropRect(bitmap, rect)
            val crop = Bitmap.createBitmap(bitmap, safe.left, safe.top, safe.width(), safe.height())
            val target = when {
                crop.width < minWidth -> {
                    val factor = minWidth.toFloat() / crop.width.toFloat()
                    Bitmap.createScaledBitmap(
                        crop,
                        minWidth,
                        max(1, (crop.height * factor).roundToInt()),
                        true,
                    )
                }
                crop.width > maxWidth -> {
                    val factor = maxWidth.toFloat() / crop.width.toFloat()
                    Bitmap.createScaledBitmap(
                        crop,
                        maxWidth,
                        max(1, (crop.height * factor).roundToInt()),
                        true,
                    )
                }
                else -> crop
            }
            val saved = saveJpeg(target, outFile, quality)
            if (target !== crop) target.recycle()
            crop.recycle()
            saved
        }.getOrDefault(false)
    }

    /** Expands [rect] by the given horizontal/vertical fractions, clamped to the bitmap. */
    fun padRect(bitmap: Bitmap, rect: Rect, padX: Float, padY: Float): Rect {
        val dx = (rect.width() * padX).roundToInt()
        val dy = (rect.height() * padY).roundToInt()
        return Rect(
            (rect.left - dx).coerceAtLeast(0),
            (rect.top - dy).coerceAtLeast(0),
            (rect.right + dx).coerceAtMost(bitmap.width),
            (rect.bottom + dy).coerceAtMost(bitmap.height),
        )
    }
}
