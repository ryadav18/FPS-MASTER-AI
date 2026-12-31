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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.model.GfxPresetType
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
    val savedConfigs by vm.gfxConfigs.collectAsState()
    var selectedGame by remember { mutableStateOf(TargetGameType.BGMI) }
    var selectedPreset by remember { mutableStateOf(GfxPresetType.SMOOTH_COMPETITIVE) }

    // Custom sliders/toggles
    var customQuality by remember { mutableStateOf("Smooth") }
    var customFps by remember { mutableStateOf("Extreme / 90 FPS (if native)") }
    var customAa by remember { mutableStateOf("Close (Off)") }
    var customTex by remember { mutableStateOf("Low") }
    var customShadows by remember { mutableStateOf("Disable") }
    var customScore by remember { mutableFloatStateOf(80f) }

    val rec = remember(selectedGame, selectedPreset, customQuality, customFps, customAa, customTex, customShadows, customScore) {
        vm.buildGfxPreview(
            gameType = selectedGame,
            preset = selectedPreset,
            customGraphics = customQuality,
            customFps = customFps,
            customResolution = "Native display resolution",
            customAa = customAa,
            customTexture = customTex,
            customShadows = customShadows,
            customScore = customScore.toInt()
        )
    }

    val savedForGame = savedConfigs.firstOrNull { it.gameKey == selectedGame.name }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "GFX Configuration Center",
            subtitle = "Separate profiles for BGMI & BGMI AIR",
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
                text = "RECOMMENDATION ONLY — NOT APPLIED TO GAME FILES. FPS MASTER AI never edits protected BGMI/BGMI AIR files, bypasses anti-cheat, or injects code. Apply these values inside the game's Settings menu.",
                accent = FpsColors.Amber
            )

            // Game Tabs
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedGame == TargetGameType.BGMI,
                    onClick = { selectedGame = TargetGameType.BGMI },
                    label = { Text("BGMI") }
                )
                FilterChip(
                    selected = selectedGame == TargetGameType.BGMI_AIR,
                    onClick = { selectedGame = TargetGameType.BGMI_AIR },
                    label = { Text("BGMI AIR") }
                )
            }

            // Preset selector
            Text("SELECT GRAPHICS PRESET", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            GfxPresetType.entries.forEach { preset ->
                val isSelected = selectedPreset == preset
                GlassCard(
                    accent = if (isSelected) FpsColors.Cyan else FpsColors.BorderSubtle,
                    onClick = { selectedPreset = preset },
                    contentPadding = 12.dp
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(preset.displayName, style = MaterialTheme.typography.titleSmall)
                        if (isSelected) StatusPill("SELECTED", FpsColors.Cyan)
                    }
                    Text(preset.summary, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (selectedPreset == GfxPresetType.CUSTOM_GRAPHICS) {
                GlassCard(accent = FpsColors.Violet) {
                    Text("Custom Checklist Preferences", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Text("Graphics Quality", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Smooth", "Balanced", "HD", "HDR").forEach { q ->
                            FilterChip(selected = customQuality == q, onClick = { customQuality = q }, label = { Text(q) })
                        }
                    }
                    Text("Anti-Aliasing", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Close (Off)", "2x", "4x").forEach { aa ->
                            FilterChip(selected = customAa == aa, onClick = { customAa = aa }, label = { Text(aa) })
                        }
                    }
                    Text("Textures", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Low", "Medium", "High").forEach { t ->
                            FilterChip(selected = customTex == t, onClick = { customTex = t }, label = { Text(t) })
                        }
                    }
                    Text("Shadows", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Disable", "Enable").forEach { s ->
                            FilterChip(selected = customShadows == s, onClick = { customShadows = s }, label = { Text(s) })
                        }
                    }
                    Text("Battery vs Performance Preference: ${customScore.toInt()}/100", style = MaterialTheme.typography.bodySmall)
                    Slider(value = customScore, onValueChange = { customScore = it }, valueRange = 0f..100f)
                }
            }

            // Recommendation detail card
            GlassCard(accent = FpsColors.Emerald) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${selectedGame.displayName} Recommendation", style = MaterialTheme.typography.titleMedium)
                    StatusPill("MANUAL APPLY", FpsColors.Amber)
                }
                Spacer(Modifier.height(8.dp))
                SpecRow("Graphics Quality", rec.graphicsQuality)
                SpecRow("Frame-Rate Target", rec.frameRateTarget)
                SpecRow("Resolution", rec.resolutionAdvice)
                SpecRow("Anti-Aliasing", rec.antiAliasing)
                SpecRow("Texture Quality", rec.textureQuality)
                SpecRow("Shadows", rec.shadows)
                SpecRow("Visual Style", rec.styleAdvice)
                SpecRow("Balance", "${rec.powerBalanceLabel} (${rec.batteryVsPerformanceScore}/100)")
                SpecRow("Applied by App?", "No — Recommended Only")

                Spacer(Modifier.height(8.dp))
                Text(rec.hardwareNote, style = MaterialTheme.typography.bodySmall, color = FpsColors.Cyan)

                Spacer(Modifier.height(10.dp))
                Text("How to Apply Safely In-Game", style = MaterialTheme.typography.labelMedium, color = FpsColors.Emerald)
                rec.manualApplySteps.forEachIndexed { idx, step ->
                    Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.saveGfxConfig(rec) },
                    colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Emerald, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save ${selectedGame.displayName} Checklist")
                }
            }

            savedForGame?.let { saved ->
                GlassCard(accent = FpsColors.BorderSubtle, contentPadding = 12.dp) {
                    Text("Saved Checklist: ${saved.presetType.replace("_", " ")}", style = MaterialTheme.typography.titleSmall)
                    Text("${saved.graphicsQuality} · ${saved.frameRateTarget} · AA: ${saved.antiAliasing}", style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = FpsColors.TextPrimary, modifier = Modifier.weight(0.58f))
    }
}
