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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.CircularSpeedometerGauge
import com.fpsmaster.ai.ui.components.GaugeColors
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun CpuControlScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val cpuInfo by vm.cpuInfo.collectAsState()
    val telemetry by vm.latestTelemetry.collectAsState()

    LaunchedEffect(Unit) { vm.refreshHardwareInfo() }

    val cpuLoad = telemetry.cpuUsagePercent.valueOrNull()

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "CPU Control",
            subtitle = "Architecture, frequencies & supported profiles",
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
            GlassCard(accent = GaugeColors.forLoadPercent(cpuLoad)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cpuInfo?.socModel ?: vm.deviceInfo.socHardware, style = MaterialTheme.typography.titleMedium)
                        Text("Arch: ${cpuInfo?.architecture ?: "Loading…"} · Cores: ${cpuInfo?.coreCount ?: vm.deviceInfo.availableProcessors}", style = MaterialTheme.typography.bodySmall)
                        Text("ABIs: ${(cpuInfo?.abis ?: vm.deviceInfo.supportedAbis).joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                        Spacer(Modifier.height(6.dp))
                        StatusPill("CLOCKS: READ ONLY", FpsColors.Amber)
                    }
                    CircularSpeedometerGauge(
                        label = "CPU",
                        value = cpuLoad,
                        maxValue = 100f,
                        unit = "%",
                        sourceNote = telemetry.cpuUsagePercent.sourceOrReason(),
                        accentColor = GaugeColors.forLoadPercent(cpuLoad),
                        size = 112.dp
                    )
                }
            }

            HonestNoticeBanner(
                text = cpuInfo?.readOnlyReason
                    ?: "Production Android kernels lock manual CPU frequency & governor writes from user and ADB-shell apps. FPS MASTER AI never writes to arbitrary sysfs or thermal nodes.",
                accent = FpsColors.Amber
            )

            GlassCard(accent = FpsColors.Cyan) {
                Text("Core Frequencies (Live Read-Only)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                val freqs = telemetry.cpuCoreFrequenciesMhz.ifEmpty { cpuInfo?.coreCurrentFreqMhz.orEmpty() }
                if (freqs.isEmpty()) {
                    Text("Not Available (kernel cpufreq sysfs restricted on this ROM/build).", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                } else {
                    freqs.chunked(2).forEachIndexed { rowIdx, pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            pair.forEachIndexed { colIdx, mhz ->
                                val coreNum = rowIdx * 2 + colIdx
                                Text("Core $coreNum: $mhz MHz", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                cpuInfo?.availableFrequenciesMhz?.takeIf { it.isNotEmpty() }?.let { avail ->
                    Spacer(Modifier.height(8.dp))
                    Text("Available Steps (core0): ${avail.joinToString(", ")} MHz", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                }
                cpuInfo?.let { info ->
                    if (info.coreMinFreqMhz.isNotEmpty() || info.coreMaxFreqMhz.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Range: ${info.coreMinFreqMhz.minOrNull() ?: "?"} MHz – ${info.coreMaxFreqMhz.maxOrNull() ?: "?"} MHz",
                            style = MaterialTheme.typography.bodySmall,
                            color = FpsColors.Cyan
                        )
                    }
                }
            }

            GlassCard(accent = FpsColors.Violet) {
                Text("Supported OS-Level Performance Hints", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text("Instead of unsafe clock locks, switch Android Game Mode profiles (requires Shizuku):", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.applyProfile(PerformanceProfileType.BALANCED) }, modifier = Modifier.weight(1f)) { Text("Balanced") }
                    OutlinedButton(onClick = { vm.applyProfile(PerformanceProfileType.PERFORMANCE) }, modifier = Modifier.weight(1f)) { Text("Performance") }
                    OutlinedButton(onClick = { vm.applyProfile(PerformanceProfileType.BATTERY_SAVER) }, modifier = Modifier.weight(1f)) { Text("Battery") }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
