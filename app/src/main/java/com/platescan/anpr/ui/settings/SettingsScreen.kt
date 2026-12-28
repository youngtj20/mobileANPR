package com.platescan.anpr.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platescan.anpr.data.AppSettings
import com.platescan.anpr.data.ScanSpeed
import com.platescan.anpr.domain.PlateCountry
import com.platescan.anpr.ui.components.ChoiceChip
import com.platescan.anpr.ui.components.ConfirmDialog
import com.platescan.anpr.ui.components.SectionLabel
import com.platescan.anpr.ui.components.ThinDivider
import com.platescan.anpr.ui.components.monoStyle
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Danger
import com.platescan.anpr.ui.theme.Ink
import com.platescan.anpr.ui.theme.InkSoft
import com.platescan.anpr.ui.theme.Line
import com.platescan.anpr.ui.theme.LineSoft
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.PanelHigh
import com.platescan.anpr.ui.theme.Success
import com.platescan.anpr.ui.theme.TextMuted
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: AppSettings,
    scanCount: Int,
    isLandscape: Boolean,
    deviceName: String,
    deviceId: String,
    onCountryChange: (PlateCountry) -> Unit,
    onLiveChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onFlashChange: (Boolean) -> Unit,
    onSpeedChange: (ScanSpeed) -> Unit,
    onApiBaseUrlChange: (String) -> Unit,
    onExportCsv: () -> Unit,
    onClearAll: () -> Unit,
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var serverUrl by remember(settings.apiBaseUrl) { mutableStateOf(settings.apiBaseUrl) }
    val horizontalPadding = if (isLandscape) 22.dp else 16.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (isLandscape) Modifier.navigationBarsPadding() else Modifier),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding)
                    .padding(top = 10.dp, bottom = 30.dp),
            ) {
                SectionLabel("APP SETTINGS")
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "Tune recognition, capture feedback and on-device data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(16.dp))

                // -------------------------------------------------------------------------
                // Recognition
                // -------------------------------------------------------------------------
                SectionHeader("Plate recognition")
                SettingsCard {
                    SettingHeading(
                        icon = Icons.Rounded.Language,
                        title = "Default plate region",
                        body = "Sets which plate format is expected. Choose Auto detect to let PlateScan try every built-in pattern.",
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlateCountry.selectable.forEach { country ->
                            ChoiceChip(
                                label = if (country == PlateCountry.AUTO) "Auto detect" else country.displayName,
                                badge = if (country == PlateCountry.AUTO) "AUTO" else country.code,
                                selected = settings.country == country,
                                onClick = { onCountryChange(country) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = InkSoft,
                        border = BorderStroke(1.dp, LineSoft),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = Amber,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(15.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = countryHint(settings.country),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ThinDivider()
                    ToggleRow(
                        icon = Icons.Rounded.Autorenew,
                        title = "Live plate detection",
                        subtitle = "Frame and read plates continuously in the camera preview. Turn off to save battery — the shutter still recognises every photo.",
                        checked = settings.liveDetection,
                        onCheckedChange = onLiveChange,
                    )
                    ThinDivider()
                    SettingHeading(
                        icon = Icons.Rounded.Speed,
                        title = "Live scan speed",
                        body = settings.scanSpeed.summary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ScanSpeed.entries.forEach { speed ->
                            ChoiceChip(
                                label = speed.label,
                                selected = settings.scanSpeed == speed,
                                onClick = { onSpeedChange(speed) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // -------------------------------------------------------------------------
                // Search server
                // -------------------------------------------------------------------------
                SectionHeader("Search server")
                SettingsCard {
                    SettingHeading(
                        icon = Icons.Rounded.Cloud,
                        title = "PlateScan backend",
                        body = "Plate lookups are sent to this server. Use http://10.0.2.2:3000 on an emulator, or your computer's LAN address (e.g. http://192.168.1.20:3000) on a physical phone.",
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Server URL") },
                        placeholder = { Text("http://10.0.2.2:3000") },
                        textStyle = monoStyle(13.sp, TextPrimary, FontWeight.Medium),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Amber,
                            unfocusedBorderColor = Line,
                            focusedLabelColor = Amber,
                            unfocusedLabelColor = TextSecondary,
                            cursorColor = Amber,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = Panel,
                            unfocusedContainerColor = Panel,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onApiBaseUrlChange(serverUrl.trim()) },
                        enabled = serverUrl.trim() != settings.apiBaseUrl.trim(),
                        modifier = Modifier.height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Line),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    ) {
                        Text("Save server", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(12.dp))
                    ThinDivider()
                    KeyValueRow("Device name", deviceName)
                    ThinDivider()
                    KeyValueRow("Device ID", deviceId)
                    Spacer(Modifier.height(4.dp))
                }

                // -------------------------------------------------------------------------
                // Camera & feedback
                // -------------------------------------------------------------------------
                SectionHeader("Camera & feedback")
                SettingsCard {
                    ToggleRow(
                        icon = Icons.Rounded.FlashOn,
                        title = "Capture flash",
                        subtitle = "Fire the flash for still captures when the camera has one. The live preview does not use the torch.",
                        checked = settings.flash,
                        onCheckedChange = onFlashChange,
                    )
                    ThinDivider()
                    ToggleRow(
                        icon = Icons.Rounded.Vibration,
                        title = "Haptic feedback",
                        subtitle = "Vibrate briefly when the shutter button fires.",
                        checked = settings.haptics,
                        onCheckedChange = onHapticsChange,
                    )
                    Spacer(Modifier.height(4.dp))
                }

                // -------------------------------------------------------------------------
                // Data & privacy
                // -------------------------------------------------------------------------
                SectionHeader("Data & privacy")
                SettingsCard {
                    SettingHeading(
                        icon = Icons.Rounded.Shield,
                        title = "100% on-device",
                        body = "Plate localisation, text recognition and parsing all run on this phone. PlateScan requests no internet permission and contains no accounts, analytics or ads.",
                        tint = Success,
                    )
                    Spacer(Modifier.height(10.dp))
                    ThinDivider()
                    KeyValueRow("Saved scans", scanCount.toString())
                    ThinDivider()
                    KeyValueRow("Storage", "Private app storage")
                    ThinDivider()
                    KeyValueRow("Export format", "CSV via share sheet")
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onExportCsv,
                            enabled = scanCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(13.dp),
                            border = BorderStroke(1.dp, if (scanCount > 0) Line else LineSoft),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TextPrimary,
                                disabledContentColor = TextMuted,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text("Export CSV", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            enabled = scanCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(13.dp),
                            border = BorderStroke(1.dp, if (scanCount > 0) Danger.copy(alpha = 0.45f) else LineSoft),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Danger,
                                disabledContentColor = TextMuted,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text("Clear log", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // -------------------------------------------------------------------------
                // About
                // -------------------------------------------------------------------------
                SectionHeader("About")
                SettingsCard {
                    KeyValueRow("App", "PlateScan ANPR")
                    ThinDivider()
                    KeyValueRow("Version", "1.0.0")
                    ThinDivider()
                    KeyValueRow("Localisation", "OpenCV 4.11")
                    ThinDivider()
                    KeyValueRow("Text recognition", "ML Kit · bundled model")
                    ThinDivider()
                    KeyValueRow("Parser", "PlateParser country rules")
                    ThinDivider()
                    KeyValueRow("Connectivity", "Works fully offline")
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Recognition accuracy depends on image quality, angle, lighting and plate condition. Always check low-confidence reads before relying on them.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TextMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "Clear the scan log?",
            body = "This permanently deletes all $scanCount saved ${if (scanCount == 1) "scan" else "scans"}, including their photos and crops, from this phone. This cannot be undone.",
            confirmLabel = "Clear all",
            onConfirm = {
                showClearConfirm = false
                onClearAll()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Row(
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(Amber),
        )
        Spacer(Modifier.width(7.dp))
        SectionLabel(text)
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Panel,
        border = BorderStroke(1.dp, Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingHeading(
    icon: ImageVector,
    title: String,
    body: String,
    tint: Color = Amber,
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(PanelHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(PanelHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) Amber else TextSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink,
                checkedTrackColor = Amber,
                checkedBorderColor = Amber,
                checkedIconColor = Ink,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = PanelHigh,
                uncheckedBorderColor = Line,
                uncheckedIconColor = Ink,
            ),
        )
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = monoStyle(11.5.sp, TextPrimary, FontWeight.SemiBold),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.3f),
        )
    }
}

private fun countryHint(country: PlateCountry): String = when (country) {
    PlateCountry.AUTO -> "Auto detect tries every built-in pattern and picks the best-scoring read. If nothing matches, the plate is kept as free-form text for you to check."
    PlateCountry.NIGERIA -> "Nigeria expects ABC 123 DE — three letters, three digits, then two letters."
    PlateCountry.DENMARK -> "Denmark expects AA 12 345 — two letters followed by five digits (e.g. CU 22 069)."
    PlateCountry.UNITED_KINGDOM -> "United Kingdom accepts current (AB12 CDE), prefix (A123 BCD) and suffix (ABC 123D) styles."
    PlateCountry.UNITED_STATES -> "United States accepts common 3-letters + 4-digits (ABC 1234) and 3 + 3, 3 + 2, 2 + 5 variants."
    PlateCountry.KENYA -> "Kenya expects KDA 123X — three letters, three digits, then one letter."
    PlateCountry.GHANA -> "Ghana expects GT 1234-24 — two letters, four digits, a hyphen and a two-digit year."
    PlateCountry.SOUTH_AFRICA -> "South Africa accepts provincial (ABC 123 GP) and national (CA 123456) styles."
    PlateCountry.EUROPE -> "Europe (generic) keeps a relaxed letters–digits–letters plate without a fixed country pattern."
}
