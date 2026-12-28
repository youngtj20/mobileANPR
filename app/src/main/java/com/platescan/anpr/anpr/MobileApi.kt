package com.platescan.anpr.anpr

import com.platescan.anpr.data.DeviceLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class ApiVehicleDocument(
    val documentType: String,
    val issueDate: String?,
    val expiryDate: String?,
    val status: String,
    val renewalDate: String?,
    val dataSource: String?,
    val durationMonths: Int?,
)

data class ApiVehicleSearchResult(
    val success: Boolean,
    val status: String,
    val plate: String,
    val message: String,
    val location: String?,
    val vehicleMake: String?,
    val vehicleModel: String?,
    val vehicleType: String?,
    val vehicleColour: String?,
    val chassisNumber: String?,
    val documents: List<ApiVehicleDocument>,
)

data class ApiDeviceMessage(
    val id: Long,
    val category: String,
    val title: String,
    val body: String,
    val createdAt: String?,
)

data class ApiDevicePollResult(
    val deviceStatus: String,
    val deviceName: String?,
    val suspendedReason: String?,
    val messages: List<ApiDeviceMessage>,
)

class ApiException(val statusCode: Int, message: String) : Exception(message)

/**
 * Thin client for the PlateScan Next.js backend. No user login is required: the device
 * identifies itself with a device id + name. The external vehicle-service token never
 * exists on the phone - this client only calls our backend.
 */
class MobileApi {

    suspend fun searchVehicle(
        baseUrl: String,
        plate: String,
        deviceId: String,
        deviceName: String,
        location: DeviceLocation? = null,
    ): ApiVehicleSearchResult = withContext(Dispatchers.IO) {
        val base = normalizeBase(baseUrl)
        val body = JSONObject()
            .put("plate", plate)
            .put("deviceId", deviceId)
            .put("deviceName", deviceName)
        putLocation(body, location)
        val (code, text) = request("POST", "$base/api/vehicle/search", body, null)
        val json = runCatching { JSONObject(text) }.getOrNull()
        if (json == null) {
            throw ApiException(
                code,
                if (code in 200..299) "Unexpected response from server" else "Server error ($code)",
            )
        }
        parseSearch(json)
    }

    suspend fun pollDevice(
        baseUrl: String,
        deviceId: String,
        deviceName: String,
        model: String?,
        osVersion: String?,
        location: DeviceLocation? = null,
    ): ApiDevicePollResult = withContext(Dispatchers.IO) {
        val base = normalizeBase(baseUrl)
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("deviceName", deviceName)
        if (!model.isNullOrBlank()) body.put("model", model)
        if (!osVersion.isNullOrBlank()) body.put("osVersion", osVersion)
        putLocation(body, location)
        val (code, text) = request("POST", "$base/api/device/poll", body, null)
        if (code !in 200..299) {
            throw ApiException(code, errorMessage(text, "Device heartbeat failed"))
        }
        parsePoll(text)
    }

    suspend fun ackMessages(baseUrl: String, deviceId: String, messageIds: List<Long>) {
        withContext(Dispatchers.IO) {
            runCatching {
                if (messageIds.isEmpty()) return@runCatching
                val base = normalizeBase(baseUrl)
                val ids = JSONArray()
                messageIds.forEach { ids.put(it) }
                val body = JSONObject()
                    .put("deviceId", deviceId)
                    .put("messageIds", ids)
                request("POST", "$base/api/device/messages/ack", body, null)
            }
        }
    }

    private fun request(
        method: String,
        urlString: String,
        body: JSONObject?,
        accessToken: String?,
    ): Pair<Int, String> {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            if (!accessToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
        }
        try {
            if (body != null) {
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSearch(json: JSONObject): ApiVehicleSearchResult {
        val documents = ArrayList<ApiVehicleDocument>()
        val array = json.optJSONArray("documents")
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                documents += ApiVehicleDocument(
                    documentType = item.optString("documentType"),
                    issueDate = item.optNullableString("issueDate"),
                    expiryDate = item.optNullableString("expiryDate"),
                    status = item.optString("status", "valid"),
                    renewalDate = item.optNullableString("renewalDate"),
                    dataSource = item.optNullableString("dataSource"),
                    durationMonths = if (item.isNull("durationMonths")) null else item.optInt("durationMonths"),
                )
            }
        }
        val success = json.optBoolean("success", false)
        val message = json.optString("message").ifBlank { json.optString("error") }
        val vehicle = json.optJSONObject("vehicle")
        return ApiVehicleSearchResult(
            success = success,
            status = json.optString("status", if (success) "success" else "error"),
            plate = json.optString("plate"),
            message = message,
            location = json.optNullableString("location"),
            vehicleMake = vehicle?.optNullableString("make"),
            vehicleModel = vehicle?.optNullableString("model"),
            vehicleType = vehicle?.optNullableString("type"),
            vehicleColour = vehicle?.optNullableString("colour"),
            chassisNumber = vehicle?.optNullableString("chassisNumber"),
            documents = documents,
        )
    }

    private fun parsePoll(text: String): ApiDevicePollResult {
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: throw ApiException(0, "Unexpected response from server")
        val device = json.optJSONObject("device")
        val messages = ArrayList<ApiDeviceMessage>()
        val array = json.optJSONArray("messages")
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                messages += ApiDeviceMessage(
                    id = item.optLong("id", 0L),
                    category = item.optString("category", "admin"),
                    title = item.optString("title"),
                    body = item.optString("body"),
                    createdAt = item.optNullableString("createdAt"),
                )
            }
        }
        return ApiDevicePollResult(
            deviceStatus = device?.optString("status") ?: "active",
            deviceName = device?.optNullableString("deviceName"),
            suspendedReason = device?.optNullableString("suspendedReason"),
            messages = messages,
        )
    }

    private fun putLocation(body: JSONObject, location: DeviceLocation?) {
        if (location == null) return
        if (!location.latitude.isFinite() || !location.longitude.isFinite()) return
        body.put("latitude", location.latitude)
        body.put("longitude", location.longitude)
        location.accuracyMeters?.takeIf { it.isFinite() }?.let {
            body.put("locationAccuracy", it.toDouble())
        }
    }

    private fun errorMessage(text: String, fallback: String): String {
        val json = runCatching { JSONObject(text) }.getOrNull()
        val message = json?.optString("error")?.takeIf { it.isNotBlank() }
            ?: json?.optString("message")?.takeIf { it.isNotBlank() }
        return message ?: fallback
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun normalizeBase(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.isBlank()) "https://enforcement.mva.ng" else trimmed
    }
}
