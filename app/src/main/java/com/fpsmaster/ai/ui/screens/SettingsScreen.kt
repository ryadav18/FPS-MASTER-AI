package com.fpsmaster.ai.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.BuildConfig
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenSystemLog: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()
    val allSnapshots by vm.allSnapshots.collectAsState()
    val primaryReport = vm.evaluatePrimaryGamingStatus()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val jsonText = vm.exportProfilesJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        vm.importProfilesJson(input.bufferedReader().readText())
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Settings & Primary Hub",
            subtitle = "Primary Gaming Control · Restore · Backup",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 17: SET AS PRIMARY GAMING APP
            GlassCard(accent = Color(primaryReport.state.colorHex)) {
                Text("PRIMARY DEFAULT GAMING CONTROL CENTER", style = MaterialTheme.typography.labelSmall, color = FpsColors.TextMuted)
                Spacer(Modifier.height(6.dp))
                StatusPill(primaryReport.state.label, Color(primaryReport.state.colorHex))
                Spacer(Modifier.height(6.dp))
                Text(primaryReport.state.explanation, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text(primaryReport.differenceExplanation, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Set as Primary Gaming App", style = MaterialTheme.typography.titleSmall)
                        Text("Uses FPS MASTER AI as your central dashboard & session hub", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = settings.primaryGamingConfigured,
                        onCheckedChange = { vm.setPrimaryGamingConfigured(it) }
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Avoid Duplicate Overlays", style = MaterialTheme.typography.bodySmall)
                        Text("Guides coexistence with Realme / ColorOS sidebar", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                    }
                    Switch(checked = settings.avoidDuplicateOverlay, onCheckedChange = { vm.setAvoidDuplicateOverlay(it) })
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Respect OEM Performance Profile", style = MaterialTheme.typography.bodySmall)
                        Text("Never force-disable ColorOS / GT Mode services", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                    }
                    Switch(checked = settings.respectOemProfile, onCheckedChange = { vm.setRespectOemProfile(it) })
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "System GameManager API: ${if (primaryReport.systemGameManagerAvailable) "Present" else "Unavailable"} · " +
                        "Can replace OEM Game Assistant? No (Android/ColorOS restriction)",
                    style = MaterialTheme.typography.bodySmall,
                    color = FpsColors.Cyan
                )
                primaryReport.detectedOemServices.forEach { oem ->
                    Text("• Detected OEM service: ${oem.displayName} (${oem.packageName})", style = MaterialTheme.typography.bodySmall, color = FpsColors.Amber)
                }
                primaryReport.compatibilityNotes.forEach { n ->
                    Text("• $n", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                }

                if (primaryReport.defaultAppsSettingsAvailable) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { runCatching { context.startActivity(vm.openDefaultAppsSettings()) } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Android Default Apps Settings") }
                }
            }

            // Core Automation
            GlassCard(accent = FpsColors.Cyan) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Gaming Mode", style = MaterialTheme.typography.titleSmall)
                        Text("Uses Usage Access to auto-detect BGMI & BGMI AIR", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoGamingModeEnabled, onCheckedChange = { vm.toggleAutoGamingMode(it) })
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Do Not Disturb", style = MaterialTheme.typography.titleSmall)
                        Text("Optional DND Access required", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoDndEnabled, onCheckedChange = { vm.setAutoDnd(it) })
                }
            }

            // Restore & Safety Center
            GlassCard(accent = if (pendingRestores.isNotEmpty()) FpsColors.Amber else FpsColors.Emerald) {
                Text("Restore & Safety Center", style = MaterialTheme.typography.titleMedium)
                Text("Pending: ${pendingRestores.size} · Snapshot history: ${allSnapshots.size}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.restoreAllSettings() },
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Emerald, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) { Text("Restore All") }
                    OutlinedButton(onClick = onOpenSystemLog, modifier = Modifier.weight(1f)) {
                        Text("Operations Log")
                    }
                }
                pendingRestores.forEach { snap ->
                    Text(
                        "• ${snap.settingKey}: applied=${snap.appliedValue}, original=${snap.originalValue ?: "unset"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FpsColors.Amber
                    )
                }
            }

            // SAF JSON Backup
            GlassCard(accent = FpsColors.Violet) {
                Text("Profile Backup (Storage Access Framework)", style = MaterialTheme.typography.titleSmall)
                Text("Exports/imports non-secret preferences only. API keys are never included.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportLauncher.launch("fpsmaster_v2_backup.json") }, modifier = Modifier.weight(1f)) { Text("Export JSON") }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.weight(1f)) { Text("Import JSON") }
                }
            }

            // Device & Version
            GlassCard(accent = FpsColors.BorderSubtle) {
                Text("Device & Build Info", style = MaterialTheme.typography.titleSmall)
                Text("Model: ${vm.deviceInfo.manufacturer} ${vm.deviceInfo.model}", style = MaterialTheme.typography.bodySmall)
                Text("Android: ${vm.deviceInfo.androidVersion} (API ${vm.deviceInfo.sdkInt})", style = MaterialTheme.typography.bodySmall)
                Text("SoC: ${vm.deviceInfo.socHardware}", style = MaterialTheme.typography.bodySmall)
                Text("Display: ${vm.deviceInfo.screenResolution} · Max ${vm.deviceInfo.maxSupportedRefreshRateHz.toInt()}Hz", style = MaterialTheme.typography.bodySmall)
                Text("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.fillMaxWidth()) {
                    Text("Replay Permission Setup Wizard")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
