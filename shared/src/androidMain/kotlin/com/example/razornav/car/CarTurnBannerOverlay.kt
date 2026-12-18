package com.example.razornav.car

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.UTurnRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.razornav.AppModel
import com.example.razornav.Fmt
import com.example.razornav.core.Geo
import com.example.razornav.core.ManeuverType

private fun maneuverVector(type: ManeuverType, leftTraffic: Boolean): ImageVector = when (type) {
    ManeuverType.DEPART -> Icons.Rounded.Navigation
    ManeuverType.ARRIVE -> Icons.Rounded.Flag
    ManeuverType.STRAIGHT -> Icons.Rounded.ArrowUpward
    ManeuverType.TURN_LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.TURN_RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    ManeuverType.UTURN -> if (leftTraffic) Icons.Rounded.UTurnRight else Icons.Rounded.UTurnLeft
    ManeuverType.MERGE -> Icons.AutoMirrored.Rounded.MergeType
    ManeuverType.RAMP_LEFT, ManeuverType.FORK_LEFT, ManeuverType.KEEP_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.RAMP_RIGHT, ManeuverType.FORK_RIGHT, ManeuverType.KEEP_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.ROUNDABOUT -> Icons.Rounded.Refresh
    ManeuverType.UNKNOWN -> Icons.AutoMirrored.Rounded.TrendingFlat
}

@Composable
fun CarTurnBannerOverlay(
    model: AppModel,
    maxWidthDp: Float = model.mapWidthDp
) {
    val nav = model.nav ?: return
    val visible = model.carVisibleArea
    val visLeft = visible?.getOrNull(0) ?: 0f
    val visRight = visible?.getOrNull(2) ?: maxWidthDp
    val effectiveWidthDp = (visRight - visLeft).coerceAtLeast(0f)
    val rightInsetDp = (maxWidthDp - visRight).coerceAtLeast(0f)
    val isSplitScreen = rightInsetDp > 120f || (effectiveWidthDp > 0f && effectiveWidthDp < 460f)

    val startPad = (visLeft + if (isSplitScreen) 6f else 10f).coerceAtLeast(6f).dp
    val topPad = if (isSplitScreen) 2.dp else 0.dp
    val maxBannerWidth = if (isSplitScreen) 220.dp else 400.dp
    val minBannerWidth = if (isSplitScreen) 175.dp else 310.dp
    val cornerRadius = if (isSplitScreen) 14.dp else 20.dp
    val arrowSize = if (isSplitScreen) 30.dp else 54.dp
    val nextArrowSize = if (isSplitScreen) 20.dp else 26.dp
    val distanceFontSp = if (isSplitScreen) 19.sp else 34.sp
    val streetFontSp = if (isSplitScreen) 13.sp else 21.sp
    val andThenFontSp = if (isSplitScreen) 12.sp else 16.sp
    val hPad = if (isSplitScreen) 10.dp else 18.dp
    val vPad = if (isSplitScreen) 7.dp else 13.dp

    if (nav.arrived) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = startPad, top = topPad),
            contentAlignment = Alignment.TopStart
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = minBannerWidth, max = maxBannerWidth)
                    .shadow(10.dp, RoundedCornerShape(cornerRadius))
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(Color(0xFF0E131D).copy(alpha = 0.96f))
                    .border(1.5.dp, Color(0xFF3B82F6).copy(alpha = 0.75f), RoundedCornerShape(cornerRadius))
                    .padding(horizontal = hPad, vertical = vPad)
            ) {
                Text(
                    text = "Arrived",
                    color = Color(0xFF3B82F6),
                    fontSize = if (isSplitScreen) 11.sp else 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = nav.destination.name,
                    color = Color.White,
                    fontSize = streetFontSp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    val progress = nav.progress
    val nextIndex = progress?.nextIndex ?: return
    val next = nav.route.maneuvers.getOrNull(nextIndex) ?: return
    val following = nav.route.maneuvers.getOrNull(nextIndex + 1)

    val mainVector = maneuverVector(next.type, Geo.drivesOnLeft(next.location))
    val nextVector = following?.let { maneuverVector(it.type, Geo.drivesOnLeft(it.location)) }

    val distanceText = Fmt.distance(progress.distanceToNext)
    val streetText = next.road?.takeIf { it.isNotBlank() } ?: next.instruction

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = startPad, top = topPad),
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = minBannerWidth, max = maxBannerWidth)
                .shadow(10.dp, RoundedCornerShape(cornerRadius))
                .clip(RoundedCornerShape(cornerRadius))
                .background(Color(0xFF0B0F17).copy(alpha = 0.97f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(cornerRadius))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = hPad, vertical = vPad),
                verticalArrangement = Arrangement.spacedBy(if (isSplitScreen) 2.dp else 5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isSplitScreen) 8.dp else 14.dp)
                ) {
                    Icon(
                        imageVector = mainVector,
                        contentDescription = next.instruction,
                        tint = Color.White,
                        modifier = Modifier.size(arrowSize)
                    )
                    if (distanceText.isNotBlank()) {
                        Text(
                            text = distanceText,
                            color = Color(0xFF60A5FA),
                            fontSize = distanceFontSp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = streetText,
                    color = Color.White,
                    fontSize = streetFontSp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (following != null && nextVector != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1B2230).copy(alpha = 0.96f))
                        .padding(
                            horizontal = hPad,
                            vertical = if (isSplitScreen) 5.dp else 9.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isSplitScreen) 6.dp else 10.dp)
                ) {
                    Icon(
                        imageVector = nextVector,
                        contentDescription = following.instruction,
                        tint = Color.White,
                        modifier = Modifier.size(nextArrowSize)
                    )
                    Text(
                        text = "and then",
                        color = Color(0xFFF1F5F9),
                        fontSize = andThenFontSp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    val nextRoad = following.road?.takeIf { it.isNotBlank() }
                    if (nextRoad != null && !isSplitScreen) {
                        Text(
                            text = nextRoad,
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}