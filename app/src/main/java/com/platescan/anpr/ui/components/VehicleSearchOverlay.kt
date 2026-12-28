package com.platescan.anpr.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.platescan.anpr.ui.theme.Amber
import com.platescan.anpr.ui.theme.Panel
import com.platescan.anpr.ui.theme.TextPrimary
import com.platescan.anpr.ui.theme.TextSecondary
import kotlin.math.abs

/**
 * Vehicle-search loader shown while a plate lookup is in flight. Runs in its own full-screen
 * dialog window so it always renders above the result bottom sheet / dialogs.
 */
@Composable
fun VehicleSearchOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "vehicleSearch")
    val drive by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "carDrive",
    )
    val scan by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scanSweep",
    )
    val road by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "roadPhase",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "docPhase",
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.66f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Panel,
                border = BorderStroke(1.dp, Amber.copy(alpha = 0.34f)),
                shadowElevation = 24.dp,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 330.dp)
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(118.dp)
                            .clip(RoundedCornerShape(30.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Amber.copy(alpha = 0.18f),
                                        Amber.copy(alpha = 0.04f),
                                    ),
                                ),
                            )
                            .border(1.dp, Amber.copy(alpha = 0.36f), RoundedCornerShape(30.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            // Animated road dashes
                            val roadY = size.height * 0.76f
                            val dash = 10.dp.toPx()
                            val gap = 8.dp.toPx()
                            val left = size.width * 0.14f
                            val right = size.width * 0.86f
                            var x = left - road * (dash + gap)
                            while (x < right) {
                                val start = x.coerceAtLeast(left)
                                val end = (x + dash).coerceAtMost(right)
                                if (end > start) {
                                    drawLine(
                                        color = Amber.copy(alpha = 0.55f),
                                        start = Offset(start, roadY),
                                        end = Offset(end, roadY),
                                        strokeWidth = 3.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                                x += dash + gap
                            }
                            // Scanning beam sweeping the vehicle
                            val scanY = size.height * (0.14f + 0.52f * scan)
                            drawLine(
                                color = Amber.copy(alpha = 0.6f),
                                start = Offset(size.width * 0.16f, scanY),
                                end = Offset(size.width * 0.84f, scanY),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        Box(modifier = Modifier.offset(x = (drive * 9).dp, y = (-8).dp)) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = null,
                                tint = Amber,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Searching vehicle records…",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Matching the plate and checking its documents",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(14.dp))
                    val steps = listOf(
                        Triple("POC", Icons.Rounded.Verified, 0f),
                        Triple("Roadworthiness", Icons.Rounded.DirectionsCar, 1f),
                        Triple("Vehicle License", Icons.Rounded.DocumentScanner, 2f),
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        steps.forEach { (label, icon, index) ->
                            val local = phase * 3f - index
                            val activity = (1f - (abs(local - 0.5f) * 2f).coerceIn(0f, 1f)) * 0.85f + 0.15f
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Amber.copy(alpha = 0.13f * activity))
                                    .border(
                                        1.dp,
                                        Amber.copy(alpha = 0.34f * activity),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Amber.copy(alpha = 0.16f * activity)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = Amber.copy(alpha = 0.55f + 0.45f * activity),
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = TextPrimary.copy(alpha = 0.55f + 0.45f * activity),
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Amber.copy(alpha = activity)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
