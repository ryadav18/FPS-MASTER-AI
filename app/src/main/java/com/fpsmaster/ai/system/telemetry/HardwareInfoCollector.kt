package com.fpsmaster.ai.system.telemetry

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.opengl.GLES20
import android.os.Build
import android.view.Display
import android.view.ViewConfiguration
import com.fpsmaster.ai.domain.model.CpuHardwareInfo
import com.fpsmaster.ai.domain.model.GpuHardwareInfo
import com.fpsmaster.ai.domain.model.TouchSpecs
import com.fpsmaster.ai.system.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface

/**
 * Reads genuine CPU, GPU (via headless EGL10/GLES20 offscreen context — works on ALL devices
 * without root or Shizuku), and Touch Input configuration specs.
 */
class HardwareInfoCollector(
    context: Context,
    private val shizukuManager: ShizukuManager
) {
    private val appContext = context.applicationContext
    private val pm = appContext.packageManager
    private val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    @Volatile
    private var cachedGpuInfo: GpuHardwareInfo? = null

    suspend fun readCpuInfo(): CpuHardwareInfo = withContext(Dispatchers.IO) {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtMost(16)
        val curFreqs = mutableListOf<Int>()
        val minFreqs = mutableListOf<Int>()
        val maxFreqs = mutableListOf<Int>()
        val availFreqs = sortedSetOf<Int>()

        for (i in 0 until cores) {
            readFreqMhz("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")?.let { curFreqs += it }
            readFreqMhz("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_min_freq")?.let { minFreqs += it }
            readFreqMhz("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")?.let { maxFreqs += it }
            readAvailFreqs("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_available_frequencies")?.let {
                availFreqs.addAll(it)
            }
        }

        // Optional Shizuku probe for core 0 min/max/available if direct sysfs was restricted
        if (curFreqs.isEmpty() && shizukuManager.isReady) {
            val cur = shizukuCat("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")?.toLongOrNull()
            if (cur != null && cur > 0) curFreqs += (cur / 1000L).toInt()
            val min = shizukuCat("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_min_freq")?.toLongOrNull()
            if (min != null && min > 0) minFreqs += (min / 1000L).toInt()
            val max = shizukuCat("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")?.toLongOrNull()
            if (max != null && max > 0) maxFreqs += (max / 1000L).toInt()
            shizukuCat("/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies")?.let { raw ->
                raw.split(Regex("\\s+")).mapNotNull { it.toLongOrNull()?.div(1000L)?.toInt() }
                    .filter { it in 100..5000 }
                    .let { availFreqs.addAll(it) }
            }
        }

        val socModel = listOfNotNull(
            Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != "unknown" },
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != "unknown" }
        ).joinToString(" ").ifBlank { Build.HARDWARE.ifBlank { "Unknown SoC" } }

        val arch = System.getProperty("os.arch").orEmpty().ifBlank {
            Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "Unknown" }
        }

        CpuHardwareInfo(
            architecture = arch,
            socModel = socModel,
            coreCount = cores,
            abis = Build.SUPPORTED_ABIS.toList(),
            coreCurrentFreqMhz = curFreqs,
            coreMinFreqMhz = minFreqs,
            coreMaxFreqMhz = maxFreqs,
            availableFrequenciesMhz = availFreqs.toList()
        )
    }

    suspend fun readGpuInfo(): GpuHardwareInfo = withContext(Dispatchers.IO) {
        cachedGpuInfo?.let { return@withContext it }

        val eglData = probeOpenGlInfo()
        val vulkanSupported = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION) ||
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)

        var model = eglData?.renderer?.takeIf { it.isNotBlank() } ?: "Not Available"
        var vendor = eglData?.vendor?.takeIf { it.isNotBlank() } ?: "Not Available"
        val driver = eglData?.version?.takeIf { it.isNotBlank() } ?: "Not Available"
        val availFreqs = mutableListOf<Int>()

        // Optional sysfs / Shizuku enrichment (read-only)
        val gpuFreqPaths = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_available_frequencies",
            "/sys/class/devfreq/gpufreq/available_frequencies"
        )
        for (p in gpuFreqPaths) {
            val raw = readFileSafe(p) ?: if (shizukuManager.isReady) shizukuCat(p) else null
            if (!raw.isNullOrBlank()) {
                raw.split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }.forEach { num ->
                    val mhz = when {
                        num > 10_000_000L -> (num / 1_000_000L).toInt()
                        num > 10_000L -> (num / 1_000L).toInt()
                        else -> num.toInt()
                    }
                    if (mhz in 50..2500) availFreqs += mhz
                }
                if (availFreqs.isNotEmpty()) break
            }
        }

        if (model == "Not Available" && shizukuManager.isReady) {
            val kgslModel = shizukuCat("/sys/class/kgsl/kgsl-3d0/gpu_model")
            val maliInfo = shizukuCat("/sys/class/misc/mali0/device/gpuinfo")
            val picked = kgslModel ?: maliInfo
            if (!picked.isNullOrBlank()) {
                model = picked.trim()
                if (vendor == "Not Available") {
                    vendor = when {
                        picked.contains("Adreno", true) -> "Qualcomm"
                        picked.contains("Mali", true) || picked.contains("Immortalis", true) -> "ARM"
                        else -> "SoC Vendor"
                    }
                }
            }
        }

        val info = GpuHardwareInfo(
            model = model,
            vendor = vendor,
            driverVersion = driver,
            openGlVersion = if (driver != "Not Available") driver.substringBefore(" (").trim() else "Not Available",
            vulkanSupported = vulkanSupported,
            availableFreqsMhz = availFreqs.distinct().sorted(),
            source = if (eglData != null) "EGL10 / GLES20" else if (shizukuManager.isReady) "Shizuku sysfs" else "Restricted"
        )
        if (info.model != "Not Available") {
            cachedGpuInfo = info
        }
        info
    }

    fun readTouchSpecs(): TouchSpecs {
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
        val rates = display?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted().orEmpty()
        val maxHz = rates.maxOrNull() ?: (display?.refreshRate ?: 60f)
        val activeHz = display?.mode?.refreshRate ?: (display?.refreshRate ?: 60f)
        val vc = ViewConfiguration.get(appContext)
        val distinctMulti = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT)
        val jazzhandMulti = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_JAZZHAND)
        val isRealme = Build.MANUFACTURER.contains("realme", true) || Build.BRAND.contains("realme", true)

        return TouchSpecs(
            displayMaxRefreshHz = maxHz,
            displayActiveRefreshHz = activeHz,
            touchSlopPx = vc.scaledTouchSlop,
            longPressTimeoutMs = ViewConfiguration.getLongPressTimeout(),
            doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout(),
            multiTouchDistinct = distinctMulti,
            multiTouchJazzhand = jazzhandMulti,
            touchSamplingRateInfo = "Not exposed by standard Android API (hardware digitizer rate is managed by kernel/OEM firmware).",
            compatibilityNote = if (isRealme) {
                "ColorOS / Realme UI controls game touch-sampling boost (e.g., HyperTouch) inside system firmware. Use the Touch Response Pad below to measure UI event timing locally."
            } else {
                "No public Android API lets third-party apps raise kernel touch polling rate. Keep display refresh at max supported Hz for lowest frame-to-input latency."
            }
        )
    }

    private data class GlStrings(val renderer: String, val vendor: String, val version: String)

    private fun probeOpenGlInfo(): GlStrings? = runCatching {
        val egl = javax.microedition.khronos.egl.EGLContext.getEGL() as EGL10
        val display: EGLDisplay = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
        if (display == EGL10.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!egl.eglInitialize(display, version)) return null

        var surface: EGLSurface = EGL10.EGL_NO_SURFACE
        var context: EGLContext = EGL10.EGL_NO_CONTEXT
        try {
            val configSpec = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!egl.eglChooseConfig(display, configSpec, configs, 1, numConfig) || numConfig[0] == 0) {
                return null
            }
            val config = configs[0] ?: return null
            val ctxAttribs = intArrayOf(0x3098, 2, EGL10.EGL_NONE) // EGL_CONTEXT_CLIENT_VERSION = 2
            context = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttribs)
            if (context == EGL10.EGL_NO_CONTEXT) return null

            val surfAttribs = intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE)
            surface = egl.eglCreatePbufferSurface(display, config, surfAttribs)
            if (surface == EGL10.EGL_NO_SURFACE) return null

            if (!egl.eglMakeCurrent(display, surface, surface, context)) return null
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty()
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty()
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
            if (renderer.isBlank() && vendor.isBlank()) null else GlStrings(renderer, vendor, glVersion)
        } finally {
            egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
            if (surface != EGL10.EGL_NO_SURFACE) egl.eglDestroySurface(display, surface)
            if (context != EGL10.EGL_NO_CONTEXT) egl.eglDestroyContext(display, context)
            egl.eglTerminate(display)
        }
    }.getOrNull()

    private fun readFileSafe(path: String): String? =
        runCatching { File(path).takeIf { it.canRead() }?.readText()?.trim() }.getOrNull()

    private fun readFreqMhz(path: String): Int? =
        readFileSafe(path)?.toLongOrNull()?.takeIf { it > 0 }?.div(1000L)?.toInt()

    private fun readAvailFreqs(path: String): List<Int>? =
        readFileSafe(path)?.split(Regex("\\s+"))
            ?.mapNotNull { it.toLongOrNull()?.div(1000L)?.toInt() }
            ?.filter { it in 100..5000 }
            ?.takeIf { it.isNotEmpty() }

    private suspend fun shizukuCat(path: String): String? {
        val res = shizukuManager.executeAllowedCommand(
            actionTitle = "Read $path",
            args = arrayOf("cat", path),
            timeoutMs = 1500L,
            recordLog = false
        )
        return if (res.isSuccess && res.stdout.isNotBlank()) res.stdout.trim() else null
    }
}
