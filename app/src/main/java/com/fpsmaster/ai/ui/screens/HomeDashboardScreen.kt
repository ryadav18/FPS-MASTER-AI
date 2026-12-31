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
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GamingFeatureTile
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
    val permissions by vm.permissions.collectAsState()
    val pendingRestores by vm.pendingRestores.collectAsState()
    val apiKeyPreview by vm.apiKeyPreview.collectAsState()

    val shizukuColor = when (shizuku.status) {
        ShizukuConnectionStatus.CONNECTED_READY -> FpsColors.Emerald
        ShizukuConnectionStatus.RUNNING_UNAUTHORIZED,
        ShizukuConnectionStatus.CONNECTED_BINDING -> FpsColors.Amber
        else -> FpsColors.Crimson
    }

    val grantedCount = permissions.count { it.isGranted }
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Brand Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "FPS MASTER AI",
                    style = MaterialTheme.typography.displaySmall,
                    color = FpsColors.TextPrimary
                )
                Text(
                    text = "${vm.deviceInfo.marketHint} · Android ${vm.deviceInfo.androidVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = FpsColors.Cyan.copy(alpha = 0.85f)
                )
            }
            StatusPill(
                label = if (shizuku.status == ShizukuConnectionStatus.CONNECTED_READY) "SHIZUKU ON" else "SHIZUKU OFF",
                color = shizukuColor
            )
        }

        Spacer(Modifier.height(14.dp))

        // Live Performance Overview Hero Card
        GlassCard(accent = Color(settings.selectedProfile.accentHex), contentPadding = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = Color(settings.selectedProfile.accentHex),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (session.isActive) "SESSION: ${session.gameName}" else settings.selectedProfile.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusPill(
                    label = if (session.isActive) "ACTIVE" else "${telemetry.refreshRateHz.formatOrNA { "${it.toInt()}Hz" }}",
                    color = if (session.isActive) FpsColors.Emerald else FpsColors.Cyan
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HeroStat(
                    label = "LIVE FPS",
                    value = telemetry.fps.formatOrNA { "%.0f".format(it) }.replace("Not Available", "N/A"),
                    color = FpsColors.Cyan,
                    modifier = Modifier.weight(1f)
                )
                HeroStat(
                    label = "RAM USED",
                    value = telemetry.ramUsedPercent.formatOrNA { "%.0f%%".format(it) }.replace("Not Available", "N/A"),
                    color = FpsColors.Emerald,
                    modifier = Modifier.weight(1f)
                )
                HeroStat(
                    label = "BATT TEMP",
                    value = telemetry.batteryTempC.formatOrNA { "%.1f°C".format(it) }.replace("Not Available", "N/A"),
                    color = FpsColors.Amber,
                    modifier = Modifier.weight(1f)
                )
                HeroStat(
                    label = "BATTERY",
                    value = telemetry.batteryPercent.formatOrNA { "$it%" }.replace("Not Available", "N/A"),
                    color = FpsColors.Violet,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            // Auto Gaming Mode Quick Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto Gaming Mode",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Auto-detects ${games.size} added game(s) & restores on exit",
                        style = MaterialTheme.typography.bodySmall,
                        color = FpsColors.TextMuted
                    )
                }
                Switch(
                    checked = settings.autoGamingModeEnabled,
                    onCheckedChange = { vm.toggleAutoGamingMode(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = FpsColors.Emerald
                    )
                )
            }
        }

        if (pendingRestores.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HonestNoticeBanner(
                text = "${pendingRestores.size} temporary system setting snapshot(s) are currently active. Tap Settings & Restore to inspect or revert.",
                accent = FpsColors.Amber
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "COMMAND MODULES",
            style = MaterialTheme.typography.labelMedium,
            color = FpsColors.TextMuted,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(10.dp))

        // 3x3 Icon Gaming Feature Grid
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(
                    icon = Icons.Rounded.Speed,
                    label = "FPS Monitor",
                    statusText = telemetry.fps.formatOrNA { "%.0f FPS".format(it) }.replace("Not Available", "Telemetry"),
                    accent = FpsColors.Cyan,
                    onClick = { onNavigate(Route.PERFORMANCE) },
                    modifier = Modifier.weight(1f)
                )
                GamingFeatureTile(
                    icon = Icons.Rounded.SportsEsports,
                    label = "My Games",
                    statusText = "${games.size} Configured",
                    accent = FpsColors.Emerald,
                    onClick = { onNavigate(Route.MY_GAMES) },
                    modifier = Modifier.weight(1f)
                )
                GamingFeatureTile(
                    icon = Icons.Rounded.Memory,
                    label = "Profiles",
                    statusText = settings.selectedProfile.shortName,
                    accent = FpsColors.Crimson,
                    onClick = { onNavigate(Route.PROFILES) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(
                    icon = Icons.Rounded.Tune,
                    label = "GFX Center",
                    statusText = "BGMI / AIR",
                    accent = FpsColors.Amber,
                    onClick = { onNavigate(Route.GFX_CENTER) },
                    modifier = Modifier.weight(1f)
                )
                GamingFeatureTile(
                    icon = Icons.Rounded.Terminal,
                    label = "Shizuku Hub",
                    statusText = if (shizuku.isUserServiceBound) "Ready" else "Setup",
                    accent = shizukuColor,
                    onClick = { onNavigate(Route.SHIZUKU) },
                    modifier = Modifier.weight(1f)
                )
                GamingFeatureTile(
                    icon = Icons.Rounded.Dashboard,
                    label = "Floating Panel",
                    statusText = if (settings.overlayEnabled) "Overlay ON" else "Edge HUD",
                    accent = FpsColors.Cyan,
                    onClick = { onNavigate(Route.OVERLAY) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamingFeatureTile(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "AI Assistant",
                    statusText = if (apiKeyPreview != null) "Cloud + Local" else "Offline AI",
                    accent = FpsColors.Violet,
                    onClick = { onNavigate(Route.AI_ASSISTANT) },
                    modifier = Modifier.weight(1f)
                )
                GamingFeatureTile(
                    icon = Icons.Rounded.Security,
                    label = "Permissions",
                    statusText = "$grantedCount/${permissions.size} Ready",
                    accent = if (grantedCount >= 3) FpsColors.Emerald else FpsColors.Amber,
                    onClick = { onNavigate(Route.PERMISSIONS) },
                    modifier = Modifier.weight(1f)
                )
                GamingFeatureTile(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    statusText = if (pendingRestores.isNotEmpty()) "${pendingRestores.size} Pending" else "Safety OK",
                    accent = FpsColors.TextSecondary,
                    onClick = { onNavigate(Route.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        HonestNoticeBanner(
            text = "Transparency: No fake FPS/GPU boosts, no game file injection, no CPU/GPU overclock claims. ColorOS HyperBoost / Hyper Vision+ remain OEM-managed.",
            accent = FpsColors.Cyan
        )

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HeroStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = FpsColors.TextMuted,
            letterSpacing = 0.6.sp
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            color = color
        )
    }
}
