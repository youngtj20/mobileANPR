package com.platescan.anpr.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.platescan.anpr.VehicleSearchDocumentUi
import com.platescan.anpr.VehicleSearchUi
import java.time.LocalDate

// Light presentation palette — the result sheet is always light, independent of the app theme.
// Slightly translucent so the dimmed camera view shows through a little.
private val SheetBg = Color(0xE6F7F9FC)
private val SheetCard = Color(0xF0FFFFFF)
private val SheetInk = Color(0xFF0F172A)
private val SheetBody = Color(0xFF475569)
private val SheetMuted = Color(0xFF64748B)
private val SheetLine = Color(0xFFE2E8F0)
private val SheetSoft = Color(0xFFF1F5F9)
private val SheetAmber = Color(0xFFB45309)
private val SheetAmberSoft = Color(0xFFFEF3C7)
private val SheetGreen = Color(0xFF047857)
private val SheetGreenSoft = Color(0xFFD1FAE5)
private val SheetRed = Color(0xFFB91C1C)
private val SheetRedSoft = Color(0xFFFEE2E2)
private val BrandAmber = Color(0xFFFFC83D)
private val BrandInk = Color(0xFF1A1200)

@Composable
fun SearchResultDialog(
    result: VehicleSearchUi,
    onDismiss: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val poc = result.documents.firstOrNull { isPoc(it.documentType) }
    val roadworthiness = result.documents.firstOrNull { isRoadworthiness(it.documentType) }
    val vehicleLicense = result.documents.firstOrNull { isVehicleLicense(it.documentType) }
    val otherDocuments = result.documents.filter { doc ->
        !isPoc(doc.documentType) &&
            !isRoadworthiness(doc.documentType) &&
            !isVehicleLicense(doc.documentType)
    }
    val location = result.location?.takeIf { it.isNotBlank() }
        ?: result.documents.firstOrNull { !it.dataSource.isNullOrBlank() }?.dataSource
        ?: "NA"
    val isErrorState = result.status == "error" || result.status == "suspended"

    val bannerColor = when {
        result.success -> SheetGreen
        result.status == "not_found" -> SheetAmber
        else -> SheetRed
    }
    val bannerSoft = when {
        result.success -> SheetGreenSoft
        result.status == "not_found" -> SheetAmberSoft
        else -> SheetRedSoft
    }
    val bannerIcon = when {
        result.success -> Icons.Rounded.Verified
        result.status == "not_found" -> Icons.Rounded.SearchOff
        else -> Icons.Rounded.ErrorOutline
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .heightIn(max = maxHeight),
                shape = RoundedCornerShape(28.dp),
                color = SheetBg,
                border = BorderStroke(1.dp, SheetLine),
                shadowElevation = 24.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SheetAmberSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = null,
                                tint = SheetAmber,
                                modifier = Modifier.size(23.dp),
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "VEHICLE SEARCH",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = SheetAmber,
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = "Plate details",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = SheetInk,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = SheetMuted,
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    VehiclePlateBadge(
                        plate = result.plate.ifBlank { "Unknown plate" },
                        vehicleType = result.vehicleType,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        maxWidth = 150.dp,
                        notFound = result.status == "not_found",
                    )

                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(SheetLine),
                    )
                    Spacer(Modifier.height(12.dp))

                    if (!result.success) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = bannerSoft,
                            border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.22f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(bannerColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = bannerIcon,
                                        contentDescription = null,
                                        tint = bannerColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = statusTitle(result),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = SheetInk,
                                    )
                                    if (result.message.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = result.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SheetBody,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }

                    if (!isErrorState) {
                        SheetSectionTitle("Vehicle details")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoTile("Vehicle Make", result.vehicleMake, Modifier.weight(1f))
                            InfoTile("Vehicle Model", result.vehicleModel, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoTile("Chassis Number", result.chassisNumber, Modifier.weight(1f), mono = true)
                            InfoTile("Location", location, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoTile("Vehicle Type", result.vehicleType, Modifier.weight(1f))
                            InfoTile("Vehicle Colour", result.vehicleColour, Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(18.dp))
                        SheetSectionTitle("Document status")
                        Spacer(Modifier.height(8.dp))
                        val documentItems = listOf(
                            evaluateDocument("POC", poc, today, Icons.Rounded.Verified),
                            evaluateDocument("Roadworthiness", roadworthiness, today, Icons.Rounded.DirectionsCar),
                            evaluateDocument("Vehicle License", vehicleLicense, today, Icons.Rounded.DocumentScanner),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            documentItems.forEach { DocumentCard(it, Modifier.fillMaxWidth()) }
                        }

                        if (otherDocuments.isNotEmpty()) {
                            Spacer(Modifier.height(18.dp))
                            SheetSectionTitle("Other documents")
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                otherDocuments.forEach { document ->
                                    DocumentCard(
                                        evaluateDocument(
                                            document.documentType,
                                            document,
                                            today,
                                            Icons.Rounded.DocumentScanner,
                                        ),
                                        Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandAmber,
                            contentColor = BrandInk,
                        ),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Done", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.Bold,
        ),
        color = SheetMuted,
    )
}

@Composable
private fun InfoTile(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
) {
    val cleaned = value?.takeIf { it.isNotBlank() }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SheetCard,
        border = BorderStroke(1.dp, SheetLine),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 1.0.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = SheetMuted,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            if (mono) {
                Text(
                    text = cleaned ?: "NA",
                    style = monoStyle(
                        13.sp,
                        if (cleaned == null) SheetMuted else SheetInk,
                        FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = cleaned ?: "NA",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (cleaned == null) SheetMuted else SheetInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DocumentCard(item: DocumentDisplay, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(13.dp),
        color = SheetCard,
        border = BorderStroke(1.dp, SheetLine),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(item.softColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.color,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SheetInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Expiry",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = SheetMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = item.expiry ?: "NA",
                    style = monoStyle(
                        14.sp,
                        if (item.expiry == null) SheetMuted else item.color,
                        FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = item.status,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = item.color,
                    maxLines = 1,
                )
            }
        }
    }
}

private data class DocumentDisplay(
    val label: String,
    val expiry: String?,
    val status: String,
    val color: Color,
    val softColor: Color,
    val icon: ImageVector,
)

private fun evaluateDocument(
    label: String,
    document: VehicleSearchDocumentUi?,
    today: LocalDate,
    icon: ImageVector,
): DocumentDisplay {
    val expiry = document?.expiryDate?.trim()?.take(10)?.takeIf { it.isNotEmpty() }
    val hasValidDate = expiry != null && Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(expiry)
    if (document == null || !hasValidDate) {
        return DocumentDisplay(label, null, "NA", SheetMuted, SheetSoft, icon)
    }
    val expired = expiry!! < today.toString()
    return if (expired) {
        DocumentDisplay(label, expiry, "Expired", SheetRed, SheetRedSoft, icon)
    } else {
        DocumentDisplay(label, expiry, "Valid", SheetGreen, SheetGreenSoft, icon)
    }
}

private fun statusTitle(result: VehicleSearchUi): String = when {
    result.success && result.documents.isNotEmpty() -> "Plate found"
    result.success -> "Plate found · no documents"
    result.status == "not_found" -> "Plate not found"
    result.status == "suspended" -> "Device suspended"
    else -> "Search failed"
}

private fun normalizeDocName(value: String): String =
    value.lowercase().replace(Regex("[^a-z0-9]"), "")

private fun isPoc(name: String): Boolean {
    val normalized = normalizeDocName(name)
    return normalized.contains("poc") || normalized.contains("proofofownership")
}

private fun isRoadworthiness(name: String): Boolean {
    val normalized = normalizeDocName(name)
    return normalized.contains("roadworth") ||
        normalized.contains("roadworthy") ||
        normalized.contains("rwc") ||
        (normalized.contains("road") && normalized.contains("worth"))
}

private fun isVehicleLicense(name: String): Boolean {
    val normalized = normalizeDocName(name)
    if (normalized == "vl") return true
    return normalized.contains("vehicl") &&
        (normalized.contains("licen") || normalized.contains("licence"))
}
