package com.platescan.anpr.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.platescan.anpr.domain.PlateCountry
import java.io.File

@Entity(tableName = "scans")
data class ScanRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val plate: String,
    val countryCode: String,
    val countryName: String,
    val confidence: Int,
    val createdAt: Long,
    val photoPath: String,
    val plateCropPath: String? = null,
    val vehicleCropPath: String? = null,
    val source: String = SOURCE_CAMERA,
    val edited: Boolean = false,
    val patternMatched: Boolean = true,
    val vehicleType: String? = null,
) {
    val country: PlateCountry
        get() = PlateCountry.fromCode(countryCode)

    /** Country chip shown across the UI. */
    val badge: String
        get() = when {
            countryCode.equals("AUTO", ignoreCase = true) -> "INTL"
            else -> countryCode.uppercase()
        }

    val photoFile: File? get() = photoPath.takeIf { it.isNotBlank() }?.let(::File)
    val plateCropFile: File? get() = plateCropPath?.takeIf { it.isNotBlank() }?.let(::File)
    val vehicleCropFile: File? get() = vehicleCropPath?.takeIf { it.isNotBlank() }?.let(::File)

    companion object {
        const val SOURCE_CAMERA = "CAMERA"
        const val SOURCE_GALLERY = "GALLERY"
    }
}
