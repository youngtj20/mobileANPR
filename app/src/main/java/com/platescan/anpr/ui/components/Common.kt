package com.platescan.anpr.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.BadgeBlue
import com.platescan.anpr.ui.theme.Danger
import com.platescan.anpr.ui.theme.Ink
import com.platescan.anpr.ui.theme.Line
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.PanelHigh
import com.platescan.anpr.ui.theme.Success
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary
import com.platescan.anpr.ui.theme.Warning

fun plateTextStyle(size: TextUnit = 26.sp, color: Color = TextPrimary): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size,
    lineHeight = size * 1.16f,
    letterSpacing = 0.7.sp,
    fontFeatureSettings = "tnum",
    color = color,
)

fun monoStyle(size: TextUnit = 13.sp, color: Color = TextSecondary, weight: FontWeight = FontWeight.Medium): TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = weight,
    fontSize = size,
    letterSpacing = 0.2.sp,
    color = color,
)

/** The blue country band shown on result cards, history rows and detail views. */
@Composable
fun CountryBadge(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp = 20.dp,
) {
    val normalised = text.uppercase()
    val unclassified = normalised == "INTL" || normalised == "AUTO" || normalised.isBlank()
    val background = if (unclassified) PanelHigh else BadgeBlue
    val foreground = if (unclassified) TextSecondary else Ink
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(5.dp))
            .background(background)
            .padding(horizontal = (height.value * 0.32f).dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (unclassified) "INTL" else normalised,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (height.value * 0.47f).sp,
                letterSpacing = 0.5.sp,
                lineHeight = (height.value * 0.6f).sp,
            ),
            color = foreground,
            maxLines = 1,
        )
    }
}

@Composable
fun ConfidenceChip(
    confidence: Int,
    patternMatched: Boolean,
    modifier: Modifier = Modifier,
    edited: Boolean = false,
    compact: Boolean = false,
) {
    val (label, tint) = when {
        edited && patternMatched -> "Verified" to Success
        !patternMatched -> "${confidence.coerceIn(0, 100)}% · check" to Warning
        confidence >= 82 -> "$confidence% match" to Success
        confidence >= 62 -> "$confidence% match" to Amber
        else -> "$confidence% · low" to Danger
    }
    val hPad = if (compact) 7.dp else 9.dp
    val vPad = if (compact) 2.dp else 4.dp
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.36f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = hPad, vertical = vPad),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(if (compact) 5.dp else 6.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = tint,
                maxLines = 1,
            )
        }
    }
}

/** Pill-shaped single-choice filter used for selecting a plate format. */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val background = if (selected) Amber else PanelHigh.copy(alpha = 0.72f)
    val foreground = if (selected) Ink else TextSecondary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, if (selected) Amber else Line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (badge != null) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.4.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = if (selected) Ink.copy(alpha = 0.68f) else Amber.copy(alpha = 0.9f),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = foreground,
            maxLines = 1,
        )
    }
}

@Composable
fun BrandLockup(
    modifier: Modifier = Modifier,
    subtitle: String = "ON-DEVICE ANPR",
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Amber),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.DocumentScanner,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Column {
            Text(
                text = "PlateScan",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = TextPrimary,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 1.35.sp),
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        modifier = modifier,
    )
}

@Composable
fun InfoBanner(
    icon: ImageVector,
    title: String,
    body: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                if (body.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(PanelHigh)
                .border(1.dp, Line, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Amber, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Ink),
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: Color = Amber,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Panel,
        border = BorderStroke(1.dp, Line),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp, fontSize = 9.sp),
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}

/** Styled confirmation dialog used for destructive actions across the app. */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    danger: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = if (danger) Danger else Amber,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = dismissLabel,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

/** Keeps manual plate typing consistent with the pending-result editor: uppercase, plate-safe. */
fun sanitizePlateInput(text: String): String =
    text.uppercase().filter { ch ->
        ch in 'A'..'Z' || ch in '0'..'9' || ch == ' ' || ch == '-' || ch == '.'
    }.take(18)

@Composable
fun ThinDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Line.copy(alpha = 0.65f)),
    )
}

@Composable
fun Dot(color: Color, size: Dp = 7.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}
