@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.platescan.anpr

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.platescan.anpr.ui.camera.CameraScreen
import com.platescan.anpr.ui.components.DeviceMessageDialog
import com.platescan.anpr.ui.history.HistoryScreen
import com.platescan.anpr.ui.history.ScanDetailOverlay
import com.platescan.anpr.ui.settings.SettingsScreen
import com.platescan.anpr.ui.shareCsv
import com.platescan.anpr.ui.shareScan
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Cyan
import com.platescan.anpr.ui.theme.Ink
import com.platescan.anpr.ui.theme.InkSoft
import com.platescan.anpr.ui.theme.PlateScanTheme
import com.platescan.anpr.ui.theme.TextSecondary
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        val app = application as AnprApplication
        setContent {
            PlateScanTheme {
                PlateScanApp(app)
            }
        }
    }
}

private enum class AppTab(val label: String, val icon: ImageVector) {
    CAMERA("Camera", Icons.Rounded.CameraAlt),
    HISTORY("History", Icons.Rounded.History),
    SETTINGS("Settings", Icons.Rounded.Tune),
}

@Composable
private fun PlateScanApp(app: AnprApplication) {
    val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app))
    val scans by vm.scans.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val pending = vm.pending
    val analyzing = vm.analyzing
    val saving = vm.saving
    val liveDetection = vm.liveDetection

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(AppTab.CAMERA) }
    var selectedScanId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedRecord = remember(scans, selectedScanId) { scans.firstOrNull { it.id == selectedScanId } }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is UiEvent.Message -> {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = event.text,
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
                is UiEvent.ShareCsv -> shareCsv(context, event.file)
            }
        }
    }

    // System back from History / Settings returns to the camera tab.
    BackHandler(enabled = tab != AppTab.CAMERA) { tab = AppTab.CAMERA }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        val isLandscape = maxWidth > maxHeight

        val content: @Composable () -> Unit = {
            when (tab) {
                AppTab.CAMERA -> CameraScreen(
                    vm = vm,
                    engine = app.engine,
                    scans = scans,
                    settings = settings,
                    pending = pending,
                    analyzing = analyzing,
                    saving = saving,
                    liveDetection = liveDetection,
                    isLandscape = isLandscape,
                    onOpenScan = { id -> selectedScanId = id },
                )

                AppTab.HISTORY -> HistoryScreen(
                    scans = scans,
                    isLandscape = isLandscape,
                    onOpenScan = { id -> selectedScanId = id },
                    onOpenCamera = { tab = AppTab.CAMERA },
                    onExportCsv = vm::exportCsv,
                    onClearAll = vm::clearAllScans,
                )

                AppTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    scanCount = scans.size,
                    isLandscape = isLandscape,
                    deviceName = vm.deviceName,
                    deviceId = vm.deviceId,
                    onCountryChange = vm::setCountry,
                    onLiveChange = vm::setLiveDetection,
                    onHapticsChange = vm::setHaptics,
                    onFlashChange = vm::setFlash,
                    onSpeedChange = vm::setScanSpeed,
                    onApiBaseUrlChange = vm::setApiBaseUrl,
                    onExportCsv = vm::exportCsv,
                    onClearAll = vm::clearAllScans,
                )
            }
        }

        if (isLandscape) {
            Row(Modifier.fillMaxSize()) {
                Surface(color = InkSoft) {
                    NavigationRail(
                        containerColor = InkSoft,
                        header = {
                            Box(Modifier.padding(top = 4.dp, bottom = 12.dp)) {
                                BrandMark()
                            }
                        },
                    ) {
                        AppTab.entries.forEach { item ->
                            NavigationRailItem(
                                selected = tab == item,
                                onClick = { tab = item },
                                icon = { TabIcon(item, scans.size) },
                                label = {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            letterSpacing = 0.3.sp,
                                            fontWeight = if (tab == item) FontWeight.ExtraBold else FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Ink,
                                    selectedTextColor = Amber,
                                    indicatorColor = Amber,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    content()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    content()
                }
                NavigationBar(
                    containerColor = InkSoft,
                    tonalElevation = 0.dp,
                ) {
                    AppTab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { TabIcon(item, scans.size) },
                            label = {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.3.sp,
                                        fontWeight = if (tab == item) FontWeight.ExtraBold else FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ink,
                                selectedTextColor = Amber,
                                indicatorColor = Amber,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                            ),
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isLandscape) 14.dp else 132.dp)
                .then(if (isLandscape) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 16.dp),
        )

        val detail = selectedRecord
        if (detail != null) {
            ScanDetailOverlay(
                record = detail,
                isLandscape = isLandscape,
                onDismiss = { selectedScanId = null },
                onUpdate = { id, text, country -> vm.updateRecordPlate(id, text, country) },
                onDelete = {
                    vm.deleteRecord(detail)
                    selectedScanId = null
                },
                onShare = { shareScan(context, detail) },
            )
        }

        val pushedMessage = vm.currentMessage
        if (pushedMessage != null) {
            DeviceMessageDialog(
                message = pushedMessage,
                onDismiss = vm::dismissMessage,
            )
        }
    }
}

@Composable
private fun BrandMark() {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Amber),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.DocumentScanner,
            contentDescription = "PlateScan",
            tint = Ink,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TabIcon(item: AppTab, scanCount: Int) {
    if (item == AppTab.HISTORY && scanCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = Cyan, contentColor = Ink) {
                    Text(
                        text = if (scanCount > 99) "99+" else scanCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            letterSpacing = 0.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                    )
                }
            },
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            modifier = Modifier.size(22.dp),
        )
    }
}
