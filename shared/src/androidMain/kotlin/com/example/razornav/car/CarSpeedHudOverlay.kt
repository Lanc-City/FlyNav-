package com.example.razornav.car

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.razornav.AppModel
import com.example.razornav.Fmt
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Round speed limit badge stacked above a Waze-style circular mph/km/h gauge
 * with a soft radial glow, anchored on the lower-right side of the Android Auto
 * map surface and shifting left when zoom/recenter controls or right-side cards
 * appear and right again when they clear.
 */
@Composable
fun CarSpeedHudOverlay(
    model: AppModel,
    maxWidthDp: Float,
    maxHeightDp: Float,
    controlsAwakeToken: Int = 0
) {
    val metric = Fmt.metric
    val loc = model.location.last
    val mps = loc?.let { if (it.speedKnown) it.speed else 0.0 } ?: 0.0
    val currentSpeed = (mps * (if (metric) 3.6 else 2.23694)).coerceAtLeast(0.0)

    val limitKmh = model.nav?.speedLimitKmh ?: model.cruise?.limitKmh
    val postedLimit = limitKmh?.let { (if (metric) it.roundToInt() else Fmt.postedMph(it)).toDouble() }
    val limitText = postedLimit?.roundToInt()?.toString()

    val overSpeed = postedLimit?.let { currentSpeed - it } ?: 0.0
    val isHeavyOver = postedLimit != null && overSpeed > 5.0
    val isModerateOver = !isHeavyOver && postedLimit != null && overSpeed > 0.0

    val wazeCircleBg = Color(0xFF1F242D).copy(alpha = 0.94f)
    val targetBadgeBg = when {
        isHeavyOver -> Color(0xFFEF4444)
        isModerateOver -> Color(0xFFF59E0B)
        else -> wazeCircleBg
    }
    val targetGlowColor = when {
        isHeavyOver -> Color(0xFFEF4444).copy(alpha = 0.45f)
        isModerateOver -> Color(0xFFF59E0B).copy(alpha = 0.40f)
        else -> Color(0xFF38BDF8).copy(alpha = 0.24f)
    }
    val targetTextColor = Color.White

    val badgeBg by animateColorAsState(targetBadgeBg, tween(250), label = "carSpeedBadgeBg")
    val glowColor by animateColorAsState(targetGlowColor, tween(250), label = "carSpeedGlowColor")
    val textColor by animateColorAsState(targetTextColor, tween(250), label = "carSpeedTextColor")

    val visibleSnapshot = remember(
        model.carVisibleArea,
        model.carVisibleArea?.contentHashCode(),
        model.nav,
        maxWidthDp,
        maxHeightDp,
        controlsAwakeToken
    ) {
        model.carVisibleArea?.copyOf()
    }
    val visibleRight = visibleSnapshot?.getOrNull(2)
    val visibleRightFromScreenRight = visibleRight?.let { (maxWidthDp - it).coerceAtLeast(0f) } ?: 0f

    var awakeControlsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(controlsAwakeToken) {
        if (controlsAwakeToken > 0) {
            awakeControlsVisible = true
            delay(4500L)
            awakeControlsVisible = false
        }
    }

    val controlsVisible = visibleRightFromScreenRight > 12f || awakeControlsVisible
    val targetEndPadding = if (controlsVisible) {
        maxOf(visibleRightFromScreenRight + 16f, 84f).dp
    } else {
        18.dp
    }
    val paddingEnd by animateDpAsState(targetEndPadding, tween(220), label = "carSpeedHudEndPadding")

    val rawBottomInset = visibleSnapshot?.getOrNull(3)?.let { (maxHeightDp - it).coerceAtLeast(0f) } ?: 0f
    val clampedBottomInset = if (model.nav != null) rawBottomInset.coerceAtMost(14f) else rawBottomInset
    val paddingBottom by animateDpAsState((clampedBottomInset + 16f).dp, tween(220), label = "carSpeedHudBottomPadding")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(end = paddingEnd, bottom = paddingBottom),
        contentAlignment = Alignment.BottomEnd
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (limitText != null) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(36.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.96f))
                        .border(
                            width = 2.5.dp,
                            color = when {
                                isHeavyOver -> Color(0xFFEF4444)
                                isModerateOver -> Color(0xFFF59E0B)
                                else -> Color(0xFFD32F2F)
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = limitText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF111827),
                        lineHeight = 12.sp
                    )
                }
            }

            // Soft radial aura behind the MPH gauge
            Box(
                modifier = Modifier.size(82.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor,
                                    glowColor.copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(
                            1.dp,
                            if (isHeavyOver || isModerateOver) Color.Transparent else Color.White.copy(alpha = 0.16f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "${currentSpeed.roundToInt()}",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = textColor,
                            lineHeight = 22.sp
                        )
                        Text(
                            text = if (metric) "km/h" else "MPH",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isHeavyOver || isModerateOver) Color.White.copy(alpha = 0.9f) else Color(0xFFB0B7C3),
                            lineHeight = 11.sp
                        )
                    }
                }
            }
        }
    }
}