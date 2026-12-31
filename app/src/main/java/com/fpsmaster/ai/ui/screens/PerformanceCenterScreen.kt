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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.CircularSpeedometerGauge
import com.fpsmaster.ai.ui.components.GaugeColors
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
    val gpuInfo by vm.gpuInfo.collectAsState()

    LaunchedEffect(Unit) { vm.refreshHardwareInfo() }

    val cpuVal = latest.cpuUsagePercent.valueOrNull()
    val gpuVal = latest.gpuUsagePercent.valueOrNull()
    val fpsVal = latest.fps.valueOrNull()
    val maxHz = latest.supportedRefreshRatesHz.maxOrNull() ?: 60f

    val fpsPoints = history.mapNotNull { it.fps.valueOrNull() }
    val ramPoints = history.mapNotNull { it.ramUsedPercent.valueOrNull() }
    val battTempPoints = history.mapNotNull { it.batteryTempC.valueOrNull() }

    val sessionSecs = latest.sessionDurationMs / 1000L
    val sessionLabel = if (session.isActive) "%02d:%02d:%02d".format(sessionSecs / 3600, (sessionSecs % 3600) / 60, sessionSecs % 60) else "Not Active"

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Performance Monitor",
            subtitle = "Real telemetry · Sampling every ${latest.samplingIntervalMs}ms",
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
                text = "Display refresh rate (${latest.refreshRateHz.formatOrNA { "${it.toInt()}Hz" }}) is NOT in-game FPS. Unavailable metrics show N/A honestly — zero simulated numbers.",
                accent = FpsColors.Cyan
            )

            // THREE LARGE INDEPENDENT CIRCULAR SPEEDOMETERS (Section 6)
            GlassCard(accent = FpsColors.Cyan, contentPadding = 12.dp) {
                Text("REAL-TIME SPEEDOMETERS", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CircularSpeedometerGauge(
                        label = "CPU",
                        value = cpuVal,
                        maxValue = 100f,
                        unit = "%",
                        sourceNote = latest.cpuFrequencyMhz.formatOrNA { "$it MHz" }.replace("Not Available", latest.cpuUsagePercent.sourceOrReason().take(18)),
                        accentColor = GaugeColors.forLoadPercent(cpuVal),
                        size = 104.dp,
                        strokeWidth = 8.5.dp,
                        valueFontSize = 18.sp
                    )
                    CircularSpeedometerGauge(
                        label = "GPU",
                        value = gpuVal,
                        maxValue = 100f,
                        unit = "%",
                        sourceNote = gpuInfo?.model?.take(14) ?: latest.gpuUsagePercent.sourceOrReason().take(18),
                        accentColor = GaugeColors.forLoadPercent(gpuVal),
                        size = 104.dp,
                        strokeWidth = 8.5.dp,
                        valueFontSize = 18.sp
                    )
                    CircularSpeedometerGauge(
                        label = "FPS",
                        value = fpsVal,
                        maxValue = maxHz.coerceAtLeast(60f),
                        unit = "fps",
                        sourceNote = latest.fps.sourceOrReason().take(18),
                        accentColor = GaugeColors.forFps(fpsVal, maxHz),
                        size = 104.dp,
                        strokeWidth = 8.5.dp,
                        valueFontSize = 18.sp
                    )
                }
            }

            // FPS Stats Card (Current / Avg / Min / Max / Sampling)
            GlassCard(accent = GaugeColors.forFps(fpsVal, maxHz)) {
                Text("Frame-Rate Statistics (Measured Only)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Source: ${latest.fps.sourceOrReason()} · Sampling: ${latest.samplingIntervalMs}ms · Jank: ${latest.jankPercent.formatOrNA { "%.1f%%".format(it) }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = FpsColors.TextMuted
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatCell("CURRENT", latest.fps.formatOrNA { "%.1f".format(it) }.replace("Not Available", "N/A"), FpsColors.Cyan)
                    StatCell("AVERAGE", latest.fpsAvg.formatOrNA { "%.1f".format(it) }.replace("Not Available", "N/A"), FpsColors.Emerald)
                    StatCell("MIN", latest.fpsMin.formatOrNA { "%.1f".format(it) }.replace("Not Available", "N/A"), FpsColors.Amber)
                    StatCell("MAX", latest.fpsMax.formatOrNA { "%.1f".format(it) }.replace("Not Available", "N/A"), FpsColors.Violet)
                }
                Spacer(Modifier.height(8.dp))
                LiveSparklineChart(
                    values = fpsPoints,
                    minY = 0f,
                    maxY = maxHz.coerceAtLeast(60f),
                    accent = FpsColors.Cyan,
                    emptyLabel = "FPS Not Available (launch BGMI/BGMI AIR with Shizuku authorized)"
                )
            }

            // RAM Trend
            GlassCard(accent = FpsColors.Emerald) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("RAM Utilization", style = MaterialTheme.typography.titleMedium)
                    Text(latest.ramUsedPercent.formatOrNA { "%.1f%%".format(it) }, color = FpsColors.Emerald, fontWeight = FontWeight.Black)
                }
                Text(
                    "Used: ${latest.ramUsedMb.formatOrNA { "$it MB" }} · Free: ${latest.ramAvailableMb.formatOrNA { "$it MB" }} · Total: ${latest.ramTotalMb.formatOrNA { "$it MB" }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                LiveSparklineChart(values = ramPoints, minY = 0f, maxY = 100f, accent = FpsColors.Emerald, emptyLabel = "Collecting RAM samples…")
            }

            // Battery & Thermal Trend
            GlassCard(accent = FpsColors.Amber) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Thermals & Battery", style = MaterialTheme.typography.titleMedium)
                    Text(latest.batteryTempC.formatOrNA { "%.1f°C".format(it) }, color = FpsColors.Amber, fontWeight = FontWeight.Black)
                }
                Text(
                    "Device Temp: ${latest.deviceTempC.formatOrNA { "%.1f°C".format(it) }} · Battery: ${latest.batteryPercent.formatOrNA { "$it%" }} · Session: $sessionLabel",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                LiveSparklineChart(values = battTempPoints, minY = 20f, maxY = 55f, accent = FpsColors.Amber, emptyLabel = "Collecting thermal samples…")
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, color: Color) {
    Column {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = FpsColors.TextMuted)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Black, color = color)
    }
}
