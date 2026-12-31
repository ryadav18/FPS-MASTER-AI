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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
fun SystemOpsLogScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val logs by vm.operationLogs.collectAsState()
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "System Operations Log",
            subtitle = "Full audit trail — failures are never hidden",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { vm.clearOperationLogs() }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear logs", tint = FpsColors.TextMuted)
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HonestNoticeBanner(
                text = "Every privileged command, setting change, verification check, and restore operation is recorded here with its previous and new value.",
                accent = FpsColors.Cyan
            )

            if (logs.isEmpty()) {
                GlassCard(accent = FpsColors.BorderSubtle) {
                    Text("No system operations recorded yet.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                logs.forEach { log ->
                    val accent = if (log.success) FpsColors.Emerald else FpsColors.Crimson
                    GlassCard(accent = accent, contentPadding = 12.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.actionTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusPill(if (log.success) "OK" else "FAILED", accent)
                        }
                        Text(
                            "${fmt.format(Date(log.timestampMs))} · Category: ${log.category} · Perm: ${log.permissionStatus}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = FpsColors.TextMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(log.detail, style = MaterialTheme.typography.bodySmall)
                        if (log.previousValue != null || log.newValue != null) {
                            Text(
                                "Prev: ${log.previousValue ?: "unset"} → New: ${log.newValue ?: "unset"}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = FpsColors.Cyan
                            )
                        }
                        log.errorInfo?.let { err ->
                            Text("Error: $err", style = MaterialTheme.typography.bodySmall, color = FpsColors.Crimson)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
