package com.platescan.anpr.data

import android.content.Context
import com.platescan.anpr.domain.PlateCountry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** A recognition that has not been written to the scan log yet. */
data class PendingScan(
    val photoPath: String,
    val photoWidth: Int,
    val photoHeight: Int,
    val plateCropPath: String? = null,
    val vehicleCropPath: String? = null,
    val plate: String = "",
    val countryCode: String = PlateCountry.AUTO.code,
    val countryName: String = "Unclassified",
    val confidence: Int = 0,
    val patternMatched: Boolean = false,
    val rawText: String = "",
    val alternatives: List<String> = emptyList(),
    val plateBox: NormRect? = null,
    val source: String = ScanRecord.SOURCE_CAMERA,
    val error: String? = null,
    val edited: Boolean = false,
) {
    val country: PlateCountry get() = PlateCountry.fromCode(countryCode)
    val hasDetection: Boolean get() = plate.isNotBlank()
    val badge: String
        get() = when {
            !patternMatched && countryCode.equals(PlateCountry.AUTO.code, ignoreCase = true) -> "INTL"
            else -> countryCode.uppercase()
        }
}

/** Rectangle normalised to 0..1 within the source image, independent of Android graphics types. */
data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

class ScanRepository(
    private val dao: ScanDao,
    context: Context,
) {
    private val appContext = context.applicationContext
    private val capturesDir = File(appContext.filesDir, "captures").apply { mkdirs() }
    private val pendingDir = File(appContext.cacheDir, "pending").apply { mkdirs() }
    private val exportsDir = File(appContext.cacheDir, "exports").apply { mkdirs() }

    val scans: Flow<List<ScanRecord>> = dao.observeAll()

    init {
        // Any pending files left from an earlier process can never be saved any more.
        runCatching {
            pendingDir.listFiles()?.forEach { it.delete() }
        }
    }

    fun observeById(id: Long): Flow<ScanRecord?> = dao.observeById(id)

    suspend fun getAll(): List<ScanRecord> = withContext(Dispatchers.IO) { dao.getAll() }

    fun newPendingFile(prefix: String, extension: String = "jpg"): File {
        pendingDir.mkdirs()
        return File(pendingDir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension")
    }

    /**
     * Copies a pending scan's photo and crops into private storage and inserts the record.
     * Pending temporaries are removed only after the database insert succeeds.
     */
    suspend fun savePending(
        pending: PendingScan,
        plate: String,
        countryCode: String,
        countryName: String,
        confidence: Int,
        patternMatched: Boolean,
        edited: Boolean,
        vehicleType: String? = null,
    ): Long = withContext(Dispatchers.IO) {
        capturesDir.mkdirs()
        val key = UUID.randomUUID().toString().replace("-", "").take(16)
        val photoTarget = File(capturesDir, "scan_${key}.jpg")
        val plateTarget = pending.plateCropPath?.let { source ->
            File(source).takeIf { it.exists() }?.let { File(capturesDir, "scan_${key}_plate.jpg") }
        }
        val vehicleTarget = pending.vehicleCropPath?.let { source ->
            File(source).takeIf { it.exists() }?.let { File(capturesDir, "scan_${key}_vehicle.jpg") }
        }

        try {
            copyFile(File(pending.photoPath), photoTarget)
            if (plateTarget != null) copyFile(File(pending.plateCropPath!!), plateTarget)
            if (vehicleTarget != null) copyFile(File(pending.vehicleCropPath!!), vehicleTarget)

            val record = ScanRecord(
                plate = plate,
                countryCode = countryCode,
                countryName = countryName,
                confidence = confidence.coerceIn(0, 100),
                createdAt = System.currentTimeMillis(),
                photoPath = photoTarget.absolutePath,
                plateCropPath = plateTarget?.absolutePath,
                vehicleCropPath = vehicleTarget?.absolutePath,
                source = pending.source,
                edited = edited,
                patternMatched = patternMatched,
                vehicleType = vehicleType,
            )
            val id = dao.insert(record)
            deletePendingFiles(pending)
            id
        } catch (t: Throwable) {
            photoTarget.delete()
            plateTarget?.delete()
            vehicleTarget?.delete()
            throw t
        }
    }

    suspend fun updatePlate(
        record: ScanRecord,
        plate: String,
        countryCode: String,
        countryName: String,
        confidence: Int,
        patternMatched: Boolean,
    ): ScanRecord = withContext(Dispatchers.IO) {
        val updated = record.copy(
            plate = plate,
            countryCode = countryCode,
            countryName = countryName,
            confidence = confidence.coerceIn(0, 100),
            patternMatched = patternMatched,
            edited = true,
        )
        dao.update(updated)
        updated
    }

    suspend fun delete(record: ScanRecord) = withContext(Dispatchers.IO) {
        dao.delete(record)
        record.photoPath.takeIf { it.isNotBlank() }?.let { File(it).delete() }
        record.plateCropPath?.takeIf { it.isNotBlank() }?.let { File(it).delete() }
        record.vehicleCropPath?.takeIf { it.isNotBlank() }?.let { File(it).delete() }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dao.clear()
        capturesDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun exportCsv(records: List<ScanRecord>): File = withContext(Dispatchers.IO) {
        exportsDir.mkdirs()
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
            .format(Instant.now().atZone(ZoneId.systemDefault()))
        val file = File(exportsDir, "platescan_$stamp.csv")
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
            .withZone(ZoneId.systemDefault())

        file.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("\uFEFF") // Helps spreadsheet apps detect UTF-8.
            writer.write("Plate,Country,Country code,Confidence %,Captured at,Source,Pattern matched,Manually edited\n")
            records.forEach { r ->
                writer.write(
                    listOf(
                        r.plate,
                        r.countryName,
                        r.badge,
                        r.confidence.toString(),
                        formatter.format(Instant.ofEpochMilli(r.createdAt)),
                        r.source,
                        r.patternMatched.toString(),
                        r.edited.toString(),
                    ).joinToString(",") { csvEscape(it) }
                )
                writer.newLine()
            }
        }
        file
    }

    fun deletePending(pending: PendingScan?) {
        if (pending != null) deletePendingFiles(pending)
    }

    private fun deletePendingFiles(pending: PendingScan) {
        runCatching {
            listOfNotNull(pending.photoPath, pending.plateCropPath, pending.vehicleCropPath)
                .distinct()
                .forEach { path ->
                    val file = File(path)
                    // Only ever remove files that live in our own pending cache.
                    if (file.parentFile?.canonicalPath == pendingDir.canonicalPath) file.delete()
                }
        }
    }

    private fun copyFile(source: File, target: File) {
        require(source.exists()) { "Missing file: ${source.name}" }
        source.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun csvEscape(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
