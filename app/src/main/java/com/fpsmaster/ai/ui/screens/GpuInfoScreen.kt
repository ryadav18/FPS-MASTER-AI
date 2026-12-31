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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.CircularSpeedometerGauge
import com.fpsmaster.ai.ui.components.GaugeColors
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun GpuInfoScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val gpuInfo by vm.gpuInfo.collectAsState()
    val telemetry by vm.latestTelemetry.collectAsState()

    LaunchedEffect(Unit) { vm.refreshHardwareInfo() }

    val gpuLoad = telemetry.gpuUsagePercent.valueOrNull()

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "GPU Information",
            subtitle = "Real EGL/GLES probe & utilization status",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.refreshHardwareInfo() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = FpsColors.Cyan)
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(accent = GaugeColors.forLoadPercent(gpuLoad)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(gpuInfo?.model ?: "Probing GPU…", style = MaterialTheme.typography.titleMedium)
                        Text("Vendor: ${gpuInfo?.vendor ?: "Not Available"}", style = MaterialTheme.typography.bodySmall)
                        Text("Source: ${gpuInfo?.source ?: "EGL10/GLES20"}", style = MaterialTheme.typography.bodySmall, color = FpsColors.Cyan)
                        Spacer(Modifier.height(6.dp))
                        StatusPill("READ ONLY", FpsColors.Amber)
                    }
                    CircularSpeedometerGauge(
                        label = "GPU",
                        value = gpuLoad,
                        maxValue = 100f,
                        unit = "%",
                        sourceNote = telemetry.gpuUsagePercent.sourceOrReason(),
                        accentColor = GaugeColors.forLoadPercent(gpuLoad),
                        size = 112.dp
                    )
                }
            }

            GlassCard(accent = FpsColors.Cyan) {
                Text("Graphics API & Driver Details", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                InfoLine("OpenGL ES Version", gpuInfo?.openGlVersion ?: "Not Available")
                InfoLine("Driver String", gpuInfo?.driverVersion ?: "Not Available")
                InfoLine("Vulkan Support", if (gpuInfo?.vulkanSupported == true) "Supported (Feature Declared)" else "Unknown / Not Declared")
                InfoLine("Current GPU Clock", telemetry.gpuFrequencyMhz.formatOrNA { "$it MHz" })
                InfoLine("Current GPU Load", telemetry.gpuUsagePercent.formatOrNA { "%.0f%%".format(it) })
                gpuInfo?.availableFreqsMhz?.takeIf { it.isNotEmpty() }?.let { freqs ->
                    Spacer(Modifier.height(4.dp))
                    InfoLine("Available Clocks", freqs.joinToString(", ") + " MHz")
                }
            }

            HonestNoticeBanner(
                text = gpuInfo?.readOnlyReason
                    ?: "Android does not allow user or ADB apps to overclock GPUs or read protected vendor utilization counters on locked kernels. When unavailable, N/A is displayed instead of fake numbers.",
                accent = FpsColors.Amber
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = FpsColors.TextPrimary, modifier = Modifier.weight(0.58f))
    }
}
