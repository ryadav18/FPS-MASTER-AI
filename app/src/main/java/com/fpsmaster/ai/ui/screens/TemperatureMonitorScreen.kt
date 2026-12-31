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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.LiveSparklineChart
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun TemperatureMonitorScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val latest by vm.latestTelemetry.collectAsState()
    val history by vm.telemetryHistory.collectAsState()

    val battTemp = latest.batteryTempC.valueOrNull()
    val devTemp = latest.deviceTempC.valueOrNull()
    val tempColor = when {
        latest.thermalStatusLevel >= 3 || (devTemp ?: battTemp ?: 0f) >= 43f -> FpsColors.Crimson
        latest.thermalStatusLevel == 2 || (devTemp ?: battTemp ?: 0f) >= 39.5f -> FpsColors.Amber
        else -> FpsColors.Emerald
    }
    val battTrend = history.mapNotNull { it.batteryTempC.valueOrNull() }
    val devTrend = history.mapNotNull { it.deviceTempC.valueOrNull() }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Temperature Monitor",
            subtitle = "Battery, PowerManager HAL & thermal zones",
            onBack = onBack,
            trailing = { StatusPill(latest.thermalStatusLabel, tempColor) }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(modifier = Modifier.weight(1f), accent = FpsColors.Amber) {
                    Text("BATTERY TEMP", style = MaterialTheme.typography.labelSmall, color = FpsColors.TextMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(latest.batteryTempC.formatOrNA { "%.1f°C".format(it) }, fontSize = 22.sp, fontWeight = FontWeight.Black, color = FpsColors.Amber)
                    Text("${latest.batteryPercent.formatOrNA { "$it%" }} · ${if (latest.batteryCharging) "Charging" else "Discharging"}", style = MaterialTheme.typography.bodySmall)
                    Text("Voltage: ${latest.batteryVoltageMv.formatOrNA { "$it mV" }}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                }
                GlassCard(modifier = Modifier.weight(1f), accent = tempColor) {
                    Text("DEVICE / SOC TEMP", style = MaterialTheme.typography.labelSmall, color = FpsColors.TextMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(latest.deviceTempC.formatOrNA { "%.1f°C".format(it) }, fontSize = 22.sp, fontWeight = FontWeight.Black, color = tempColor)
                    Text("Headroom (10s): ${latest.thermalHeadroom.formatOrNA { "%.2f".format(it) }}", style = MaterialTheme.typography.bodySmall)
                    Text("Source: ${latest.deviceTempC.sourceOrReason()}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted, maxLines = 1)
                }
            }

            GlassCard(accent = FpsColors.Amber) {
                Text("Battery Temperature Trend (°C)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                LiveSparklineChart(
                    values = battTrend,
                    minY = 20f,
                    maxY = 55f,
                    accent = FpsColors.Amber,
                    emptyLabel = "Collecting battery thermal readings…"
                )
            }

            if (devTrend.size >= 2) {
                GlassCard(accent = tempColor) {
                    Text("Device / SoC Temperature Trend (°C)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    LiveSparklineChart(values = devTrend, minY = 25f, maxY = 90f, accent = tempColor)
                }
            }

            GlassCard(accent = FpsColors.Cyan) {
                Text("Named Thermal Zones (`dumpsys thermalservice`)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                if (latest.thermalZones.isEmpty()) {
                    Text("Connect Shizuku to read individual CPU/GPU/Skin thermal zones (when exposed by HAL).", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                } else {
                    latest.thermalZones.take(12).forEach { z ->
                        val zColor = when {
                            z.valueC >= 60f && z.typeLabel == "CPU" -> FpsColors.Crimson
                            z.valueC >= 43f && z.typeLabel in setOf("Skin", "Battery") -> FpsColors.Crimson
                            z.valueC >= 40f && z.typeLabel in setOf("Skin", "Battery") -> FpsColors.Amber
                            else -> FpsColors.Cyan
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${z.typeLabel} · ${z.name}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextSecondary, modifier = Modifier.weight(1f))
                            Text("%.1f°C".format(z.valueC), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = zColor)
                        }
                    }
                }
            }

            HonestNoticeBanner(
                text = "Thermal protection is never bypassed or disabled. Avoid fast-charging during ranked matches if battery temperature approaches 40–42°C.",
                accent = FpsColors.Emerald
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}
