package com.platescan.anpr

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.platescan.anpr.anpr.AnprEngine
import com.platescan.anpr.anpr.ApiException
import com.platescan.anpr.anpr.ApiVehicleSearchResult
import com.platescan.anpr.anpr.ImageUtils
import com.platescan.anpr.anpr.LiveDetection
import com.platescan.anpr.anpr.MobileApi
import com.platescan.anpr.data.AppSettings
import com.platescan.anpr.data.DeviceLocation
import com.platescan.anpr.data.DeviceLocationProvider
import com.platescan.anpr.data.DeviceStore
import com.platescan.anpr.data.PendingScan
import com.platescan.anpr.data.ScanRecord
import com.platescan.anpr.data.ScanRepository
import com.platescan.anpr.data.ScanSpeed
import com.platescan.anpr.data.SettingsRepository
import com.platescan.anpr.domain.PlateCountry
import com.platescan.anpr.domain.PlateParser
import com.platescan.anpr.domain.TextHypothesis
import com.platescan.anpr.domain.TextSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class ShareCsv(val file: File) : UiEvent
}

data class VehicleSearchDocumentUi(
    val documentType: String,
    val issueDate: String?,
    val expiryDate: String?,
    val status: String,
    val renewalDate: String?,
    val dataSource: String?,
)

data class VehicleSearchUi(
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
    val documents: List<VehicleSearchDocumentUi>,
)

data class DeviceMessageUi(
    val id: Long,
    val category: String,
    val title: String,
    val body: String,
    val createdAt: String?,
)

