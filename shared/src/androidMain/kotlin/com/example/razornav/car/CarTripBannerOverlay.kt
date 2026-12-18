package com.example.razornav.car

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.razornav.AppModel
import com.example.razornav.Fmt
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Composable
fun CarTripBannerOverlay(
    model: AppModel,
    maxWidthDp: Float = model.mapWidthDp,
    onStopButtonBoundsChanged: (Rect?) -> Unit = {}
) {
    val nav = model.nav ?: return
    if (nav.arrived) return
    val progress = nav.progress ?: return

    val visible = model.carVisibleArea
    val visLeft = visible?.getOrNull(0) ?: 0f
    val visRight = visible?.getOrNull(2) ?: maxWidthDp
    val effectiveWidthDp = (visRight - visLeft).coerceAtLeast(0f)
    val rightInsetDp = (maxWidthDp - visRight).coerceAtLeast(0f)
    val isSplitScreen = rightInsetDp > 120f || (effectiveWidthDp > 0f && effectiveWidthDp < 460f)

    val startPad = (visLeft + if (isSplitScreen) 8f else 12f).coerceAtLeast(8f).dp
    val bottomPad = if (isSplitScreen) 10.dp else 14.dp

    val totalMinutes = (progress.remainingSeconds / 60.0).roundToInt().coerceAtLeast(0)
    val durationText = if (totalMinutes >= 60) {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        if (mins == 0) "${hours}h" else "${hours}h ${mins}m"
    } else {
        "$totalMinutes min"
    }

    val etaText = runCatching {
        LocalTime.now()
            .plusSeconds(progress.remainingSeconds.toLong().coerceAtLeast(0L))
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    }.getOrDefault("")

    val remainingDistText = Fmt.distance(progress.remainingMeters)
    val subLine = listOfNotNull(
        etaText.takeIf { it.isNotBlank() && !isSplitScreen },
        remainingDistText.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    val cornerRadius = if (isSplitScreen) 14.dp else 20.dp
    val durationSp = if (isSplitScreen) 15.sp else 20.sp
    val metaSp = if (isSplitScreen) 11.sp else 15.sp
    val stopSize = if (isSplitScreen) 30.dp else 40.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = startPad, bottom = bottomPad),
        contentAlignment = Alignment.BottomStart
    ) {
        Row(
            modifier = Modifier
                .shadow(8.dp, RoundedCornerShape(cornerRadius))
                .clip(RoundedCornerShape(cornerRadius))
                .background(Color(0xFF0E131D).copy(alpha = 0.96f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(cornerRadius))
                .padding(
                    start = if (isSplitScreen) 8.dp else 12.dp,
                    end = if (isSplitScreen) 12.dp else 18.dp,
                    top = if (isSplitScreen) 7.dp else 11.dp,
                    bottom = if (isSplitScreen) 7.dp else 11.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isSplitScreen) 10.dp else 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(stopSize)
                    .onGloballyPositioned { coords ->
                        onStopButtonBoundsChanged(coords.boundsInRoot())
                    }
                    .clip(CircleShape)
                    .background(Color(0xFF1F2937))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable { model.endNavigation() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "✕",
                    color = Color.White,
                    fontSize = if (isSplitScreen) 13.sp else 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(if (isSplitScreen) 1.dp else 2.dp)) {
                Text(
                    text = durationText,
                    color = Color(0xFF60A5FA),
                    fontSize = durationSp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                if (subLine.isNotBlank()) {
                    Text(
                        text = subLine,
                        color = Color(0xFFE2E8F0),
                        fontSize = metaSp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}