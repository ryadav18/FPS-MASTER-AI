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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun DisplayRefreshScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val telemetry by vm.latestTelemetry.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()
    val activeHz = telemetry.refreshRateHz.valueOrNull()
    val modes = vm.deviceInfo.supportedRefreshRatesHz.distinct().sorted()

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Display & Refresh Rate",
            subtitle = "Hardware modes & reversible Hz requests",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(accent = FpsColors.Cyan) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Active Display Mode", style = MaterialTheme.typography.titleMedium)
                        Text("Resolution: ${vm.deviceInfo.screenResolution}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "HDR: ${if (vm.deviceInfo.isHdrCapable) "Capable" else "No"} · Wide Color: ${if (vm.deviceInfo.isWideColorGamut) "Yes" else "No"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FpsColors.TextMuted
                        )
                    }
                    StatusPill(activeHz?.let { "${it.toInt()} Hz" } ?: "N/A", FpsColors.Cyan)
                }
            }

            GlassCard(accent = FpsColors.Emerald) {
                Text("Select Preferred Refresh Rate", style = MaterialTheme.typography.titleSmall)
                Text("Writes reversible `peak_refresh_rate` via Shizuku or Modify System Settings.", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { hz ->
                        FilterChip(
                            selected = activeHz != null && kotlin.math.abs(activeHz - hz) < 2f,
                            onClick = { vm.applyQuickRefreshRate(hz) },
                            label = { Text("${hz.toInt()}Hz") }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { vm.applyQuickRefreshRate(vm.deviceInfo.maxSupportedRefreshRateHz) },
                    colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Cyan, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Request Max (${vm.deviceInfo.maxSupportedRefreshRateHz.toInt()}Hz)")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { vm.restoreAllSettings() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restore Original Display Setting (${pendingRestores.size} pending)")
                }
            }

            HonestNoticeBanner(
                text = "Display refresh rate is NOT the same as in-game FPS. Even at 144Hz, ColorOS may override per-app refresh rates and BGMI/BGMI AIR enforce their own internal FPS caps.",
                accent = FpsColors.Amber
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}
