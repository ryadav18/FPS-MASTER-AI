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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.model.OverlayEdge
import com.fpsmaster.ai.domain.model.PermissionId
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun FloatingPanelConfigScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val permissions by vm.permissions.collectAsState()
    val overlayGranted = permissions.find { it.id == PermissionId.OVERLAY }?.isGranted == true

    LaunchedEffect(Unit) { vm.refreshPermissions() }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Floating Gaming Panel",
            subtitle = "Edge-mounted transparent glass HUD",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(accent = if (settings.overlayEnabled) FpsColors.Emerald else FpsColors.Cyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Overlay Status", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = if (settings.overlayEnabled) "ACTIVE" else "STOPPED",
                        color = if (settings.overlayEnabled) FpsColors.Emerald else FpsColors.TextSecondary
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Display Over Other Apps: ${if (overlayGranted) "Granted" else "Not Granted"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (overlayGranted) FpsColors.Emerald else FpsColors.Amber
                )
                Spacer(Modifier.height(10.dp))

                if (!overlayGranted) {
                    Button(
                        onClick = {
                            vm.permissionIntent(PermissionId.OVERLAY)?.let { runCatching { context.startActivity(it) } }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Amber, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Display Over Other Apps")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.setOverlayEnabled(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Emerald, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) { Text("Launch Panel") }
                        OutlinedButton(
                            onClick = { vm.setOverlayEnabled(false) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Stop Panel") }
                    }
                }
            }

            GlassCard(accent = FpsColors.Cyan) {
                Text("Panel Position & Appearance", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("Docking Edge", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.overlayEdge == OverlayEdge.LEFT,
                        onClick = { vm.setOverlayEdge(OverlayEdge.LEFT) },
                        label = { Text("Left Edge") }
                    )
                    FilterChip(
                        selected = settings.overlayEdge == OverlayEdge.RIGHT,
                        onClick = { vm.setOverlayEdge(OverlayEdge.RIGHT) },
                        label = { Text("Right Edge") }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Glass Opacity: ${(settings.overlayAlpha * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.overlayAlpha,
                    onValueChange = { vm.setOverlayAlpha(it) },
                    valueRange = 0.45f..1.0f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-show when game opens", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = settings.overlayAutoShowOnGame, onCheckedChange = { vm.setOverlayAutoShow(it) })
                }
            }

            GlassCard(accent = FpsColors.Violet) {
                Text("Included Controls", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text("• Drag handle to reposition anywhere along the screen edge", style = MaterialTheme.typography.bodySmall)
                Text("• Live FPS (when Shizuku exposes frame timings), CPU, RAM, Temperature", style = MaterialTheme.typography.bodySmall)
                Text("• Gaming Auto Mode toggle & Performance / Balanced / Battery quick switch", style = MaterialTheme.typography.bodySmall)
                Text("• Screenshot shortcut (uses Shizuku screencap; honest guide otherwise)", style = MaterialTheme.typography.bodySmall)
                Text("• Screen Recording shortcut (launches OEM screen recorder if installed)", style = MaterialTheme.typography.bodySmall)
                Text("• Do Not Disturb toggle (requires optional DND Access)", style = MaterialTheme.typography.bodySmall)
                Text("• Quick Open App & Close Overlay buttons", style = MaterialTheme.typography.bodySmall)
            }

            HonestNoticeBanner(
                text = "Overlay avoids blocking center/trigger zones and uses spring collapse animation. It does not simulate touches, auto-aim, or modify game rendering.",
                accent = FpsColors.Cyan
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}
