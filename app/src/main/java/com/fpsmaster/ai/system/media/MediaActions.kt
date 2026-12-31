package com.fpsmaster.ai.system.media

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import com.fpsmaster.ai.system.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles genuine screenshot & screen-recording shortcuts without Accessibility abuse.
 */
class MediaActions(
    context: Context,
    private val shizukuManager: ShizukuManager
) {
    private val appContext = context.applicationContext

    suspend fun takeScreenshotViaShizuku(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!shizukuManager.isReady) {
            return@withContext false to "Shizuku is not connected. Use ColorOS 3-finger swipe or Power + Volume Down, or connect Shizuku for 1-tap capture."
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dir = "/sdcard/Pictures/FPSMasterAI"
        val filePath = "$dir/fpsmaster_$stamp.png"

        val mkdirRes = shizukuManager.executeAllowedCommand(
            actionTitle = "Prepare Screenshot Folder",
            args = arrayOf("mkdir", "-p", dir),
            timeoutMs = 3000L
        )
        if (!mkdirRes.isSuccess) {
            return@withContext false to "Could not create Pictures/FPSMasterAI folder: ${mkdirRes.stderr}"
        }

        val capRes = shizukuManager.executeAllowedCommand(
            actionTitle = "Capture Screenshot",
            args = arrayOf("screencap", "-p", filePath),
            timeoutMs = 6000L
        )
        if (!capRes.isSuccess) {
            return@withContext false to "Screenshot failed: ${capRes.stderr.ifBlank { capRes.rejectionReason }}"
        }

        MediaScannerConnection.scanFile(appContext, arrayOf(filePath), arrayOf("image/png"), null)
        true to "Saved screenshot: Pictures/FPSMasterAI/fpsmaster_$stamp.png"
    }

    /**
     * Attempts to open OEM screen recorder app if installed (ColorOS / Realme / Oplus).
     * Never shows a fake recording indicator.
     */
    fun launchScreenRecorderShortcut(): Pair<Boolean, String> {
        val candidates = listOf(
            "com.coloros.screenrecorder",
            "com.oplus.screenrecorder"
        )
        val pm = appContext.packageManager
        for (pkg in candidates) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return runCatching {
                    appContext.startActivity(intent)
                    true to "Opened system screen recorder."
                }.getOrElse { false to "Could not launch system recorder: ${it.message}" }
            }
        }
        return false to "No supported OEM screen recorder launcher found. Swipe down Quick Settings and tap Screen Recording."
    }
}
