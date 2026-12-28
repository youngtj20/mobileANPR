@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.platescan.anpr.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.platescan.anpr.data.ScanRecord
import com.platescan.anpr.domain.PlateCountry
import com.platescan.anpr.domain.PlateParser
import com.platescan.anpr.ui.components.ChoiceChip
import com.platescan.anpr.ui.components.ConfidenceChip
import com.platescan.anpr.ui.components.ConfirmDialog
import com.platescan.anpr.ui.components.CountryBadge
import com.platescan.anpr.ui.components.SectionLabel
import com.platescan.anpr.ui.components.ThinDivider
import com.platescan.anpr.ui.components.monoStyle
import com.platescan.anpr.ui.components.VehiclePlateBadge
import com.platescan.anpr.ui.components.plateTextStyle
import com.platescan.anpr.ui.components.sanitizePlateInput
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Danger
import com.platescan.anpr.ui.theme.Ink
import com.platescan.anpr.ui.theme.InkSoft
import com.platescan.anpr.ui.theme.Line
import com.platescan.anpr.ui.theme.LineSoft
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.TextMuted
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary

/**
 * Full-screen scan detail overlay with photo, metadata, inline plate editing, sharing and deletion.
 * Landscape uses a two-pane layout (photo | details); portrait stacks them in one scroll.
 */
