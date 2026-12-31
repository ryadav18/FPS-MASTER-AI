package com.fpsmaster.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.domain.model.MetricValue
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.LiveSparklineChart
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun PerformanceCenterScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val latest by vm.latestTelemetry.collectAsState()
    val history by vm.telemetryHistory.collectAsState()
    val session by vm.activeSession.collectAsState()

    val fpsPoints = history.mapNotNull { it.fps.valueOrNull() }
    val ramPoints = history.mapNotNull { it.ramUsedPercent.valueOrNull() }
    val battTempPoints = history.mapNotNull { it.batteryTempC.valueOrNull() }
    val cpuPoints = history.mapNotNull { it.cpuUsagePercent.valueOrNull() }

    val sessionSecs = latest.sessionDurationMs / 1000L
    val sessionLabel = if (session.isActive) {
        "%02d:%02d:%02d".format(sessionSecs / 3600, (sessionSecs % 3600) / 60, sessionSecs % 60)
    } else "Not Active"

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Performance Center",
            subtitle = "Real hardware telemetry · Zero fabricated values",
            onBack = onBack,
            trailing = {
                StatusPill(
                    label = latest.thermalStatusLabel,
                    color = if (latest.thermalStatusLevel >= 3) FpsColors.Crimson
                    else if (latest.thermalStatusLevel == 2) FpsColors.Amber
                    else FpsColors.Emerald
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HonestNoticeBanner(
                text = "Any sensor restricted by SELinux, missing sysfs nodes, or missing Shizuku authorization is shown honestly as 'Not Available'.",
                accent = FpsColors.Cyan
            )

            // FPS Graph Card
            GlassCard(accent = FpsColors.Cyan) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("FPS Telemetry", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = latest.fps.formatOrNA { "%.1f FPS".format(it) },
                        color = FpsColors.Cyan,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                Text(
                    text = sourceText(latest.fps) +
                        " · Frame time: ${latest.frameTimeMs.formatOrNA { "%.1f ms".format(it) }}" +
                        " · Jank: ${latest.jankPercent.formatOrNA { "%.1f%%".format(it) }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                LiveSparklineChart(
                    values = fpsPoints,
                    minY = 0f,
                    maxY = (latest.supportedRefreshRatesHz.maxOrNull() ?: 120f).coerceAtLeast(60f),
                    accent = FpsColors.Cyan,
                    emptyLabel = "FPS Not Available (start a game session with Shizuku authorized)"
                )
            }

            // CPU & GPU Grid
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox(
                    title = "CPU Usage",
                    value = latest.cpuUsagePercent.formatOrNA { "%.1f%%".format(it) },
                    detail = sourceText(latest.cpuUsagePercent),
                    accent = FpsColors.Violet,
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    title = "CPU Peak Freq",
                    value = latest.cpuFrequencyMhz.formatOrNA { "$it MHz" },
                    detail = if (latest.cpuCoreFrequenciesMhz.isNotEmpty()) "${latest.cpuCoreFrequenciesMhz.size} cores sampled" else sourceText(latest.cpuFrequencyMhz),
                    accent = FpsColors.Violet,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox(
                    title = "GPU Usage",
                    value = latest.gpuUsagePercent.formatOrNA { "%.0f%%".format(it) },
                    detail = sourceText(latest.gpuUsagePercent),
                    accent = FpsColors.Crimson,
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    title = "GPU Frequency",
                    value = latest.gpuFrequencyMhz.formatOrNA { "$it MHz" },
                    detail = sourceText(latest.gpuFrequencyMhz),
                    accent = FpsColors.Crimson,
                    modifier = Modifier.weight(1f)
                )
            }

            if (cpuPoints.size >= 2) {
                GlassCard(accent = FpsColors.Violet) {
                    Text("CPU Load Trend (%)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    LiveSparklineChart(
                        values = cpuPoints,
                        minY = 0f,
                        maxY = 100f,
                        accent = FpsColors.Violet
                    )
                }
            }

            // RAM Trend
            GlassCard(accent = FpsColors.Emerald) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("RAM Utilization", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = latest.ramUsedPercent.formatOrNA { "%.1f%%".format(it) },
                        color = FpsColors.Emerald,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    text = "Used: ${latest.ramUsedMb.formatOrNA { "$it MB" }} · Free: ${latest.ramAvailableMb.formatOrNA { "$it MB" }} · Total: ${latest.ramTotalMb.formatOrNA { "$it MB" }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                LiveSparklineChart(
                    values = ramPoints,
                    minY = 0f,
                    maxY = 100f,
                    accent = FpsColors.Emerald,
                    emptyLabel = "Collecting RAM samples…"
                )
            }

            // Thermal & Battery Trend
            GlassCard(accent = FpsColors.Amber) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Battery & Device Thermals", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = latest.batteryTempC.formatOrNA { "%.1f°C".format(it) },
                        color = FpsColors.Amber,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    text = "Device/SoC Temp: ${latest.deviceTempC.formatOrNA { "%.1f°C".format(it) }} · Thermal Headroom: ${latest.thermalHeadroom.formatOrNA { "%.2f".format(it) }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Battery: ${latest.batteryPercent.formatOrNA { "$it%" }} (${if (latest.batteryCharging) "Charging" else "Discharging"}) · Voltage: ${latest.batteryVoltageMv.formatOrNA { "$it mV" }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                LiveSparklineChart(
                    values = battTempPoints,
                    minY = 20f,
                    maxY = 55f,
                    accent = FpsColors.Amber,
                    emptyLabel = "Collecting battery temp samples…"
                )
            }

            // Display & Session info
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox(
                    title = "Refresh Rate",
                    value = latest.refreshRateHz.formatOrNA { "${it.toInt()} Hz" },
                    detail = if (latest.supportedRefreshRatesHz.isNotEmpty())
                        "Modes: ${latest.supportedRefreshRatesHz.joinToString("/") { "${it.toInt()}" }}Hz"
                    else "DisplayManager",
                    accent = FpsColors.Cyan,
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    title = "Resolution",
                    value = if (latest.screenWidthPx > 0) "${latest.screenWidthPx}×${latest.screenHeightPx}" else "Not Available",
                    detail = "Session: $sessionLabel",
                    accent = FpsColors.Cyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun MetricBox(
    title: String,
    value: String,
    detail: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier, accent = accent, contentPadding = 12.dp) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = FpsColors.TextMuted)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = accent)
        Spacer(Modifier.height(2.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextSecondary, maxLines = 2)
    }
}

private fun sourceText(metric: MetricValue<*>): String = when (metric) {
    is MetricValue.Available -> "Source: ${metric.source}"
    is MetricValue.Unavailable -> metric.reason
}
