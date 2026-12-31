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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.domain.model.PermissionId
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun ShizukuControlCenterScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val shizuku by vm.shizukuState.collectAsState()
    val logs by vm.operationLogs.collectAsState()
    val shizukuLogs = logs.filter { it.category == "SHIZUKU" }

    LaunchedEffect(Unit) { vm.refreshShizuku() }

    val statusColor = when (shizuku.status) {
        ShizukuConnectionStatus.CONNECTED_READY -> FpsColors.Emerald
        ShizukuConnectionStatus.RUNNING_UNAUTHORIZED,
        ShizukuConnectionStatus.CONNECTED_BINDING -> FpsColors.Amber
        else -> FpsColors.Crimson
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Shizuku Control Center",
            subtitle = "Official Shizuku API 13.1.5 · UserService (UID 2000)",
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
                text = "Shizuku provides ADB-shell (UID 2000) privileges without root — it is NOT root access. Privileged operations are strictly allowlisted and audited below.",
                accent = FpsColors.Cyan
            )

            // Status Overview Card
            GlassCard(accent = statusColor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Connection Status", style = MaterialTheme.typography.titleMedium)
                    StatusPill(label = shizuku.status.label, color = statusColor)
                }
                Spacer(Modifier.height(8.dp))
                Text("Installed: ${if (shizuku.isInstalled) "Yes" else "No"} · Binder Alive: ${if (shizuku.isBinderAlive) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                Text("Authorized: ${if (shizuku.hasPermission) "Yes" else "No"} · UserService Bound: ${if (shizuku.isUserServiceBound) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                Text("Identity: ${shizuku.identitySummary}", style = MaterialTheme.typography.bodySmall, color = FpsColors.Cyan)
                if (shizuku.shizukuVersion > 0) {
                    Text("Shizuku API Version: v${shizuku.shizukuVersion}", style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(10.dp))
                shizuku.lastOperationResult?.let { last ->
                    Text(
                        "Last Result: $last",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (shizuku.lastOperationSuccess == true) FpsColors.Emerald else FpsColors.Amber
                    )
                }
                shizuku.lastError?.let { err ->
                    Spacer(Modifier.height(4.dp))
                    Text("Error: $err", style = MaterialTheme.typography.bodySmall, color = FpsColors.Crimson)
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (shizuku.isBinderAlive && !shizuku.hasPermission) {
                                vm.requestShizukuPermission()
                            } else if (!shizuku.isBinderAlive && shizuku.isInstalled) {
                                vm.permissionIntent(PermissionId.SHIZUKU)?.let { runCatching { context.startActivity(it) } }
                            } else {
                                vm.refreshShizuku()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Cyan, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            when {
                                !shizuku.isInstalled -> "Refresh Status"
                                !shizuku.isBinderAlive -> "Open Shizuku"
                                !shizuku.hasPermission -> "Authorize"
                                else -> "Refresh"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = { vm.reconnectShizuku() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reconnect")
                    }
                }

                if (shizuku.status == ShizukuConnectionStatus.CONNECTED_READY) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.runShizukuTestIdentity() }, modifier = Modifier.weight(1f)) {
                            Text("Test `id`")
                        }
                        OutlinedButton(onClick = { vm.runShizukuThermalCheck() }, modifier = Modifier.weight(1f)) {
                            Text("Test Thermal")
                        }
                    }
                }
            }

            // Supported Operations
            Text("AVAILABLE SYSTEM OPERATIONS", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            shizuku.availableOperations.forEach { op ->
                GlassCard(accent = if (op.isSupported) FpsColors.Emerald else FpsColors.Amber, contentPadding = 12.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(op.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusPill(if (op.isReadOnly) "READ ONLY" else "REVERSIBLE", FpsColors.Cyan)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(op.explanation, style = MaterialTheme.typography.bodySmall)
                    Text(
                        op.commandPreview,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = FpsColors.TextMuted
                    )
                }
            }

            // Unsupported / Blocked Operations
            Text("UNSUPPORTED / BLOCKED OPERATIONS", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            shizuku.unsupportedOperations.forEach { op ->
                GlassCard(accent = FpsColors.Crimson, contentPadding = 12.dp) {
                    Text(op.title, style = MaterialTheme.typography.titleSmall, color = Color(0xFFFF8A80))
                    Text(op.explanation, style = MaterialTheme.typography.bodySmall)
                }
            }

            // Troubleshooting
            GlassCard(accent = FpsColors.Violet) {
                Text("Setup & Troubleshooting (Android 11–17 / ColorOS 17)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text("1. Install official Shizuku from Google Play or shizuku.rikka.app.", style = MaterialTheme.typography.bodySmall)
                Text("2. Enable Developer Options → Wireless Debugging (or connect USB ADB).", style = MaterialTheme.typography.bodySmall)
                Text("3. On Realme/ColorOS: disable 'Disable permission monitoring' if Developer Options resets Shizuku pairing.", style = MaterialTheme.typography.bodySmall)
                Text("4. Start Shizuku using Wireless Debugging pairing code (needs restart after every reboot on non-root phones).", style = MaterialTheme.typography.bodySmall)
                Text("5. Return here and tap Authorize → Approve official Shizuku prompt.", style = MaterialTheme.typography.bodySmall)
            }

            // Audit Log
            if (shizukuLogs.isNotEmpty()) {
                Text("RECENT AUDIT LOG (${shizukuLogs.size})", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
                shizukuLogs.take(15).forEach { log ->
                    GlassCard(
                        accent = if (log.success) FpsColors.Emerald else FpsColors.Crimson,
                        contentPadding = 10.dp
                    ) {
                        Text("${if (log.success) "✓" else "✕"} ${log.actionTitle}", style = MaterialTheme.typography.titleSmall)
                        Text(log.detail, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
