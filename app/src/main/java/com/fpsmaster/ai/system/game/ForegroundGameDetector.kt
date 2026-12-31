package com.fpsmaster.ai.system.game

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process

/**
 * Detects the current foreground app package using Android's documented UsageStatsManager API.
 * Does not interfere with other applications or abuse AccessibilityService.
 */
class ForegroundGameDetector(context: Context) {

    private val appContext = context.applicationContext
    private val usageStatsManager =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    private var lastDetectedPackage: String? = null

    fun hasUsageAccess(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                appContext.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Queries the latest foreground resume event within [lookbackMs].
     * Retains the last known package if no new transition event occurred during the lookback window.
     */
    fun getForegroundPackage(lookbackMs: Long = 15_000L): String? {
        if (!hasUsageAccess()) return null
        val end = System.currentTimeMillis()
        val start = (end - lookbackMs).coerceAtLeast(0L)
        return runCatching {
            val events = usageStatsManager.queryEvents(start, end)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTs = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isForeground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                if (isForeground && event.timeStamp >= latestTs && !event.packageName.isNullOrBlank()) {
                    latestTs = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            if (latestPkg != null) {
                lastDetectedPackage = latestPkg
            }
            latestPkg ?: lastDetectedPackage
        }.getOrNull()
    }

    fun resetCache() {
        lastDetectedPackage = null
    }
}
