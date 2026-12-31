package com.fpsmaster.ai.system.shizuku

/**
 * Strict allowlist enforced inside BOTH the app and the privileged Shizuku UserService.
 * Blocks shell injection, destructive operations, unknown commands, force-stopping unrelated apps,
 * and game-file tampering.
 */
object ShellCommandValidator {

    data class ValidationResult(
        val allowed: Boolean,
        val reason: String = ""
    )

    private val ALLOWED_SYSTEM_KEYS = setOf(
        "peak_refresh_rate",
        "min_refresh_rate",
        "screen_brightness_mode",
        "screen_brightness",
        "screen_off_timeout",
        "haptic_feedback_enabled"
    )

    private val ALLOWED_GLOBAL_KEYS = setOf(
        "window_animation_scale",
        "transition_animation_scale",
        "animator_duration_scale",
        "zen_mode"
    )

    private val ALLOWED_SECURE_READ_ONLY_KEYS = setOf(
        "refresh_rate_mode"
    )

    private val ALLOWED_GAME_MODES = setOf("standard", "performance", "battery", "1", "2", "3")

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val SAFE_VALUE_REGEX = Regex("^[a-zA-Z0-9._\\-]{1,32}$")
    private val SAFE_SCREENSHOT_PATH_REGEX =
        Regex("^/sdcard/Pictures/FPSMasterAI/fpsmaster_[0-9_]{1,24}\\.png$")

    private val READ_ONLY_SYSFS_EXACT = setOf(
        "/proc/stat",
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/misc/mali0/device/utilization",
        "/sys/class/devfreq/gpufreq/cur_freq",
        "/sys/class/thermal/thermal_zone0/temp",
        "/sys/class/thermal/thermal_zone1/temp"
    )

    private val CPU_FREQ_SYSFS_REGEX =
        Regex("^/sys/devices/system/cpu/cpu[0-9]{1,2}/cpufreq/scaling_cur_freq$")

    fun validate(args: Array<String>): ValidationResult {
        if (args.isEmpty()) {
            return ValidationResult(false, "Empty command rejected.")
        }
        // Reject shell metacharacters across every token
        if (args.any { token -> token.contains(';') || token.contains('|') || token.contains('&') || token.contains('`') || token.contains("$(") || token.contains('\n') }) {
            return ValidationResult(false, "Shell metacharacters are forbidden.")
        }

        return when (args[0]) {
            "id" -> {
                if (args.size == 1) ValidationResult(true)
                else ValidationResult(false, "Unexpected arguments to `id`.")
            }

            "settings" -> validateSettings(args)

            "cmd" -> validateCmd(args)

            "dumpsys" -> validateDumpsys(args)

            "cat" -> validateCat(args)

            "screencap" -> {
                if (args.size == 3 && args[1] == "-p" && SAFE_SCREENSHOT_PATH_REGEX.matches(args[2])) {
                    ValidationResult(true)
                } else {
                    ValidationResult(false, "Screenshot path must be under /sdcard/Pictures/FPSMasterAI/.")
                }
            }

            "mkdir" -> {
                if (args.size == 3 && args[1] == "-p" && args[2] == "/sdcard/Pictures/FPSMasterAI") {
                    ValidationResult(true)
                } else {
                    ValidationResult(false, "Only FPSMasterAI Pictures directory creation is allowed.")
                }
            }

            else -> ValidationResult(false, "Command '${args[0]}' is not in the FPS MASTER AI allowlist.")
        }
    }

    private fun validateSettings(args: Array<String>): ValidationResult {
        if (args.size < 4) return ValidationResult(false, "Incomplete `settings` command.")
        val action = args[1]
        val namespace = args[2]
        val key = args[3]

        val keyAllowed = when (namespace) {
            "system" -> key in ALLOWED_SYSTEM_KEYS
            "global" -> key in ALLOWED_GLOBAL_KEYS
            "secure" -> action == "get" && key in ALLOWED_SECURE_READ_ONLY_KEYS
            else -> false
        }
        if (!keyAllowed) {
            return ValidationResult(false, "Setting '$namespace/$key' is not allowlisted for action '$action'.")
        }

        return when (action) {
            "get", "delete" -> {
                if (args.size == 4) ValidationResult(true)
                else ValidationResult(false, "Unexpected arguments to `settings $action`.")
            }
            "put" -> {
                if (args.size == 5 && SAFE_VALUE_REGEX.matches(args[4])) ValidationResult(true)
                else ValidationResult(false, "Invalid value for `settings put`.")
            }
            else -> ValidationResult(false, "Action '$action' is not allowed on `settings`.")
        }
    }

    private fun validateCmd(args: Array<String>): ValidationResult {
        if (args.size == 4 && args[1] == "game" && args[2] == "mode" && PACKAGE_REGEX.matches(args[3])) {
            return ValidationResult(true)
        }
        if (args.size == 5 && args[1] == "game" && args[2] == "mode" &&
            args[3] in ALLOWED_GAME_MODES && PACKAGE_REGEX.matches(args[4])
        ) {
            return ValidationResult(true)
        }
        if (args.size == 4 && args[1] == "game" && args[2] == "reset" && PACKAGE_REGEX.matches(args[3])) {
            return ValidationResult(true)
        }
        return ValidationResult(false, "Only documented `cmd game mode|reset <package>` commands are allowed.")
    }

    private fun validateDumpsys(args: Array<String>): ValidationResult {
        if (args.size < 2) return ValidationResult(false, "Incomplete `dumpsys` command.")
        return when (args[1]) {
            "thermalservice", "display", "game" -> {
                if (args.size == 2 || (args[1] == "game" && args.size == 3 && PACKAGE_REGEX.matches(args[2]))) {
                    ValidationResult(true)
                } else {
                    ValidationResult(false, "Unexpected arguments for `dumpsys ${args[1]}`.")
                }
            }
            "gfxinfo" -> {
                if ((args.size == 3 || (args.size == 4 && args[3] == "framestats")) && PACKAGE_REGEX.matches(args[2])) {
                    ValidationResult(true)
                } else {
                    ValidationResult(false, "Invalid `dumpsys gfxinfo` target.")
                }
            }
            "SurfaceFlinger" -> {
                if (args.size == 3 && args[2] == "--list") {
                    ValidationResult(true)
                } else if (args.size == 4 && args[2] == "--latency" && args[3].length in 1..200) {
                    ValidationResult(true)
                } else {
                    ValidationResult(false, "Only read-only SurfaceFlinger --list/--latency is allowed.")
                }
            }
            else -> ValidationResult(false, "`dumpsys ${args[1]}` is not allowlisted.")
        }
    }

    private fun validateCat(args: Array<String>): ValidationResult {
        if (args.size != 2) return ValidationResult(false, "`cat` accepts exactly one read-only path.")
        val path = args[1]
        return if (path in READ_ONLY_SYSFS_EXACT || CPU_FREQ_SYSFS_REGEX.matches(path)) {
            ValidationResult(true)
        } else {
            ValidationResult(false, "Path '$path' is not an allowlisted read-only telemetry node.")
        }
    }
}