class MainViewModel(
    private val application: Application,
    private val repository: ScanRepository,
    private val settingsRepository: SettingsRepository,
    private val engine: AnprEngine,
    private val deviceStore: DeviceStore,
    private val mobileApi: MobileApi,
) : ViewModel() {

    val scans: StateFlow<List<ScanRecord>> = repository.scans.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList(),
    )

    val settings: StateFlow<AppSettings> = settingsRepository.settings

    /** Result awaiting confirmation, editing and saving. */
    var pending by mutableStateOf<PendingScan?>(null)
        private set

    /** True while a captured or imported photo is being analysed. */
    var analyzing by mutableStateOf(false)
        private set

    var saving by mutableStateOf(false)
        private set

    /** True while a search is in flight (also used as the result panel's busy state). */
    var searching by mutableStateOf(false)
        private set

    /** Latest vehicle-search result shown in the result dialog. */
    var searchResult by mutableStateOf<VehicleSearchUi?>(null)
        private set

    /** True when an administrator has suspended this device. */
    var deviceSuspended by mutableStateOf(false)
        private set

    var suspendedReason by mutableStateOf<String?>(null)
        private set

    /** Next unread message pushed by the dashboard, shown as a dialog. */
    var currentMessage by mutableStateOf<DeviceMessageUi?>(null)
        private set

    val deviceId: String get() = deviceStore.deviceId
    val deviceName: String get() = deviceStore.deviceName

    private val locationProvider = DeviceLocationProvider(application)

    private val messageQueue = ArrayDeque<DeviceMessageUi>()
    private val presentedMessageIds = mutableSetOf<Long>()

    init {
        viewModelScope.launch {
            pollDevice()
            while (isActive) {
                delay(60_000)
                pollDevice()
            }
        }
    }

    /** Latest live-overlay detection; cleared automatically after a short hold. */
    var liveDetection by mutableStateOf<LiveDetection?>(null)
        private set

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val clearLiveRunnable = Runnable { liveDetection = null }

    // ---------------------------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------------------------

    fun setCountry(country: PlateCountry) = settingsRepository.update { it.copy(countryCode = country.code) }
    fun setLiveDetection(enabled: Boolean) {
        settingsRepository.update { it.copy(liveDetection = enabled) }
        if (!enabled) clearLive()
    }
    fun setHaptics(enabled: Boolean) = settingsRepository.update { it.copy(haptics = enabled) }
    fun setFlash(enabled: Boolean) = settingsRepository.update { it.copy(flash = enabled) }
    fun setScanSpeed(speed: ScanSpeed) = settingsRepository.update { it.copy(scanSpeed = speed) }
    fun setApiBaseUrl(url: String) {
        settingsRepository.update { it.copy(apiBaseUrl = url.trim()) }
        viewModelScope.launch { pollDevice() }
    }

    // ---------------------------------------------------------------------------------------
    // Capture / import / analysis
    // ---------------------------------------------------------------------------------------

    fun newCaptureFile(): File = repository.newPendingFile("capture")

    /** Called by the camera once ImageCapture has written a JPEG. */
    fun onPhotoCaptured(rawFile: File) {
        if (analyzing || pending != null) {
            rawFile.delete()
            return
        }
        analyzing = true
        clearLive()
        viewModelScope.launch {
            runAnalysis(rawFile, ScanRecord.SOURCE_CAMERA)
        }
    }

    /** Imports a photo chosen through the system photo picker. */
    fun importFromUri(uri: Uri?) {
        if (uri == null) return
        if (analyzing || pending != null) {
            emit("Finish the current scan first")
            return
        }
        analyzing = true
        clearLive()
        viewModelScope.launch {
            val temp = withContext(Dispatchers.IO) {
                runCatching {
                    val target = repository.newPendingFile("import", "img")
                    val input = application.contentResolver.openInputStream(uri) ?: return@runCatching null
                    input.use { source ->
                        target.outputStream().use { sink -> source.copyTo(sink) }
                    }
                    target
                }.getOrNull()
            }
            if (temp == null) {
                analyzing = false
                emit("Could not open that image")
                return@launch
            }
            runAnalysis(temp, ScanRecord.SOURCE_GALLERY)
        }
    }

    private suspend fun runAnalysis(rawFile: File, source: String) {
        val started = System.currentTimeMillis()
        var outcome: PendingScan? = null
        var errorText: String? = null

        withContext(Dispatchers.Default) {
            val bitmap = runCatching { ImageUtils.loadBitmap(rawFile, 2560) }.getOrNull()
            if (bitmap == null) {
                errorText = "Could not read that image. Try another photo."
                rawFile.delete()
                return@withContext
            }
            rawFile.delete()

            val photoFile = repository.newPendingFile("photo")
            val plateFile = repository.newPendingFile("plate")
            val vehicleFile = repository.newPendingFile("vehicle")

            try {
                val analysis = engine.analyzePhoto(
                    sourceBitmap = bitmap,
                    normalizedPhotoFile = photoFile,
                    plateCropFile = plateFile,
                    vehicleCropFile = vehicleFile,
                    selectedCountry = settings.value.country,
                )
                if (!photoFile.exists()) {
                    errorText = "Could not prepare that photo for recognition."
                } else {
                    if (!analysis.plateCropSaved) plateFile.delete()
                    if (!analysis.vehicleCropSaved) vehicleFile.delete()
                    val match = analysis.match
                    outcome = PendingScan(
                        photoPath = photoFile.absolutePath,
                        photoWidth = analysis.photoWidth,
                        photoHeight = analysis.photoHeight,
                        plateCropPath = plateFile.absolutePath.takeIf { analysis.plateCropSaved },
                        vehicleCropPath = vehicleFile.absolutePath.takeIf { analysis.vehicleCropSaved },
                        plate = match?.plate.orEmpty(),
                        countryCode = match?.country?.code ?: PlateCountry.AUTO.code,
                        countryName = match?.countryLabel ?: "Unclassified",
                        confidence = ((match?.confidence ?: 0f) * 100f).roundToInt().coerceIn(0, 100),
                        patternMatched = match?.patternMatched ?: false,
                        rawText = analysis.rawText,
                        alternatives = analysis.alternatives,
                        plateBox = analysis.plateBox,
                        source = source,
                        error = if (match == null && analysis.ocrFailures > 0) {
                            "The on-device text reader could not process this image. Try again or enter the plate manually."
                        } else null,
                        edited = false,
                    )
                }
            } catch (t: Throwable) {
                errorText = "Recognition failed on this image. You can still enter the plate manually."
                if (photoFile.exists()) {
                    plateFile.delete()
                    vehicleFile.delete()
                    outcome = PendingScan(
                        photoPath = photoFile.absolutePath,
                        photoWidth = bitmap.width,
                        photoHeight = bitmap.height,
                        countryCode = settings.value.country.code,
                        countryName = if (settings.value.country == PlateCountry.AUTO) "Unclassified" else settings.value.country.displayName,
                        source = source,
                        error = errorText,
                    )
                } else {
                    photoFile.delete()
                    plateFile.delete()
                    vehicleFile.delete()
                }
            } finally {
                bitmap.recycle()
            }
        }

        val result = outcome
        if (result == null) {
            analyzing = false
            emit(errorText ?: "Recognition failed. Please try again.")
            return
        }
        // Avoid showing a zero-delay transition if analysis was almost instant.
        val elapsed = System.currentTimeMillis() - started
        if (elapsed in 0..180) kotlinx.coroutines.delay(180 - elapsed)
        pending = result
        analyzing = false
    }

    // ---------------------------------------------------------------------------------------
    // Pending result editing
    // ---------------------------------------------------------------------------------------

    fun updatePendingPlate(text: String) {
        val current = pending ?: return
        val filtered = text.uppercase(Locale.ROOT).filter { ch ->
            ch in 'A'..'Z' || ch in '0'..'9' || ch == ' ' || ch == '-' || ch == '.'
        }.take(18)
        pending = current.copy(plate = filtered, edited = true)
    }

    fun updatePendingCountry(country: PlateCountry) {
        val current = pending ?: return
        val typed = current.plate
        if (typed.isBlank()) {
            pending = current.copy(
                countryCode = country.code,
                countryName = if (country == PlateCountry.AUTO) "Unclassified" else country.displayName,
                patternMatched = false,
                confidence = 0,
                edited = true,
            )
            return
        }
        val match = PlateParser.parse(
            listOf(TextHypothesis(typed, TextSource.MANUAL)),
            selectedCountry = country,
            ocrQuality = 0.84f,
        )
        if (match != null) {
            pending = current.copy(
                plate = match.plate,
                countryCode = match.country.code,
                countryName = match.countryLabel,
                confidence = (match.confidence * 100f).roundToInt().coerceIn(0, 100),
                patternMatched = match.patternMatched,
                edited = true,
            )
        } else {
            pending = current.copy(
                countryCode = country.code,
                countryName = if (country == PlateCountry.AUTO) "Unclassified" else country.displayName,
                patternMatched = false,
                confidence = 0,
                edited = true,
            )
        }
    }

    fun applyAlternative(alternative: String) {
        val current = pending ?: return
        pending = current.copy(plate = alternative, edited = true)
        updatePendingCountry(current.country)
    }

    fun discardPending() {
        if (saving) return
        repository.deletePending(pending)
        pending = null
    }

    /** Primary action on the result panel: search the plate via the PlateScan backend. */
    fun searchPending() {
        val current = pending ?: return
        if (saving || searching) return
        if (deviceSuspended) {
            emit(
                suspendedReason?.let { "Device suspended: $it" }
                    ?: "This device has been suspended. Contact an administrator.",
            )
            return
        }
        val alnum = PlateParser.alnumOf(current.plate)
        if (alnum.length < 3) {
            emit("Enter a plate number before searching")
            return
        }
        viewModelScope.launch { executeSearch(current) }
    }

    fun dismissSearchResult() {
        searchResult = null
    }

    /** Dismisses the current push message, acknowledges it and shows the next queued one. */
    fun dismissMessage() {
        val message = currentMessage ?: return
        currentMessage = messageQueue.removeFirstOrNull()
        viewModelScope.launch {
            runCatching {
                mobileApi.ackMessages(settings.value.apiBaseUrl, deviceStore.deviceId, listOf(message.id))
            }
        }
    }

    /** Manual plate search from the dock (no photo required). */
    fun manualSearch(rawPlate: String) {
        val plate = PlateParser.cleanText(rawPlate).ifBlank { return }
        if (PlateParser.alnumOf(plate).length < 3) {
            emit("Enter a plate number with at least 3 characters")
            return
        }
        if (saving || searching) return
        if (deviceSuspended) {
            emit(
                suspendedReason?.let { "Device suspended: $it" }
                    ?: "This device has been suspended. Contact an administrator.",
            )
            return
        }
        viewModelScope.launch { executeManualSearch(plate) }
    }

    private suspend fun executeSearch(current: PendingScan) {
        saving = true
        searching = true
        try {
            val result = mobileApi.searchVehicle(
                baseUrl = settings.value.apiBaseUrl,
                plate = current.plate,
                deviceId = deviceStore.deviceId,
                deviceName = deviceStore.deviceName,
                location = currentDeviceLocation(),
            )
            if (result.status == "suspended") {
                deviceSuspended = true
                suspendedReason = result.message.takeIf { it.isNotBlank() }
                emit(result.message.ifBlank { "This device has been suspended. Contact an administrator." })
                return
            }
            deviceSuspended = false
            suspendedReason = null
            val saved = persistPendingToLog(current, result.vehicleType)
            if (saved) {
                pending = null
            } else {
                emit("Search complete, but the scan could not be saved locally")
            }
            searchResult = toSearchUi(result, current.plate)
            if (!result.success) {
                emit(result.message.ifBlank { "Plate not found" })
            }
            viewModelScope.launch { pollDevice() }
        } catch (e: ApiException) {
            searchResult = errorSearchUi(current.plate, e.message?.takeIf { it.isNotBlank() } ?: "Search failed")
        } catch (t: Throwable) {
            searchResult = errorSearchUi(current.plate, unreachableMessage())
        } finally {
            saving = false
            searching = false
        }
    }

    private suspend fun executeManualSearch(plate: String) {
        saving = true
        searching = true
        try {
            val result = mobileApi.searchVehicle(
                baseUrl = settings.value.apiBaseUrl,
                plate = plate,
                deviceId = deviceStore.deviceId,
                deviceName = deviceStore.deviceName,
                location = currentDeviceLocation(),
            )
            if (result.status == "suspended") {
                deviceSuspended = true
                suspendedReason = result.message.takeIf { it.isNotBlank() }
                emit(result.message.ifBlank { "This device has been suspended. Contact an administrator." })
                return
            }
            deviceSuspended = false
            suspendedReason = null
            searchResult = toSearchUi(result, plate)
            if (!result.success) {
                emit(result.message.ifBlank { "Plate not found" })
            }
            viewModelScope.launch { pollDevice() }
        } catch (e: ApiException) {
            searchResult = errorSearchUi(plate, e.message?.takeIf { it.isNotBlank() } ?: "Search failed")
        } catch (t: Throwable) {
            searchResult = errorSearchUi(plate, unreachableMessage())
        } finally {
            saving = false
            searching = false
        }
    }

    private fun toSearchUi(result: ApiVehicleSearchResult, fallbackPlate: String): VehicleSearchUi =
        VehicleSearchUi(
            success = result.success,
            status = result.status,
            plate = result.plate.ifBlank { PlateParser.alnumOf(fallbackPlate) },
            message = result.message.ifBlank {
                if (result.success) "Search complete" else "Search failed"
            },
            location = result.location,
            vehicleMake = result.vehicleMake,
            vehicleModel = result.vehicleModel,
            vehicleType = result.vehicleType,
            vehicleColour = result.vehicleColour,
            chassisNumber = result.chassisNumber,
            documents = result.documents.map { doc ->
                VehicleSearchDocumentUi(
                    documentType = doc.documentType,
                    issueDate = doc.issueDate,
                    expiryDate = doc.expiryDate,
                    status = doc.status,
                    renewalDate = doc.renewalDate,
                    dataSource = doc.dataSource,
                )
            },
        )

    private fun errorSearchUi(plate: String, message: String): VehicleSearchUi =
        VehicleSearchUi(
            success = false,
            status = "error",
            plate = PlateParser.alnumOf(plate),
            message = message,
            location = null,
            vehicleMake = null,
            vehicleModel = null,
            vehicleType = null,
            vehicleColour = null,
            chassisNumber = null,
            documents = emptyList(),
        )

    private fun unreachableMessage(): String {
        val base = settings.value.apiBaseUrl.trim().ifBlank { "https://enforcement.mva.ng" }
        return "Could not reach the search server at $base. " +
            "Check your internet connection and try again, or open Settings → Search server " +
            "to change the server address."
    }

    /** Best-effort device location; null when permission is missing or no fix is available. */
    private suspend fun currentDeviceLocation(): DeviceLocation? =
        runCatching { locationProvider.currentLocation() }.getOrNull()

    /** Heartbeat: refreshes device status (active/suspended), location and pushed messages. */
    private suspend fun pollDevice() {
        val location = currentDeviceLocation()
        val result = runCatching {
            mobileApi.pollDevice(
                baseUrl = settings.value.apiBaseUrl,
                deviceId = deviceStore.deviceId,
                deviceName = deviceStore.deviceName,
                model = deviceStore.model,
                osVersion = deviceStore.osVersion,
                location = location,
            )
        }.getOrNull() ?: return

        deviceSuspended = result.deviceStatus == "suspended"
        suspendedReason = if (deviceSuspended) result.suspendedReason else null

        val fresh = result.messages
            .filter { presentedMessageIds.add(it.id) }
            .map { DeviceMessageUi(it.id, it.category, it.title, it.body, it.createdAt) }
        if (fresh.isNotEmpty()) {
            messageQueue.addAll(fresh)
            if (currentMessage == null) {
                currentMessage = messageQueue.removeFirstOrNull()
            }
        }
    }

    private suspend fun persistPendingToLog(current: PendingScan, vehicleType: String? = null): Boolean {
        val selected = current.country
        val match = PlateParser.parse(
            hypotheses = listOf(TextHypothesis(current.plate, TextSource.MANUAL)),
            selectedCountry = selected,
            ocrQuality = 0.84f,
        )
        val finalPlate = match?.plate ?: PlateParser.cleanText(current.plate).ifBlank { PlateParser.alnumOf(current.plate) }
        val finalCountry = match?.country ?: selected
        val finalName = if (finalCountry == PlateCountry.AUTO) "Unclassified" else finalCountry.displayName
        val sameText = finalPlate == current.plate
        val confidence = when {
            current.edited && match != null -> (match.confidence * 100f).roundToInt()
            current.confidence > 0 && sameText -> current.confidence
            match != null -> (match.confidence * 100f).roundToInt()
            else -> current.confidence
        }
        val patternMatched = match?.patternMatched ?: current.patternMatched
        return runCatching {
            repository.savePending(
                pending = current,
                plate = finalPlate,
                countryCode = finalCountry.code,
                countryName = finalName,
                confidence = confidence,
                patternMatched = patternMatched,
                edited = current.edited,
                vehicleType = vehicleType,
            )
        }.isSuccess
    }

    // ---------------------------------------------------------------------------------------
    // History actions
    // ---------------------------------------------------------------------------------------

    fun updateRecordPlate(recordId: Long, text: String, country: PlateCountry) {
        val record = scans.value.firstOrNull { it.id == recordId } ?: return
        if (PlateParser.alnumOf(text).length < 3) {
            emit("Enter a plate number before saving")
            return
        }
        viewModelScope.launch {
            val match = PlateParser.parse(
                listOf(TextHypothesis(text, TextSource.MANUAL)),
                selectedCountry = country,
                ocrQuality = 0.84f,
            )
            val plate = match?.plate ?: PlateParser.cleanText(text)
            val resolved = match?.country ?: country
            val name = if (resolved == PlateCountry.AUTO) "Unclassified" else resolved.displayName
            val confidence = match?.let { (it.confidence * 100f).roundToInt() } ?: record.confidence
            runCatching {
                repository.updatePlate(
                    record = record,
                    plate = plate,
                    countryCode = resolved.code,
                    countryName = name,
                    confidence = confidence,
                    patternMatched = match?.patternMatched ?: false,
                )
            }.onSuccess { emit("Plate updated") }.onFailure { emit("Could not update the scan") }
        }
    }

    fun deleteRecord(record: ScanRecord) {
        viewModelScope.launch {
            runCatching { repository.delete(record) }
                .onSuccess { emit("Deleted ${record.plate}") }
                .onFailure { emit("Could not delete the scan") }
        }
    }

    fun clearAllScans() {
        viewModelScope.launch {
            runCatching { repository.clearAll() }
                .onSuccess { emit("Scan log cleared") }
                .onFailure { emit("Could not clear the scan log") }
        }
    }

    fun exportCsv() {
        val records = scans.value
        if (records.isEmpty()) {
            emit("There are no scans to export yet")
            return
        }
        viewModelScope.launch {
            runCatching { repository.exportCsv(records) }
                .onSuccess { file -> _events.emit(UiEvent.ShareCsv(file)) }
                .onFailure { emit("Could not export the scan log") }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Live overlay
    // ---------------------------------------------------------------------------------------

    fun onLiveResult(detection: LiveDetection?) {
        if (detection == null) return
        if (!settings.value.liveDetection) return
        liveDetection = detection
        mainHandler.removeCallbacks(clearLiveRunnable)
        mainHandler.postDelayed(clearLiveRunnable, 1900L)
    }

    fun clearLive() {
        mainHandler.removeCallbacks(clearLiveRunnable)
        liveDetection = null
    }

    private fun emit(message: String) {
        _events.tryEmit(UiEvent.Message(message))
    }

    override fun onCleared() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onCleared()
    }

    class Factory(private val app: AnprApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                app,
                app.repository,
                app.settingsRepository,
                app.engine,
                app.deviceStore,
                app.mobileApi,
            ) as T
        }
    }
}
