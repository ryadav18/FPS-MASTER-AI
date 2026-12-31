package com.fpsmaster.ai.domain.engine

import android.os.Build
import com.fpsmaster.ai.domain.model.CustomOptimizationOptions
import com.fpsmaster.ai.domain.model.DeviceInfo
import com.fpsmaster.ai.domain.model.OptimizationAction
import com.fpsmaster.ai.domain.model.OptimizationPlan
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.SettingNamespace

/**
 * Builds transparent, reversible optimization plans strictly using supported Android APIs
 * or allowlisted Shizuku shell commands across all 5 profiles.
 * Never claims overclocking, thermal bypass, or unsupported FPS-cap unlocking.
 */
object OptimizationPlanner {

    fun buildPlan(
        profile: PerformanceProfileType,
        targetPackage: String?,
        deviceInfo: DeviceInfo?,
        shizukuReady: Boolean,
        hasWriteSettings: Boolean,
        hasDndAccess: Boolean,
        customOptions: CustomOptimizationOptions = CustomOptimizationOptions(),
        sdkInt: Int = Build.VERSION.SDK_INT
    ): OptimizationPlan {
        val actions = mutableListOf<OptimizationAction>()
        val unavailableNotes = mutableListOf<String>()
        val supportedRates = deviceInfo?.supportedRefreshRatesHz?.sorted() ?: listOf(60f)
        val maxHz = supportedRates.maxOrNull() ?: 60f
        val minHz = supportedRates.minOrNull() ?: 60f

        val refreshTarget: Float?
        val reduceAnimations: Boolean
        val gameMode: String?
        val downscaleRatio: Float?
        val autoBrightnessOff: Boolean
        val brightnessPercent: Int?
        val enableDnd: Boolean
        val screenTimeoutMs: Int?

        when (profile) {
            PerformanceProfileType.BALANCED -> {
                refreshTarget = supportedRates.firstOrNull { it in 85f..95f }
                    ?: supportedRates.firstOrNull { it >= 60f }
                reduceAnimations = false
                gameMode = "standard"
                downscaleRatio = null
                autoBrightnessOff = false
                brightnessPercent = null
                enableDnd = false
                screenTimeoutMs = null
            }

            PerformanceProfileType.PERFORMANCE -> {
                refreshTarget = supportedRates.firstOrNull { it in 115f..125f }
                    ?: if (maxHz > 60f) maxHz else null
                reduceAnimations = true
                gameMode = "performance"
                downscaleRatio = null
                autoBrightnessOff = false
                brightnessPercent = null
                enableDnd = customOptions.enableDndDuringSession
                screenTimeoutMs = 900_000 // 15 min
            }

            PerformanceProfileType.HIGH_PERFORMANCE -> {
                refreshTarget = if (maxHz > 60f) maxHz else null
                reduceAnimations = true
                gameMode = "performance"
                downscaleRatio = customOptions.downscaleRatio
                autoBrightnessOff = customOptions.lockAutoBrightnessOff
                brightnessPercent = customOptions.targetBrightnessPercent
                enableDnd = true
                screenTimeoutMs = 1_800_000 // 30 min
            }

            PerformanceProfileType.BATTERY_SAVER -> {
                refreshTarget = minHz.coerceAtMost(60f)
                reduceAnimations = true
                gameMode = "battery"
                downscaleRatio = null
                autoBrightnessOff = true
                brightnessPercent = 45
                enableDnd = false
                screenTimeoutMs = null
            }

            PerformanceProfileType.CUSTOM -> {
                refreshTarget = customOptions.targetRefreshRateHz?.let { desired ->
                    supportedRates.minByOrNull { kotlin.math.abs(it - desired) }
                }
                reduceAnimations = customOptions.reduceAnimationScales
                gameMode = if (customOptions.applyGameModeHint) customOptions.gameModeHint else null
                downscaleRatio = customOptions.downscaleRatio
                autoBrightnessOff = customOptions.lockAutoBrightnessOff
                brightnessPercent = customOptions.targetBrightnessPercent
                enableDnd = customOptions.enableDndDuringSession
                screenTimeoutMs = customOptions.keepScreenAwakeTimeoutMs
            }
        }

        // 1. Refresh rate hint
        if (refreshTarget != null) {
            val hzText = if (refreshTarget % 1f == 0f) refreshTarget.toInt().toString() else "%.1f".format(refreshTarget)
            val ns = if (shizukuReady) SettingNamespace.SHIZUKU_SYSTEM else SettingNamespace.ANDROID_SYSTEM
            val supported = shizukuReady || hasWriteSettings
            actions += OptimizationAction(
                key = "peak_refresh_rate",
                label = "Target Refresh Rate (${hzText}Hz)",
                explanation = "Requests peak_refresh_rate=${hzText}Hz (supported by display hardware). ColorOS may override per-app Hz.",
                namespace = ns,
                desiredValue = hzText,
                isSupported = supported,
                requiresPermissionLabel = if (shizukuReady) "Shizuku" else "Modify System Settings",
                statusNote = if (supported) "Ready" else "Requires Shizuku or Modify System Settings"
            )
            if (!supported) {
                unavailableNotes += "Refresh rate configuration needs Shizuku or Modify System Settings."
            }
        }

        // 2. Android 12+ Game Mode Intervention hint via Shizuku
        if (gameMode != null && sdkInt >= Build.VERSION_CODES.S) {
            val hasPkg = !targetPackage.isNullOrBlank()
            val supported = shizukuReady && hasPkg
            actions += OptimizationAction(
                key = "game_mode",
                label = "Android Game Mode (${gameMode.replaceFirstChar { it.uppercase() }})",
                explanation = "Runs `cmd game mode $gameMode` for the target game. Games/OEM ROMs decide whether to honor it.",
                namespace = SettingNamespace.SHIZUKU_GAME_MODE,
                desiredValue = gameMode,
                isSupported = supported,
                requiresPermissionLabel = "Shizuku + Selected Game",
                targetPackage = targetPackage,
                statusNote = when {
                    !shizukuReady -> "Requires Shizuku authorization"
                    !hasPkg -> "Add/select a target game first"
                    else -> "Ready for $targetPackage"
                }
            )
            if (!shizukuReady) {
                unavailableNotes += "Android Game Mode hint (`cmd game mode`) requires Shizuku."
            }
        }

        // 3. Optional per-app render downscale (safe Game Mode API — NOT global wm size!)
        if (downscaleRatio != null && downscaleRatio < 1.0f && !targetPackage.isNullOrBlank()) {
            val ratioStr = "%.2f".format(downscaleRatio).trimEnd('0').trimEnd('.')
            actions += OptimizationAction(
                key = "game_downscale",
                label = "Per-App Render Scale (${(downscaleRatio * 100).toInt()}%)",
                explanation = "Uses Android Game Mode downscale ($ratioStr) ONLY for $targetPackage. Phone UI stays native; resets via `cmd game reset`.",
                namespace = SettingNamespace.SHIZUKU_GAME_MODE,
                desiredValue = "downscale:$ratioStr",
                isSupported = shizukuReady,
                requiresPermissionLabel = "Shizuku",
                targetPackage = targetPackage,
                statusNote = if (shizukuReady) "Ready (restart game to apply)" else "Requires Shizuku"
            )
        }

        // 4. UI animation scales
        if (reduceAnimations) {
            val scale = "0.5"
            val supported = shizukuReady
            for (animKey in listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")) {
                actions += OptimizationAction(
                    key = animKey,
                    label = animKey.replace("_", " ").replaceFirstChar { it.uppercase() } + " → ${scale}x",
                    explanation = "Makes OS window transitions snappier when switching apps. Does not change in-game rendering FPS.",
                    namespace = SettingNamespace.SHIZUKU_GLOBAL,
                    desiredValue = scale,
                    isSupported = supported,
                    requiresPermissionLabel = "Shizuku",
                    statusNote = if (supported) "Ready" else "Requires Shizuku"
                )
            }
            if (!shizukuReady) {
                unavailableNotes += "System animation scale adjustments require Shizuku."
            }
        }

        // 5. Brightness
        if (autoBrightnessOff) {
            val supported = hasWriteSettings || shizukuReady
            actions += OptimizationAction(
                key = "screen_brightness_mode",
                label = "Manual Brightness Lock",
                explanation = "Switches off adaptive brightness during session; restores previous mode on exit.",
                namespace = if (hasWriteSettings) SettingNamespace.ANDROID_SYSTEM else SettingNamespace.SHIZUKU_SYSTEM,
                desiredValue = "0",
                isSupported = supported,
                requiresPermissionLabel = "Modify System Settings or Shizuku",
                statusNote = if (supported) "Ready" else "Requires Modify System Settings"
            )
        }
        if (brightnessPercent != null) {
            val rawBrightness = ((brightnessPercent.coerceIn(10, 100) / 100f) * 255f).toInt().coerceIn(20, 255)
            val supported = hasWriteSettings || shizukuReady
            actions += OptimizationAction(
                key = "screen_brightness",
                label = "Screen Brightness (${brightnessPercent}%)",
                explanation = "Sets brightness to $brightnessPercent% ($rawBrightness/255) to balance visibility and heat.",
                namespace = if (hasWriteSettings) SettingNamespace.ANDROID_SYSTEM else SettingNamespace.SHIZUKU_SYSTEM,
                desiredValue = rawBrightness.toString(),
                isSupported = supported,
                requiresPermissionLabel = "Modify System Settings or Shizuku",
                statusNote = if (supported) "Ready" else "Requires Modify System Settings"
            )
        }

        // 6. Screen timeout
        if (screenTimeoutMs != null) {
            val supported = hasWriteSettings || shizukuReady
            actions += OptimizationAction(
                key = "screen_off_timeout",
                label = "Keep Screen On (${screenTimeoutMs / 60000} min)",
                explanation = "Prevents accidental screen-off in lobbies; restored when session ends.",
                namespace = if (hasWriteSettings) SettingNamespace.ANDROID_SYSTEM else SettingNamespace.SHIZUKU_SYSTEM,
                desiredValue = screenTimeoutMs.toString(),
                isSupported = supported,
                requiresPermissionLabel = "Modify System Settings or Shizuku",
                statusNote = if (supported) "Ready" else "Requires Modify System Settings"
            )
        }

        // 7. Do Not Disturb
        if (enableDnd) {
            actions += OptimizationAction(
                key = "dnd_priority",
                label = "Do Not Disturb (Priority Alerts)",
                explanation = "Mutes distracting pop-up notifications during gameplay; restores original filter on exit.",
                namespace = SettingNamespace.ANDROID_DND,
                desiredValue = "priority",
                isSupported = hasDndAccess,
                requiresPermissionLabel = "Do Not Disturb Access",
                statusNote = if (hasDndAccess) "Ready" else "Requires optional DND Access"
            )
            if (!hasDndAccess) {
                unavailableNotes += "Do Not Disturb toggle requires optional DND Access."
            }
        }

        unavailableNotes += "CPU/GPU overclocking, thermal protection disabling, and proprietary OEM AI frame interpolation cannot be modified safely via Android or Shizuku."

        return OptimizationPlan(
            profileType = profile,
            targetPackage = targetPackage,
            actions = actions,
            unavailableNotes = unavailableNotes.distinct()
        )
    }
}
