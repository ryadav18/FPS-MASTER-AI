package com.fpsmaster.ai.system.telemetry

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import com.fpsmaster.ai.domain.model.DeviceInfo
import com.fpsmaster.ai.domain.model.MetricValue
import com.fpsmaster.ai.domain.model.TelemetrySnapshot
import com.fpsmaster.ai.domain.model.ThermalZoneReading
import com.fpsmaster.ai.system.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Collects ONLY genuine, validated hardware & OS telemetry.
 * Never fabricates FPS, CPU, GPU, or temperature numbers.
 */
class TelemetryCollector(
    context: Context,
    private val shizukuManager: ShizukuManager
) {
    private val appContext = context.applicationContext
    private val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    private var prevCpuStat: FpsParser.CpuStatCounters? = null
    private var cachedSurfaceLayer: Pair<String, String>? = null

    fun readDeviceInfo(): DeviceInfo {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val display = getPrimaryDisplay()
        val modes = display?.supportedModes?.toList().orEmpty()
        val rates = modes.map { it.refreshRate }.distinct().sorted()
        val maxMode = modes.maxByOrNull { it.physicalWidth * it.physicalHeight } ?: display?.mode
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val isRealmeOrOplus = manufacturer.contains("realme", true) ||
            brand.contains("realme", true) ||
            manufacturer.contains("oppo", true) ||
            manufacturer.contains("oneplus", true) ||
            Build.DISPLAY.contains("RMX", true)

        val soc = listOfNotNull(
            Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != "unknown" },
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != "unknown" }
        ).joinToString(" ").ifBlank { Build.HARDWARE.orEmpty() }

        val marketHint = when {
            model.contains("P4", true) && isRealmeOrOplus -> "Realme P4 Series (target)"
            isRealmeOrOplus -> "Realme / Oplus / ColorOS Device"
            else -> "$manufacturer $model".trim()
        }

        val hdrCapable = display?.isHdr ?: false
        val wideColor = display?.isWideColorGamut ?: false

        return DeviceInfo(
            manufacturer = manufacturer,
            model = model,
            marketHint = marketHint,
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            socHardware = soc.ifBlank { "Unknown SoC" },
            board = Build.BOARD.orEmpty(),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            isRealmeOrOplus = isRealmeOrOplus,
            isColorOsFamily = isRealmeOrOplus,
            maxSupportedRefreshRateHz = rates.maxOrNull() ?: (display?.refreshRate ?: 60f),
            supportedRefreshRatesHz = if (rates.isNotEmpty()) rates else listOf(display?.refreshRate ?: 60f),
            screenResolution = if (maxMode != null) "${maxMode.physicalWidth} × ${maxMode.physicalHeight}" else "Unknown",
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availableProcessors = Runtime.getRuntime().availableProcessors(),
            isHdrCapable = hdrCapable,
            isWideColorGamut = wideColor
        )
    }

    suspend fun collectSnapshot(
        activeGamePackage: String? = null,
        sessionDurationMs: Long = 0L,
        samplingIntervalMs: Int = 1500,
        allowShizukuProbes: Boolean = true
    ): TelemetrySnapshot = withContext(Dispatchers.IO) {
        val shizukuReady = allowShizukuProbes && shizukuManager.isReady

        // 1. RAM (always genuine via ActivityManager)
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val usedPct = if (totalMb > 0) (usedMb.toFloat() / totalMb.toFloat()) * 100f else 0f

        // 2. Battery
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battPct = if (level >= 0 && scale > 0) {
            MetricValue.Available((level * 100) / scale, "BatteryManager")
        } else MetricValue.Unavailable("Not Available")

        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val battTemp = if (tempRaw != Int.MIN_VALUE && tempRaw > 0) {
            MetricValue.Available(tempRaw / 10f, "BatteryManager")
        } else MetricValue.Unavailable("Not Available")

        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val battVoltage = if (voltageMv > 0) {
            MetricValue.Available(voltageMv, "BatteryManager")
        } else MetricValue.Unavailable("Not Available")

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        // 3. Display refresh rate & resolution (always genuine)
        val display = getPrimaryDisplay()
        val mode = display?.mode
        val supportedRates = display?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted().orEmpty()
        val refreshMetric = if (mode != null) {
            MetricValue.Available(mode.refreshRate, "DisplayManager")
        } else if (display != null) {
            MetricValue.Available(display.refreshRate, "DisplayManager")
        } else {
            MetricValue.Unavailable("Not Available")
        }

        // 4. Thermal status & headroom
        val thermalLevel = powerManager.currentThermalStatus
        val thermalLabel = thermalLevelToLabel(thermalLevel)
        var thermalHeadroom: MetricValue<Float> = runCatching {
            val h = powerManager.getThermalHeadroom(10)
            if (h.isNaN() || h <= 0f) MetricValue.Unavailable("Not Available on this HAL")
            else MetricValue.Available(h, "PowerManager")
        }.getOrElse { MetricValue.Unavailable("Not Available") }

        if (!thermalHeadroom.isAvailable && shizukuReady && Build.VERSION.SDK_INT >= 35) {
            val hrRes = shizukuManager.executeAllowedCommand(
                actionTitle = "Read Thermal Headroom",
                args = arrayOf("cmd", "thermalservice", "headroom", "10"),
                timeoutMs = 1500L,
                recordLog = false
            )
            if (hrRes.isSuccess) {
                Regex("([0-9]+(?:\\.[0-9]+)?)").find(hrRes.stdout)?.groupValues?.get(1)?.toFloatOrNull()?.let { v ->
                    if (v > 0f && v < 10f) {
                        thermalHeadroom = MetricValue.Available(v, "thermalservice")
                    }
                }
            }
        }

        // 5. CPU frequencies
        val coreFreqs = readCpuCoreFrequencies(shizukuReady)
        val cpuFreqMetric = if (coreFreqs.isNotEmpty()) {
            MetricValue.Available(coreFreqs.maxOrNull() ?: 0, "cpufreq sysfs")
        } else {
            MetricValue.Unavailable("Not Available (kernel restricted)")
        }

        // 6. CPU usage
        val cpuUsageMetric = readCpuUsage(shizukuReady)

        // 7. GPU usage & frequency
        val (gpuUsage, gpuFreq) = readGpuMetrics(shizukuReady)

        // 8. Device temp + individual thermal zones
        val (deviceTemp, thermalZones) = readDeviceTemperatureAndZones(shizukuReady)

        // 9. FPS telemetry (NEVER simulated)
        val (fpsMetric, frameTimeMetric, p99Metric, jankMetric) =
            readFpsMetrics(activeGamePackage, shizukuReady)

        TelemetrySnapshot(
            timestampMs = System.currentTimeMillis(),
            cpuUsagePercent = cpuUsageMetric,
            cpuFrequencyMhz = cpuFreqMetric,
            cpuCoreFrequenciesMhz = coreFreqs,
            gpuUsagePercent = gpuUsage,
            gpuFrequencyMhz = gpuFreq,
            ramUsedMb = MetricValue.Available(usedMb, "ActivityManager"),
            ramAvailableMb = MetricValue.Available(availMb, "ActivityManager"),
            ramTotalMb = MetricValue.Available(totalMb, "ActivityManager"),
            ramUsedPercent = MetricValue.Available(usedPct, "ActivityManager"),
            deviceTempC = deviceTemp,
            thermalStatusLabel = thermalLabel,
            thermalStatusLevel = thermalLevel,
            thermalHeadroom = thermalHeadroom,
            thermalZones = thermalZones,
            batteryTempC = battTemp,
            batteryPercent = battPct,
            batteryCharging = charging,
            batteryVoltageMv = battVoltage,
            refreshRateHz = refreshMetric,
            supportedRefreshRatesHz = supportedRates,
            screenWidthPx = mode?.physicalWidth ?: 0,
            screenHeightPx = mode?.physicalHeight ?: 0,
            fps = fpsMetric,
            frameTimeMs = frameTimeMetric,
            frameP99Ms = p99Metric,
            jankPercent = jankMetric,
            samplingIntervalMs = samplingIntervalMs,
            activeGamePackage = activeGamePackage,
            sessionDurationMs = sessionDurationMs
        )
    }

    private fun getPrimaryDisplay(): Display? =
        displayManager.getDisplay(Display.DEFAULT_DISPLAY)

    private suspend fun readCpuCoreFrequencies(shizukuReady: Boolean): List<Int> {
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtMost(12)
        val freqs = mutableListOf<Int>()
        for (i in 0 until coreCount) {
            val path = "/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq"
            val raw = runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim() }.getOrNull()
                ?.toLongOrNull()
            if (raw != null && raw > 0) {
                freqs += (raw / 1000L).toInt()
            }
        }
        if (freqs.isNotEmpty()) return freqs

        if (shizukuReady) {
            val res = shizukuManager.executeAllowedCommand(
                actionTitle = "Read CPU0 Frequency",
                args = arrayOf("cat", "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq"),
                timeoutMs = 1500L,
                recordLog = false
            )
            val khz = res.stdout.trim().toLongOrNull()
            if (res.isSuccess && khz != null && khz > 0) {
                return listOf((khz / 1000L).toInt())
            }
        }
        return emptyList()
    }

    private suspend fun readCpuUsage(shizukuReady: Boolean): MetricValue<Float> {
        val content = runCatching {
            val f = File("/proc/stat")
            if (f.canRead()) f.readText() else null
        }.getOrNull() ?: if (shizukuReady) {
            val res = shizukuManager.executeAllowedCommand(
                actionTitle = "Read /proc/stat",
                args = arrayOf("cat", "/proc/stat"),
                timeoutMs = 1500L,
                recordLog = false
            )
            if (res.isSuccess) res.stdout else null
        } else null

        if (content.isNullOrBlank()) {
            return MetricValue.Unavailable(
                if (shizukuReady) "Not Available (blocked by SELinux)" else "Not Available (requires Shizuku)"
            )
        }

        val curr = FpsParser.parseProcStat(content)
            ?: return MetricValue.Unavailable("Not Available")
        val prev = prevCpuStat
        prevCpuStat = curr
        if (prev == null) return MetricValue.Unavailable("Sampling baseline…")

        val pct = FpsParser.computeCpuUsagePercent(prev, curr)
            ?: return MetricValue.Unavailable("Sampling…")
        return MetricValue.Available(pct, "/proc/stat")
    }

    private suspend fun readGpuMetrics(
        shizukuReady: Boolean
    ): Pair<MetricValue<Float>, MetricValue<Int>> {
        val usageNodes = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
            "/sys/class/misc/mali0/device/utilization"
        )
        val freqNodes = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpuclk",
            "/sys/class/devfreq/gpufreq/cur_freq"
        )

        var usage: MetricValue<Float> = MetricValue.Unavailable(
            if (shizukuReady) "Not Available (kernel restricted)" else "Not Available (requires Shizuku / SoC support)"
        )
        for (node in usageNodes) {
            val raw = readNodeDirectOrShizuku(node, shizukuReady) ?: continue
            val value = Regex("([0-9]+(?:\\.[0-9]+)?)").find(raw)?.groupValues?.get(1)?.toFloatOrNull()
            if (value != null && value in 0f..100f) {
                usage = MetricValue.Available(value, node.substringAfterLast('/'))
                break
            }
        }

        var freq: MetricValue<Int> = MetricValue.Unavailable("Not Available")
        for (node in freqNodes) {
            val raw = readNodeDirectOrShizuku(node, shizukuReady) ?: continue
            val num = Regex("([0-9]+)").find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: continue
            val mhz = when {
                num > 10_000_000L -> (num / 1_000_000L).toInt()
                num > 10_000L -> (num / 1_000L).toInt()
                else -> num.toInt()
            }
            if (mhz in 50..2500) {
                freq = MetricValue.Available(mhz, node.substringAfterLast('/'))
                break
            }
        }

        return usage to freq
    }

    private suspend fun readDeviceTemperatureAndZones(
        shizukuReady: Boolean
    ): Pair<MetricValue<Float>, List<ThermalZoneReading>> {
        if (shizukuReady) {
            val res = shizukuManager.executeAllowedCommand(
                actionTitle = "Read Thermal Service",
                args = arrayOf("dumpsys", "thermalservice"),
                timeoutMs = 2000L,
                recordLog = false
            )
            if (res.isSuccess) {
                val zones = FpsParser.parseThermalZones(res.stdout)
                val maxCore = zones.filter { it.typeLabel in setOf("CPU", "GPU", "Skin") }.maxOfOrNull { it.valueC }
                if (maxCore != null) {
                    return MetricValue.Available(maxCore, "thermalservice") to zones
                }
                if (zones.isNotEmpty()) {
                    return MetricValue.Available(zones.maxOf { it.valueC }, "thermalservice") to zones
                }
            }
        }

        for (path in listOf("/sys/class/thermal/thermal_zone0/temp", "/sys/class/thermal/thermal_zone1/temp")) {
            val raw = runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim() }
                .getOrNull()?.toFloatOrNull() ?: continue
            val tempC = if (raw > 200f) raw / 1000f else raw
            if (tempC in 15f..115f) {
                return MetricValue.Available(tempC, "thermal_zone") to listOf(
                    ThermalZoneReading(path.substringAfterLast('/'), "Zone", tempC)
                )
            }
        }
        return MetricValue.Unavailable("Not Available (SoC sensor restricted)") to emptyList()
    }

    private suspend fun readNodeDirectOrShizuku(path: String, shizukuReady: Boolean): String? {
        val direct = runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim() }.getOrNull()
        if (!direct.isNullOrBlank()) return direct
        if (!shizukuReady) return null
        val res = shizukuManager.executeAllowedCommand(
            actionTitle = "Read $path",
            args = arrayOf("cat", path),
            timeoutMs = 1200L,
            recordLog = false
        )
        return if (res.isSuccess && res.stdout.isNotBlank()) res.stdout.trim() else null
    }

    private suspend fun readFpsMetrics(
        activeGamePackage: String?,
        shizukuReady: Boolean
    ): FpsReadout {
        if (activeGamePackage.isNullOrBlank()) {
            return FpsReadout.unavailable("No active game session")
        }
        if (!shizukuReady) {
            return FpsReadout.unavailable("Not Available (requires Shizuku)")
        }

        val gfxRes = shizukuManager.executeAllowedCommand(
            actionTitle = "Sample Frame Stats ($activeGamePackage)",
            args = arrayOf("dumpsys", "gfxinfo", activeGamePackage, "framestats"),
            timeoutMs = 2500L,
            recordLog = false
        )
        if (gfxRes.isSuccess) {
            FpsParser.parseGfxInfoFramestats(gfxRes.stdout)?.let { metrics ->
                return FpsReadout(
                    fps = MetricValue.Available(metrics.fps, metrics.source),
                    frameTime = MetricValue.Available(metrics.avgFrameTimeMs, metrics.source),
                    p99 = MetricValue.Available(metrics.p99FrameTimeMs, metrics.source),
                    jank = MetricValue.Available(metrics.jankPercent, metrics.source)
                )
            }
        }

        val layerName = findGameSurfaceLayer(activeGamePackage)
        if (layerName != null) {
            val sfRes = shizukuManager.executeAllowedCommand(
                actionTitle = "Sample SurfaceFlinger Latency",
                args = arrayOf("dumpsys", "SurfaceFlinger", "--latency", layerName),
                timeoutMs = 2500L,
                recordLog = false
            )
            if (sfRes.isSuccess) {
                FpsParser.parseSurfaceFlingerLatency(sfRes.stdout)?.let { metrics ->
                    return FpsReadout(
                        fps = MetricValue.Available(metrics.fps, metrics.source),
                        frameTime = MetricValue.Available(metrics.avgFrameTimeMs, metrics.source),
                        p99 = MetricValue.Available(metrics.p99FrameTimeMs, metrics.source),
                        jank = MetricValue.Available(metrics.jankPercent, metrics.source)
                    )
                }
            }
        }

        return FpsReadout.unavailable("Not Available (layer blocked or no active frames)")
    }

    private suspend fun findGameSurfaceLayer(pkg: String): String? {
        cachedSurfaceLayer?.let { (cachedPkg, layer) ->
            if (cachedPkg == pkg) return layer
        }
        val listRes = shizukuManager.executeAllowedCommand(
            actionTitle = "List SurfaceFlinger Layers",
            args = arrayOf("dumpsys", "SurfaceFlinger", "--list"),
            timeoutMs = 2000L,
            recordLog = false
        )
        if (!listRes.isSuccess) return null
        val match = listRes.stdout.lineSequence()
            .map { it.trim() }
            .firstOrNull { line ->
                line.contains(pkg, ignoreCase = true) &&
                    (line.contains("SurfaceView", ignoreCase = true) || line.contains("Game", ignoreCase = true))
            }
            ?: listRes.stdout.lineSequence().map { it.trim() }
                .firstOrNull { it.contains(pkg, ignoreCase = true) }
        if (match != null) {
            cachedSurfaceLayer = pkg to match
        }
        return match
    }

    private data class FpsReadout(
        val fps: MetricValue<Float>,
        val frameTime: MetricValue<Float>,
        val p99: MetricValue<Float>,
        val jank: MetricValue<Float>
    ) {
        companion object {
            fun unavailable(reason: String) = FpsReadout(
                fps = MetricValue.Unavailable(reason),
                frameTime = MetricValue.Unavailable(reason),
                p99 = MetricValue.Unavailable(reason),
                jank = MetricValue.Unavailable(reason)
            )
        }
    }

    companion object {
        fun thermalLevelToLabel(level: Int): String = when (level) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light Warmth"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate Heat"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe (Throttling)"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown Risk"
            else -> "Not Available"
        }
    }
}
