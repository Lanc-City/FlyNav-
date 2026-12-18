package com.example.razornav.car

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.razornav.AppModel
import com.example.razornav.Fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Draws a modern Waze-style dark route-preview card on the Android Auto map Canvas
 * when directions are open prior to active turn-by-turn navigation.
 */
object CarRoutePreviewOverlay {

    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(246, 14, 18, 27)
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 59, 130, 246)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(42, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }

    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(37, 99, 235) // Clean Waze navigation blue
        style = Paint.Style.FILL
    }

    private val altBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(51, 65, 85) // Muted dark slate for alternate
        style = Paint.Style.FILL
    }

    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(225, 30, 41, 59)
        style = Paint.Style.FILL
    }

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 31f
        isFakeBoldText = true
    }

    private val durationPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(96, 165, 250) // Clean Waze navigation blue duration
        textSize = 28f
        isFakeBoldText = true
    }

    private val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(241, 245, 249)
        textSize = 25f
        isFakeBoldText = true
    }


    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 19f
        isFakeBoldText = true
    }

    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(203, 213, 225)
        textSize = 19f
        isFakeBoldText = true
    }

    private val altRowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 30, 41, 59)
        style = Paint.Style.FILL
    }

    private val altRowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(226, 232, 240)
        textSize = 20f
        isFakeBoldText = true
    }

    fun draw(canvas: Canvas, width: Int, height: Int, model: AppModel): Boolean {
        val d = model.directions ?: return false
        if (model.nav != null) return false

        val destination = d.destination ?: return false
        val routes = d.current.orEmpty()
        val selectedIndex = if (routes.isNotEmpty()) {
            (d.selected ?: 0).coerceIn(0, routes.lastIndex)
        } else {
            0
        }
        val activeRoute = routes.getOrNull(selectedIndex)

        val destinationName = destination.name.takeIf { it.isNotBlank() } ?: "Destination"
        val addressText = destination.address?.takeIf { it.isNotBlank() }
        val viaSummary = activeRoute?.summary?.takeIf { it.isNotBlank() }?.let { "via $it" } ?: addressText

        val isFastest = selectedIndex == 0
        val routeBadge = if (isFastest) "FASTEST" else "ROUTE ${selectedIndex + 1}"
        val counterText = if (routes.size > 1) "${selectedIndex + 1} of ${routes.size}" else null

        val durationText = if (activeRoute != null) {
            val minutes = (activeRoute.durationSeconds / 60.0).roundToInt().coerceAtLeast(1)
            if (minutes < 60) {
                "$minutes min"
            } else {
                val hrs = minutes / 60
                val rem = minutes % 60
                if (rem == 0) "$hrs hr" else "$hrs hr $rem min"
            }
        } else {
            "Calculating…"
        }

        val distanceText = activeRoute?.let { Fmt.distance(it.distanceMeters) }
            ?: destination.distanceMeters?.let { Fmt.distance(it) }

        val etaText = activeRoute?.let {
            val etaMillis = System.currentTimeMillis() + (it.durationSeconds * 1000.0).toLong()
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(etaMillis))
        }

        val leftMargin = (width * 0.12f).coerceAtLeast(84f)
        val rightMargin = (width * 0.12f).coerceAtLeast(100f)
        val cardWidth = (width - leftMargin - rightMargin).coerceAtLeast(280f)
        val hasAltRow = routes.size > 1
        val cardHeight = if (hasAltRow) 146f else (if (viaSummary != null) 124f else 100f)
        val bottomMargin = 22f
        val top = (height - bottomMargin - cardHeight).coerceAtLeast(16f)
        val rect = RectF(leftMargin, top, leftMargin + cardWidth, top + cardHeight)

        canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

        var counterRightEdge = rect.right - 20f
        if (counterText != null) {
            val pillW = pillTextPaint.measureText(counterText) + 22f
            val pillRect = RectF(
                rect.right - 20f - pillW,
                rect.top + 16f,
                rect.right - 20f,
                rect.top + 44f
            )
            canvas.drawRoundRect(pillRect, 12f, 12f, pillPaint)
            canvas.drawText(counterText, pillRect.left + 11f, pillRect.top + 19f, pillTextPaint)
            counterRightEdge = pillRect.left - 12f
        }

        val badgeWidth = badgeTextPaint.measureText(routeBadge) + 22f
        val badgeRect = RectF(
            rect.left + 20f,
            rect.top + 16f,
            rect.left + 20f + badgeWidth,
            rect.top + 44f
        )
        canvas.drawRoundRect(badgeRect, 12f, 12f, if (isFastest) badgePaint else altBadgePaint)
        canvas.drawText(routeBadge, badgeRect.left + 11f, badgeRect.top + 19f, badgeTextPaint)

        val maxTitleWidth = counterRightEdge - (badgeRect.right + 14f)
        val clippedTitle = trimToWidth(destinationName, titlePaint, maxTitleWidth)
        canvas.drawText(clippedTitle, badgeRect.right + 14f, rect.top + 41f, titlePaint)

        val telemetryY = rect.top + 80f
        canvas.drawText(durationText, rect.left + 20f, telemetryY, durationPaint)
        val durWidth = durationPaint.measureText(durationText)
        val extras = listOfNotNull(etaText, distanceText, viaSummary)
        if (extras.isNotEmpty()) {
            val secondaryTelemetry = "  ·  ${extras.joinToString("  ·  ")}"
            val clippedSecondary = trimToWidth(
                secondaryTelemetry,
                metaPaint,
                cardWidth - 40f - durWidth
            )
            canvas.drawText(clippedSecondary, rect.left + 20f + durWidth, telemetryY, metaPaint)
        }

        if (hasAltRow) {
            val dividerY = rect.top + 96f
            canvas.drawLine(rect.left + 20f, dividerY, rect.right - 20f, dividerY, dividerPaint)

            val altRowRect = RectF(
                rect.left + 16f,
                dividerY + 8f,
                rect.right - 16f,
                rect.bottom - 10f
            )
            canvas.drawRoundRect(altRowRect, 12f, 12f, altRowBgPaint)

            val altSummaries = routes.mapIndexed { idx, r ->
                val mins = (r.durationSeconds / 60.0).roundToInt()
                val label = if (idx == 0) "Fastest ${mins}m" else "R${idx + 1} ${mins}m"
                val via = r.summary?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                val selMarker = if (idx == selectedIndex) "✓ " else ""
                "$selMarker$label$via"
            }.joinToString("  |  ")

            val clippedAlts = trimToWidth(altSummaries, altRowTextPaint, altRowRect.width() - 20f)
            canvas.drawText(clippedAlts, altRowRect.left + 10f, altRowRect.top + 22f, altRowTextPaint)
        }

        return true
    }

    private fun trimToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 24f || paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val avail = (maxWidth - paint.measureText(ellipsis)).coerceAtLeast(0f)
        var end = text.length
        while (end > 0 && paint.measureText(text, 0, end) > avail) {
            end--
        }
        return text.substring(0, end).trimEnd() + ellipsis
    }
}
