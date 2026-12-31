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

    fun sourceOrReason(): String = when (this) {
        is Available -> source
        is Unavailable -> reason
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
    val thermalZones: List<ThermalZoneReading> = emptyList(),
    val batteryTempC: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val batteryPercent: MetricValue<Int> = MetricValue.Unavailable("Not Available"),
    val batteryCharging: Boolean = false,
    val batteryVoltageMv: MetricValue<Int> = MetricValue.Unavailable("Not Available"),
    val refreshRateHz: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val supportedRefreshRatesHz: List<Float> = emptyList(),
    val screenWidthPx: Int = 0,
    val screenHeightPx: Int = 0,
    val fps: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val fpsAvg: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val fpsMin: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val fpsMax: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val frameTimeMs: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val frameP99Ms: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val jankPercent: MetricValue<Float> = MetricValue.Unavailable("Not Available"),
    val samplingIntervalMs: Int = 1500,
    val activeGamePackage: String? = null,
    val sessionDurationMs: Long = 0L
)

data class ThermalZoneReading(
    val name: String,
    val typeLabel: String,
    val valueC: Float,
    val statusCode: Int = 0
)

data class CpuHardwareInfo(
    val architecture: String,
    val socModel: String,
    val coreCount: Int,
    val abis: List<String>,
    val coreCurrentFreqMhz: List<Int>,
    val coreMinFreqMhz: List<Int>,
    val coreMaxFreqMhz: List<Int>,
    val availableFrequenciesMhz: List<Int>,
    val isLockedReadOnly: Boolean = true,
    val readOnlyReason: String = "Production Android kernels lock CPU governor and clock writes from user/ADB apps."
)

data class GpuHardwareInfo(
    val model: String,
    val vendor: String,
    val driverVersion: String,
    val openGlVersion: String,
    val vulkanSupported: Boolean,
    val availableFreqsMhz: List<Int>,
    val source: String,
    val isLockedReadOnly: Boolean = true,
    val readOnlyReason: String = "GPU clock & voltage tuning require kernel/root interfaces unavailable on locked devices."
)

data class NetworkMetrics(
    val connected: Boolean,
    val transportLabel: String, // "Wi-Fi", "5G/Cellular", "Ethernet", "Offline"
    val isValidated: Boolean,
    val downstreamKbps: Int?,
    val upstreamKbps: Int?,
    val wifiRssiDbm: Int?,
    val wifiLinkSpeedMbps: Int?,
    val pingAvgMs: Float? = null,
    val pingMinMs: Float? = null,
    val pingMaxMs: Float? = null,
    val jitterMs: Float? = null,
    val packetLossPct: Float? = null,
    val pingTargetHost: String? = null,
    val stabilityLabel: String = "Not Tested",
    val sampledAtMs: Long = System.currentTimeMillis()
)

data class TouchSpecs(
    val displayMaxRefreshHz: Float,
    val displayActiveRefreshHz: Float,
    val touchSlopPx: Int,
    val longPressTimeoutMs: Int,
    val doubleTapTimeoutMs: Int,
    val multiTouchDistinct: Boolean,
    val multiTouchJazzhand: Boolean,
    val touchSamplingRateInfo: String,
    val compatibilityNote: String
)

enum class PerformanceProfileType(
    val displayName: String,
    val shortName: String,
    val tagline: String,
    val accentHex: Long
) {
    BALANCED(
        displayName = "Balanced",
        shortName = "Balanced",
        tagline = "Stable frame pacing with balanced display Hz and thermal awareness",
        accentHex = 0xFF00E5FF
    ),
    PERFORMANCE(
        displayName = "Performance",
        shortName = "Perf",
        tagline = "High refresh preference, Game Mode performance hint, reduced UI animations",
        accentHex = 0xFF3B82F6
    ),
    HIGH_PERFORMANCE(
        displayName = "High Performance",
        shortName = "High Perf",
        tagline = "Max hardware refresh rate, DND option, keep-awake timeout & aggressive monitoring",
        accentHex = 0xFFFF2E54
    ),
    BATTERY_SAVER(
        displayName = "Battery Saver",
        shortName = "Battery",
        tagline = "60Hz preference, reduced brightness/animations & Game Mode battery hint",
        accentHex = 0xFF00E676
    ),
    CUSTOM(
        displayName = "Custom",
        shortName = "Custom",
        tagline = "Tune individual supported, reversible Android options per game",
        accentHex = 0xFF8B5CF6
    )
}

@Serializable
data class CustomOptimizationOptions(
    val targetRefreshRateHz: Float? = null,
    val lockAutoBrightnessOff: Boolean = false,
    val targetBrightnessPercent: Int? = null,
    val reduceAnimationScales: Boolean = true,
    val applyGameModeHint: Boolean = true,
    val gameModeHint: String = "performance",
    val downscaleRatio: Float? = null, // e.g., 1.0f, 0.9f, 0.85f, 0.8f, 0.7f (per-app Game Mode)
    val enableDndDuringSession: Boolean = false,
    val keepScreenAwakeTimeoutMs: Int? = 1800000
)

/**
 * Exact 4 Primary Gaming Control states required by Section 17.
 */
enum class PrimaryGamingState(
    val label: String,
    val colorHex: Long,
    val explanation: String
) {
    PRIMARY_GAMING_CONTROL_ACTIVE(
        label = "PRIMARY GAMING CONTROL ACTIVE",
        colorHex = 0xFF00E676,
        explanation = "FPS MASTER AI is actively managing the current BGMI / BGMI AIR session with live telemetry and profile controls."
    ),
    PRIMARY_CONTROL_CONFIGURED(
        label = "PRIMARY CONTROL CONFIGURED",
        colorHex = 0xFF00E5FF,
        explanation = "Auto Gaming Mode, Usage Access, games, and user preference are ready. Launch BGMI or BGMI AIR to activate automatically."
    ),
    COMPATIBILITY_LIMITED(
        label = "COMPATIBILITY LIMITED",
        colorHex = 0xFFFFB300,
        explanation = "Grant missing Usage Access / Overlay / Shizuku permissions or disable overlapping OEM pop-ups for smoother control."
    ),
    SYSTEM_DEFAULT_REPLACEMENT_NOT_SUPPORTED(
        label = "SYSTEM DEFAULT REPLACEMENT NOT SUPPORTED",
        colorHex = 0xFFFF2E54,
        explanation = "This Android / ColorOS build does not expose a public API to replace the manufacturer's built-in Game Assistant. FPS MASTER AI operates as your primary user-facing gaming hub without disabling OEM system apps."
    )
}

data class OemGameServiceInfo(
    val packageName: String,
    val displayName: String,
    val isInstalled: Boolean
)

data class PrimaryGamingStatusReport(
    val state: PrimaryGamingState,
    val systemGameManagerAvailable: Boolean,
    val defaultAppsSettingsAvailable: Boolean,
    val detectedOemServices: List<OemGameServiceInfo>,
    val canReplaceSystemGameAssistant: Boolean = false,
    val differenceExplanation: String,
    val compatibilityNotes: List<String>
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
    val batteryVsPerformanceScore: Int,
    val hardwareNote: String,
    val appliedByApp: Boolean = false,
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
    val availableProcessors: Int,
    val isHdrCapable: Boolean = false,
    val isWideColorGamut: Boolean = false
)

enum class OverlayEdge {
    LEFT,
    RIGHT
}
