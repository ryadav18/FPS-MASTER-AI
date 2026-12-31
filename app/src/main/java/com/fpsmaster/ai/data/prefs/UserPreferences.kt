package com.fpsmaster.ai.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fpsmaster.ai.domain.model.OverlayEdge
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "fpsmaster_prefs")

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val autoGamingModeEnabled: Boolean = false,
    val primaryGamingConfigured: Boolean = false,
    val avoidDuplicateOverlay: Boolean = true,
    val respectOemProfile: Boolean = true,
    val selectedProfile: PerformanceProfileType = PerformanceProfileType.BALANCED,
    val overlayEnabled: Boolean = false,
    val overlayEdge: OverlayEdge = OverlayEdge.RIGHT,
    val overlayAlpha: Float = 0.88f,
    val overlayAutoShowOnGame: Boolean = true,
    val overlayYFraction: Float = 0.28f,
    val autoDndEnabled: Boolean = false,
    val telemetryIntervalMs: Int = 1500,
    val aiProvider: String = "gemini",
    val aiEndpointUrl: String = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
    val aiModelName: String = "gemini-2.5-flash",
    val hinglishResponses: Boolean = true
)

class UserPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val AUTO_GAMING_MODE = booleanPreferencesKey("auto_gaming_mode")
        val PRIMARY_CONFIGURED = booleanPreferencesKey("primary_configured")
        val AVOID_DUP_OVERLAY = booleanPreferencesKey("avoid_dup_overlay")
        val RESPECT_OEM_PROFILE = booleanPreferencesKey("respect_oem_profile")
        val SELECTED_PROFILE = stringPreferencesKey("selected_profile")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val OVERLAY_EDGE = stringPreferencesKey("overlay_edge")
        val OVERLAY_ALPHA = floatPreferencesKey("overlay_alpha")
        val OVERLAY_AUTO_SHOW = booleanPreferencesKey("overlay_auto_show")
        val OVERLAY_Y_FRACTION = floatPreferencesKey("overlay_y_fraction")
        val AUTO_DND = booleanPreferencesKey("auto_dnd")
        val TELEMETRY_INTERVAL_MS = intPreferencesKey("telemetry_interval_ms")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_ENDPOINT = stringPreferencesKey("ai_endpoint")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val HINGLISH_MODE = booleanPreferencesKey("hinglish_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val profileName = prefs[Keys.SELECTED_PROFILE] ?: PerformanceProfileType.BALANCED.name
        val edgeName = prefs[Keys.OVERLAY_EDGE] ?: OverlayEdge.RIGHT.name
        AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            autoGamingModeEnabled = prefs[Keys.AUTO_GAMING_MODE] ?: false,
            primaryGamingConfigured = prefs[Keys.PRIMARY_CONFIGURED] ?: false,
            avoidDuplicateOverlay = prefs[Keys.AVOID_DUP_OVERLAY] ?: true,
            respectOemProfile = prefs[Keys.RESPECT_OEM_PROFILE] ?: true,
            selectedProfile = runCatching { PerformanceProfileType.valueOf(profileName) }
                .getOrDefault(PerformanceProfileType.BALANCED),
            overlayEnabled = prefs[Keys.OVERLAY_ENABLED] ?: false,
            overlayEdge = runCatching { OverlayEdge.valueOf(edgeName) }
                .getOrDefault(OverlayEdge.RIGHT),
            overlayAlpha = (prefs[Keys.OVERLAY_ALPHA] ?: 0.88f).coerceIn(0.45f, 1.0f),
            overlayAutoShowOnGame = prefs[Keys.OVERLAY_AUTO_SHOW] ?: true,
            overlayYFraction = (prefs[Keys.OVERLAY_Y_FRACTION] ?: 0.28f).coerceIn(0.08f, 0.85f),
            autoDndEnabled = prefs[Keys.AUTO_DND] ?: false,
            telemetryIntervalMs = (prefs[Keys.TELEMETRY_INTERVAL_MS] ?: 1500).coerceIn(1000, 5000),
            aiProvider = prefs[Keys.AI_PROVIDER] ?: "gemini",
            aiEndpointUrl = prefs[Keys.AI_ENDPOINT]
                ?: "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            aiModelName = prefs[Keys.AI_MODEL] ?: "gemini-2.5-flash",
            hinglishResponses = prefs[Keys.HINGLISH_MODE] ?: true
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setAutoGamingMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_GAMING_MODE] = enabled }
    }

    suspend fun setPrimaryGamingConfigured(configured: Boolean) {
        context.dataStore.edit { it[Keys.PRIMARY_CONFIGURED] = configured }
    }

    suspend fun setAvoidDuplicateOverlay(avoid: Boolean) {
        context.dataStore.edit { it[Keys.AVOID_DUP_OVERLAY] = avoid }
    }

    suspend fun setRespectOemProfile(respect: Boolean) {
        context.dataStore.edit { it[Keys.RESPECT_OEM_PROFILE] = respect }
    }

    suspend fun setSelectedProfile(profile: PerformanceProfileType) {
        context.dataStore.edit { it[Keys.SELECTED_PROFILE] = profile.name }
    }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun setOverlayEdge(edge: OverlayEdge) {
        context.dataStore.edit { it[Keys.OVERLAY_EDGE] = edge.name }
    }

    suspend fun setOverlayAlpha(alpha: Float) {
        context.dataStore.edit { it[Keys.OVERLAY_ALPHA] = alpha.coerceIn(0.45f, 1.0f) }
    }

    suspend fun setOverlayAutoShow(autoShow: Boolean) {
        context.dataStore.edit { it[Keys.OVERLAY_AUTO_SHOW] = autoShow }
    }

    suspend fun setOverlayYFraction(fraction: Float) {
        context.dataStore.edit { it[Keys.OVERLAY_Y_FRACTION] = fraction.coerceIn(0.08f, 0.85f) }
    }

    suspend fun setAutoDnd(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DND] = enabled }
    }

    suspend fun setTelemetryIntervalMs(intervalMs: Int) {
        context.dataStore.edit { it[Keys.TELEMETRY_INTERVAL_MS] = intervalMs.coerceIn(1000, 5000) }
    }

    suspend fun setAiConfig(provider: String, endpointUrl: String, modelName: String) {
        context.dataStore.edit {
            it[Keys.AI_PROVIDER] = provider
            it[Keys.AI_ENDPOINT] = endpointUrl.trim()
            it[Keys.AI_MODEL] = modelName.trim()
        }
    }

    suspend fun setHinglishResponses(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HINGLISH_MODE] = enabled }
    }
}
