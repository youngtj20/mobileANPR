package com.platescan.anpr.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platescan.anpr.R

private val NotFoundPlateText = Color(0xFFA8A5A5)
private val NotFoundStamp = Color(0xFFFF7074)

/**
 * Renders a plate number on the Nigerian plate background (`plate_bg`), auto-fitting the text to
 * the plate face. Text colour follows the vehicle type: private = #2443FD, commercial = #FE0201.
 * When [notFound] is true the plate number is shown in #A8A5A5 with a diagonal "NOT FOUND"
 * stamp in #FF7074.
 */
@Composable
fun VehiclePlateBadge(
    plate: String,
    vehicleType: String?,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 236.dp,
    notFound: Boolean = false,
) {
    val color = if (notFound) NotFoundPlateText else vehiclePlateTextColor(vehicleType)
    val measurer = rememberTextMeasurer()
    Box(
        modifier = modifier
            .widthIn(max = maxWidth)
            .aspectRatio(151f / 76f)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, Color(0xFFD5DEE8), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.plate_bg),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxWidthPx = constraints.maxWidth
            val maxHeightPx = constraints.maxHeight
            val fittedSize = remember(plate, color, maxWidthPx, maxHeightPx) {
                var low = 8f
                var high = 64f
                repeat(12) {
                    val mid = (low + high) / 2f
                    val measured = measurer.measure(
                        text = plate,
                        style = plateTextStyle(mid.sp, color),
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (measured.size.width <= maxWidthPx && measured.size.height <= maxHeightPx) {
                        low = mid
                    } else {
                        high = mid
                    }
                }
                low
            }
            Text(
                text = plate,
                style = plateTextStyle(fittedSize.sp, color),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (notFound) {
                val stampSize = (this.maxWidth.value * 0.115f).coerceIn(8.5f, 15f)
                Text(
                    text = "NOT FOUND",
                    style = plateTextStyle(stampSize.sp, NotFoundStamp).copy(
                        letterSpacing = 0.9.sp,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .rotate(-18f),
                )
            }
        }
    }
}

fun vehiclePlateTextColor(vehicleType: String?): Color {
    val normalized = (vehicleType ?: "").lowercase()
    return when {
        normalized.contains("private") -> Color(0xFF2443FD)
        normalized.contains("commercial") -> Color(0xFFFE0201)
        else -> Color(0xFF0F172A)
    }
}
