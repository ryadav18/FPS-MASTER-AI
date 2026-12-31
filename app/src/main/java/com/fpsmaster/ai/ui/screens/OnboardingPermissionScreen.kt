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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.fpsmaster.ai.ui.theme.FpsColors

/**
 * Step-by-step transparent permission onboarding explaining every permission
 * before opening the official Android system dialog or Settings page.
 */
@Composable
fun OnboardingPermissionScreen(
    vm: MainViewModel,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsState()
    var stepIndex by remember { mutableIntStateOf(0) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        vm.refreshPermissions()
    }

    LaunchedEffect(Unit) { vm.refreshPermissions() }

    val current = permissions.getOrNull(stepIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "FPS MASTER AI SETUP",
                style = MaterialTheme.typography.displaySmall,
                color = FpsColors.Cyan
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Step ${stepIndex + 1} of ${permissions.size} · Transparent Permission Review",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(16.dp))

            HonestNoticeBanner(
                text = "We never request permissions blindly or imitate Android dialogs. Review each permission below and skip any optional feature you don't need.",
                accent = FpsColors.Cyan
            )

            Spacer(Modifier.height(16.dp))

            if (current != null) {
                GlassCard(
                    accent = if (current.isGranted) FpsColors.Emerald else if (current.isMandatory) FpsColors.Crimson else FpsColors.Amber,
                    contentPadding = 18.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = if (current.isMandatory) "RECOMMENDED CORE" else "OPTIONAL",
                            color = if (current.isMandatory) FpsColors.Crimson else FpsColors.Amber
                        )
                        StatusPill(
                            label = current.statusLabel,
                            color = if (current.isGranted) FpsColors.Emerald else FpsColors.TextSecondary
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(text = current.name, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(10.dp))

                    Text("Why it is needed", style = MaterialTheme.typography.labelMedium, color = FpsColors.Cyan)
                    Text(current.whyNeeded, style = MaterialTheme.typography.bodyMedium)

                    Spacer(Modifier.height(10.dp))
                    Text("What the app will access / dependent features", style = MaterialTheme.typography.labelMedium, color = FpsColors.Cyan)
                    Text(current.dependentFeatures, style = MaterialTheme.typography.bodyMedium)

                    Spacer(Modifier.height(10.dp))
                    Text("What happens if denied", style = MaterialTheme.typography.labelMedium, color = FpsColors.Amber)
                    Text(
                        if (current.isMandatory) "Auto Gaming Mode or active session notifications cannot operate reliably; manual dashboard tools stay available."
                        else "Only this optional feature stays disabled — all other FPS MASTER AI features continue normally.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(10.dp))
                    Text("How to grant", style = MaterialTheme.typography.labelMedium, color = FpsColors.Emerald)
                    Text(current.howToGrant, style = MaterialTheme.typography.bodySmall)

                    Spacer(Modifier.height(8.dp))
                    Text("How to revoke", style = MaterialTheme.typography.labelMedium, color = FpsColors.TextMuted)
                    Text(current.howToRevoke, style = MaterialTheme.typography.bodySmall)

                    Spacer(Modifier.height(16.dp))

                    if (!current.isGranted &&
                        current.id != PermissionId.MEDIA_SAF_PICKER &&
                        current.id != PermissionId.NETWORK_INTERNET
                    ) {
                        Button(
                            onClick = {
                                when (current.id) {
                                    PermissionId.SHIZUKU -> {
                                        val launched = vm.permissionIntent(PermissionId.SHIZUKU)
                                        if (launched != null) {
                                            vm.requestShizukuPermission()
                                        }
                                    }
                                    PermissionId.POST_NOTIFICATIONS -> {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    else -> {
                                        vm.permissionIntent(current.id)?.let { intent ->
                                            runCatching { context.startActivity(intent) }
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Cyan, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Official System Prompt / Settings")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stepIndex > 0) {
                    OutlinedButton(
                        onClick = { stepIndex-- },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back")
                    }
                }
                Button(
                    onClick = {
                        vm.refreshPermissions()
                        if (stepIndex < permissions.lastIndex) {
                            stepIndex++
                        } else {
                            vm.completeOnboarding()
                            onFinish()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (stepIndex == permissions.lastIndex) FpsColors.Emerald else FpsColors.Crimson,
                        contentColor = if (stepIndex == permissions.lastIndex) Color.Black else Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (stepIndex == permissions.lastIndex) "Enter Dashboard" else "Next")
                }
            }
            TextButton(
                onClick = {
                    vm.completeOnboarding()
                    onFinish()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Skip for now (configure anytime in Permissions)", color = FpsColors.TextMuted)
            }
        }
    }
}
