@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.platescan.anpr.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.platescan.anpr.MainViewModel
import com.platescan.anpr.anpr.AnprEngine
import com.platescan.anpr.anpr.CameraSession
import com.platescan.anpr.anpr.LiveDetection
import com.platescan.anpr.data.AppSettings
import com.platescan.anpr.data.PendingScan
import com.platescan.anpr.data.ScanRecord
import com.platescan.anpr.ui.components.BrandLockup
import com.platescan.anpr.ui.components.ConfidenceChip
import com.platescan.anpr.ui.components.CountryBadge
import com.platescan.anpr.ui.components.ManualSearchDialog
import com.platescan.anpr.ui.components.ResultPanel
import com.platescan.anpr.ui.components.SearchResultDialog
import com.platescan.anpr.ui.components.SectionLabel
import com.platescan.anpr.ui.components.VehicleSearchOverlay
import com.platescan.anpr.ui.components.monoStyle
import com.platescan.anpr.ui.components.plateTextStyle
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Cyan
import com.platescan.anpr.ui.theme.Danger
import com.platescan.anpr.ui.theme.Ink
import com.platescan.anpr.ui.theme.InkSoft
import com.platescan.anpr.ui.theme.Line
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.PanelHigh
import com.platescan.anpr.ui.theme.Success
import com.platescan.anpr.ui.theme.TextMuted
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.max

private val RailWidth = 236.dp

