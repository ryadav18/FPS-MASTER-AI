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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.navigation.Route
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun GamingModeScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onNavigate: (Route) -> Unit
) {
    val settings by vm.settings.collectAsState()
    val session by vm.activeSession.collectAsState()
    val telemetry by vm.latestTelemetry.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()
    val primaryReport = vm.evaluatePrimaryGamingStatus()
    var brightnessDraft by remember { mutableFloatStateOf(75f) }

    val secs = telemetry.sessionDurationMs / 1000L
    val timerLabel = if (session.isActive) "%02d:%02d:%02d".format(secs / 3600, (secs % 3600) / 60, secs % 60) else "00:00:00"

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "System Gaming Mode",
            subtitle = "Primary gaming hub · Reversible controls",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 17 Primary Status Card
            GlassCard(accent = Color(primaryReport.state.colorHex)) {
                Text("PRIMARY GAMING STATUS", style = MaterialTheme.typography.labelSmall, color = FpsColors.TextMuted)
                Spacer(Modifier.height(4.dp))
                StatusPill(primaryReport.state.label, Color(primaryReport.state.colorHex))
                Spacer(Modifier.height(6.dp))
                Text(primaryReport.state.explanation, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text(primaryReport.differenceExplanation, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
            }

            // Active Session & Master Toggle
            GlassCard(accent = if (session.isActive) FpsColors.Emerald else FpsColors.Cyan) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (session.isActive) "Session: ${session.gameName}" else "Auto Gaming Mode", style = MaterialTheme.typography.titleMedium)
                        Text("Timer: $timerLabel · Profile: ${settings.selectedProfile.displayName}", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoGamingModeEnabled, onCheckedChange = { vm.toggleAutoGamingMode(it) })
                }
                Spacer(Modifier.height(8.dp))
                Text("Active Profile", style = MaterialTheme.typography.labelSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        PerformanceProfileType.BALANCED,
                        PerformanceProfileType.PERFORMANCE,
                        PerformanceProfileType.HIGH_PERFORMANCE,
                        PerformanceProfileType.BATTERY_SAVER
                    ).forEach { p ->
                        FilterChip(
                            selected = settings.selectedProfile == p,
                            onClick = { vm.applyProfile(p) },
                            label = { Text(p.shortName) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.setOverlayEnabled(!settings.overlayEnabled) },
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Cyan, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) { Text(if (settings.overlayEnabled) "Hide Floating HUD" else "Launch Floating HUD") }
                    OutlinedButton(
                        onClick = { vm.restoreAllSettings() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Restore (${pendingRestores.size})") }
                }
            }

            // Quick Gaming Controls
            GlassCard(accent = FpsColors.Amber) {
                Text("Display, Brightness & Interruptions", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Brightness Request: ${brightnessDraft.toInt()}%", style = MaterialTheme.typography.bodySmall)
                Slider(value = brightnessDraft, onValueChange = { brightnessDraft = it }, valueRange = 20f..100f)
                OutlinedButton(
                    onClick = { vm.applyQuickBrightness(brightnessDraft.toInt()) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply Reversible Brightness (${brightnessDraft.toInt()}%)") }

                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto Do Not Disturb (requires DND Access)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = settings.autoDndEnabled, onCheckedChange = { vm.setAutoDnd(it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Avoid Duplicate OEM Overlay Reminder", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = settings.avoidDuplicateOverlay, onCheckedChange = { vm.setAvoidDuplicateOverlay(it) })
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate(Route.DISPLAY_REFRESH) }, modifier = Modifier.weight(1f)) { Text("Refresh Rate") }
                    OutlinedButton(onClick = { onNavigate(Route.NETWORK_MONITOR) }, modifier = Modifier.weight(1f)) { Text("Network") }
                }
            }

            // Background App Guidance (Honest, no indiscriminate killing!)
            GlassCard(accent = FpsColors.Violet) {
                Text("Safe Background App Guidance", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("• RAM currently used: ${telemetry.ramUsedPercent.formatOrNA { "%.0f%%".format(it) }} (${telemetry.ramAvailableMb.formatOrNA { "$it MB free" }}).", style = MaterialTheme.typography.bodySmall)
                Text("• FPS MASTER AI intentionally does NOT force-stop unrelated apps, kill system services, or disable Android thermal protections.", style = MaterialTheme.typography.bodySmall)
                Text("• Close heavy apps (video editors, browsers, cameras) manually from Recents only when free RAM drops below 1.5 GB.", style = MaterialTheme.typography.bodySmall)
            }

            HonestNoticeBanner(
                text = "Thermal protections & OEM safety governors stay enabled at all times.",
                accent = FpsColors.Emerald
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}
