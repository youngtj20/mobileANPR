package com.platescan.anpr.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.platescan.anpr.data.PendingScan
import com.platescan.anpr.domain.PlateCountry
import com.platescan.anpr.domain.PlateParser
import com.platescan.anpr.ui.theme.Amber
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
import com.platescan.anpr.ui.theme.Warning
import java.io.File

/**
 * Adaptive confirmation panel shown after a photo is analysed (or when manual entry is needed).
 * Landscape uses a scrollable dialog card; portrait uses a modal bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultPanel(
    pending: PendingScan,
    saving: Boolean,
    isLandscape: Boolean,
    onPlateChange: (String) -> Unit,
    onCountryChange: (PlateCountry) -> Unit,
    onAlternative: (String) -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
) {
    val content: @Composable (Modifier) -> Unit = { modifier ->
        ResultContent(
            pending = pending,
            saving = saving,
            isLandscape = isLandscape,
            onPlateChange = onPlateChange,
            onCountryChange = onCountryChange,
            onAlternative = onAlternative,
            onDiscard = onDiscard,
            onSave = onSave,
            modifier = modifier,
        )
    }

    if (isLandscape) {
        Dialog(
            onDismissRequest = { if (!saving) onDiscard() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnClickOutside = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.66f))
                    .safeDrawingPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(24.dp),
                    color = Panel,
                    border = BorderStroke(1.dp, Line),
                    shadowElevation = 20.dp,
                ) {
                    content(Modifier.fillMaxSize())
                }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = { if (!saving) onDiscard() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Panel,
            contentColor = TextPrimary,
            scrimColor = Color.Black.copy(alpha = 0.62f),
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp)) { SheetHandle() } },
        ) {
            content(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 740.dp)
                    .imePadding(),
            )
        }
    }
}

@Composable
private fun SheetHandle() {
    Box(
        Modifier
            .size(width = 38.dp, height = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(Line),
    )
}

@Composable
private fun ResultContent(
    pending: PendingScan,
    saving: Boolean,
    isLandscape: Boolean,
    onPlateChange: (String) -> Unit,
    onCountryChange: (PlateCountry) -> Unit,
    onAlternative: (String) -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val alnumLength = PlateParser.alnumOf(pending.plate).length
    val canSave = alnumLength >= 3 && !saving
    val hasDetection = pending.hasDetection

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = if (isLandscape) 16.dp else 2.dp, bottom = 22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("Recognition result")
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (hasDetection) "Plate captured" else "No plate recognised",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
            }
            IconButton(onClick = onDiscard, enabled = !saving) {
                Icon(Icons.Rounded.Close, contentDescription = "Close result", tint = TextSecondary)
            }
        }

        Spacer(Modifier.height(10.dp))
        PhotoPreview(pending, maxHeight = if (isLandscape) 148.dp else 218.dp)
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            CountryBadge(pending.badge, height = 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasDetection || !pending.countryCode.equals("AUTO", true)) pending.countryName else "Unclassified",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (hasDetection) {
                ConfidenceChip(
                    confidence = pending.confidence,
                    patternMatched = pending.patternMatched,
                    edited = pending.edited,
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Warning.copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, Warning.copy(alpha = 0.36f)),
                ) {
                    Text(
                        text = "Manual entry",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                        color = Warning,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!hasDetection) {
            InfoBanner(
                icon = Icons.Rounded.SearchOff,
                title = "Plate not found in this photo",
                body = pending.error
                    ?: "Move closer, keep the plate flat and evenly lit, or type the number manually below.",
                tint = Warning,
            )
            if (pending.rawText.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Text reader saw: ${pending.rawText}",
                    style = monoStyle(11.sp, TextMuted),
                    maxLines = 3,
                )
            }
            Spacer(Modifier.height(12.dp))
        } else if (!pending.patternMatched || pending.confidence < 62) {
            InfoBanner(
                icon = if (!pending.patternMatched) Icons.Rounded.ErrorOutline else Icons.Rounded.WarningAmber,
                title = if (!pending.patternMatched) "Check this read" else "Low-confidence read",
                body = if (!pending.patternMatched) {
                    "These characters do not fully match the selected plate format. Check them or choose another country."
                } else {
                    "The image was difficult to read. Compare the characters with the photo before saving."
                },
                tint = Warning,
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = pending.plate,
            onValueChange = onPlateChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !saving,
            textStyle = plateTextStyle(if (pending.plate.length > 11) 21.sp else 27.sp),
            label = { Text(if (hasDetection) "Plate number" else "Enter plate number manually") },
            placeholder = { Text("e.g. ABC 123 DE", style = plateTextStyle(24.sp, TextMuted.copy(alpha = 0.6f))) },
            leadingIcon = {
                CountryBadge(pending.badge, modifier = Modifier.padding(start = 10.dp), height = 22.dp)
            },
            trailingIcon = {
                if (pending.plate.isNotEmpty() && !saving) {
                    IconButton(onClick = { onPlateChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear plate", tint = TextSecondary)
                    }
                }
            },
            isError = pending.plate.isNotBlank() && alnumLength < 3,
            supportingText = {
                when {
                    pending.plate.isNotBlank() && alnumLength < 3 -> Text("A plate needs at least 3 characters")
                    hasDetection && pending.patternMatched && pending.confidence >= 62 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = Success, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Matches the ${pending.countryName} plate format")
                    }
                    pending.plate.isNotBlank() && pending.patternMatched -> Text("Relaxed pattern match — verify the characters")
                    pending.plate.isNotBlank() -> Text("No country pattern matched — kept as a free-form plate")
                    else -> Text("Type what you see on the plate, then save to the log")
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Amber,
                unfocusedBorderColor = Line,
                disabledBorderColor = Line,
                focusedLabelColor = Amber,
                unfocusedLabelColor = TextSecondary,
                cursorColor = Amber,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                disabledTextColor = TextPrimary,
                focusedContainerColor = InkSoft,
                unfocusedContainerColor = InkSoft,
                disabledContainerColor = InkSoft,
                focusedSupportingTextColor = TextSecondary,
                unfocusedSupportingTextColor = TextSecondary,
                errorSupportingTextColor = Danger,
                errorBorderColor = Danger,
                errorLabelColor = Danger,
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        )

        val alternatives = pending.alternatives.filter { it != pending.plate && it.isNotBlank() }
        if (alternatives.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            SectionLabel("Other reads")
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                alternatives.forEach { alt ->
                    ChoiceChip(label = alt, selected = false, onClick = { onAlternative(alt) })
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionLabel("Plate format / country")
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlateCountry.selectable.forEach { country ->
                ChoiceChip(
                    label = if (country == PlateCountry.AUTO) "Auto detect" else country.displayName,
                    badge = if (country == PlateCountry.AUTO) "AUTO" else country.code,
                    selected = pending.country == country,
                    onClick = { onCountryChange(country) },
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onDiscard,
                enabled = !saving,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
            ) {
                Text(if (hasDetection) "Discard" else "Retake", fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSave()
                },
                enabled = canSave,
                modifier = Modifier
                    .weight(1.4f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Amber,
                    contentColor = Ink,
                    disabledContainerColor = PanelHigh,
                    disabledContentColor = TextMuted,
                ),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(17.dp),
                        color = Ink,
                        strokeWidth = 2.dp,
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (saving) "Searching…" else "Search",
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Plate lookups are logged to your PlateScan server",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = TextMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun PhotoPreview(pending: PendingScan, maxHeight: Dp) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val ratio = (pending.photoWidth.toFloat() / pending.photoHeight.coerceAtLeast(1).toFloat())
            .coerceIn(0.5f, 2.6f)
        val previewWidth = minOf(maxWidth, maxHeight * ratio)
        val previewHeight = previewWidth / ratio

        Box(
            modifier = Modifier
                .size(width = previewWidth, height = previewHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(Ink)
                .border(1.dp, Line, RoundedCornerShape(16.dp)),
        ) {
            AsyncImage(
                model = File(pending.photoPath),
                contentDescription = "Captured photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            val box = pending.plateBox
            if (box != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val left = box.left * size.width
                    val top = box.top * size.height
                    val right = box.right * size.width
                    val bottom = box.bottom * size.height
                    val rect = ComposeRect(left, top, right, bottom)
                    val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    drawRoundRect(
                        color = Amber.copy(alpha = 0.24f),
                        topLeft = rect.topLeft,
                        size = Size(rect.width, rect.height),
                        cornerRadius = corner,
                        style = Stroke(width = 7.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Amber,
                        topLeft = rect.topLeft,
                        size = Size(rect.width, rect.height),
                        cornerRadius = corner,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }
        }
    }
}
