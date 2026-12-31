package com.fpsmaster.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.engine.OptimizationPlanner
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun OptimizationProfilesScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val settings by vm.settings.collectAsState()
    val shizuku by vm.shizukuState.collectAsState()
    val permissions by vm.permissions.collectAsState()
    val myGames by vm.myGames.collectAsState()
    val customOpts by vm.customOptions.collectAsState()
    val outcomes by vm.lastApplyOutcomes.collectAsState()
    val restoreOutcome by vm.lastRestoreOutcome.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()

    var selectedProfile by remember(settings.selectedProfile) { mutableStateOf(settings.selectedProfile) }
    val shizukuReady = shizuku.status == ShizukuConnectionStatus.CONNECTED_READY
    val hasWriteSettings = permissions.find { it.id.name == "WRITE_SETTINGS" }?.isGranted == true
    val hasDnd = permissions.find { it.id.name == "DND_ACCESS" }?.isGranted == true

    val plan = remember(selectedProfile, shizukuReady, hasWriteSettings, hasDnd, customOpts, myGames) {
        OptimizationPlanner.buildPlan(
            profile = selectedProfile,
            targetPackage = myGames.firstOrNull()?.packageName,
            deviceInfo = vm.deviceInfo,
            shizukuReady = shizukuReady,
            hasWriteSettings = hasWriteSettings,
            hasDndAccess = hasDnd,
            customOptions = customOpts
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Optimization Engine",
            subtitle = "Supported, verified & 100% reversible settings",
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
                text = "No overclocking, no voltage tweaks, no fake FPS-cap unlocks. Original values are backed up in Room before any setting is applied.",
                accent = FpsColors.Cyan
            )

            // Profile selector cards
            PerformanceProfileType.entries.forEach { profile ->
                val accent = Color(profile.accentHex)
                val selected = selectedProfile == profile
                GlassCard(
                    accent = if (selected) accent else FpsColors.BorderSubtle,
                    onClick = { selectedProfile = profile },
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(profile.tagline, style = MaterialTheme.typography.bodySmall)
                        }
                        if (selected) StatusPill("SELECTED", accent)
                    }
                }
            }

            // Custom Mode Controls
            if (selectedProfile == PerformanceProfileType.CUSTOM) {
                GlassCard(accent = FpsColors.Violet) {
                    Text("Custom Mode Options", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))

                    Text("Preferred Refresh Rate", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.deviceInfo.supportedRefreshRatesHz.distinct().sorted().forEach { hz ->
                            FilterChip(
                                selected = customOpts.targetRefreshRateHz == hz,
                                onClick = { vm.saveCustomOptions(customOpts.copy(targetRefreshRateHz = hz)) },
                                label = { Text("${hz.toInt()}Hz") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reduce UI Animation Scales (0.5x)", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = customOpts.reduceAnimationScales,
                            onCheckedChange = { vm.saveCustomOptions(customOpts.copy(reduceAnimationScales = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Android Game Mode Hint", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = customOpts.applyGameModeHint,
                            onCheckedChange = { vm.saveCustomOptions(customOpts.copy(applyGameModeHint = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable DND During Session", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = customOpts.enableDndDuringSession,
                            onCheckedChange = { vm.saveCustomOptions(customOpts.copy(enableDndDuringSession = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Lock Auto-Brightness Off", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = customOpts.lockAutoBrightnessOff,
                            onCheckedChange = { vm.saveCustomOptions(customOpts.copy(lockAutoBrightnessOff = it)) }
                        )
                    }
                    val brightPct = customOpts.targetBrightnessPercent ?: 70
                    Text("Target Brightness: ${brightPct}% (toggle off if unset)", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = brightPct.toFloat(),
                        onValueChange = { vm.saveCustomOptions(customOpts.copy(targetBrightnessPercent = it.toInt())) },
                        valueRange = 20f..100f
                    )
                }
            }

            // Action preview list
            GlassCard(accent = FpsColors.Cyan) {
                Text("Planned Operations (${plan.actions.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                plan.actions.forEach { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(action.label, style = MaterialTheme.typography.titleSmall)
                            Text(action.explanation, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = if (action.isSupported) "READY" else "NEEDS PERM",
                            color = if (action.isSupported) FpsColors.Emerald else FpsColors.Amber
                        )
                    }
                }
                if (plan.unavailableNotes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    plan.unavailableNotes.forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.bodySmall, color = FpsColors.Amber)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { vm.applyProfile(selectedProfile) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(selectedProfile.accentHex),
                        contentColor = if (selectedProfile == PerformanceProfileType.PERFORMANCE) Color.White else Color.Black
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Apply ${selectedProfile.shortName}")
                }
                OutlinedButton(
                    onClick = { vm.restoreAllSettings() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Restore (${pendingRestores.size})")
                }
            }

            // Last execution outcomes
            if (outcomes.isNotEmpty()) {
                GlassCard(accent = FpsColors.Emerald) {
                    Text("Last Apply Verification", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    outcomes.forEach { o ->
                        Text(
                            "${if (o.success) "✓" else "✕"} ${o.action.label}: ${o.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (o.success) FpsColors.Emerald else FpsColors.Amber
                        )
                    }
                }
            }

            restoreOutcome?.let { ro ->
                GlassCard(accent = if (ro.failedCount == 0) FpsColors.Emerald else FpsColors.Crimson) {
                    Text(
                        "Restore Report: ${ro.restoredCount}/${ro.totalAttempted} restored (${ro.failedCount} failed)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    ro.details.forEach { d ->
                        Text("• $d", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
