package com.platescan.anpr.data

import android.content.Context
import com.platescan.anpr.BuildConfig
import com.platescan.anpr.domain.PlateCountry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ScanSpeed(val label: String, val intervalMs: Long, val summary: String) {
    FAST("Fast", 280L, "Most responsive live overlay · higher battery use"),
    BALANCED("Balanced", 480L, "Recommended mix of speed and battery"),
    BATTERY("Eco", 850L, "Slower live overlay · saves battery"),
}

data class AppSettings(
    val countryCode: String = PlateCountry.NIGERIA.code,
    val liveDetection: Boolean = true,
    val haptics: Boolean = true,
    val flash: Boolean = false,
    val scanSpeed: ScanSpeed = ScanSpeed.BALANCED,
    val apiBaseUrl: String = BuildConfig.API_BASE_URL,
) {
    val country: PlateCountry get() = PlateCountry.fromCode(countryCode)
}

/** Lightweight Settings persistence. Everything stays on the device. */
class SettingsRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("platescan_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun read(): AppSettings = AppSettings(
        countryCode = prefs.getString(KEY_COUNTRY, PlateCountry.NIGERIA.code) ?: PlateCountry.NIGERIA.code,
        liveDetection = prefs.getBoolean(KEY_LIVE, true),
        haptics = prefs.getBoolean(KEY_HAPTICS, true),
        flash = prefs.getBoolean(KEY_FLASH, false),
        scanSpeed = runCatching {
            ScanSpeed.valueOf(prefs.getString(KEY_SPEED, ScanSpeed.BALANCED.name) ?: ScanSpeed.BALANCED.name)
        }.getOrDefault(ScanSpeed.BALANCED),
        apiBaseUrl = prefs.getString(KEY_API_BASE, BuildConfig.API_BASE_URL)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.API_BASE_URL,
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putString(KEY_COUNTRY, updated.countryCode)
            .putBoolean(KEY_LIVE, updated.liveDetection)
            .putBoolean(KEY_HAPTICS, updated.haptics)
            .putBoolean(KEY_FLASH, updated.flash)
            .putString(KEY_SPEED, updated.scanSpeed.name)
            .putString(KEY_API_BASE, updated.apiBaseUrl)
            .apply()
        _settings.value = updated
    }

    companion object {
        private const val KEY_COUNTRY = "country_code"
        private const val KEY_LIVE = "live_detection"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_FLASH = "flash"
        private const val KEY_SPEED = "scan_speed"
        private const val KEY_API_BASE = "api_base_url"
    }
}
