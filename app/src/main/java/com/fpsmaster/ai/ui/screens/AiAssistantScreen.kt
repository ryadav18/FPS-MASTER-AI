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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fpsmaster.ai.domain.engine.TelemetryAnalyzer
import com.fpsmaster.ai.domain.model.BottleneckSeverity
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.StatusPill
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun AiAssistantScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val settings by vm.settings.collectAsState()
    val report by vm.aiReport.collectAsState()
    val messages by vm.aiMessages.collectAsState()
    val busy by vm.aiBusy.collectAsState()
    val apiKeyPreview by vm.apiKeyPreview.collectAsState()
    val sessions by vm.recentSessions.collectAsState()

    var input by remember { mutableStateOf("") }
    var showKeyDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "AI Gaming Assistant",
            subtitle = if (apiKeyPreview != null) "Cloud API (Keystore) + Offline Engine" else "Offline Telemetry Diagnostics",
            onBack = onBack,
            trailing = {
                Row {
                    IconButton(onClick = { showKeyDialog = true }) {
                        Icon(Icons.Rounded.Key, contentDescription = "API Key Settings", tint = FpsColors.Cyan)
                    }
                    IconButton(onClick = { vm.clearAiChat() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Chat", tint = FpsColors.TextMuted)
                    }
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
                text = "AI gives telemetry-based recommendations ONLY — it never modifies system or game settings directly, and refuses cheating requests (aimbot, recoil, ESP, memory hacks).",
                accent = FpsColors.Violet
            )

            // Quick Actions Card
            GlassCard(accent = FpsColors.Violet) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Response Language: ${if (settings.hinglishResponses) "Hinglish" else "English"}", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = settings.hinglishResponses, onCheckedChange = { vm.setHinglish(it) })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.runLocalAiAnalysis() },
                        colors = ButtonDefaults.buttonColors(containerColor = FpsColors.Violet),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Analyze Telemetry")
                    }
                    OutlinedButton(
                        onClick = {
                            vm.sendAiMessage(
                                if (settings.hinglishResponses) "Meri recent performance aur thermal drops ka reason explain karo aur BGMI GFX settings recommend karo."
                                else "Explain my current performance bottlenecks, thermal risk, and recommend safe BGMI GFX settings."
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ask Advisor")
                    }
                }
            }

            // Local Analysis Report
            report?.let { r ->
                GlassCard(accent = FpsColors.Cyan) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Telemetry Diagnosis", style = MaterialTheme.typography.titleMedium)
                        StatusPill("PRESET: ${r.suggestedPreset.displayName}", FpsColors.Emerald)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(r.summary, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    r.findings.forEach { f ->
                        val c = when (f.severity) {
                            BottleneckSeverity.CRITICAL -> FpsColors.Crimson
                            BottleneckSeverity.WARNING -> FpsColors.Amber
                            BottleneckSeverity.GOOD -> FpsColors.Emerald
                            BottleneckSeverity.INFO -> FpsColors.Cyan
                        }
                        Text("• ${f.title}", style = MaterialTheme.typography.titleSmall, color = c)
                        Text(f.explanation, style = MaterialTheme.typography.bodySmall)
                        Text("→ ${f.recommendation}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                        Spacer(Modifier.height(4.dp))
                    }
                    if (r.dataLimitations.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Data Limitations:", style = MaterialTheme.typography.labelSmall, color = FpsColors.Amber)
                        r.dataLimitations.forEach { lim ->
                            Text("- $lim", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                        }
                    }
                }
            }

            // Session comparison when 2+ sessions exist
            if (sessions.size >= 2) {
                val comp = remember(sessions) { TelemetryAnalyzer.compareSessions(sessions[0], sessions[1]) }
                GlassCard(accent = FpsColors.Amber, contentPadding = 12.dp) {
                    Text("Latest Session Comparison", style = MaterialTheme.typography.titleSmall)
                    Text(comp.summary, style = MaterialTheme.typography.bodySmall)
                    Text("FPS: ${comp.avgFpsDelta} · Temp: ${comp.maxTempDelta} · RAM: ${comp.avgRamDelta}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                }
            }

            // Chat History
            messages.forEach { msg ->
                val isUser = msg.role == "user"
                GlassCard(
                    accent = if (isUser) FpsColors.Cyan else FpsColors.Violet,
                    contentPadding = 12.dp
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isUser) "You" else "FPS MASTER AI", style = MaterialTheme.typography.labelMedium, color = if (isUser) FpsColors.Cyan else FpsColors.Violet)
                        if (!isUser) {
                            StatusPill(if (msg.mode == "api") "CLOUD API" else "LOCAL", FpsColors.TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), color = FpsColors.Violet, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Analyzing telemetry…", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Prompt input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Ask in English or Hinglish…") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3
                )
                IconButton(
                    onClick = {
                        val text = input
                        input = ""
                        vm.sendAiMessage(text)
                    },
                    enabled = input.isNotBlank() && !busy
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = FpsColors.Cyan)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showKeyDialog) {
        var provider by remember { mutableStateOf(settings.aiProvider) }
        var endpoint by remember { mutableStateOf(settings.aiEndpointUrl) }
        var model by remember { mutableStateOf(settings.aiModelName) }
        var keyDraft by remember { mutableStateOf("") }
        var showAdvanced by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            containerColor = FpsColors.CarbonSurface,
            title = { Text("AI API Key (Keystore Vault)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pick a provider and paste your API key — no backend URL required. Encrypted locally with Android Keystore AES-256-GCM; never logged.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (apiKeyPreview != null) {
                        Text("Saved key: $apiKeyPreview", style = MaterialTheme.typography.bodySmall, color = FpsColors.Emerald)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = provider == "gemini" && endpoint.contains("googleapis"),
                            onClick = {
                                provider = "gemini"
                                endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
                                model = "gemini-2.5-flash"
                            },
                            label = { Text("Gemini") }
                        )
                        FilterChip(
                            selected = provider == "openai_compatible" && endpoint.contains("openai"),
                            onClick = {
                                provider = "openai_compatible"
                                endpoint = "https://api.openai.com/v1/chat/completions"
                                model = "gpt-4o-mini"
                            },
                            label = { Text("OpenAI") }
                        )
                        FilterChip(
                            selected = provider == "openai_compatible" && endpoint.contains("groq"),
                            onClick = {
                                provider = "openai_compatible"
                                endpoint = "https://api.groq.com/openai/v1/chat/completions"
                                model = "llama-3.3-70b-versatile"
                            },
                            label = { Text("Groq") }
                        )
                    }
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text("Paste API Key (blank keeps existing)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Text(if (showAdvanced) "Hide Advanced Settings" else "Advanced Endpoint / Model")
                    }
                    if (showAdvanced) {
                        OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("HTTPS Endpoint") }, singleLine = true)
                        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model Name") }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.saveAiSettings(provider, endpoint, model, keyDraft)
                    showKeyDialog = false
                }) { Text("Save Securely") }
            },
            dismissButton = {
                Row {
                    if (apiKeyPreview != null) {
                        TextButton(onClick = {
                            vm.clearApiKey()
                            showKeyDialog = false
                        }) { Text("Clear Key", color = FpsColors.Crimson) }
                    }
                    TextButton(onClick = { showKeyDialog = false }) { Text("Cancel") }
                }
            }
        )
    }
}
