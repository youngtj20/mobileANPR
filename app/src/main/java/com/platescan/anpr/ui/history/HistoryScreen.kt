@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.platescan.anpr.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.platescan.anpr.data.ScanRecord
import com.platescan.anpr.domain.PlateParser
import com.platescan.anpr.ui.components.ChoiceChip
import com.platescan.anpr.ui.components.ConfidenceChip
import com.platescan.anpr.ui.components.ConfirmDialog
import com.platescan.anpr.ui.components.CountryBadge
import com.platescan.anpr.ui.components.EmptyState
import com.platescan.anpr.ui.components.SectionLabel
import com.platescan.anpr.ui.components.StatTile
import com.platescan.anpr.ui.components.monoStyle
import com.platescan.anpr.ui.components.VehiclePlateBadge
import com.platescan.anpr.ui.components.plateTextStyle
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Cyan
import com.platescan.anpr.ui.theme.Ink
import com.platescan.anpr.ui.theme.Line
import com.platescan.anpr.ui.theme.LineSoft
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.Success
import com.platescan.anpr.ui.theme.TextMuted
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class HistoryFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    WEEK("7 days"),
    VERIFIED("Verified"),
}

private data class ScanDayGroup(
    val date: LocalDate,
    val label: String,
    val records: List<ScanRecord>,
)

/**
 * On-device scan log: summary stats, search, date filters and date-grouped cards.
 * Every row opens the detail overlay; export produces a CSV through the system share sheet.
 */
