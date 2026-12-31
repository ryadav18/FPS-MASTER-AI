package com.fpsmaster.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.CircularSpeedometerGauge
import com.fpsmaster.ai.ui.components.GamingFeatureTile
import com.fpsmaster.ai.ui.components.GaugeColors
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.navigation.Route
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun HomeDashboardScreen(
    vm: MainViewModel,
    onNavigate: (Route) -> Unit
) {
    val settings by vm.settings.collectAsState()
    val telemetry by vm.latestTelemetry.collectAsState()
    val shizuku by vm.shizukuState.collectAsState()
    val games by vm.myGames.collectAsState()
    val session by vm.activeSession.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()
    val apiKeyPreview by vm.apiKeyPreview.collectAsState()
    val permissions by vm.permissions.collectAsState()
    val primaryReport = vm.evaluatePrimaryGamingStatus()

    val shizukuColor = when (shizuku.status) {
        ShizukuConnectionStatus.CONNECTED_READY -> FpsColors.Emerald
        ShizukuConnectionStatus.RUNNING_UNAUTHORIZED,
        ShizukuConnectionStatus.CONNECTED_BINDING -> FpsColors.Amber
        else -> FpsColors.Crimson
    }
    val cpuLoad = telemetry.cpuUsagePercent.valueOrNull()
    val gpuLoad = telemetry.gpuUsagePercent.valueOrNull()
    val fpsVal = telemetry.fps.valueOrNull()
    val maxHz = telemetry.supportedRefreshRatesHz.maxOrNull() ?: 60f
    val grantedCount = permissions.count { it.isGranted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("FPS MASTER AI", style = MaterialTheme.typography.displaySmall)
                Text(
                    "${vm.deviceInfo.marketHint} · Android ${vm.deviceInfo.androidVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = FpsColors.Cyan.copy(alpha = 0.85f)
                )
            }
            StatusPill(
                label = if (shizuku.status == ShizukuConnectionStatus.CONNECTED_READY) "SHIZUKU ON" else "SHIZUKU OFF",
                color = shizukuColor
            )
        }

        Spacer(Modifier.height(10.dp))

        // Section 17 Primary Status Pill
        StatusPill(
            label = primaryReport.state.label,
            color = Color(primaryReport.state.colorHex)
        )

        Spacer(Modifier.height(12.dp))

        // Hero Live Command Card with 3 compact speedometer gauges
        GlassCard(accent = Color(settings.selectedProfile.accentHex), contentPadding = 14.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(settings.selectedProfile.accentHex), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (session.isActive) "SESSION: ${session.gameName}" else settings.selectedProfile.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusPill(
                    label = telemetry.refreshRateHz.formatOrNA { "${it.toInt()}Hz" }.replace("Not Available", "--Hz"),
                    color = FpsColors.Cyan
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                CircularSpeedometerGauge(
                    label = "CPU",
                    value = cpuLoad,
                    maxValue = 100f,
                    unit = "%",
                    accentColor = GaugeColors.forLoadPercent(cpuLoad),
                    size = 86.dp,
                    strokeWidth = 7.dp,
                    valueFontSize = 15.sp,
                    compact = true
                )
                CircularSpeedometerGauge(
                    label = "GPU",
                    value = gpuLoad,
                    maxValue = 100f,
                    unit = "%",
                    accentColor = GaugeColors.forLoadPercent(gpuLoad),
                    size = 86.dp,
                    strokeWidth = 7.dp,
                    valueFontSize = 15.sp,
                    compact = true
                )
                CircularSpeedometerGauge(
                    label = "FPS",
                    value = fpsVal,
                    maxValue = maxHz.coerceAtLeast(60f),
                    unit = "fps",
                    accentColor = GaugeColors.forFps(fpsVal, maxHz),
                    size = 86.dp,
                    strokeWidth = 7.dp,
                    valueFontSize = 15.sp,
                    compact = true
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto Gaming Mode", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "RAM ${telemetry.ramUsedPercent.formatOrNA { "%.0f%%".format(it) }} · Batt ${telemetry.batteryTempC.formatOrNA { "%.1f°C".format(it) }} · ${games.size} game(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = FpsColors.TextMuted
                    )
                }
                Switch(
                    checked = settings.autoGamingModeEnabled,
                    onCheckedChange = { vm.toggleAutoGamingMode(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = FpsColors.Emerald)
                )
            }
        }

        if (pendingRestores.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HonestNoticeBanner(
                text = "${pendingRestores.size} temporary setting snapshot(s) active. Open Settings to restore anytime.",
                accent = FpsColors.Amber
            )
        }

        Spacer(Modifier.height(14.dp))
        Text("CONTROL MODULES", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(10.dp))

        // 3-Column Icon Grid covering ALL 13 requested modules + Overlay, Permissions & Logs
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(Icons.Rounded.Bolt, "Gaming Mode", if (session.isActive) "Active" else "Control", FpsColors.Emerald, { onNavigate(Route.GAMING_MODE) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.Tune, "GFX Opt", "BGMI / AIR", FpsColors.Amber, { onNavigate(Route.GFX_CENTER) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.Speed, "Performance", "3 Gauges", FpsColors.Cyan, { onNavigate(Route.PERFORMANCE) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(Icons.Rounded.Memory, "CPU Control", "Read-Only", FpsColors.Violet, { onNavigate(Route.CPU_CONTROL) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.DeveloperBoard, "GPU Info", "EGL Probe", FpsColors.Crimson, { onNavigate(Route.GPU_INFO) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.DisplaySettings, "Display & Hz", "${maxHz.toInt()}Hz Max", FpsColors.Cyan, { onNavigate(Route.DISPLAY_REFRESH) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(Icons.Rounded.TouchApp, "Touch Opt", "Input Pad", FpsColors.Violet, { onNavigate(Route.TOUCH_OPT) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.NetworkCheck, "Network", "TCP Ping", Color(0xFF3B82F6), { onNavigate(Route.NETWORK_MONITOR) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.DeviceThermostat, "Temperature", telemetry.batteryTempC.formatOrNA { "%.0f°C".format(it) }.replace("Not Available", "Zones"), FpsColors.Amber, { onNavigate(Route.TEMP_MONITOR) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(Icons.Rounded.AutoAwesome, "AI Advisor", if (apiKeyPreview != null) "Cloud+Local" else "Offline AI", FpsColors.Violet, { onNavigate(Route.AI_ASSISTANT) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.Terminal, "Shizuku", if (shizuku.isUserServiceBound) "Ready" else "Setup", shizukuColor, { onNavigate(Route.SHIZUKU) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.SportsEsports, "Game Library", "${games.size} Added", FpsColors.Emerald, { onNavigate(Route.MY_GAMES) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(Icons.Rounded.Dashboard, "Floating HUD", if (settings.overlayEnabled) "ON" else "Edge Pill", FpsColors.Cyan, { onNavigate(Route.OVERLAY) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.GraphicEq, "Profiles", settings.selectedProfile.shortName, Color(settings.selectedProfile.accentHex), { onNavigate(Route.PROFILES) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.Security, "Permissions", "$grantedCount/${permissions.size}", if (grantedCount >= 3) FpsColors.Emerald else FpsColors.Amber, { onNavigate(Route.PERMISSIONS) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(Icons.Rounded.ReceiptLong, "System Log", "Audit Trail", FpsColors.TextSecondary, { onNavigate(Route.SYSTEM_LOG) }, Modifier.weight(1f))
                GamingFeatureTile(Icons.Rounded.Settings, "Settings", "Primary Hub", FpsColors.Cyan, { onNavigate(Route.SETTINGS) }, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(14.dp))
        HonestNoticeBanner(
            text = "Real APIs only: Zero fake FPS/GPU data, zero game file edits, zero overclocking claims.",
            accent = FpsColors.Cyan
        )
        Spacer(Modifier.height(20.dp))
    }
}
