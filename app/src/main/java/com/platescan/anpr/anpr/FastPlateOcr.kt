package com.platescan.anpr.anpr

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * fast-plate-ocr CCT OCR model (`cct-xs-v2-global-model`) running on-device with ONNX Runtime.
 *
 * The model expects a cropped plate resized to [imgWidth]x[imgHeight] RGB uint8 in NHWC layout
 * (`[1, 64, 128, 3]`) and outputs per-slot character probabilities (`plate`, `[1, 10, 37]`). We
 * take the argmax per slot, strip trailing padding characters and average the kept character
 * probabilities into a single confidence score.
 */
class FastPlateOcr(context: Context) {

    data class Recognition(
        val text: String,
        val confidence: Float,
    )

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String
    private val plateOutputName: String
    private val maxSlots: Int
    private val alphabet: String
    private val padChar: Char
    private val imgWidth: Int
    private val imgHeight: Int
    private val channels: Int
    private val lock = Any()

    init {
        val ctx = context.applicationContext
        val json = ctx.assets.open(CONFIG_ASSET).bufferedReader().use { JSONObject(it.readText()) }
        maxSlots = json.getInt("maxPlateSlots")
        alphabet = json.getString("alphabet")
        padChar = json.optString("padChar", "_").firstOrNull() ?: '_'
        imgWidth = json.getInt("imgWidth")
        imgHeight = json.getInt("imgHeight")
        channels =
            if (json.optString("imageColorMode", "rgb").equals("grayscale", ignoreCase = true)) 1 else 3

        val modelBytes = ctx.assets.open(MODEL_ASSET).use { it.readBytes() }
        session = OrtSession.SessionOptions().use { options ->
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            env.createSession(modelBytes, options)
        }
        inputName = session.inputNames.first()
        plateOutputName =
            if ("plate" in session.outputNames) "plate" else session.outputNames.first()
    }

    /** Recognises the plate text in a cropped plate bitmap, or null when nothing was decoded. */
    fun recognize(bitmap: Bitmap): Recognition? {
        if (bitmap.isRecycled || bitmap.width < 2 || bitmap.height < 2) return null
        return synchronized(lock) { runRecognition(bitmap) }
    }

    /** Runs one inference on a blank crop so the native session and thread pool are ready. */
    fun warmUp() {
        val blank = Bitmap.createBitmap(imgWidth, imgHeight, Bitmap.Config.ARGB_8888)
        try {
            recognize(blank)
        } finally {
            if (!blank.isRecycled) blank.recycle()
        }
    }

    private fun runRecognition(bitmap: Bitmap): Recognition? {
        val scaled = Bitmap.createScaledBitmap(bitmap, imgWidth, imgHeight, true)
        val pixels = IntArray(imgWidth * imgHeight)
        try {
            scaled.getPixels(pixels, 0, imgWidth, 0, 0, imgWidth, imgHeight)
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }

        val data = ByteArray(imgWidth * imgHeight * channels)
        var offset = 0
        if (channels == 1) {
            for (pixel in pixels) {
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                data[offset++] = ((r * 77 + g * 150 + b * 29) shr 8).toByte()
            }
        } else {
            for (pixel in pixels) {
                data[offset++] = ((pixel shr 16) and 0xFF).toByte()
                data[offset++] = ((pixel shr 8) and 0xFF).toByte()
                data[offset++] = (pixel and 0xFF).toByte()
            }
        }

        val shape = longArrayOf(1, imgHeight.toLong(), imgWidth.toLong(), channels.toLong())
        val tensor = OnnxTensor.createTensor(
            env,
            ByteBuffer.wrap(data),
            shape,
            OnnxJavaType.UINT8,
        )
        val raw: FloatArray
        try {
            session.run(mapOf(inputName to tensor), setOf(plateOutputName)).use { result ->
                val output = result.get(0) as OnnxTensor
                val buffer = output.floatBuffer
                raw = FloatArray(buffer.remaining())
                buffer.get(raw)
            }
        } finally {
            runCatching { tensor.close() }
        }

        return PlateOcrDecoder.decode(
            raw = raw,
            alphabet = alphabet,
            maxSlots = maxSlots,
            padChar = padChar,
        )
    }

    companion object {
        const val MODEL_ASSET = "models/plate_ocr_cct_xs_v2.onnx"
        const val CONFIG_ASSET = "models/plate_ocr_config.json"
    }
}

/**
 * Greedy per-slot decoder for the fast-plate-ocr CCT plate head. Pure Kotlin so it can be unit
 * tested without the native runtime.
 */
internal object PlateOcrDecoder {

    fun decode(
        raw: FloatArray,
        alphabet: String,
        maxSlots: Int,
        padChar: Char,
    ): FastPlateOcr.Recognition? {
        val vocab = alphabet.length
        if (vocab == 0 || maxSlots <= 0) return null
        val slots = min(maxSlots, raw.size / vocab)
        if (slots <= 0) return null

        val chars = StringBuilder(slots)
        val probabilities = FloatArray(slots)
        for (slot in 0 until slots) {
            val base = slot * vocab
            var bestIndex = 0
            var best = -Float.MAX_VALUE
            for (c in 0 until vocab) {
                val p = raw[base + c]
                if (p > best) {
                    best = p
                    bestIndex = c
                }
            }
            chars.append(alphabet[bestIndex])
            probabilities[slot] = if (best.isFinite()) best.coerceIn(0f, 1f) else 0f
        }

        var length = slots
        while (length > 0 && chars[length - 1] == padChar) length--
        if (length == 0) return null

        val text = chars.substring(0, length).trim()
        if (text.isEmpty()) return null
        var sum = 0f
        for (i in 0 until length) sum += probabilities[i]
        val confidence = (sum / length).coerceIn(0f, 1f)
        return FastPlateOcr.Recognition(text = text, confidence = confidence)
    }
}
