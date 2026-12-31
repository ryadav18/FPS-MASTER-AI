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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.model.OverlayEdge
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.TargetGameType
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
fun MyGamesScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val myGames by vm.myGames.collectAsState()
    val discovered by vm.discoveredApps.collectAsState()
    val sessions by vm.recentSessions.collectAsState()
    var searchQuery by remember { mutableStateOf("") }
    var showAllApps by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refreshInstalledGames() }

    val availableToAdd = discovered.filter { app ->
        !app.isAddedToMyGames &&
            (showAllApps || app.isCategoryGame || app.gameType != TargetGameType.OTHER) &&
            (searchQuery.isBlank() ||
                app.label.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true))
    }

    val dateFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "My Games",
            subtitle = "Verified installed package discovery",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.refreshInstalledGames() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = FpsColors.Cyan)
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HonestNoticeBanner(
                text = "Packages are discovered directly via Android PackageManager. BGMI (com.pubg.imobile) and BGMI AIR (com.krafton.bgmilite) are validated only if installed on your device.",
                accent = FpsColors.Cyan
            )

            // Added Games
            Text("CONFIGURED GAMES (${myGames.size})", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            if (myGames.isEmpty()) {
                GlassCard(accent = FpsColors.BorderSubtle) {
                    Text(
                        "No games added yet. Install BGMI or BGMI AIR (or toggle 'Show all apps' below) and tap Add.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                myGames.forEach { game ->
                    val currentProfile = runCatching { PerformanceProfileType.valueOf(game.profileType) }
                        .getOrDefault(PerformanceProfileType.BALANCED)
                    GlassCard(accent = Color(currentProfile.accentHex)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(game.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${game.packageName} · v${game.versionName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FpsColors.TextMuted
                                )
                            }
                            IconButton(onClick = { vm.removeGame(game.packageName) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = FpsColors.Crimson)
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Per-game Profile", style = MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                PerformanceProfileType.PERFORMANCE,
                                PerformanceProfileType.BALANCED,
                                PerformanceProfileType.BATTERY_SAVER
                            ).forEach { profile ->
                                FilterChip(
                                    selected = currentProfile == profile,
                                    onClick = { vm.updateGame(game.copy(profileType = profile.name)) },
                                    label = { Text(profile.shortName) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto Gaming Mode", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = game.autoActivate,
                                onCheckedChange = { vm.updateGame(game.copy(autoActivate = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Floating Panel (${game.preferredOverlayEdge})", style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = game.preferredOverlayEdge == OverlayEdge.LEFT.name,
                                    onClick = { vm.updateGame(game.copy(preferredOverlayEdge = OverlayEdge.LEFT.name)) },
                                    label = { Text("L") }
                                )
                                Spacer(Modifier.width(4.dp))
                                FilterChip(
                                    selected = game.preferredOverlayEdge == OverlayEdge.RIGHT.name,
                                    onClick = { vm.updateGame(game.copy(preferredOverlayEdge = OverlayEdge.RIGHT.name)) },
                                    label = { Text("R") }
                                )
                                Spacer(Modifier.width(6.dp))
                                Switch(
                                    checked = game.showFloatingPanel,
                                    onCheckedChange = { vm.updateGame(game.copy(showFloatingPanel = it)) }
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { vm.launchGame(game) },
                            colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Emerald, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Launch with ${currentProfile.shortName}")
                        }
                    }
                }
            }

            // Discover & Add Installed Games
            Spacer(Modifier.height(6.dp))
            Text("DISCOVER INSTALLED APPS", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search game or package name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !showAllApps,
                    onClick = { showAllApps = false },
                    label = { Text("Detected Games Only") }
                )
                Spacer(Modifier.width(8.dp))
                FilterChip(
                    selected = showAllApps,
                    onClick = { showAllApps = true },
                    label = { Text("All Installed Apps") }
                )
            }

            if (availableToAdd.isEmpty()) {
                GlassCard(accent = FpsColors.BorderSubtle) {
                    Text(
                        "No matching games found on this device. Install BGMI or BGMI AIR from Google Play and tap Refresh.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                availableToAdd.take(20).forEach { app ->
                    GlassCard(
                        accent = if (app.gameType != TargetGameType.OTHER) FpsColors.Emerald else FpsColors.Cyan,
                        contentPadding = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(app.label, style = MaterialTheme.typography.titleSmall)
                                    if (app.gameType != TargetGameType.OTHER) {
                                        Spacer(Modifier.width(6.dp))
                                        StatusPill(label = app.gameType.displayName, color = FpsColors.Emerald)
                                    }
                                }
                                Text(
                                    "${app.packageName} · v${app.versionName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FpsColors.TextMuted
                                )
                            }
                            OutlinedButton(onClick = { vm.addGame(app) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }
            }

            // Recent Gaming Sessions
            Spacer(Modifier.height(6.dp))
            Text("RECENT SESSIONS (${sessions.size})", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
            if (sessions.isEmpty()) {
                GlassCard(accent = FpsColors.BorderSubtle) {
                    Text("No sessions recorded yet.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                sessions.take(10).forEach { s ->
                    GlassCard(accent = FpsColors.Violet, contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${s.gameName} · ${s.profileUsed}", style = MaterialTheme.typography.titleSmall)
                            Text(dateFormat.format(Date(s.startedAtMs)), style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Avg FPS: ${s.avgFps?.let { "%.1f".format(it) } ?: "N/A"} · Peak Batt Temp: ${s.maxBatteryTempC?.let { "%.1f°C".format(it) } ?: "N/A"} · Avg RAM: ${s.avgRamUsedPercent?.let { "%.0f%%".format(it) } ?: "N/A"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        s.restoreSummary?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = FpsColors.Emerald)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