private val APP_PERMISSIONS = arrayOf(
    Manifest.permission.CAMERA,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * Full camera experience: preview + live plate overlay + shutter + recent-reads rail
 * (landscape) + result confirmation panel + permission / error / progress states.
 */
@Composable
fun CameraScreen(
    vm: MainViewModel,
    engine: AnprEngine,
    scans: List<ScanRecord>,
    settings: AppSettings,
    pending: PendingScan?,
    analyzing: Boolean,
    saving: Boolean,
    liveDetection: LiveDetection?,
    isLandscape: Boolean,
    onOpenScan: (Long) -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled by rememberUpdatedState(settings.haptics)

    var hasPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    var permissionAsked by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionAsked = true
        hasPermission = result[Manifest.permission.CAMERA] == true || hasCameraPermission(context)
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> vm.importFromUri(uri) }
    val launchGallery: () -> Unit = {
        if (!analyzing && pending == null) {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    // Keep permission state in sync when the user returns from system settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = hasCameraPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Ask once automatically on entering the camera for the first time (camera + location).
    LaunchedEffect(Unit) {
        if ((!hasPermission || !hasLocationPermission(context)) && !permissionAsked) {
            permissionAsked = true
            permissionLauncher.launch(APP_PERMISSIONS)
        }
    }

    DisposableEffect(hasPermission, activity) {
        if (hasPermission) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler(enabled = pending != null && !saving) {
        vm.discardPending()
    }

    var showManualSearch by remember { mutableStateOf(false) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var session by remember { mutableStateOf<CameraSession?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var sessionGeneration by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, previewView, hasPermission, sessionGeneration) {
        val pv = previewView
        if (hasPermission && pv != null) {
            val newSession = CameraSession(
                context = context.applicationContext,
                lifecycleOwner = lifecycleOwner,
                previewView = pv,
                engine = engine,
                onLiveResult = { detection -> vm.onLiveResult(detection) },
                onError = { message ->
                    cameraError = message
                    hasFlash = false
                },
                onCapabilities = { flashAvailable -> hasFlash = flashAvailable },
            )
            session = newSession
            cameraError = null
            newSession.start()
            onDispose {
                newSession.stop()
                if (session === newSession) session = null
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(session, settings.liveDetection, settings.scanSpeed, settings.country, settings.flash) {
        session?.updateConfig(
            live = settings.liveDetection,
            intervalMs = settings.scanSpeed.intervalMs,
            selectedCountry = settings.country,
            flash = settings.flash,
        )
    }
    LaunchedEffect(session, analyzing, pending) {
        session?.setProcessing(analyzing || pending != null)
    }
    LaunchedEffect(settings.liveDetection) {
        if (!settings.liveDetection) vm.clearLive()
    }

    var clock by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            clock = LocalTime.now()
        }
    }
    val todayKey = java.time.LocalDate.now()
    val todayStart = remember(todayKey) {
        todayKey.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val todayCount = remember(scans, todayStart) { scans.count { it.createdAt >= todayStart } }
    val clockText = remember(clock) { clock.format(DateTimeFormatter.ofPattern("HH:mm:ss")) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        val railSlots = if (maxHeight < 350.dp) 2 else 3

        if (!hasPermission) {
            PermissionView(
                onAllow = { permissionLauncher.launch(APP_PERMISSIONS) },
                onOpenSettings = {
                    runCatching {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }
                },
                onGallery = launchGallery,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (cameraError == null) {
                PreviewCameraView(
                    modifier = Modifier.fillMaxSize(),
                    onReady = { view -> previewView = view },
                )
                LiveOverlay(
                    detection = liveDetection.takeIf { pending == null && !analyzing },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(InkSoft),
                )
            }

            // Cinematic scrims keep HUD text legible over bright scenes.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.68f),
                            0.22f to Color.Transparent,
                            0.68f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
            )

            CameraTopBar(
                settings = settings,
                analyzing = analyzing,
                hasDetection = liveDetection != null && pending == null,
                onToggleLive = {
                    if (!analyzing) vm.setLiveDetection(!settings.liveDetection)
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )

            if (vm.deviceSuspended) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 70.dp)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Danger.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Danger),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = vm.suspendedReason
                                ?.let { "Device suspended: $it" }
                                ?: "This device is suspended. Searches are disabled — contact an administrator.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
                    }
                }
            }

            if (cameraError == null && pending == null && !analyzing && liveDetection == null) {
                CaptureGuide(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .then(
                            if (isLandscape) Modifier.padding(end = RailWidth + 12.dp)
                            else Modifier.padding(bottom = 36.dp),
                        ),
                )
            }

            val error = cameraError
            if (error != null) {
                CameraErrorCard(
                    message = error,
                    onRetry = {
                        previewView = null
                        cameraError = null
                        sessionGeneration++
                    },
                    onGallery = launchGallery,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            if (isLandscape && pending == null && !analyzing) {
                RecentRail(
                    scans = scans,
                    slots = railSlots,
                    onOpenScan = onOpenScan,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 72.dp, bottom = 12.dp, end = 12.dp)
                        .navigationBarsPadding()
                        .width(RailWidth),
                )
            }

            val canCapture = cameraError == null && !analyzing && pending == null
            BottomDock(
                todayCount = todayCount,
                totalCount = scans.size,
                clockText = clockText,
                liveEnabled = settings.liveDetection,
                flashAvailable = hasFlash,
                flashEnabled = settings.flash && hasFlash,
                canCapture = canCapture,
                analyzing = analyzing,
                onGallery = launchGallery,
                onManualSearch = { if (!analyzing) showManualSearch = true },
                onToggleLive = { if (!analyzing) vm.setLiveDetection(!settings.liveDetection) },
                onToggleFlash = { if (hasFlash && !analyzing) vm.setFlash(!settings.flash) },
                onCapture = {
                    val camera = session
                    if (camera == null) {
                        Toast.makeText(context, "Camera is still starting — try again in a moment.", Toast.LENGTH_SHORT).show()
                    } else if (canCapture) {
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val file = vm.newCaptureFile()
                        camera.capture(file) { result ->
                            result.onSuccess { saved -> vm.onPhotoCaptured(saved) }
                            result.onFailure {
                                Toast.makeText(
                                    context,
                                    "Capture failed. Hold steady and try again.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.padding(end = RailWidth + 18.dp) else Modifier)
                    .then(if (isLandscape) Modifier.navigationBarsPadding() else Modifier)
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 8.dp),
            )
        }

        if (analyzing) {
            AnalyzingOverlay(modifier = Modifier.fillMaxSize())
        }

        val currentPending = pending
        if (currentPending != null) {
            ResultPanel(
                pending = currentPending,
                saving = saving,
                isLandscape = isLandscape,
                onPlateChange = vm::updatePendingPlate,
                onCountryChange = vm::updatePendingCountry,
                onAlternative = vm::applyAlternative,
                onDiscard = vm::discardPending,
                onSave = vm::searchPending,
            )
        }

        val currentSearchResult = vm.searchResult
        if (currentSearchResult != null) {
            SearchResultDialog(
                result = currentSearchResult,
                onDismiss = vm::dismissSearchResult,
            )
        }

        if (showManualSearch) {
            ManualSearchDialog(
                onSearch = { plate ->
                    showManualSearch = false
                    vm.manualSearch(plate)
                },
                onDismiss = { showManualSearch = false },
            )
        }

        if (saving) {
            VehicleSearchOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
private fun PreviewCameraView(
    modifier: Modifier,
    onReady: (PreviewView) -> Unit,
) {
    val currentOnReady by rememberUpdatedState(onReady)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                setBackgroundColor(android.graphics.Color.BLACK)
            }
        },
        update = { view -> currentOnReady(view) },
    )
}

// ---------------------------------------------------------------------------------------------
// Permission / error / progress states
// ---------------------------------------------------------------------------------------------

@Composable
private fun PermissionView(
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(Color(0xFF122131), Ink, Ink),
            ),
        ),
    ) {
        BrandLockup(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 430.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp, vertical = 84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(PanelHigh)
                    .border(1.dp, Line, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = null,
                    tint = Amber,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Point. Shoot. Read the plate.",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "PlateScan uses the rear camera to find licence plates and read them entirely on this phone. Your device location is also shared with the dashboard so administrators know where the app is being used.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onAllow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Ink),
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Allow camera & location", fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import a photo from gallery", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onOpenSettings) {
                Text("Open system settings", color = Amber, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Photos stay in this app's private storage",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun AnalyzingOverlay(modifier: Modifier = Modifier) {
    val swallowClicks = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.64f))
            // Swallow taps so controls underneath cannot be triggered while reading a photo.
            .clickable(interactionSource = swallowClicks, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Panel,
            border = BorderStroke(1.dp, Line),
            shadowElevation = 18.dp,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(58.dp),
                        color = Amber,
                        strokeWidth = 4.dp,
                    )
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = Amber,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Reading plate on-device…",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Locating the plate, then recognising its characters",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun CameraErrorCard(
    message: String,
    onRetry: () -> Unit,
    onGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 360.dp),
        shape = RoundedCornerShape(22.dp),
        color = Panel,
        border = BorderStroke(1.dp, Line),
        shadowElevation = 16.dp,
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Danger.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.VideocamOff, contentDescription = null, tint = Danger, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("Camera unavailable", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Ink),
            ) {
                Text("Try again", fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onGallery) {
                Text("Import a photo instead", color = TextSecondary)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Top HUD bar
// ---------------------------------------------------------------------------------------------

@Composable
private fun CameraTopBar(
    settings: AppSettings,
    analyzing: Boolean,
    hasDetection: Boolean,
    onToggleLive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandLockup()
        Spacer(Modifier.weight(1f))
        LiveStatusPill(
            liveEnabled = settings.liveDetection,
            analyzing = analyzing,
            hasDetection = hasDetection,
            onClick = onToggleLive,
        )
    }
}

@Composable
private fun LiveStatusPill(
    liveEnabled: Boolean,
    analyzing: Boolean,
    hasDetection: Boolean,
    onClick: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "livePulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "livePulseAlpha",
    )
    val label: String
    val tint: Color
    when {
        analyzing -> {
            label = "READING"
            tint = Cyan
        }
        hasDetection -> {
            label = "PLATE FOUND"
            tint = Success
        }
        liveEnabled -> {
            label = "LIVE SCAN"
            tint = Amber
        }
        else -> {
            label = "STILL MODE"
            tint = TextSecondary
        }
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = Ink.copy(alpha = 0.74f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.42f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = if (liveEnabled || analyzing) pulse else 1f)),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.9.sp),
                color = tint,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Live detection overlay + capture guide
// ---------------------------------------------------------------------------------------------

@Composable
private fun LiveOverlay(
    detection: LiveDetection?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val d = detection ?: return@BoxWithConstraints

        Canvas(Modifier.fillMaxSize()) {
            // PreviewView uses FILL_CENTER: map the rotated analysed frame into the view with a
            // centre-crop transform and draw the plate rectangle at its exact position.
            val scale = max(size.width / d.frameWidth.toFloat(), size.height / d.frameHeight.toFloat())
            val displayW = d.frameWidth * scale
            val displayH = d.frameHeight * scale
            val offsetX = (size.width - displayW) / 2f
            val offsetY = (size.height - displayH) / 2f

            val left = offsetX + d.box.left * displayW
            val top = offsetY + d.box.top * displayH
            val right = offsetX + d.box.right * displayW
            val bottom = offsetY + d.box.bottom * displayH
            val rectHeight = (bottom - top).coerceAtLeast(1f)
            val paddedTop = top - rectHeight * 0.08f
            val paddedBottom = bottom + rectHeight * 0.08f
            val width = (right - left).coerceAtLeast(1f)
            val height = (paddedBottom - paddedTop).coerceAtLeast(1f)
            val corner = CornerRadius(10.dp.toPx(), 10.dp.toPx())

            drawRoundRect(
                color = Amber.copy(alpha = 0.22f),
                topLeft = Offset(left, paddedTop),
                size = Size(width, height),
                cornerRadius = corner,
                style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round),
            )
            drawRoundRect(
                color = Amber,
                topLeft = Offset(left, paddedTop),
                size = Size(width, height),
                cornerRadius = corner,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Label chip positioned just above the detection rectangle.
        val scaleDp = max(maxWidth.value / d.frameWidth.toFloat(), maxHeight.value / d.frameHeight.toFloat())
        val displayWDp = d.frameWidth * scaleDp
        val displayHDp = d.frameHeight * scaleDp
        val offsetXDp = (maxWidth.value - displayWDp) / 2f
        val offsetYDp = (maxHeight.value - displayHDp) / 2f
        val leftDp = offsetXDp + d.box.left * displayWDp
        val topDp = offsetYDp + d.box.top * displayHDp
        val labelX = leftDp.coerceIn(6f, (maxWidth.value - 244f).coerceAtLeast(6f))
        val labelY = (topDp - 46f).coerceAtLeast(62f)

        Surface(
            modifier = Modifier
                .offset(x = labelX.dp, y = labelY.dp)
                .widthIn(max = 252.dp),
            shape = RoundedCornerShape(11.dp),
            color = Ink.copy(alpha = 0.93f),
            border = BorderStroke(1.5.dp, Amber),
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CountryBadge(d.badge, height = 19.dp)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = d.plate,
                    style = plateTextStyle(19.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "${d.confidence}%",
                    style = monoStyle(11.sp, Success, FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CaptureGuide(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.widthIn(max = 300.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .width(228.dp)
                .height(90.dp),
        ) {
            val stroke = 3.dp.toPx()
            val arm = 26.dp.toPx()
            val color = Color.White.copy(alpha = 0.88f)
            val w = size.width
            val h = size.height

            // Top-left corner
            drawLine(color, Offset(0f, arm), Offset(0f, 0f), stroke, StrokeCap.Round)
            drawLine(color, Offset(0f, 0f), Offset(arm, 0f), stroke, StrokeCap.Round)
            // Top-right corner
            drawLine(color, Offset(w - arm, 0f), Offset(w, 0f), stroke, StrokeCap.Round)
            drawLine(color, Offset(w, 0f), Offset(w, arm), stroke, StrokeCap.Round)
            // Bottom-left corner
            drawLine(color, Offset(0f, h - arm), Offset(0f, h), stroke, StrokeCap.Round)
            drawLine(color, Offset(0f, h), Offset(arm, h), stroke, StrokeCap.Round)
            // Bottom-right corner
            drawLine(color, Offset(w - arm, h), Offset(w, h), stroke, StrokeCap.Round)
            drawLine(color, Offset(w, h), Offset(w, h - arm), stroke, StrokeCap.Round)

            // Centre scan line accent
            drawLine(
                color = Amber.copy(alpha = 0.9f),
                start = Offset(w * 0.32f, h / 2f),
                end = Offset(w * 0.68f, h / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = Ink.copy(alpha = 0.66f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        ) {
            Text(
                text = "Align a plate inside the frame",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Hold steady · tap the shutter to read",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = TextPrimary.copy(alpha = 0.72f),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Recent reads rail (landscape)
// ---------------------------------------------------------------------------------------------

@Composable
private fun RecentRail(
    scans: List<ScanRecord>,
    slots: Int,
    onOpenScan: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Recent reads")
            Spacer(Modifier.weight(1f))
            Text(
                text = scans.size.toString().padStart(2, '0'),
                style = monoStyle(11.sp, TextSecondary, FontWeight.Bold),
            )
        }
        Spacer(Modifier.height(6.dp))

        if (scans.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Panel.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Line),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = Amber,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Saved reads appear here",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Tap the shutter to capture and recognise a plate.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TextSecondary,
                    )
                }
            }
        } else {
            scans.take(slots).forEachIndexed { index, record ->
                if (index > 0) Spacer(Modifier.height(6.dp))
                RecentReadCard(record = record, onClick = { onOpenScan(record.id) })
            }
        }
    }
}

@Composable
private fun RecentReadCard(
    record: ScanRecord,
    onClick: () -> Unit,
) {
    val thumb: File? = record.vehicleCropFile?.takeIf { it.exists() } ?: record.photoFile?.takeIf { it.exists() }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = Panel.copy(alpha = 0.93f),
        border = BorderStroke(1.dp, Line),
        shadowElevation = 5.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(76.dp)
                    .fillMaxHeight()
                    .background(Ink),
            ) {
                if (thumb != null) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = "Vehicle for ${record.plate}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CountryBadge(record.badge, height = 18.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = formatRailTime(record.createdAt),
                        style = monoStyle(10.sp, TextSecondary),
                        maxLines = 1,
                    )
                    Spacer(Modifier.weight(1f))
                    if (record.edited) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Manually verified",
                            tint = Success,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Text(
                    text = record.plate,
                    style = plateTextStyle(14.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatRailTime(timestamp: Long): String {
    val instant = java.time.Instant.ofEpochMilli(timestamp).atZone(java.time.ZoneId.systemDefault())
    val today = java.time.LocalDate.now()
    return if (instant.toLocalDate() == today) {
        instant.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else {
        instant.format(DateTimeFormatter.ofPattern("dd MMM"))
    }
}

// ---------------------------------------------------------------------------------------------
// Bottom control dock
// ---------------------------------------------------------------------------------------------

@Composable
private fun BottomDock(
    todayCount: Int,
    totalCount: Int,
    clockText: String,
    liveEnabled: Boolean,
    flashAvailable: Boolean,
    flashEnabled: Boolean,
    canCapture: Boolean,
    analyzing: Boolean,
    onGallery: () -> Unit,
    onManualSearch: () -> Unit,
    onToggleLive: () -> Unit,
    onToggleFlash: () -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            HudStat(label = "TODAY", value = todayCount.toString().padStart(2, '0'))
            HudDivider()
            HudStat(label = "LOG", value = totalCount.toString().padStart(2, '0'))
            HudDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = Amber,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(text = clockText, style = monoStyle(13.sp, TextPrimary, FontWeight.Bold))
            }
            HudDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Success),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "ON-DEVICE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.9.sp),
                    color = TextSecondary,
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.Start),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudCircleButton(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "Import a photo from the gallery",
                    onClick = onGallery,
                    enabled = !analyzing,
                )
                HudCircleButton(
                    icon = Icons.Rounded.Autorenew,
                    contentDescription = if (liveEnabled) "Turn live scanning off" else "Turn live scanning on",
                    onClick = onToggleLive,
                    active = liveEnabled,
                    enabled = !analyzing,
                )
            }

            ShutterButton(
                enabled = canCapture,
                analyzing = analyzing,
                onClick = onCapture,
            )

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudCircleButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = "Manual plate search",
                    onClick = onManualSearch,
                    enabled = !analyzing,
                )
                HudCircleButton(
                    icon = if (flashEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = when {
                        !flashAvailable -> "Flash not available on this camera"
                        flashEnabled -> "Turn capture flash off"
                        else -> "Turn capture flash on"
                    },
                    onClick = onToggleFlash,
                    active = flashEnabled,
                    enabled = flashAvailable && !analyzing,
                )
            }
        }
    }
}

@Composable
private fun HudStat(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.9.sp),
            color = TextSecondary,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = value,
            style = monoStyle(13.sp, Amber, FontWeight.Bold),
        )
    }
}

@Composable
private fun HudDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 9.dp)
            .width(1.dp)
            .height(12.dp)
            .background(Line),
    )
}

@Composable
private fun HudCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val container = when {
        active -> Amber
        else -> Ink.copy(alpha = 0.70f)
    }
    val content = when {
        !enabled -> TextMuted
        active -> Ink
        else -> TextPrimary
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(44.dp)
            .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = container,
        border = BorderStroke(1.dp, if (active) Amber else Line),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun ShutterButton(
    enabled: Boolean,
    analyzing: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .border(
                width = 2.5.dp,
                color = if (enabled) Amber else Amber.copy(alpha = 0.42f),
                shape = CircleShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "Capture photo and read plate",
                onClick = onClick,
            )
            .padding(7.dp)
            .semantics { contentDescription = "Capture photo and read plate" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (enabled) Color.White else Color.White.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            if (analyzing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = Ink,
                    strokeWidth = 3.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = Ink,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
