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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.model.GfxPresetType
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.domain.model.TargetGameType
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun GfxCenterScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val telemetry by vm.latestTelemetry.collectAsState()
    val shizuku by vm.shizukuState.collectAsState()
    val myGames by vm.myGames.collectAsState()
    val savedConfigs by vm.gfxConfigs.collectAsState()

    var selectedGame by remember { mutableStateOf(TargetGameType.BGMI) }
    var selectedPreset by remember { mutableStateOf(GfxPresetType.SMOOTH_COMPETITIVE) }
    var selectedScale by remember { mutableStateOf(0.85f) }
    var selectedHz by remember { mutableStateOf(vm.deviceInfo.maxSupportedRefreshRateHz) }

    val targetPkg = myGames.firstOrNull { it.gameType == selectedGame.name }?.packageName
        ?: selectedGame.knownPackageHints.firstOrNull().orEmpty()
    val shizukuReady = shizuku.status == ShizukuConnectionStatus.CONNECTED_READY

    val rec = remember(selectedGame, selectedPreset) {
        vm.buildGfxPreview(selectedGame, selectedPreset)
    }

    val saved = savedConfigs.firstOrNull { it.gameKey == selectedGame.name }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "GFX Optimization Center",
            subtitle = "Supported OS controls + honest in-game guides",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HonestNoticeBanner(
                text = "FPS MASTER AI never edits BGMI/BGMI AIR files, injects code, or unlocks server-restricted FPS tiers. System-supported controls below execute via Android/Shizuku with Reset; game-side items are marked clearly.",
                accent = FpsColors.Amber
            )

            // Game Tabs
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedGame == TargetGameType.BGMI, onClick = { selectedGame = TargetGameType.BGMI }, label = { Text("BGMI") })
                FilterChip(selected = selectedGame == TargetGameType.BGMI_AIR, onClick = { selectedGame = TargetGameType.BGMI_AIR }, label = { Text("BGMI AIR") })
            }

            // Supported OS Control 1: Display Refresh Rate
            GlassCard(accent = FpsColors.Cyan) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Display Refresh Rate", style = MaterialTheme.typography.titleSmall)
                    StatusPill("OS SUPPORTED", FpsColors.Emerald)
                }
                Text(
                    "Current: ${telemetry.refreshRateHz.formatOrNA { "${it.toInt()}Hz" }} · Recommended: ${vm.deviceInfo.maxSupportedRefreshRateHz.toInt()}Hz",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.deviceInfo.supportedRefreshRatesHz.distinct().sorted().forEach { hz ->
                        FilterChip(selected = selectedHz == hz, onClick = { selectedHz = hz }, label = { Text("${hz.toInt()}Hz") })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.applyQuickRefreshRate(selectedHz) },
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Cyan, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) { Text("Apply ${selectedHz.toInt()}Hz") }
                    OutlinedButton(onClick = { vm.restoreAllSettings() }, modifier = Modifier.weight(1f)) { Text("Reset") }
                }
            }

            // Supported OS Control 2: Per-App Render Resolution Scale (Android Game Mode API)
            GlassCard(accent = FpsColors.Violet) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Per-App Render Scale (${selectedGame.displayName})", style = MaterialTheme.typography.titleSmall)
                    StatusPill(if (shizukuReady) "SHIZUKU READY" else "NEEDS SHIZUKU", if (shizukuReady) FpsColors.Emerald else FpsColors.Amber)
                }
                Text(
                    "Current UI: ${vm.deviceInfo.screenResolution} · Target Game Scale: ${(selectedScale * 100).toInt()}% (uses safe `cmd game` API, does NOT modify phone UI or game files).",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.0f, 0.9f, 0.85f, 0.8f, 0.7f).forEach { r ->
                        FilterChip(
                            selected = selectedScale == r,
                            onClick = { selectedScale = r },
                            label = { Text("${(r * 100).toInt()}%") }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.applyPerAppDownscale(targetPkg, selectedScale) },
                        enabled = shizukuReady && targetPkg.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Violet),
                        modifier = Modifier.weight(1f)
                    ) { Text("Apply Scale") }
                    OutlinedButton(
                        onClick = { vm.resetGameMode(targetPkg) },
                        enabled = shizukuReady && targetPkg.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Reset Game") }
                }
            }

            // Game-Side Graphics Preset Recommendations
            Text("IN-GAME GRAPHICS PRESETS (RECOMMENDATION ONLY)", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GfxPresetType.entries.take(3).forEach { p ->
                    FilterChip(
                        selected = selectedPreset == p,
                        onClick = { selectedPreset = p },
                        label = { Text(p.displayName.substringBefore(" ")) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GfxPresetType.entries.drop(3).forEach { p ->
                    FilterChip(
                        selected = selectedPreset == p,
                        onClick = { selectedPreset = p },
                        label = { Text(p.displayName.substringBefore(" ")) }
                    )
                }
            }

            GlassCard(accent = FpsColors.Emerald) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${selectedGame.displayName} · ${rec.preset.displayName}", style = MaterialTheme.typography.titleMedium)
                    StatusPill("GAME-SIDE ONLY", FpsColors.Amber)
                }
                Spacer(Modifier.height(6.dp))
                GfxCompareRow("Graphics Quality", "Managed in-game", rec.graphicsQuality)
                GfxCompareRow("Frame-Rate Pref", "Whitelist-capped", rec.frameRateTarget)
                GfxCompareRow("Textures", "Managed in-game", rec.textureQuality)
                GfxCompareRow("Anti-Aliasing", "Managed in-game", rec.antiAliasing)
                GfxCompareRow("Shadows", "Managed in-game", rec.shadows)
                GfxCompareRow("Rendering Note", "Native GLES/Vulkan", "No forced ANGLE override")
                Spacer(Modifier.height(6.dp))
                Text(rec.hardwareNote, style = MaterialTheme.typography.bodySmall, color = FpsColors.Cyan)
                Spacer(Modifier.height(8.dp))
                rec.manualApplySteps.forEachIndexed { i, step ->
                    Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { vm.saveGfxConfig(rec) },
                    colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Emerald, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Checklist for ${selectedGame.displayName}") }
            }

            saved?.let {
                GlassCard(accent = FpsColors.BorderSubtle, contentPadding = 12.dp) {
                    Text("Saved: ${it.presetType.replace("_", " ")} (${it.graphicsQuality} · AA ${it.antiAliasing})", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun GfxCompareRow(label: String, current: String, recommended: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = FpsColors.TextMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Now: $current", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextSecondary, modifier = Modifier.weight(0.45f))
            Text("Rec: $recommended", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = FpsColors.Emerald, modifier = Modifier.weight(0.55f))
        }
    }
}
