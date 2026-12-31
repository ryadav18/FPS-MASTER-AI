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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun NetworkMonitorScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val net by vm.networkMetrics.collectAsState()
    val testing by vm.networkTesting.collectAsState()
    var targetHost by remember { mutableStateOf("1.1.1.1") }

    LaunchedEffect(Unit) { vm.refreshNetworkStatus() }

    val gradeColor = when {
        !net.connected -> FpsColors.Crimson
        net.stabilityLabel.startsWith("Excellent") -> FpsColors.Emerald
        net.stabilityLabel.startsWith("Good") -> FpsColors.Cyan
        net.stabilityLabel.startsWith("Fair") -> FpsColors.Amber
        net.stabilityLabel.startsWith("Poor") || net.stabilityLabel.startsWith("Unreachable") -> FpsColors.Crimson
        else -> FpsColors.TextSecondary
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Network Monitor",
            subtitle = "Real ConnectivityManager status & TCP RTT test",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(accent = gradeColor) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(net.transportLabel, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            if (net.isValidated) "Internet Validated" else if (net.connected) "Connected (No validation)" else "Offline",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    StatusPill(net.stabilityLabel, gradeColor)
                }

                Spacer(Modifier.height(10.dp))
                NetRow("Reported Down / Up Link", "${net.downstreamKbps?.div(1000) ?: "N/A"} / ${net.upstreamKbps?.div(1000) ?: "N/A"} Mbps")
                NetRow("Wi-Fi Signal (RSSI)", net.wifiRssiDbm?.let { "$it dBm" } ?: "Not Available")
                NetRow("Wi-Fi Link Speed", net.wifiLinkSpeedMbps?.let { "$it Mbps" } ?: "Not Available")
            }

            GlassCard(accent = FpsColors.Cyan) {
                Text("Live TCP Latency & Jitter Test", style = MaterialTheme.typography.titleMedium)
                Text("Sends 5 real TCP handshake probes over HTTPS (port 443). Note: Actual BGMI game-server ping depends on Krafton regional routing.", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1.1.1.1" to "Cloudflare", "8.8.8.8" to "Google DNS", "9.9.9.9" to "Quad9").forEach { (ip, label) ->
                        FilterChip(
                            selected = targetHost == ip,
                            onClick = { targetHost = ip },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { vm.runNetworkPingTest(targetHost) },
                    enabled = !testing,
                    colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Cyan, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp, color = Color.Black)
                    } else {
                        Text("Run Ping Test ($targetHost)")
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    PingStat("AVG RTT", net.pingAvgMs?.let { "%.1f ms".format(it) } ?: "N/A", FpsColors.Cyan)
                    PingStat("MIN/MAX", if (net.pingMinMs != null && net.pingMaxMs != null) "%.0f/%.0f".format(net.pingMinMs, net.pingMaxMs) else "N/A", FpsColors.Emerald)
                    PingStat("JITTER", net.jitterMs?.let { "%.1f ms".format(it) } ?: "N/A", FpsColors.Amber)
                    PingStat("LOSS", net.packetLossPct?.let { "%.0f%%".format(it) } ?: "N/A", FpsColors.Crimson)
                }
            }

            HonestNoticeBanner(
                text = "FPS MASTER AI never alters system DNS, Wi-Fi sleep flags, or VPN routing silently.",
                accent = FpsColors.Cyan
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun NetRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PingStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 9.sp, color = FpsColors.TextMuted, fontWeight = FontWeight.Bold)
        Text(value, fontSize = 13.sp, color = color, fontWeight = FontWeight.Black)
    }
}
