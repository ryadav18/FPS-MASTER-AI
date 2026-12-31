package com.fpsmaster.ai.domain.engine

import android.os.PowerManager
import com.fpsmaster.ai.data.db.GameSessionEntity
import com.fpsmaster.ai.domain.model.AiAnalysisReport
import com.fpsmaster.ai.domain.model.AiFinding
import com.fpsmaster.ai.domain.model.BottleneckSeverity
import com.fpsmaster.ai.domain.model.GfxPresetType
import com.fpsmaster.ai.domain.model.SessionComparison
import com.fpsmaster.ai.domain.model.TelemetrySnapshot
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure statistical analyzer turning genuine device telemetry into explainable insights.
 * Never fabricates missing FPS/GPU/CPU numbers — explicitly reports data limitations.
 */
object TelemetryAnalyzer {

    fun analyzeSnapshots(
        samples: List<TelemetrySnapshot>,
        hinglish: Boolean = false
    ): AiAnalysisReport {
        if (samples.isEmpty()) {
            return AiAnalysisReport(
                summary = if (hinglish) {
                    "Abhi sufficient telemetry samples nahi hain. Game session start karke ya Performance Center open rakhke real data collect hone dein."
                } else {
                    "Insufficient telemetry samples collected yet. Keep the Performance Center open or run a gaming session to gather real measurements."
                },
                findings = emptyList(),
                suggestedPreset = GfxPresetType.BALANCED_GRAPHICS,
                dataLimitations = listOf("No telemetry samples available yet.")
            )
        }

        val findings = mutableListOf<AiFinding>()
        val limitations = mutableListOf<String>()

        val fpsValues = samples.mapNotNull { it.fps.valueOrNull() }
        val cpuValues = samples.mapNotNull { it.cpuUsagePercent.valueOrNull() }
        val gpuValues = samples.mapNotNull { it.gpuUsagePercent.valueOrNull() }
        val ramPctValues = samples.mapNotNull { it.ramUsedPercent.valueOrNull() }
        val batteryTemps = samples.mapNotNull { it.batteryTempC.valueOrNull() }
        val deviceTemps = samples.mapNotNull { it.deviceTempC.valueOrNull() }
        val jankValues = samples.mapNotNull { it.jankPercent.valueOrNull() }
        val maxThermalLevel = samples.maxOfOrNull { it.thermalStatusLevel } ?: -1

        var suggestedPreset = GfxPresetType.SMOOTH_COMPETITIVE

        // Track unavailable metrics honestly
        if (fpsValues.isEmpty()) {
            limitations.add("Live FPS telemetry was unavailable (requires Shizuku authorization and a gfxinfo/SurfaceFlinger-compatible render layer).")
        }
        if (cpuValues.isEmpty()) {
            limitations.add("CPU usage percentage was unavailable (Android SELinux restricts /proc/stat without Shizuku shell access).")
        }
        if (gpuValues.isEmpty()) {
            limitations.add("GPU utilization was unavailable (SoC vendor sysfs node is restricted or absent on this ROM).")
        }
        if (deviceTemps.isEmpty()) {
            limitations.add("Direct SoC/skin temperature was unavailable; battery temperature and Android thermal status are used instead.")
        }

        // 1. Thermal throttling analysis
        val peakTemp = (deviceTemps.maxOrNull() ?: batteryTemps.maxOrNull())
        val tempLabel = if (deviceTemps.isNotEmpty()) "device" else "battery"
        if (maxThermalLevel >= PowerManager.THERMAL_STATUS_SEVERE || (peakTemp != null && peakTemp >= 43f)) {
            suggestedPreset = GfxPresetType.BATTERY_EFFICIENT
            findings += AiFinding(
                title = "Thermal Throttling Detected",
                explanation = if (hinglish) {
                    "Peak $tempLabel temperature ${peakTemp?.let { "%.1f°C".format(it) } ?: "high"} aur Android thermal level $maxThermalLevel mila. Is stage pe ColorOS/SoC CPU aur GPU clocks kam kar deta hai, jisse sudden FPS drops hote hain."
                } else {
                    "Peak $tempLabel temperature reached ${peakTemp?.let { "%.1f°C".format(it) } ?: "a high threshold"} (Android thermal status level $maxThermalLevel). Modern SoCs reduce CPU/GPU clocks to protect hardware, directly causing FPS drops."
                },
                recommendation = if (hinglish) {
                    "Screen brightness 55–65% karein, case hatayein, charging off rakhein, aur in-game Smooth + lower FPS cap choose karein."
                } else {
                    "Lower brightness to 55–65%, avoid charging while gaming, remove thick cases, and switch in-game settings to Smooth with lower FPS cap."
                },
                severity = BottleneckSeverity.CRITICAL
            )
        } else if (maxThermalLevel == PowerManager.THERMAL_STATUS_MODERATE || (peakTemp != null && peakTemp >= 39.5f)) {
            suggestedPreset = GfxPresetType.SMOOTH_COMPETITIVE
            findings += AiFinding(
                title = "Elevated Temperature Trend",
                explanation = if (hinglish) {
                    "Peak $tempLabel temp ${peakTemp?.let { "%.1f°C".format(it) } ?: "moderate"} hai. Long matches mein frame pacing degrade ho sakti hai."
                } else {
                    "Peak $tempLabel temperature is ${peakTemp?.let { "%.1f°C".format(it) } ?: "elevated"}. Sustained heavy matches may trigger light throttling."
                },
                recommendation = if (hinglish) {
                    "BGMI/BGMI AIR mein Anti-Aliasing aur Shadows off rakhein taaki heat control mein rahe."
                } else {
                    "Disable Anti-Aliasing and Shadows inside the game to lower sustained heat load."
                },
                severity = BottleneckSeverity.WARNING
            )
        } else if (peakTemp != null) {
            findings += AiFinding(
                title = "Thermals Healthy",
                explanation = if (hinglish) {
                    "Peak $tempLabel temp sirf %.1f°C hai — thermal throttling ka koi sign nahi mila.".format(peakTemp)
                } else {
                    "Peak $tempLabel temperature stayed at %.1f°C with no thermal throttling signals.".format(peakTemp)
                },
                recommendation = "Safe to sustain your current graphics preset.",
                severity = BottleneckSeverity.GOOD
            )
        }

        // 2. FPS stability & variance analysis
        if (fpsValues.size >= 3) {
            val avgFps = fpsValues.average().toFloat()
            val minFps = fpsValues.minOrNull() ?: avgFps
            val maxFps = fpsValues.maxOrNull() ?: avgFps
            val variance = fpsValues.map { (it - avgFps) * (it - avgFps) }.average()
            val stdDev = kotlin.math.sqrt(variance).toFloat()
            val avgJank = if (jankValues.isNotEmpty()) jankValues.average().toFloat() else null

            if (stdDev >= 10f || (maxFps - minFps) >= 25f || (avgJank != null && avgJank >= 12f)) {
                findings += AiFinding(
                    title = "Unstable Frame-Rate Pattern",
                    explanation = if (hinglish) {
                        "FPS %.1f se %.1f ke beech fluctuate hua (avg %.1f, jitter σ=%.1f%s). Isse fights mein stutter feel hota hai.".format(
                            minFps, maxFps, avgFps, stdDev,
                            avgJank?.let { ", jank %.1f%%".format(it) }.orEmpty()
                        )
                    } else {
                        "Measured FPS swung between %.1f and %.1f (avg %.1f, std dev %.1f%s), causing noticeable stutter.".format(
                            minFps, maxFps, avgFps, stdDev,
                            avgJank?.let { ", jank %.1f%%".format(it) }.orEmpty()
                        )
                    },
                    recommendation = if (hinglish) {
                        "Smooth Competitive preset manually apply karein — ek stable 60/90 FPS unsteady higher FPS se zyada responsive hota hai."
                    } else {
                        "Switch manually to Smooth Competitive in-game. A steady frame-rate target feels smoother than an erratic peak target."
                    },
                    severity = BottleneckSeverity.WARNING
                )
            } else {
                findings += AiFinding(
                    title = "Stable Frame Pacing",
                    explanation = "Measured FPS averaged %.1f (range %.1f–%.1f, std dev %.1f).".format(avgFps, minFps, maxFps, stdDev),
                    recommendation = "Frame pacing looks consistent across the sampled window.",
                    severity = BottleneckSeverity.GOOD
                )
            }
        }

        // 3. RAM pressure analysis
        if (ramPctValues.isNotEmpty()) {
            val maxRam = ramPctValues.maxOrNull() ?: 0f
            val avgRam = ramPctValues.average().toFloat()
            if (maxRam >= 86f) {
                findings += AiFinding(
                    title = "High Memory Pressure",
                    explanation = if (hinglish) {
                        "RAM usage %.0f%% tak pahunch gayi (avg %.0f%%). Background reloads ya texture hitches ho sakte hain.".format(maxRam, avgRam)
                    } else {
                        "RAM utilization peaked at %.0f%% (avg %.0f%%). High memory pressure can cause background reloads and frame hitches.".format(maxRam, avgRam)
                    },
                    recommendation = if (hinglish) {
                        "Game kholne se pehle heavy apps (browser, video editor, camera) manually Recents se close karein. FPS MASTER AI kisi system app ko forcefully kill nahi karta."
                    } else {
                        "Manually close heavy foreground apps from Recents before playing. FPS MASTER AI does not force-stop unrelated apps or kill system services."
                    },
                    severity = BottleneckSeverity.WARNING
                )
            } else {
                findings += AiFinding(
                    title = "Memory Headroom Sufficient",
                    explanation = "Average RAM usage was %.0f%% (peak %.0f%%).".format(avgRam, maxRam),
                    recommendation = "No RAM bottleneck detected.",
                    severity = BottleneckSeverity.INFO
                )
            }
        }

        // 4. CPU / GPU utilization imbalance
        if (cpuValues.isNotEmpty()) {
            val avgCpu = cpuValues.average().toFloat()
            if (avgCpu >= 85f) {
                findings += AiFinding(
                    title = "CPU-Bound Load",
                    explanation = "Average measured CPU usage reached %.0f%%, leaving limited burst headroom during combat.".format(avgCpu),
                    recommendation = "Reduce Shadows, turn off background downloads/screen-recording, and keep Performance Mode active.",
                    severity = BottleneckSeverity.WARNING
                )
            }
        }
        if (gpuValues.isNotEmpty()) {
            val avgGpu = gpuValues.average().toFloat()
            if (avgGpu >= 88f) {
                findings += AiFinding(
                    title = "GPU-Bound Load",
                    explanation = "Average measured GPU usage reached %.0f%%. Lowering visual shaders directly frees frame time.".format(avgGpu),
                    recommendation = "Inside the game, move Graphics down one tier (e.g., HDR/HD → Balanced/Smooth) and disable Anti-Aliasing.",
                    severity = BottleneckSeverity.WARNING
                )
            }
        }

        // 5. Refresh rate check
        val latest = samples.last()
        val activeHz = latest.refreshRateHz.valueOrNull()
        val maxHz = latest.supportedRefreshRatesHz.maxOrNull()
        if (activeHz != null && maxHz != null && maxHz - activeHz >= 25f) {
            findings += AiFinding(
                title = "Display Refresh Below Hardware Max",
                explanation = "Screen is currently at ${activeHz.roundToInt()}Hz while display hardware supports up to ${maxHz.roundToInt()}Hz.",
                recommendation = "Use Performance Mode (if your ROM allows peak_refresh_rate changes) or set High Refresh Rate in Display settings. Note: games still enforce their own internal FPS cap.",
                severity = BottleneckSeverity.INFO
            )
        }

        // 6. Battery charging heat note
        if (latest.batteryCharging && (peakTemp ?: 0f) >= 38f) {
            findings += AiFinding(
                title = "Charging Heat Overlap",
                explanation = "Device is charging while warm (${peakTemp?.let { "%.1f°C".format(it) } ?: "elevated"}). Fast charging adds heat on top of gaming load.",
                recommendation = "Unplug the charger during ranked matches to minimize throttling and protect battery longevity.",
                severity = BottleneckSeverity.WARNING
            )
        }

        val summary = if (findings.any { it.severity == BottleneckSeverity.CRITICAL }) {
            if (hinglish) "Thermal pressure zyada hai — overheating & frame drops rokne ke liye Battery Efficient / Smooth settings recommended hain."
            else "High thermal pressure detected. Lower graphics load and improve cooling to prevent throttling."
        } else if (findings.any { it.severity == BottleneckSeverity.WARNING }) {
            if (hinglish) "Kuch performance warnings mile (${findings.count { it.severity == BottleneckSeverity.WARNING }}). Niche diye gaye recommendations check karein — FPS MASTER AI sirf advice de raha hai, koi hidden setting change nahi ki gayi."
            else "Detected ${findings.count { it.severity == BottleneckSeverity.WARNING }} bottleneck signal(s). Review the advisory recommendations below (no settings were changed by AI)."
        } else {
            if (hinglish) "Available metrics healthy lag rahe hain. ${limitations.size} metric(s) device restrictions ki wajah se unavailable hain."
            else "Available metrics look healthy. Note: ${limitations.size} metric(s) were unavailable due to Android access restrictions."
        }

        return AiAnalysisReport(
            summary = summary,
            findings = findings,
            suggestedPreset = suggestedPreset,
            dataLimitations = limitations
        )
    }

