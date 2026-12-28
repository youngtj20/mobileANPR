package com.platescan.anpr.anpr

import android.content.Context
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.platescan.anpr.domain.PlateCountry
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns CameraX use cases for the camera screen: full-bleed preview, high-resolution still
 * capture, and a backpressured Y-plane analysis stream for live plate overlay.
 */
class CameraSession(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView,
    private val engine: AnprEngine,
    private val onLiveResult: (LiveDetection?) -> Unit,
    private val onError: (String) -> Unit,
    private val onCapabilities: (hasFlash: Boolean) -> Unit,
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "platescan-live").apply { isDaemon = true }
    }

    // OCR is slow compared with copying a Y plane, so live recognition runs on its own worker.
    // The analysis executor only ever does the quick frame copy and never queues behind OCR.
    private val workExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "platescan-ocr-live").apply { isDaemon = true }
    }

    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var analysis: ImageAnalysis? = null
    private var analyzer: LiveAnalyzer? = null
    private var bound = false
    @Volatile private var released = false

    @Volatile private var liveEnabled = true
    @Volatile private var processing = false
    @Volatile private var scanIntervalMs = 480L
    @Volatile private var country: PlateCountry = PlateCountry.AUTO
    private var flashEnabled = false
    private var hasFlashUnit = false

    fun start() {
        val future = ProcessCameraProvider.getInstance(previewView.context)
        future.addListener({
            if (released) return@addListener
            try {
                val cameraProvider = future.get()
                provider = cameraProvider
                bindUseCases(cameraProvider)
            } catch (t: Throwable) {
                if (!released) onError("Camera could not be started on this device.")
            }
        }, mainExecutor)
    }

    private fun bindUseCases(cameraProvider: ProcessCameraProvider) {
        if (released) return
        try {
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setFlashMode(if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                .build()

            val liveAnalyzer = LiveAnalyzer(
                engine = engine,
                workExecutor = workExecutor,
                shouldRun = { liveEnabled && !processing && !released },
                countryProvider = { country },
                intervalProvider = { scanIntervalMs },
                onResult = { detection ->
                    if (!released) mainExecutor.execute { onLiveResult(detection) }
                },
            )

            val analysisUseCase = ImageAnalysis.Builder()
                .setTargetResolution(Size(1280, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()
            analysisUseCase.setAnalyzer(analysisExecutor, liveAnalyzer)

            cameraProvider.unbindAll()
            val boundCamera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                capture,
                analysisUseCase,
            )
            camera = boundCamera
            imageCapture = capture
            analysis = analysisUseCase
            analyzer = liveAnalyzer
            hasFlashUnit = boundCamera.cameraInfo.hasFlashUnit()
            bound = true
            onCapabilities(hasFlashUnit)
        } catch (t: Throwable) {
            onError("Camera could not be started on this device.")
        }
    }

    fun updateConfig(live: Boolean, intervalMs: Long, selectedCountry: PlateCountry, flash: Boolean) {
        liveEnabled = live
        scanIntervalMs = intervalMs
        country = selectedCountry
        if (flashEnabled != flash) {
            flashEnabled = flash
            applyFlashMode()
        }
    }

    /** Pauses live analysis while a photo is being captured, analysed and reviewed. */
    fun setProcessing(value: Boolean) {
        processing = value
    }

    fun capture(outputFile: File, onDone: (Result<File>) -> Unit) {
        val capture = imageCapture
        if (capture == null || !bound || released) {
            onDone(Result.failure(IllegalStateException("The camera is not ready yet")))
            return
        }
        processing = true
        val options = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        capture.takePicture(
            options,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (released) {
                        outputFile.delete()
                        return
                    }
                    onDone(Result.success(outputFile))
                }

                override fun onError(exception: ImageCaptureException) {
                    outputFile.delete()
                    if (!released) {
                        processing = false
                        onDone(Result.failure(exception))
                    }
                }
            },
        )
    }

    private fun applyFlashMode() {
        val capture = imageCapture ?: return
        if (hasFlashUnit) {
            capture.flashMode = if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        } else {
            capture.flashMode = ImageCapture.FLASH_MODE_OFF
        }
    }

    fun stop() {
        released = true
        bound = false
        runCatching { analysis?.clearAnalyzer() }
        runCatching { provider?.unbindAll() }
        analysisExecutor.shutdownNow()
        workExecutor.shutdownNow()
        analyzer = null
        analysis = null
        imageCapture = null
        camera = null
    }
}

private class LiveAnalyzer(
    private val engine: AnprEngine,
    private val workExecutor: ExecutorService,
    private val shouldRun: () -> Boolean,
    private val countryProvider: () -> PlateCountry,
    private val intervalProvider: () -> Long,
    private val onResult: (LiveDetection?) -> Unit,
) : ImageAnalysis.Analyzer {

    private val busy = AtomicBoolean(false)
    @Volatile private var lastSubmittedAt = 0L

    override fun analyze(image: ImageProxy) {
        if (!shouldRun() || busy.get()) {
            image.close()
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastSubmittedAt < intervalProvider()) {
            image.close()
            return
        }
        val bitmap = try {
            ImageUtils.yuvToGrayBitmap(image, targetWidth = LIVE_WIDTH)
        } catch (t: Throwable) {
            null
        } finally {
            runCatching { image.close() }
        }
        if (bitmap == null) return

        lastSubmittedAt = now
        if (!busy.compareAndSet(false, true)) {
            bitmap.recycle()
            return
        }

        // Hand the slow OCR work to the dedicated worker. analyze() returns immediately, so the
        // analysis stream never backs up (KEEP_ONLY_LATEST + busy flag drop any newer frames).
        try {
            workExecutor.execute {
                try {
                    if (shouldRun()) {
                        val detection = runBlocking { engine.analyzeLive(bitmap, countryProvider()) }
                        if (shouldRun()) onResult(detection)
                    }
                } catch (_: Throwable) {
                    // A dropped live frame is harmless; the next one will try again.
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    busy.set(false)
                }
            }
        } catch (_: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            busy.set(false)
        }
    }

    companion object {
        private const val LIVE_WIDTH = 1100
    }
}
