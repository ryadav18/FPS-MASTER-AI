package com.fpsmaster.ai.system.optimization

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.fpsmaster.ai.data.db.OperationLogDao
import com.fpsmaster.ai.data.db.OperationLogEntity
import com.fpsmaster.ai.data.db.SettingSnapshotDao
import com.fpsmaster.ai.data.db.SettingSnapshotEntity
import com.fpsmaster.ai.domain.model.OperationApplyOutcome
import com.fpsmaster.ai.domain.model.OptimizationAction
import com.fpsmaster.ai.domain.model.OptimizationPlan
import com.fpsmaster.ai.domain.model.RestoreOutcome
import com.fpsmaster.ai.domain.model.SettingNamespace
import com.fpsmaster.ai.system.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Idempotent, reversible settings controller.
 * - Skips redundant writes if current OS value already matches desired value.
 * - Records previousValue, newValue, permissionStatus, and errorInfo in OperationLogEntity.
 * - Supports Android 12–17 per-app Game Mode downscale + mode reset.
 */
class SystemSettingsController(
    context: Context,
    private val shizukuManager: ShizukuManager,
    private val snapshotDao: SettingSnapshotDao,
    private val operationLogDao: OperationLogDao
) {
    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun canWriteSystemSettings(): Boolean = Settings.System.canWrite(appContext)
    fun hasDndAccess(): Boolean = notificationManager.isNotificationPolicyAccessGranted

    suspend fun applyPlan(
        plan: OptimizationPlan,
        sessionId: Long?
    ): List<OperationApplyOutcome> = withContext(Dispatchers.IO) {
        val outcomes = mutableListOf<OperationApplyOutcome>()
        for (action in plan.actions) {
            if (!action.isSupported) {
                logOp(
                    category = "OPTIMIZATION",
                    title = action.label,
                    detail = "Skipped: ${action.statusNote}",
                    success = false,
                    permissionStatus = "Missing (${action.requiresPermissionLabel})",
                    previousValue = null,
                    newValue = action.desiredValue,
                    errorInfo = action.statusNote
                )
                outcomes += OperationApplyOutcome(
                    action = action,
                    originalValue = null,
                    verifiedValue = null,
                    success = false,
                    message = "Skipped: ${action.statusNote}"
                )
                continue
            }
            outcomes += applyAction(action, sessionId)
        }
        outcomes
    }

    suspend fun applyAction(
        action: OptimizationAction,
        sessionId: Long?
    ): OperationApplyOutcome = withContext(Dispatchers.IO) {
        val originalValue = readCurrentValue(action.namespace, action.key, action.targetPackage)
        val permStatus = when (action.namespace) {
            SettingNamespace.ANDROID_SYSTEM -> if (canWriteSystemSettings()) "WRITE_SETTINGS Granted" else "Denied"
            SettingNamespace.ANDROID_DND -> if (hasDndAccess()) "DND Access Granted" else "Denied"
            SettingNamespace.SHIZUKU_SYSTEM,
            SettingNamespace.SHIZUKU_GLOBAL,
            SettingNamespace.SHIZUKU_GAME_MODE -> if (shizukuManager.isReady) "Shizuku Authorized" else "Not Authorized"
        }

        // Idempotency guard: avoid repeatedly executing commands if already applied!
        if (originalValue != null && valuesMatch(action.key, originalValue, action.desiredValue)) {
            val msg = "Already set to '$originalValue' — skipped redundant write."
            logOp("OPTIMIZATION", action.label, msg, true, permStatus, originalValue, action.desiredValue, null)
            return@withContext OperationApplyOutcome(action, originalValue, originalValue, true, msg)
        }

        val applyResult = when (action.namespace) {
            SettingNamespace.ANDROID_SYSTEM -> applyViaWriteSettings(action.key, action.desiredValue)
            SettingNamespace.SHIZUKU_SYSTEM -> applyViaShizukuSettings("system", action.key, action.desiredValue)
            SettingNamespace.SHIZUKU_GLOBAL -> applyViaShizukuSettings("global", action.key, action.desiredValue)
            SettingNamespace.ANDROID_DND -> applyDnd(action.desiredValue)
            SettingNamespace.SHIZUKU_GAME_MODE -> applyGameModeAction(action.key, action.targetPackage, action.desiredValue)
        }

        if (!applyResult.first) {
            logOp("OPTIMIZATION", action.label, "Failed: ${applyResult.second}", false, permStatus, originalValue, action.desiredValue, applyResult.second)
            return@withContext OperationApplyOutcome(
                action = action,
                originalValue = originalValue,
                verifiedValue = null,
                success = false,
                message = applyResult.second
            )
        }

        val verified = readCurrentValue(action.namespace, action.key, action.targetPackage)

        if (action.canRestore) {
            snapshotDao.insert(
                SettingSnapshotEntity(
                    sessionId = sessionId,
                    namespace = action.namespace.name,
                    settingKey = action.key,
                    targetPackage = action.targetPackage,
                    originalValue = originalValue,
                    appliedValue = action.desiredValue,
                    verifiedValue = verified
                )
            )
        }

        val verifiedOk = verified == null || valuesMatch(action.key, verified, action.desiredValue)
        val msg = if (verifiedOk) {
            "Applied & verified (${verified ?: action.desiredValue}). Prev: ${originalValue ?: "unset"}"
        } else {
            "Command accepted, OS reported '$verified' instead of '${action.desiredValue}' (ROM may override)."
        }
        logOp("OPTIMIZATION", action.label, msg, true, permStatus, originalValue, verified ?: action.desiredValue, if (verifiedOk) null else "ROM value mismatch")

        OperationApplyOutcome(
            action = action,
            originalValue = originalValue,
            verifiedValue = verified,
            success = true,
            message = msg
        )
    }

    suspend fun restorePendingForSession(sessionId: Long?): RestoreOutcome = withContext(Dispatchers.IO) {
        val pending = if (sessionId != null) {
            snapshotDao.getPendingForSession(sessionId)
        } else {
            snapshotDao.getPendingRestores()
        }
        restoreSnapshots(pending)
    }

    suspend fun restoreAllPending(): RestoreOutcome = withContext(Dispatchers.IO) {
        restoreSnapshots(snapshotDao.getPendingRestores())
    }

    suspend fun resetGameModeForPackage(pkg: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        restoreGameMode(pkg, null)
    }

    suspend fun applyQuickRefreshRate(hz: Float, sessionId: Long?): OperationApplyOutcome {
        val hzText = if (hz % 1f == 0f) hz.toInt().toString() else "%.1f".format(hz)
        val useShizuku = shizukuManager.isReady
        val action = OptimizationAction(
            key = "peak_refresh_rate",
            label = "Refresh Rate → ${hzText}Hz",
            explanation = "Sets peak_refresh_rate to ${hzText}Hz (reversible).",
            namespace = if (useShizuku) SettingNamespace.SHIZUKU_SYSTEM else SettingNamespace.ANDROID_SYSTEM,
            desiredValue = hzText,
            isSupported = useShizuku || canWriteSystemSettings(),
            requiresPermissionLabel = if (useShizuku) "Shizuku" else "Modify System Settings"
        )
        return applyAction(action, sessionId)
    }

    suspend fun applyQuickBrightnessPercent(percent: Int, sessionId: Long?): OperationApplyOutcome {
        val raw = ((percent.coerceIn(10, 100) / 100f) * 255f).toInt().coerceIn(20, 255)
        val useWrite = canWriteSystemSettings()
        val action = OptimizationAction(
            key = "screen_brightness",
            label = "Brightness → $percent%",
            explanation = "Sets screen brightness to $percent% ($raw/255).",
            namespace = if (useWrite) SettingNamespace.ANDROID_SYSTEM else SettingNamespace.SHIZUKU_SYSTEM,
            desiredValue = raw.toString(),
            isSupported = useWrite || shizukuManager.isReady,
            requiresPermissionLabel = "Modify System Settings or Shizuku"
        )
        return applyAction(action, sessionId)
    }

    private fun valuesMatch(key: String, current: String, desired: String): Boolean {
        if (current.equals(desired, ignoreCase = true)) return true
        if (key == "peak_refresh_rate" || key == "min_refresh_rate" || key.endsWith("_scale")) {
            val c = current.toFloatOrNull()
            val d = desired.toFloatOrNull()
            if (c != null && d != null && kotlin.math.abs(c - d) < 0.05f) return true
        }
        if (key == "game_mode" && current.contains(desired, ignoreCase = true)) return true
        return false
    }

    private suspend fun restoreSnapshots(snapshots: List<SettingSnapshotEntity>): RestoreOutcome {
        if (snapshots.isEmpty()) {
            return RestoreOutcome(0, 0, 0, listOf("No pending temporary settings to restore."))
        }

        var restored = 0
        var failed = 0
        val details = mutableListOf<String>()

        for (snap in snapshots.asReversed()) {
            val ns = runCatching { SettingNamespace.valueOf(snap.namespace) }.getOrNull()
            if (ns == null) {
                failed++
                details += "Unknown namespace for ${snap.settingKey}"
                continue
            }
            val (ok, msg) = when (ns) {
                SettingNamespace.ANDROID_SYSTEM -> restoreWriteSettings(snap.settingKey, snap.originalValue)
                SettingNamespace.SHIZUKU_SYSTEM -> restoreShizukuSetting("system", snap.settingKey, snap.originalValue)
                SettingNamespace.SHIZUKU_GLOBAL -> restoreShizukuSetting("global", snap.settingKey, snap.originalValue)
                SettingNamespace.ANDROID_DND -> restoreDnd(snap.originalValue)
                SettingNamespace.SHIZUKU_GAME_MODE -> restoreGameMode(snap.targetPackage, snap.originalValue)
            }

            if (ok) {
                restored++
                snapshotDao.update(
                    snap.copy(restored = true, restoreError = null, restoredAtMs = System.currentTimeMillis())
                )
                details += "Restored ${snap.settingKey} → ${snap.originalValue ?: "default"}"
                logOp("RESTORE", "Restored ${snap.settingKey}", msg, true, "Active", snap.appliedValue, snap.originalValue ?: "default", null)
            } else {
                failed++
                snapshotDao.update(snap.copy(restoreError = msg))
                details += "Failed to restore ${snap.settingKey}: $msg"
                logOp("RESTORE", "Restore failed: ${snap.settingKey}", msg, false, "Check Permission", snap.appliedValue, snap.originalValue, msg)
            }
        }

        return RestoreOutcome(snapshots.size, restored, failed, details)
    }

    suspend fun readCurrentValue(
        namespace: SettingNamespace,
        key: String,
        targetPackage: String?
    ): String? = when (namespace) {
        SettingNamespace.ANDROID_SYSTEM -> runCatching { Settings.System.getString(contentResolver, key) }.getOrNull()
        SettingNamespace.SHIZUKU_SYSTEM -> {
            val res = shizukuManager.executeAllowedCommand("Read system/$key", arrayOf("settings", "get", "system", key), 2000L, recordLog = false)
            if (res.isSuccess) res.stdout.takeIf { it.isNotBlank() && it != "null" } else null
        }
        SettingNamespace.SHIZUKU_GLOBAL -> {
            val res = shizukuManager.executeAllowedCommand("Read global/$key", arrayOf("settings", "get", "global", key), 2000L, recordLog = false)
            if (res.isSuccess) res.stdout.takeIf { it.isNotBlank() && it != "null" } else null
        }
        SettingNamespace.ANDROID_DND -> notificationManager.currentInterruptionFilter.toString()
        SettingNamespace.SHIZUKU_GAME_MODE -> {
            if (targetPackage.isNullOrBlank()) null
            else {
                val res = shizukuManager.executeAllowedCommand("Read game mode ($targetPackage)", arrayOf("cmd", "game", "mode", targetPackage), 2500L, recordLog = false)
                if (res.isSuccess) res.stdout.trim().takeIf { it.isNotBlank() } else null
            }
        }
    }

    private fun applyViaWriteSettings(key: String, value: String): Pair<Boolean, String> {
        if (!canWriteSystemSettings()) return false to "Modify System Settings permission not granted."
        return runCatching {
            val ok = Settings.System.putString(contentResolver, key, value)
            if (ok) true to "Updated $key to $value" else false to "OS rejected $key"
        }.getOrElse { false to (it.message ?: "Write error") }
    }

    private fun restoreWriteSettings(key: String, original: String?): Pair<Boolean, String> {
        if (!canWriteSystemSettings()) return false to "Modify System Settings permission revoked."
        return runCatching {
            if (original == null) true to "Original value was unset."
            else {
                val ok = Settings.System.putString(contentResolver, key, original)
                if (ok) true to "Reverted $key to $original" else false to "OS rejected revert of $key"
            }
        }.getOrElse { false to (it.message ?: "Revert error") }
    }

    private suspend fun applyViaShizukuSettings(ns: String, key: String, value: String): Pair<Boolean, String> {
        val res = shizukuManager.executeAllowedCommand("Apply $ns/$key = $value", arrayOf("settings", "put", ns, key, value), 3000L)
        return if (res.isSuccess) true to "OK" else false to (res.rejectionReason.ifBlank { res.stderr.ifBlank { "Exit ${res.exitCode}" } })
    }

    private suspend fun restoreShizukuSetting(ns: String, key: String, original: String?): Pair<Boolean, String> {
        val args = if (original == null) arrayOf("settings", "delete", ns, key) else arrayOf("settings", "put", ns, key, original)
        val res = shizukuManager.executeAllowedCommand("Restore $ns/$key", args, 3000L)
        return if (res.isSuccess) true to "Restored" else false to (res.stderr.ifBlank { "Exit ${res.exitCode}" })
    }

    private suspend fun applyGameModeAction(key: String, pkg: String?, desiredValue: String): Pair<Boolean, String> {
        if (pkg.isNullOrBlank()) return false to "No target package selected."
        if (key == "game_downscale" || desiredValue.startsWith("downscale:")) {
            val ratio = desiredValue.removePrefix("downscale:")
            val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                arrayOf("cmd", "game", "set", "--mode", "2", "--downscale", ratio, pkg)
            } else {
                arrayOf("cmd", "game", "downscale", ratio, pkg)
            }
            val res = shizukuManager.executeAllowedCommand("Per-App Render Scale $ratio ($pkg)", args, 3500L)
            return if (res.isSuccess) true to res.stdout.ifBlank { "Applied downscale $ratio" }
            else false to res.stderr.ifBlank { res.stdout.ifBlank { "Exit ${res.exitCode}" } }
        }
        val res = shizukuManager.executeAllowedCommand("Game Mode → $desiredValue ($pkg)", arrayOf("cmd", "game", "mode", desiredValue, pkg), 3500L)
        return if (res.isSuccess) true to res.stdout.ifBlank { "Applied $desiredValue" }
        else false to res.stderr.ifBlank { res.stdout.ifBlank { "Exit ${res.exitCode}" } }
    }

    private suspend fun restoreGameMode(pkg: String?, original: String?): Pair<Boolean, String> {
        if (pkg.isNullOrBlank()) return true to "No package to reset."
        val res = shizukuManager.executeAllowedCommand("Reset Game Mode ($pkg)", arrayOf("cmd", "game", "reset", pkg), 3500L)
        return if (res.isSuccess) true to "Reset Game Mode for $pkg (was ${original ?: "default"})"
        else false to res.stderr.ifBlank { "Exit ${res.exitCode}" }
    }

    fun toggleDnd(enable: Boolean): Pair<Boolean, String> {
        if (!hasDndAccess()) return false to "Do Not Disturb access not granted."
        return runCatching {
            val filter = if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
            notificationManager.setInterruptionFilter(filter)
            true to if (enable) "DND enabled (Priority)" else "DND disabled"
        }.getOrElse { false to (it.message ?: "DND toggle error") }
    }

    fun isDndEnabled(): Boolean =
        notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    private fun applyDnd(mode: String): Pair<Boolean, String> = toggleDnd(mode != "all" && mode != "off")

    private fun restoreDnd(original: String?): Pair<Boolean, String> {
        if (!hasDndAccess()) return false to "DND access revoked."
        val filter = original?.toIntOrNull() ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return runCatching {
            notificationManager.setInterruptionFilter(filter)
            true to "Restored interruption filter $filter"
        }.getOrElse { false to (it.message ?: "DND restore error") }
    }

    private suspend fun logOp(
        category: String,
        title: String,
        detail: String,
        success: Boolean,
        permissionStatus: String,
        previousValue: String?,
        newValue: String?,
        errorInfo: String?
    ) {
        operationLogDao.insert(
            OperationLogEntity(
                category = category,
                actionTitle = title,
                detail = detail,
                success = success,
                permissionStatus = permissionStatus,
                previousValue = previousValue,
                newValue = newValue,
                errorInfo = errorInfo
            )
        )
    }
}