@Composable
fun ScanDetailOverlay(
    record: ScanRecord,
    isLandscape: Boolean,
    onDismiss: () -> Unit,
    onUpdate: (Long, String, PlateCountry) -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
) {
    var editing by remember(record.id) { mutableStateOf(false) }
    var plateText by remember(record.id) { mutableStateOf(record.plate) }
    var country by remember(record.id) { mutableStateOf(record.country) }
    var confirmDelete by remember(record.id) { mutableStateOf(false) }

    LaunchedEffect(record.plate, record.countryCode, editing) {
        if (!editing) {
            plateText = record.plate
            country = record.country
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.70f))
                .safeDrawingPadding()
                .padding(if (isLandscape) 12.dp else 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 800.dp)
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier.fillMaxHeight() else Modifier),
                shape = RoundedCornerShape(24.dp),
                color = Panel,
                border = BorderStroke(1.dp, Line),
                shadowElevation = 24.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isLandscape) Modifier.fillMaxHeight() else Modifier),
                ) {
                    DetailTopBar(
                        record = record,
                        onDismiss = onDismiss,
                        onShare = onShare,
                        onDeleteRequest = { confirmDelete = true },
                    )
                    ThinDivider()
                    if (isLandscape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            PhotoPane(
                                record = record,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(LineSoft),
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1.12f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                            ) {
                                InfoContent(
                                    record = record,
                                    editing = editing,
                                    plateText = plateText,
                                    country = country,
                                    onPlateTextChange = { plateText = sanitizePlateInput(it) },
                                    onCountryChange = { country = it },
                                    onStartEdit = { editing = true },
                                    onCancelEdit = {
                                        editing = false
                                        plateText = record.plate
                                        country = record.country
                                    },
                                    onSaveEdit = {
                                        onUpdate(record.id, plateText, country)
                                        editing = false
                                    },
                                    onShare = onShare,
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            PhotoPane(
                                record = record,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(238.dp),
                            )
                            InfoContent(
                                record = record,
                                editing = editing,
                                plateText = plateText,
                                country = country,
                                onPlateTextChange = { plateText = sanitizePlateInput(it) },
                                onCountryChange = { country = it },
                                onStartEdit = { editing = true },
                                onCancelEdit = {
                                    editing = false
                                    plateText = record.plate
                                    country = record.country
                                },
                                onSaveEdit = {
                                    onUpdate(record.id, plateText, country)
                                    editing = false
                                },
                                onShare = onShare,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this scan?",
            body = "The photo, crops and log entry for ${record.plate} will be permanently removed from this phone.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun DetailTopBar(
    record: ScanRecord,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Close scan details", tint = TextSecondary)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = "Scan details",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
            Text(
                text = "#${record.id.toString().padStart(4, '0')} · ${
                    if (record.source == ScanRecord.SOURCE_GALLERY) "Gallery import" else "Camera capture"
                }",
                style = monoStyle(10.5.sp, TextMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onShare) {
            Icon(Icons.Rounded.IosShare, contentDescription = "Share this scan", tint = TextPrimary)
        }
        IconButton(onClick = onDeleteRequest) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete this scan", tint = Danger)
        }
    }
}

@Composable
private fun PhotoPane(record: ScanRecord, modifier: Modifier = Modifier) {
    val photo = record.photoFile?.takeIf { it.exists() }
    Box(
        modifier = modifier.background(Ink),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            AsyncImage(
                model = photo,
                contentDescription = "Captured photo showing plate ${record.plate}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.HideImage,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Photo unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun InfoContent(
    record: ScanRecord,
    editing: Boolean,
    plateText: String,
    country: PlateCountry,
    onPlateTextChange: (String) -> Unit,
    onCountryChange: (PlateCountry) -> Unit,
    onStartEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdit: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val alnumLength = PlateParser.alnumOf(plateText).length
    val canSaveEdit = alnumLength >= 3 && (plateText != record.plate || country != record.country)

    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CountryBadge(record.badge, height = 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = record.countryName,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            ConfidenceChip(
                confidence = record.confidence,
                patternMatched = record.patternMatched,
                edited = record.edited,
            )
        }

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = InkSoft,
            border = BorderStroke(1.dp, Amber.copy(alpha = 0.34f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(42.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Amber),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SectionLabel("Plate number")
                    Spacer(Modifier.height(6.dp))
                    VehiclePlateBadge(
                        plate = record.plate,
                        vehicleType = record.vehicleType,
                        maxWidth = 220.dp,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (editing) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = InkSoft,
                border = BorderStroke(1.dp, Amber.copy(alpha = 0.42f)),
            ) {
                Column(Modifier.padding(14.dp)) {
                    SectionLabel("Edit plate")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = plateText,
                        onValueChange = onPlateTextChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = plateTextStyle(22.sp, TextPrimary),
                        placeholder = {
                            Text("e.g. ABC 123 DE", style = plateTextStyle(20.sp, TextMuted.copy(alpha = 0.6f)))
                        },
                        isError = plateText.isNotBlank() && alnumLength < 3,
                        supportingText = {
                            if (plateText.isNotBlank() && alnumLength < 3) {
                                Text("A plate needs at least 3 characters")
                            } else {
                                Text("Saved in the selected country's format when recognised")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Amber,
                            unfocusedBorderColor = Line,
                            cursorColor = Amber,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = Panel,
                            unfocusedContainerColor = Panel,
                            focusedLabelColor = Amber,
                            unfocusedLabelColor = TextSecondary,
                            focusedSupportingTextColor = TextMuted,
                            unfocusedSupportingTextColor = TextMuted,
                            errorSupportingTextColor = Danger,
                            errorBorderColor = Danger,
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    )
                    Spacer(Modifier.height(10.dp))
                    SectionLabel("Plate format")
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlateCountry.selectable.forEach { option ->
                            ChoiceChip(
                                label = if (option == PlateCountry.AUTO) "Auto detect" else option.displayName,
                                badge = if (option == PlateCountry.AUTO) "AUTO" else option.code,
                                selected = country == option,
                                onClick = { onCountryChange(option) },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                focusManager.clearFocus()
                                onCancelEdit()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(13.dp),
                            border = BorderStroke(1.dp, Line),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSaveEdit()
                            },
                            enabled = canSaveEdit,
                            modifier = Modifier
                                .weight(1.15f)
                                .height(46.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Amber,
                                contentColor = Ink,
                                disabledContainerColor = Panel,
                                disabledContentColor = TextMuted,
                            ),
                        ) {
                            Text("Save changes", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onStartEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Ink),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Edit plate", fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, Line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Share", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("Capture details")
        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = InkSoft,
            border = BorderStroke(1.dp, LineSoft),
        ) {
            Column(Modifier.padding(vertical = 3.dp)) {
                MetaRow("Captured", fullTimestamp(record.createdAt))
                ThinDivider()
                MetaRow(
                    label = "Source",
                    value = if (record.source == ScanRecord.SOURCE_GALLERY) "Gallery import" else "Camera capture",
                )
                ThinDivider()
                MetaRow(
                    label = "Confidence",
                    value = if (record.confidence > 0) "${record.confidence}% match" else "Not scored (manual)",
                )
                ThinDivider()
                MetaRow(
                    label = "Pattern match",
                    value = if (record.patternMatched) "Matched format" else "Free-form / unconfirmed",
                )
                ThinDivider()
                MetaRow(
                    label = "Review",
                    value = if (record.edited) "Manually verified" else "Saved as read",
                )
                ThinDivider()
                MetaRow("Region", "${record.countryName} (${record.badge})")
                ThinDivider()
                MetaRow("Recognition", "On-device · offline")
            }
        }

        val plateCrop = record.plateCropFile?.takeIf { it.exists() }
        if (plateCrop != null) {
            Spacer(Modifier.height(14.dp))
            SectionLabel("Plate crop used for recognition")
            Spacer(Modifier.height(7.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp),
                shape = RoundedCornerShape(12.dp),
                color = Ink,
                border = BorderStroke(1.dp, LineSoft),
            ) {
                AsyncImage(
                    model = plateCrop,
                    contentDescription = "Cropped plate image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(13.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "This scan lives only in this app's private storage on this phone. Nothing is uploaded.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = TextMuted,
            )
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(0.8f),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.2f),
        )
    }
}
