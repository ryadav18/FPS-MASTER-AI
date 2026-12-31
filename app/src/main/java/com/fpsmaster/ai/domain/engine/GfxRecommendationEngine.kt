package com.fpsmaster.ai.domain.engine

import com.fpsmaster.ai.domain.model.DeviceInfo
import com.fpsmaster.ai.domain.model.GfxPresetType
import com.fpsmaster.ai.domain.model.GfxRecommendation
import com.fpsmaster.ai.domain.model.TargetGameType

/**
 * Generates transparent, hardware-aware graphics recommendations for BGMI and BGMI AIR.
 * Never edits protected game files, bypasses anti-cheat, or claims to unlock unsupported FPS tiers.
 */
object GfxRecommendationEngine {

    fun buildRecommendation(
        gameType: TargetGameType,
        preset: GfxPresetType,
        deviceInfo: DeviceInfo?,
        customGraphics: String? = null,
        customFps: String? = null,
        customResolution: String? = null,
        customAa: String? = null,
        customTexture: String? = null,
        customShadows: String? = null,
        customBalanceScore: Int? = null
    ): GfxRecommendation {
        val ramGb = (deviceInfo?.totalRamMb ?: 8192L) / 1024f
        val maxHz = deviceInfo?.maxSupportedRefreshRateHz ?: 60f
        val isHighRefresh = maxHz >= 90f
        val is120Plus = maxHz >= 120f
        val isRealmeP4Power = deviceInfo?.model?.contains("P4", ignoreCase = true) == true ||
            (deviceInfo?.isRealmeOrOplus == true && maxHz >= 140f)
        val isBgmiAir = gameType == TargetGameType.BGMI_AIR

        val hardwareNote = buildString {
            if (isRealmeP4Power) {
                append("Detected Realme/ColorOS high-refresh device (${maxHz.toInt()}Hz). ")
                append("Note: Proprietary Hyper Vision+ AI interpolation and OEM game engine modes are managed exclusively by ColorOS and cannot be toggled by third-party apps. ")
            } else {
                append("Display max: ${maxHz.toInt()}Hz · RAM: ${String.format("%.1f", ramGb)} GB. ")
            }
            if (isBgmiAir) {
                append("BGMI AIR uses lighter asset packs and lower shader overhead than standard BGMI, allowing cooler sustained sessions.")
            } else {
                append("Frame-rate options inside BGMI depend strictly on Krafton's server-side device whitelist and cannot be safely unlocked externally.")
            }
        }

        val manualSteps = listOf(
            "Launch ${gameType.displayName} normally (FPS MASTER AI does not modify game files or bypass anti-cheat).",
            "Open Settings → Graphics & Audio → Combat (or Graphics tab).",
            "Manually select the recommended Graphics, Frame Rate, Style, and Anti-Aliasing values below.",
            "Keep Auto-Adjust Graphics enabled if battery temp exceeds 41°C during long ranked matches.",
            "Apply changes, then return to Lobby and restart the match once so shader cache settles."
        )

        return when (preset) {
            GfxPresetType.SMOOTH_COMPETITIVE -> GfxRecommendation(
                gameType = gameType,
                preset = preset,
                graphicsQuality = "Smooth",
                frameRateTarget = when {
                    is120Plus && isBgmiAir -> "Extreme / 90–120 FPS (whichever game natively exposes)"
                    isHighRefresh -> "Extreme / 90 FPS (whichever game natively exposes)"
                    else -> "Extreme (60 FPS) or Ultra"
                },
                resolutionAdvice = if (isBgmiAir) "Native (light assets keep load low)" else "Standard / Game default (avoid forced resolution scaling)",
                antiAliasing = "Close (Off) for sharpest target contrast & minimal GPU overhead",
                textureQuality = "Low / Smooth assets only",
                shadows = "Disable",
                styleAdvice = "Colorful or Classic (strong enemy visibility)",
                powerBalanceLabel = "Max Competitive Stability",
                batteryVsPerformanceScore = 92,
                hardwareNote = hardwareNote,
                appliedByApp = false,
                manualApplySteps = manualSteps
            )

            GfxPresetType.BALANCED_GRAPHICS -> GfxRecommendation(
                gameType = gameType,
                preset = preset,
                graphicsQuality = if (ramGb >= 7.5f || isBgmiAir) "Balanced" else "Smooth",
                frameRateTarget = if (isHighRefresh) "Extreme (60 FPS) / Ultra" else "High / Ultra",
                resolutionAdvice = "Native display resolution (no external DPI override)",
                antiAliasing = "2x (only if GPU stays cool below 40°C)",
                textureQuality = "Medium",
                shadows = "Disable or Low",
                styleAdvice = "Classic / Soft",
                powerBalanceLabel = "Balanced Visuals & Thermals",
                batteryVsPerformanceScore = 58,
                hardwareNote = hardwareNote,
                appliedByApp = false,
                manualApplySteps = manualSteps
            )

            GfxPresetType.HIGH_QUALITY -> GfxRecommendation(
                gameType = gameType,
                preset = preset,
                graphicsQuality = when {
                    isBgmiAir -> "HD"
                    ramGb >= 7.5f -> "HDR (or HD if sustained temp > 41°C)"
                    else -> "HD"
                },
                frameRateTarget = "Ultra / Extreme (if temperature remains below 42°C)",
                resolutionAdvice = "Native display resolution",
                antiAliasing = "2x (Close if FPS drops during hot drops)",
                textureQuality = "High",
                shadows = "Enable (Standard)",
                styleAdvice = "Realistic or Movie",
                powerBalanceLabel = "Visual Quality Priority",
                batteryVsPerformanceScore = 76,
                hardwareNote = hardwareNote,
                appliedByApp = false,
                manualApplySteps = manualSteps
            )

            GfxPresetType.BATTERY_EFFICIENT -> GfxRecommendation(
                gameType = gameType,
                preset = preset,
                graphicsQuality = "Smooth",
                frameRateTarget = if (isBgmiAir) "High (30 FPS) or Ultra (40 FPS)" else "High (30 FPS) / Ultra",
                resolutionAdvice = "Native display with 60Hz system refresh preference",
                antiAliasing = "Close (Off)",
                textureQuality = "Low",
                shadows = "Disable",
                styleAdvice = "Classic",
                powerBalanceLabel = "Cool & Battery Friendly",
                batteryVsPerformanceScore = 22,
                hardwareNote = hardwareNote,
                appliedByApp = false,
                manualApplySteps = manualSteps
            )

            GfxPresetType.CUSTOM_GRAPHICS -> GfxRecommendation(
                gameType = gameType,
                preset = preset,
                graphicsQuality = customGraphics ?: "Smooth",
                frameRateTarget = customFps ?: if (isHighRefresh) "Extreme / 90 FPS (native only)" else "Extreme (60 FPS)",
                resolutionAdvice = customResolution ?: "Native display resolution",
                antiAliasing = customAa ?: "Close (Off)",
                textureQuality = customTexture ?: "Low",
                shadows = customShadows ?: "Disable",
                styleAdvice = "User preference",
                powerBalanceLabel = "Custom Balance (${customBalanceScore ?: 65}/100)",
                batteryVsPerformanceScore = (customBalanceScore ?: 65).coerceIn(0, 100),
                hardwareNote = hardwareNote,
                appliedByApp = false,
                manualApplySteps = manualSteps
            )
        }
    }
}
