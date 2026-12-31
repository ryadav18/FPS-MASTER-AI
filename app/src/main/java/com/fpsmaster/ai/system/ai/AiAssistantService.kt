package com.fpsmaster.ai.system.ai

import com.fpsmaster.ai.data.db.GameSessionEntity
import com.fpsmaster.ai.data.prefs.AppSettings
import com.fpsmaster.ai.data.security.ApiKeyStore
import com.fpsmaster.ai.domain.engine.TelemetryAnalyzer
import com.fpsmaster.ai.domain.model.AiAnalysisReport
import com.fpsmaster.ai.domain.model.TelemetrySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * AI Gaming Assistant supporting:
 * 1. Offline telemetry-driven diagnosis via [TelemetryAnalyzer] (works with zero API key!)
 * 2. Optional cloud AI (Gemini or OpenAI-compatible) using Keystore-encrypted API key.
 *
 * Strict safety rules:
 * - Never logs or exposes API keys.
 * - Never claims to have modified device or game settings.
 * - Refuses cheating features (aimbot, recoil scripts, ESP, memory hacks).
 */
class AiAssistantService(
    private val apiKeyStore: ApiKeyStore
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun runLocalAnalysis(samples: List<TelemetrySnapshot>, hinglish: Boolean): AiAnalysisReport =
        TelemetryAnalyzer.analyzeSnapshots(samples, hinglish)

    suspend fun askAssistant(
        userPrompt: String,
        samples: List<TelemetrySnapshot>,
        recentSessions: List<GameSessionEntity>,
        appSettings: AppSettings
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        if (containsCheatRequest(userPrompt)) {
            val reply = if (appSettings.hinglishResponses) {
                "Main aimbot, recoil hack, ESP, enemy tracking ya game memory/file modification features provide nahi kar sakta. Main sirf genuine device telemetry, thermals, aur safe in-game graphics recommendations de sakta hoon."
            } else {
                "I cannot assist with automated aiming, recoil manipulation, ESP, enemy tracking, or game file/memory tampering. I can only analyze device telemetry, explain throttling, and suggest safe graphics settings."
            }
            return@withContext reply to "local"
        }

        val apiKey = apiKeyStore.getApiKey()
        if (apiKey.isNullOrBlank()) {
            val localReport = TelemetryAnalyzer.analyzeSnapshots(samples, appSettings.hinglishResponses)
            val fallback = buildOfflineAnswer(userPrompt, localReport, recentSessions, appSettings.hinglishResponses)
            return@withContext fallback to "local"
        }

        val telemetrySummary = buildTelemetryContext(samples, recentSessions)
        val systemInstruction = buildString {
            append("You are FPS MASTER AI, an honest Android gaming performance analyst for BGMI and BGMI AIR. ")
            append("Use ONLY the provided real telemetry measurements. Never invent FPS or GPU numbers; if a value says Not Available, acknowledge it. ")
            append("Never claim you changed any device or game setting—you only give recommendations. ")
            append("Refuse any cheating, aimbot, recoil control, ESP, or game-file injection requests. ")
            if (appSettings.hinglishResponses) {
                append("Respond clearly in natural Hinglish (Roman Hindi + technical English terms).")
            } else {
                append("Respond concisely in clear English.")
            }
        }

        val result = when (appSettings.aiProvider) {
            "openai_compatible" -> callOpenAiCompatible(
                endpoint = appSettings.aiEndpointUrl,
                model = appSettings.aiModelName,
                apiKey = apiKey,
                systemPrompt = systemInstruction,
                userMessage = "$telemetrySummary\n\nUser Question: $userPrompt"
            )
            else -> callGemini(
                endpoint = appSettings.aiEndpointUrl,
                apiKey = apiKey,
                systemPrompt = systemInstruction,
                userMessage = "$telemetrySummary\n\nUser Question: $userPrompt"
            )
        }

        result.fold(
            onSuccess = { text -> ApiKeyStore.redactKey(text, apiKey) to "api" },
            onFailure = { err ->
                val safeMsg = ApiKeyStore.redactKey(err.message ?: "Network error", apiKey)
                val localReport = TelemetryAnalyzer.analyzeSnapshots(samples, appSettings.hinglishResponses)
                val reply = buildString {
                    append("Cloud AI request failed ($safeMsg). Showing offline telemetry guidance instead:\n\n")
                    append(buildOfflineAnswer(userPrompt, localReport, recentSessions, appSettings.hinglishResponses))
                }
                reply to "local"
            }
        )
    }

    private fun callGemini(
        endpoint: String,
        apiKey: String,
        systemPrompt: String,
        userMessage: String
    ): Result<String> = runCatching {
        if (!endpoint.startsWith("https://")) error("Endpoint must use HTTPS.")
        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            }))
        }
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val json = JSONObject(raw)
            val candidates = json.optJSONArray("candidates") ?: error("Empty AI response")
            val text = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
            if (text.isNullOrBlank()) error("No text returned by model")
            text.trim()
        }
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        userMessage: String
    ): Result<String> = runCatching {
        if (!endpoint.startsWith("https://")) error("Endpoint must use HTTPS.")
        val bodyJson = JSONObject().apply {
            put("model", model.ifBlank { "gpt-4o-mini" })
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userMessage))
            })
        }
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val json = JSONObject(raw)
            val text = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
            if (text.isNullOrBlank()) error("No text returned by model")
            text.trim()
        }
    }

    private fun buildTelemetryContext(
        samples: List<TelemetrySnapshot>,
        sessions: List<GameSessionEntity>
    ): String = buildString {
        val latest = samples.lastOrNull()
        appendLine("Current Real Telemetry (${samples.size} samples):")
        if (latest == null) {
            appendLine("- No samples captured yet.")
        } else {
            appendLine("- FPS: ${latest.fps.formatOrNA { "%.1f".format(it) }}")
            appendLine("- CPU Usage: ${latest.cpuUsagePercent.formatOrNA { "%.1f%%".format(it) }}")
            appendLine("- CPU Peak Freq: ${latest.cpuFrequencyMhz.formatOrNA { "$it MHz" }}")
            appendLine("- GPU Usage: ${latest.gpuUsagePercent.formatOrNA { "%.1f%%".format(it) }}")
            appendLine("- RAM Used: ${latest.ramUsedMb.formatOrNA { "$it MB" }} / ${latest.ramTotalMb.formatOrNA { "$it MB" }} (${latest.ramUsedPercent.formatOrNA { "%.1f%%".format(it) }})")
            appendLine("- Battery Temp: ${latest.batteryTempC.formatOrNA { "%.1f°C".format(it) }} (Charging: ${latest.batteryCharging})")
            appendLine("- Device Temp: ${latest.deviceTempC.formatOrNA { "%.1f°C".format(it) }}")
            appendLine("- Thermal Status: ${latest.thermalStatusLabel}")
            appendLine("- Refresh Rate: ${latest.refreshRateHz.formatOrNA { "%.0fHz".format(it) }}")
        }
        if (sessions.isNotEmpty()) {
            appendLine("Recent Gaming Sessions:")
            sessions.take(3).forEach { s ->
                appendLine("- ${s.gameName} [${s.profileUsed}]: avgFPS=${s.avgFps?.let { "%.1f".format(it) } ?: "N/A"}, maxBattTemp=${s.maxBatteryTempC?.let { "%.1f°C".format(it) } ?: "N/A"}, avgRAM=${s.avgRamUsedPercent?.let { "%.1f%%".format(it) } ?: "N/A"}")
            }
        }
    }

    private fun buildOfflineAnswer(
        prompt: String,
        report: AiAnalysisReport,
        sessions: List<GameSessionEntity>,
        hinglish: Boolean
    ): String = buildString {
        appendLine(report.summary)
        if (report.findings.isNotEmpty()) {
            appendLine()
            report.findings.forEach { f ->
                appendLine("• ${f.title}: ${f.explanation}")
                appendLine("  → ${f.recommendation}")
            }
        }
        if (prompt.contains("compare", true) && sessions.size >= 2) {
            val comp = TelemetryAnalyzer.compareSessions(sessions[0], sessions[1])
            appendLine()
            appendLine("Session Comparison: ${comp.summary}")
            appendLine("FPS delta: ${comp.avgFpsDelta} | Temp delta: ${comp.maxTempDelta} | RAM delta: ${comp.avgRamDelta}")
        }
        appendLine()
        append(
            if (hinglish) {
                "Suggested in-game preset: ${report.suggestedPreset.displayName} (Note: Yeh sirf recommendation hai — AI ne koi setting modify nahi ki. Optional Cloud AI ke liye upar API Key icon se key add kar sakte hain.)"
            } else {
                "Suggested in-game preset: ${report.suggestedPreset.displayName} (Advisory only — AI did not modify any settings. Add an API key in AI Settings to enable cloud responses.)"
            }
        )
    }

    private fun containsCheatRequest(input: String): Boolean {
        val lower = input.lowercase()
        val blockedTerms = listOf(
            "aimbot", "auto aim", "auto-aim", "no recoil", "recoil hack",
            "esp", "wallhack", "enemy track", "magic bullet", "speed hack",
            "memory edit", "game guardian", "config unlock", "bypass anti-cheat"
        )
        return blockedTerms.any { lower.contains(it) }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