    fun compareSessions(a: GameSessionEntity, b: GameSessionEntity): SessionComparison {
        val fpsDelta = if (a.avgFps != null && b.avgFps != null) {
            val d = a.avgFps - b.avgFps
            "%+.1f FPS (%.1f vs %.1f)".format(d, a.avgFps, b.avgFps)
        } else {
            "Not Available (missing FPS telemetry)"
        }

        val tempA = a.maxDeviceTempC ?: a.maxBatteryTempC
        val tempB = b.maxDeviceTempC ?: b.maxBatteryTempC
        val tempDelta = if (tempA != null && tempB != null) {
            val d = tempA - tempB
            "%+.1f°C (%.1f°C vs %.1f°C)".format(d, tempA, tempB)
        } else {
            "Not Available"
        }

        val ramDelta = if (a.avgRamUsedPercent != null && b.avgRamUsedPercent != null) {
            val d = a.avgRamUsedPercent - b.avgRamUsedPercent
            "%+.1f%% (%.1f%% vs %.1f%%)".format(d, a.avgRamUsedPercent, b.avgRamUsedPercent)
        } else {
            "Not Available"
        }

        val summary = buildString {
            append("${a.gameName} (${a.profileUsed}) vs ${b.gameName} (${b.profileUsed}): ")
            if (a.avgFps != null && b.avgFps != null) {
                val d = a.avgFps - b.avgFps
                when {
                    abs(d) < 2f -> append("Average FPS was practically identical. ")
                    d > 0 -> append("Latest session averaged %.1f higher FPS. ".format(d))
                    else -> append("Previous session averaged %.1f higher FPS. ".format(-d))
                }
            } else {
                append("FPS delta unavailable without Shizuku telemetry. ")
            }
            if (tempA != null && tempB != null && tempA - tempB >= 2f) {
                append("Latest session ran %.1f°C warmer.".format(tempA - tempB))
            } else if (tempA != null && tempB != null && tempB - tempA >= 2f) {
                append("Latest session ran %.1f°C cooler.".format(tempB - tempA))
            }
        }

        return SessionComparison(
            sessionALabel = "${a.gameName} · ${a.profileUsed}",
            sessionBLabel = "${b.gameName} · ${b.profileUsed}",
            avgFpsDelta = fpsDelta,
            maxTempDelta = tempDelta,
            avgRamDelta = ramDelta,
            summary = summary
        )
    }
}
