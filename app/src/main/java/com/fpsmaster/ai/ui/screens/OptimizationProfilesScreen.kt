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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val history by vm.profileHistory.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()

    var selectedProfile by remember(settings.selectedProfile) { mutableStateOf(settings.selectedProfile) }
    val shizukuReady = shizuku.status == ShizukuConnectionStatus.CONNECTED_READY
    val hasWrite = permissions.find { it.id.name == "WRITE_SETTINGS" }?.isGranted == true
    val hasDnd = permissions.find { it.id.name == "DND_ACCESS" }?.isGranted == true
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    val plan = remember(selectedProfile, shizukuReady, hasWrite, hasDnd, customOpts, myGames) {
        OptimizationPlanner.buildPlan(
            profile = selectedProfile,
            targetPackage = myGames.firstOrNull()?.packageName,
            deviceInfo = vm.deviceInfo,
            shizukuReady = shizukuReady,
            hasWriteSettings = hasWrite,
            hasDndAccess = hasDnd,
            customOptions = customOpts
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Profile Manager",
            subtitle = "5 reversible profiles · History tracked",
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
                text = "Balanced, Performance, High Performance, Battery Saver & Custom. Original OS values are backed up and restored automatically on game exit.",
                accent = FpsColors.Cyan
            )

            PerformanceProfileType.entries.forEach { profile ->
                val accent = Color(profile.accentHex)
                val selected = selectedProfile == profile
                GlassCard(accent = if (selected) accent else FpsColors.BorderSubtle, onClick = { selectedProfile = profile }, contentPadding = 12.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(profile.tagline, style = MaterialTheme.typography.bodySmall)
                        }
                        if (selected) StatusPill("SELECTED", accent)
                    }
                }
            }

            if (selectedProfile == PerformanceProfileType.CUSTOM || selectedProfile == PerformanceProfileType.HIGH_PERFORMANCE) {
                GlassCard(accent = FpsColors.Violet) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Editable Profile Settings", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = { vm.resetProfileDefaults() }) { Text("Defaults") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.deviceInfo.supportedRefreshRatesHz.distinct().sorted().forEach { hz ->
                            FilterChip(selected = customOpts.targetRefreshRateHz == hz, onClick = { vm.saveCustomOptions(customOpts.copy(targetRefreshRateHz = hz)) }, label = { Text("${hz.toInt()}Hz") })
                        }
                    }
                    Text("Optional Per-App Render Scale (Shizuku)", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(null to "Native", 0.9f to "90%", 0.85f to "85%", 0.75f to "75%").forEach { (r, label) ->
                            FilterChip(selected = customOpts.downscaleRatio == r, onClick = { vm.saveCustomOptions(customOpts.copy(downscaleRatio = r)) }, label = { Text(label) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Reduce UI Animation Scales (0.5x)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = customOpts.reduceAnimationScales, onCheckedChange = { vm.saveCustomOptions(customOpts.copy(reduceAnimationScales = it)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto Do Not Disturb", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = customOpts.enableDndDuringSession, onCheckedChange = { vm.saveCustomOptions(customOpts.copy(enableDndDuringSession = it)) })
                    }
                    val bright = customOpts.targetBrightnessPercent ?: 75
                    Text("Brightness Target: $bright%", style = MaterialTheme.typography.bodySmall)
                    Slider(value = bright.toFloat(), onValueChange = { vm.saveCustomOptions(customOpts.copy(targetBrightnessPercent = it.toInt())) }, valueRange = 20f..100f)
                }
            }

            GlassCard(accent = FpsColors.Cyan) {
                Text("Preview Actions (${plan.actions.size})", style = MaterialTheme.typography.titleSmall)
                plan.actions.forEach { a ->
                    Text("${if (a.isSupported) "✓" else "!"} ${a.label} — ${a.statusNote}", style = MaterialTheme.typography.bodySmall, color = if (a.isSupported) FpsColors.Emerald else FpsColors.Amber)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { vm.applyProfile(selectedProfile) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(selectedProfile.accentHex), contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) { Text("Apply ${selectedProfile.shortName}") }
                OutlinedButton(onClick = { vm.restoreAllSettings() }, modifier = Modifier.weight(1f)) {
                    Text("Restore (${pendingRestores.size})")
                }
            }

            if (outcomes.isNotEmpty()) {
                GlassCard(accent = FpsColors.Emerald) {
                    Text("Last Execution Verification", style = MaterialTheme.typography.titleSmall)
                    outcomes.forEach { o ->
                        Text("${if (o.success) "✓" else "✕"} ${o.action.label}: ${o.message}", style = MaterialTheme.typography.bodySmall, color = if (o.success) FpsColors.Emerald else FpsColors.Amber)
                    }
                }
            }

            if (history.isNotEmpty()) {
                Text("PROFILE HISTORY (${history.size})", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
                history.take(10).forEach { h ->
                    GlassCard(accent = FpsColors.BorderSubtle, contentPadding = 10.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(h.profileType, style = MaterialTheme.typography.titleSmall)
                            Text(fmt.format(Date(h.appliedAtMs)), style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                        }
                        Text("${h.summary}${h.targetPackage?.let { " · $it" } ?: ""}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