@Composable
fun HistoryScreen(
    scans: List<ScanRecord>,
    isLandscape: Boolean,
    onOpenScan: (Long) -> Unit,
    onOpenCamera: () -> Unit,
    onExportCsv: () -> Unit,
    onClearAll: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(HistoryFilter.ALL.name) }
    val filter = remember(filterName) {
        runCatching { HistoryFilter.valueOf(filterName) }.getOrDefault(HistoryFilter.ALL)
    }
    var showClearConfirm by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val zone = remember { ZoneId.systemDefault() }
    val todayStart = remember(today, zone) {
        today.atStartOfDay(zone).toInstant().toEpochMilli()
    }
    val weekStart = remember(today, zone) {
        today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    val total = scans.size
    val todayCount = remember(scans, todayStart) { scans.count { it.createdAt >= todayStart } }
    val weekCount = remember(scans, weekStart) { scans.count { it.createdAt >= weekStart } }
    val verifiedCount = remember(scans) { scans.count { it.edited && it.patternMatched } }
    val uniqueCount = remember(scans) {
        scans.map { PlateParser.alnumOf(it.plate) }.filter { it.isNotEmpty() }.distinct().size
    }
    val avgConfidence = remember(scans) {
        val scored = scans.filter { it.confidence > 0 }
        if (scored.isEmpty()) 0 else (scored.sumOf { it.confidence }.toFloat() / scored.size).roundToInt()
    }

    val trimmedQuery = query.trim().uppercase()
    val filtered = remember(scans, trimmedQuery, filter, todayStart, weekStart) {
        val alnumQuery = trimmedQuery.filter { it.isLetterOrDigit() }
        scans.filter { record ->
            val matchesQuery = trimmedQuery.isEmpty() ||
                record.plate.uppercase().contains(trimmedQuery) ||
                (alnumQuery.isNotEmpty() && PlateParser.alnumOf(record.plate).contains(alnumQuery)) ||
                record.countryName.uppercase().contains(trimmedQuery) ||
                record.countryCode.uppercase().contains(trimmedQuery) ||
                record.badge.uppercase().contains(trimmedQuery)
            val matchesFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.TODAY -> record.createdAt >= todayStart
                HistoryFilter.WEEK -> record.createdAt >= weekStart
                HistoryFilter.VERIFIED -> record.edited && record.patternMatched
            }
            matchesQuery && matchesFilter
        }
    }

    val groups = remember(filtered, today) {
        val byDate = LinkedHashMap<LocalDate, MutableList<ScanRecord>>()
        filtered.forEach { record ->
            byDate.getOrPut(dateOf(record.createdAt)) { mutableListOf() }.add(record)
        }
        byDate.entries
            .sortedByDescending { it.key }
            .map { (date, records) -> ScanDayGroup(date, dateHeaderLabel(date, today), records) }
    }

    val horizontalPadding = if (isLandscape) 22.dp else 16.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (isLandscape) Modifier.navigationBarsPadding() else Modifier),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 10.dp,
                bottom = 28.dp,
            ),
        ) {
            item(key = "history_header") {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SectionLabel("ON-DEVICE LOG")
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Scan log",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                            )
                        }
                        IconButton(onClick = onExportCsv, enabled = scans.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.IosShare,
                                contentDescription = "Export scan log as CSV",
                                tint = if (scans.isNotEmpty()) Amber else TextMuted,
                            )
                        }
                        IconButton(
                            onClick = { showClearConfirm = true },
                            enabled = scans.isNotEmpty(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear the scan log",
                                tint = if (scans.isNotEmpty()) TextSecondary else TextMuted,
                            )
                        }
                    }
                    Text(
                        text = if (scans.isEmpty()) {
                            "Saved reads will appear here — stored only on this phone."
                        } else {
                            "$total saved ${if (total == 1) "read" else "reads"} · stored only on this phone"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatTile(
                            value = total.toString(),
                            label = "TOTAL",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            value = todayCount.toString(),
                            label = "TODAY",
                            modifier = Modifier.weight(1f),
                            accent = Cyan,
                        )
                        StatTile(
                            value = uniqueCount.toString(),
                            label = "PLATES",
                            modifier = Modifier.weight(1f),
                            accent = Success,
                        )
                        StatTile(
                            value = if (avgConfidence > 0) "$avgConfidence%" else "—",
                            label = "AVG %",
                            modifier = Modifier.weight(1f),
                            accent = TextPrimary,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(32) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Search plate, country or code",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Amber,
                            unfocusedBorderColor = Line,
                            cursorColor = Amber,
                            focusedContainerColor = Panel,
                            unfocusedContainerColor = Panel,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                        ),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChoiceChip(
                            label = HistoryFilter.ALL.label,
                            badge = total.toString(),
                            selected = filter == HistoryFilter.ALL,
                            onClick = { filterName = HistoryFilter.ALL.name },
                        )
                        ChoiceChip(
                            label = HistoryFilter.TODAY.label,
                            badge = todayCount.toString(),
                            selected = filter == HistoryFilter.TODAY,
                            onClick = { filterName = HistoryFilter.TODAY.name },
                        )
                        ChoiceChip(
                            label = HistoryFilter.WEEK.label,
                            badge = weekCount.toString(),
                            selected = filter == HistoryFilter.WEEK,
                            onClick = { filterName = HistoryFilter.WEEK.name },
                        )
                        ChoiceChip(
                            label = HistoryFilter.VERIFIED.label,
                            badge = verifiedCount.toString(),
                            selected = filter == HistoryFilter.VERIFIED,
                            onClick = { filterName = HistoryFilter.VERIFIED.name },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (filtered.isEmpty()) {
                item(key = "history_empty") {
                    if (scans.isEmpty()) {
                        EmptyState(
                            icon = Icons.Rounded.History,
                            title = "No scans yet",
                            body = "Take a photo of a licence plate or import one from your gallery. Every saved read appears here and never leaves your phone.",
                            actionLabel = "Open camera",
                            onAction = onOpenCamera,
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Rounded.SearchOff,
                            title = "No matching scans",
                            body = "Nothing in the log matches \"$trimmedQuery\" with the ${filter.label.lowercase()} filter. Try a shorter plate fragment or clear the filters.",
                            actionLabel = "Clear search & filters",
                            onAction = {
                                query = ""
                                filterName = HistoryFilter.ALL.name
                            },
                        )
                    }
                }
            } else {
                groups.forEach { group ->
                    item(key = "day_${group.date}") {
                        DayHeader(label = group.label, count = group.records.size)
                    }
                    items(items = group.records, key = { it.id }) { record ->
                        ScanCard(
                            record = record,
                            modifier = Modifier.padding(bottom = 8.dp),
                            onClick = { onOpenScan(record.id) },
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "Clear the scan log?",
            body = "This permanently deletes all $total saved ${if (total == 1) "scan" else "scans"}, including their photos and crops, from this phone. This cannot be undone.",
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
private fun DayHeader(label: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
            color = TextSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(LineSoft),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count.toString().padStart(2, '0'),
            style = monoStyle(10.5.sp, TextMuted, FontWeight.Bold),
        )
    }
}

@Composable
private fun ScanCard(
    record: ScanRecord,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumb = record.vehicleCropFile?.takeIf { it.exists() }
        ?: record.plateCropFile?.takeIf { it.exists() }
        ?: record.photoFile?.takeIf { it.exists() }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Panel,
        border = BorderStroke(1.dp, Line),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 68.dp, height = 54.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Ink),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = "Photo for plate ${record.plate}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VehiclePlateBadge(
                        plate = record.plate,
                        vehicleType = record.vehicleType,
                        modifier = Modifier.weight(1f, fill = false),
                        maxWidth = 112.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    CountryBadge(record.badge, height = 18.dp)
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (record.source == ScanRecord.SOURCE_GALLERY) {
                            Icons.Rounded.PhotoLibrary
                        } else {
                            Icons.Rounded.PhotoCamera
                        },
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = minuteOf(record.createdAt),
                        style = monoStyle(11.sp, TextSecondary),
                    )
                    Spacer(Modifier.width(8.dp))
                    ConfidenceChip(
                        confidence = record.confidence,
                        patternMatched = record.patternMatched,
                        edited = record.edited,
                        compact = true,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
