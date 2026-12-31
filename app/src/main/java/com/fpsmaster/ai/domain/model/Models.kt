package com.fpsmaster.ai.domain.model

import kotlinx.serialization.Serializable

/**
 * Explicit wrapper that prevents ever fabricating telemetry metrics.
 * Unavailable metrics always carry an honest human-readable reason.
 */
sealed class MetricValue<out T> {
    data class Available<T>(
        val value: T,
        val source: String
    ) : MetricValue<T>()

    data class Unavailable(
        val reason: String = "Not Available"
    ) : MetricValue<Nothing>()

    val isAvailable: Boolean get() = this is Available

    fun valueOrNull(): T? = (this as? Available)?.value

    fun formatOrNA(formatter: (T) -> String): String = when (this) {
        is Available -> formatter(value)
        is Unavailable -> "Not Available"
    }
}

data class TelemetrySnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val cpuUsagePercent: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val cpuFrequencyMhz: MetricValue<Int> = MetricValue.Unavailable("Not Available"),
    val cpuCoreFrequenciesMhz: List<Int> = emptyList(),
    val gpuUsagePercent: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val gpuFrequencyMhz: MetricValue<Int> = MetricValue.Unavailable("Not Available"),
    val ramUsedMb: MetricValue<Long> = MetricValue.Unavailable("Not Available"),
    val ramAvailableMb: MetricValue<Long> = MetricValue.Unavailable("Not Available"),
    val ramTotalMb: MetricValue<Long> = MetricValue.Unavailable("Not Available"),
    val ramUsedPercent: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val deviceTempC: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val thermalStatusLabel: String = "Unknown",
    val thermalStatusLevel: Int = -1,
    val thermalHeadroom: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val batteryTempC: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val batteryPercent: MetricValue<Int> = MetricValue.Unavailable("Not Available"),
    val batteryCharging: Boolean = false,
    val batteryVoltageMv: MetricValue<Int> = MetricValue.Unavailable("Not Available"),
    val refreshRateHz: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val supportedRefreshRatesHz: List<Float> = emptyList(),
    val screenWidthPx: Int = 0,
    val screenHeightPx: Int = 0,
    val fps: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val frameTimeMs: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val frameP99Ms: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val jankPercent: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val activeGamePackage: String? = null,
    val sessionDurationMs: Long = 0L
)

enum class PerformanceProfileType(
    val displayName: String,
    val shortName: String,
    val tagline: String,
    val accentHex: Long
) {
    PERFORMANCE(
        displayName = "Performance Mode",
        shortName = "Performance",
        tagline = "Max supported refresh rate, Game Mode performance hint, reduced UI animations",
        accentHex = 0xFFFF2E54
    ),
    BALANCED(
        displayName = "Balanced Mode",
        shortName = "Balanced",
        tagline = "Stable frame pacing with balanced display Hz and thermal awareness",
        accentHex = 0xFF00E5FF
    ),
    BATTERY_SAVER(
        displayName = "Battery Saver Mode",
        shortName = "Battery",
        tagline = "60Hz preference, reduced brightness/animations, standard Game Mode battery hint",
        accentHex = 0xFF00E676
    ),
    CUSTOM(
        displayName = "Custom Mode",
        shortName = "Custom",
        tagline = "Choose individual supported, reversible Android settings",
        accentHex = 0xFF7C4DFF
    )
}

@Serializable
data class CustomOptimizationOptions(
    val targetRefreshRateHz: Float? = null,
    val lockAutoBrightnessOff: Boolean = false,
    val targetBrightnessPercent: Int? = null,
    val reduceAnimationScales: Boolean = true,
    val applyGameModeHint: Boolean = true,
    val gameModeHint: String = "performance", // "performance", "standard", "battery"
    val enableDndDuringSession: Boolean = false,
    val keepScreenAwakeTimeoutMs: Int? = 1800000 // 30 min max
)

enum class GfxPresetType(
    val displayName: String,
    val summary: String
) {
    SMOOTH_COMPETITIVE(
        "Smooth Competitive",
        "Lowest visual load for highest sustainable FPS and lowest touch latency"
    ),
    BALANCED_GRAPHICS(
        "Balanced Graphics",
        "Clean visibility with moderate GPU load and stable thermals"
    ),
    HIGH_QUALITY(
        "High Quality",
        "Richer textures and shadows; monitor battery temperature closely"
    ),
    BATTERY_EFFICIENT(
        "Battery Efficient",
        "Minimal heat and power draw for long casual sessions"
    ),
    CUSTOM_GRAPHICS(
        "Custom Graphics",
        "User-tuned recommendation checklist applied manually inside game settings"
    )
}

enum class TargetGameType(
    val displayName: String,
    val knownPackageHints: List<String>
) {
    BGMI("BGMI", listOf("com.pubg.imobile")),
    BGMI_AIR("BGMI AIR", listOf("com.krafton.bgmilite")),
    OTHER("Other Game", emptyList())
}

data class GfxRecommendation(
    val gameType: TargetGameType,
    val preset: GfxPresetType,
    val graphicsQuality: String,
    val frameRateTarget: String,
    val resolutionAdvice: String,
    val antiAliasing: String,
    val textureQuality: String,
    val shadows: String,
    val styleAdvice: String,
    val powerBalanceLabel: String,
    val batteryVsPerformanceScore: Int, // 0 = battery, 100 = performance
    val hardwareNote: String,
    val appliedByApp: Boolean = false, // Always false for BGMI/BGMI AIR: honest!
    val manualApplySteps: List<String>
)

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val marketHint: String,
    val androidVersion: String,
    val sdkInt: Int,
    val socHardware: String,
    val board: String,
    val supportedAbis: List<String>,
    val isRealmeOrOplus: Boolean,
    val isColorOsFamily: Boolean,
    val maxSupportedRefreshRateHz: Float,
    val supportedRefreshRatesHz: List<Float>,
    val screenResolution: String,
    val totalRamMb: Long,
    val availableProcessors: Int
)

enum class OverlayEdge {
    LEFT,
    RIGHT
}
