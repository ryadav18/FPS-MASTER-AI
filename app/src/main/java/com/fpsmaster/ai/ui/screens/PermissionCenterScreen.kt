package com.fpsmaster.ai.ui.screens

import android.Manifest
import android.os.Build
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.fpsmaster.ai.domain.model.PermissionId
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun PermissionCenterScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsState()
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { vm.refreshPermissions() }

    LaunchedEffect(Unit) { vm.refreshPermissions() }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Permission Center",
            subtitle = "Zero hidden permissions · No Accessibility or Device Admin",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.refreshPermissions() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = FpsColors.Cyan)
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
                text = "FPS MASTER AI intentionally avoids Accessibility Service, Device Administrator, and broad MANAGE_EXTERNAL_STORAGE access. Every permission below explains its exact purpose.",
                accent = FpsColors.Emerald
            )

            permissions.forEach { perm ->
                val accent = when {
                    perm.isGranted -> FpsColors.Emerald
                    perm.isMandatory -> FpsColors.Crimson
                    else -> FpsColors.Amber
                }
                GlassCard(accent = accent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(perm.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        StatusPill(
                            label = if (perm.isMandatory) "CORE" else "OPTIONAL",
                            color = if (perm.isMandatory) FpsColors.Crimson else FpsColors.Amber
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Status: ${perm.statusLabel}", style = MaterialTheme.typography.bodySmall, color = accent)
                    Spacer(Modifier.height(6.dp))
                    Text("Why: ${perm.whyNeeded}", style = MaterialTheme.typography.bodySmall)
                    Text("Depends on this: ${perm.dependentFeatures}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                    Text("Grant: ${perm.howToGrant}", style = MaterialTheme.typography.bodySmall, color = FpsColors.Cyan.copy(alpha = 0.85f))
                    Text("Revoke: ${perm.howToRevoke}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)

                    if (!perm.isGranted &&
                        perm.id != PermissionId.MEDIA_SAF_PICKER &&
                        perm.id != PermissionId.NETWORK_INTERNET
                    ) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                when (perm.id) {
                                    PermissionId.SHIZUKU -> vm.requestShizukuPermission()
                                    PermissionId.POST_NOTIFICATIONS -> {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    else -> {
                                        vm.permissionIntent(perm.id)?.let { runCatching { context.startActivity(it) } }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant / Configure")
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
