package com.platescan.anpr.data

import android.content.Context
import android.os.Build
import java.util.UUID

/**
 * Stable device identity sent with every search and heartbeat. Searches do not require a
 * user login - the backend identifies the device by this id + its friendly name.
 */
class DeviceStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("platescan_device", Context.MODE_PRIVATE)

    val deviceId: String by lazy {
        prefs.getString(KEY_DEVICE_ID, null)
            ?: UUID.randomUUID().toString().replace("-", "").take(32).also {
                prefs.edit().putString(KEY_DEVICE_ID, it).apply()
            }
    }

    val deviceName: String by lazy {
        val model = Build.MODEL?.trim().orEmpty()
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val name = when {
            manufacturer.isNotEmpty() && model.isNotEmpty() &&
                !model.startsWith(manufacturer, ignoreCase = true) -> "$manufacturer $model"
            model.isNotEmpty() -> model
            else -> "Android device"
        }
        name.take(190)
    }

    val model: String get() = Build.MODEL?.trim().orEmpty().take(190)

    val osVersion: String get() = "Android ${Build.VERSION.RELEASE}".take(80)

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
    }
}
