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
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()
    val allSnapshots by vm.allSnapshots.collectAsState()
    val logs by vm.operationLogs.collectAsState()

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
                        val text = input.bufferedReader().readText()
                        vm.importProfilesJson(text)
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Settings & Safety",
            subtitle = "Restore snapshots · OEM transparency · Backup",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Core toggles
            GlassCard(accent = FpsColors.Cyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Gaming Mode", style = MaterialTheme.typography.titleSmall)
                        Text("Uses Usage Access to auto-detect added games", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoGamingModeEnabled, onCheckedChange = { vm.toggleAutoGamingMode(it) })
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Do Not Disturb", style = MaterialTheme.typography.titleSmall)
                        Text("Requires optional DND Access permission", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoDndEnabled, onCheckedChange = { vm.setAutoDnd(it) })
                }
            }

            // ColorOS / Android 17 Gaming Service Transparency
            HonestNoticeBanner(
                text = "OEM Gaming Service Limit (Realme P4 Power 5G · Android 17 / ColorOS 17): Android provides NO public API to replace ColorOS Games Space, HyperBoost, or Hyper Vision+ AI chip frame interpolation. You can keep ColorOS Games enabled alongside FPS MASTER AI, or disable individual OEM pop-ups manually in ColorOS Settings.",
                accent = FpsColors.Amber
            )

            // Restore & Safety Snapshots
            GlassCard(accent = if (pendingRestores.isNotEmpty()) FpsColors.Amber else FpsColors.Emerald) {
                Text("Restore & Safety Center", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Pending un-restored temporary settings: ${pendingRestores.size} · Total history: ${allSnapshots.size}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.restoreAllSettings() },
                    colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Emerald, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Restore All Temporary Settings Now")
                }
                if (pendingRestores.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    pendingRestores.forEach { snap ->
                        Text(
                            "• ${snap.settingKey}: applied=${snap.appliedValue}, original=${snap.originalValue ?: "unset"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FpsColors.Amber
                        )
                    }
                }
            }

            // SAF Export / Import (no broad storage permission!)
            GlassCard(accent = FpsColors.Violet) {
                Text("Profile Backup (Storage Access Framework)", style = MaterialTheme.typography.titleSmall)
                Text("Exports/imports non-secret preferences via Android's document picker. API keys are never exported.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch("fpsmaster_profile_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Export JSON") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Import JSON") }
                }
            }

            // Device details
            GlassCard(accent = FpsColors.BorderSubtle) {
                Text("Device & Build Info", style = MaterialTheme.typography.titleSmall)
                Text("Model: ${vm.deviceInfo.manufacturer} ${vm.deviceInfo.model}", style = MaterialTheme.typography.bodySmall)
                Text("Android: ${vm.deviceInfo.androidVersion} (API ${vm.deviceInfo.sdkInt})", style = MaterialTheme.typography.bodySmall)
                Text("SoC / Hardware: ${vm.deviceInfo.socHardware}", style = MaterialTheme.typography.bodySmall)
                Text("Display: ${vm.deviceInfo.screenResolution} · Max ${vm.deviceInfo.maxSupportedRefreshRateHz.toInt()}Hz", style = MaterialTheme.typography.bodySmall)
                Text("RAM: ${vm.deviceInfo.totalRamMb} MB · Cores: ${vm.deviceInfo.availableProcessors}", style = MaterialTheme.typography.bodySmall)
                Text("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.fillMaxWidth()) {
                    Text("Replay Transparent Permission Onboarding")
                }
            }

            if (logs.isNotEmpty()) {
                Text("SAFETY AUDIT LOG", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
                logs.take(10).forEach { log ->
                    GlassCard(
                        accent = if (log.success) FpsColors.Emerald else FpsColors.Crimson,
                        contentPadding = 10.dp
                    ) {
                        Text("[${log.category}] ${log.actionTitle}", style = MaterialTheme.typography.titleSmall)
                        Text(log.detail, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
