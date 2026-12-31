package com.fpsmaster.ai.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.ui.theme.FpsColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dynamic gaming status color mapping matching Section 6:
 * Cyan = normal, Green = good performance, Yellow = high load, Red = critical.
 */
object GaugeColors {
    val NormalCyan = Color(0xFF00E5FF)
    val GoodGreen = Color(0xFF00E676)
    val HighYellow = Color(0xFFFFD600)
    val CriticalRed = Color(0xFFFF2E54)
    val Unavailable = Color(0xFF475569)

    fun forLoadPercent(pct: Float?): Color = when {
        pct == null -> Unavailable
        pct >= 88f -> CriticalRed
        pct >= 70f -> HighYellow
        pct <= 45f -> GoodGreen
        else -> NormalCyan
    }

    fun forFps(fps: Float?, targetMax: Float = 60f): Color {
        if (fps == null) return Unavailable
        val ratio = fps / targetMax.coerceAtLeast(30f)
        return when {
            ratio >= 0.85f -> GoodGreen
            ratio >= 0.65f -> NormalCyan
            ratio >= 0.45f -> HighYellow
            else -> CriticalRed
        }
    }
}

/**
 * Speedometer-style circular arc gauge with animated sweep, subtle radial glow,
 * precision tick marks, animated needle dot, and crisp center digital readout.
 * Displays "N/A" honestly when [value] is null — never simulates readings.
 */
@Composable
fun CircularSpeedometerGauge(
    label: String,
    value: Float?,
    maxValue: Float,
    unit: String = "",
    centerTextOverride: String? = null,
    sourceNote: String? = null,
    accentColor: Color,
    size: Dp = 112.dp,
    strokeWidth: Dp = 9.dp,
    valueFontSize: TextUnit = 20.sp,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val targetFraction = if (value != null && maxValue > 0f) {
        (value / maxValue).coerceIn(0f, 1f)
    } else 0f

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "gaugeSweep_$label"
    )

    val startAngle = 135f
    val totalSweep = 270f

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = strokeWidth.toPx()
                val pad = strokePx + 6f
                val arcSize = Size(this.size.width - pad * 2, this.size.height - pad * 2)
                val topLeft = Offset(pad, pad)
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val radius = arcSize.width / 2f

                // Subtle inner glow backdrop
                if (value != null) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.20f), Color.Transparent),
                            center = center,
                            radius = radius * 1.08f
                        ),
                        radius = radius * 1.08f,
                        center = center
                    )
                }

                // Track background arc
                drawArc(
                    color = Color.White.copy(alpha = 0.09f),
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Speedometer radial ticks
                val tickCount = if (compact) 7 else 11
                for (i in 0 until tickCount) {
                    val deg = startAngle + (totalSweep * i / (tickCount - 1))
                    val rad = deg * (PI / 180.0)
                    val innerR = radius - strokePx * 0.95f
                    val outerR = radius - strokePx * 0.45f
                    drawLine(
                        color = if (i.toFloat() / (tickCount - 1) <= animatedFraction && value != null) {
                            accentColor.copy(alpha = 0.7f)
                        } else Color.White.copy(alpha = 0.16f),
                        start = Offset(center.x + (cos(rad) * innerR).toFloat(), center.y + (sin(rad) * innerR).toFloat()),
                        end = Offset(center.x + (cos(rad) * outerR).toFloat(), center.y + (sin(rad) * outerR).toFloat()),
                        strokeWidth = if (compact) 1.5f else 2.2f,
                        cap = StrokeCap.Round
                    )
                }

                // Animated active arc + glow halo
                val sweep = totalSweep * animatedFraction
                if (sweep > 0.5f && value != null) {
                    drawArc(
                        color = accentColor.copy(alpha = 0.28f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx + 6f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to accentColor.copy(alpha = 0.55f),
                            0.5f to accentColor,
                            1.0f to accentColor
                        ),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    // Animated indicator needle tip
                    val tipRad = (startAngle + sweep) * (PI / 180.0)
                    val tipX = center.x + (cos(tipRad) * radius).toFloat()
                    val tipY = center.y + (sin(tipRad) * radius).toFloat()
                    drawCircle(
                        color = Color.White,
                        radius = strokePx * 0.36f,
                        center = Offset(tipX, tipY)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text(
                    text = centerTextOverride ?: value?.let { "%.0f".format(it) } ?: "N/A",
                    color = if (value != null) Color.White else FpsColors.TextMuted,
                    fontSize = if (value != null) valueFontSize else (valueFontSize * 0.78f),
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
                if (unit.isNotEmpty() && value != null) {
                    Text(
                        text = unit,
                        color = accentColor,
                        fontSize = if (compact) 8.sp else 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = label,
                    color = FpsColors.TextSecondary,
                    fontSize = if (compact) 8.5.sp else 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }
        }

        if (!sourceNote.isNullOrBlank()) {
            Spacer(Modifier.height(if (compact) 1.dp else 4.dp))
            Text(
                text = sourceNote,
                color = if (value != null) accentColor.copy(alpha = 0.85f) else FpsColors.TextMuted,
                fontSize = if (compact) 7.5.sp else 9.5.sp,
                textAlign = TextAlign.Center,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
