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
 * or allowlisted Shizuku shell commands. Never claims overclocking or FPS-cap unlocking.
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
        val autoBrightnessOff: Boolean
        val brightnessPercent: Int?
        val enableDnd: Boolean
        val screenTimeoutMs: Int?

        when (profile) {
            PerformanceProfileType.PERFORMANCE -> {
                refreshTarget = if (maxHz > 60f) maxHz else null
                reduceAnimations = true
                gameMode = "performance"
                autoBrightnessOff = false
                brightnessPercent = null
                enableDnd = customOptions.enableDndDuringSession
                screenTimeoutMs = 1800000
            }

            PerformanceProfileType.BALANCED -> {
                refreshTarget = supportedRates.firstOrNull { it in 85f..95f }
                    ?: supportedRates.firstOrNull { it >= 60f }
                reduceAnimations = false
                gameMode = "standard"
                autoBrightnessOff = false
                brightnessPercent = null
                enableDnd = false
                screenTimeoutMs = null
            }

            PerformanceProfileType.BATTERY_SAVER -> {
                refreshTarget = minHz.coerceAtMost(60f)
                reduceAnimations = true
                gameMode = "battery"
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
                autoBrightnessOff = customOptions.lockAutoBrightnessOff
                brightnessPercent = customOptions.targetBrightnessPercent
                enableDnd = customOptions.enableDndDuringSession
                screenTimeoutMs = customOptions.keepScreenAwakeTimeoutMs
            }
        }

        // 1. Refresh rate hint (via Shizuku system settings; falls back to WRITE_SETTINGS if permitted)
        if (refreshTarget != null) {
            val hzText = if (refreshTarget % 1f == 0f) refreshTarget.toInt().toString() else "%.1f".format(refreshTarget)
            val ns = if (shizukuReady) SettingNamespace.SHIZUKU_SYSTEM else SettingNamespace.ANDROID_SYSTEM
            val supported = shizukuReady || hasWriteSettings
            actions += OptimizationAction(
                key = "peak_refresh_rate",
                label = "Target Refresh Rate (${hzText}Hz)",
                explanation = "Requests peak_refresh_rate=${hzText}Hz (supported by display hardware). Some OEM ROMs (including ColorOS) may override per-app refresh rates.",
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
                explanation = "Invokes Android's documented `cmd game mode $gameMode` for the selected game. Not all games or OEM ROMs honor every mode.",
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
        } else if (gameMode != null) {
            unavailableNotes += "Android Game Mode API requires Android 12 (API 31)+."
        }

        // 3. System animation scales (UI responsiveness only — does NOT boost game FPS)
        if (reduceAnimations) {
            val scale = if (profile == PerformanceProfileType.BALANCED) "1.0" else "0.5"
            val supported = shizukuReady
            for (animKey in listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")) {
                actions += OptimizationAction(
                    key = animKey,
                    label = animKey.replace("_", " ").replaceFirstChar { it.uppercase() } + " → ${scale}x",
                    explanation = "Makes system UI transitions snappier when switching apps. Does not change in-game rendering FPS.",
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

        // 4. Brightness lock / target
        if (autoBrightnessOff) {
            val supported = hasWriteSettings || shizukuReady
            actions += OptimizationAction(
                key = "screen_brightness_mode",
                label = "Manual Brightness Lock",
                explanation = "Temporarily switches off adaptive brightness to prevent sudden dimming during matches; restores original mode on exit.",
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
                explanation = "Sets screen brightness to $brightnessPercent% ($rawBrightness/255) during the session to manage heat and battery.",
                namespace = if (hasWriteSettings) SettingNamespace.ANDROID_SYSTEM else SettingNamespace.SHIZUKU_SYSTEM,
                desiredValue = rawBrightness.toString(),
                isSupported = supported,
                requiresPermissionLabel = "Modify System Settings or Shizuku",
                statusNote = if (supported) "Ready" else "Requires Modify System Settings"
            )
        }

        // 5. Screen timeout
        if (screenTimeoutMs != null) {
            val supported = hasWriteSettings || shizukuReady
            actions += OptimizationAction(
                key = "screen_off_timeout",
                label = "Keep Screen On (${screenTimeoutMs / 60000} min)",
                explanation = "Prevents accidental dimming while waiting in lobbies; automatically restored after the gaming session.",
                namespace = if (hasWriteSettings) SettingNamespace.ANDROID_SYSTEM else SettingNamespace.SHIZUKU_SYSTEM,
                desiredValue = screenTimeoutMs.toString(),
                isSupported = supported,
                requiresPermissionLabel = "Modify System Settings or Shizuku",
                statusNote = if (supported) "Ready" else "Requires Modify System Settings"
            )
        }

        // 6. Do Not Disturb
        if (enableDnd) {
            actions += OptimizationAction(
                key = "dnd_priority",
                label = "Do Not Disturb (Alarms / Priority)",
                explanation = "Mutes distracting pop-up alerts during gameplay while respecting your original interruption filter on exit.",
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

        // Transparent hardware honesty notes
        unavailableNotes += "CPU/GPU overclocking, voltage tuning, and proprietary OEM AI frame interpolation cannot be modified safely via Android or Shizuku."

        return OptimizationPlan(
            profileType = profile,
            targetPackage = targetPackage,
            actions = actions,
            unavailableNotes = unavailableNotes.distinct()
        )
    }
}
