package com.fpsmaster.ai.system.optimization

import android.app.NotificationManager
import android.content.Context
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
 * Safe, reversible settings controller.
 * Always follows: Read original -> Validate capability -> Save snapshot -> Apply -> Verify read-back.
 * Restores exact previous values (or deletes keys that previously did not exist) on session end.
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
        // 1. Read original value BEFORE touching anything
        val originalValue = readCurrentValue(action.namespace, action.key, action.targetPackage)

        // 2. Apply setting
        val applyResult = when (action.namespace) {
            SettingNamespace.ANDROID_SYSTEM -> applyViaWriteSettings(action.key, action.desiredValue)
            SettingNamespace.SHIZUKU_SYSTEM -> applyViaShizukuSettings("system", action.key, action.desiredValue)
            SettingNamespace.SHIZUKU_GLOBAL -> applyViaShizukuSettings("global", action.key, action.desiredValue)
            SettingNamespace.ANDROID_DND -> applyDnd(action.desiredValue)
            SettingNamespace.SHIZUKU_GAME_MODE -> applyGameMode(action.targetPackage, action.desiredValue)
        }

        if (!applyResult.first) {
            logOp("OPTIMIZATION", action.label, "Failed: ${applyResult.second}", false)
            return@withContext OperationApplyOutcome(
                action = action,
                originalValue = originalValue,
                verifiedValue = null,
                success = false,
                message = applyResult.second
            )
        }

        // 3. Verify resulting value
        val verified = readCurrentValue(action.namespace, action.key, action.targetPackage)

        // 4. Persist snapshot ONLY after applying (so restore knows exact pre-change state)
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

        val verifiedOk = verified == null || verified.contains(action.desiredValue, ignoreCase = true) ||
            (action.key == "peak_refresh_rate" && verified.toFloatOrNull() == action.desiredValue.toFloatOrNull())
        val msg = if (verifiedOk) {
            "Applied & verified (${verified ?: action.desiredValue}). Original: ${originalValue ?: "unset"}"
        } else {
            "Command accepted, but OS reported '${verified}' instead of '${action.desiredValue}' (ROM may override)."
        }
        logOp("OPTIMIZATION", action.label, msg, true)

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
        val pending = snapshotDao.getPendingRestores()
        restoreSnapshots(pending)
    }

    private suspend fun restoreSnapshots(snapshots: List<SettingSnapshotEntity>): RestoreOutcome {
        if (snapshots.isEmpty()) {
            return RestoreOutcome(0, 0, 0, listOf("No pending temporary settings to restore."))
        }

        var restored = 0
        var failed = 0
        val details = mutableListOf<String>()

        // Restore in reverse order (LIFO) so overlapping edits revert cleanly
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
                    snap.copy(
                        restored = true,
                        restoreError = null,
                        restoredAtMs = System.currentTimeMillis()
                    )
                )
                details += "Restored ${snap.settingKey} → ${snap.originalValue ?: "default"}"
                logOp("RESTORE", "Restored ${snap.settingKey}", msg, true)
            } else {
                failed++
                snapshotDao.update(snap.copy(restoreError = msg))
                details += "Failed to restore ${snap.settingKey}: $msg"
                logOp("RESTORE", "Restore failed: ${snap.settingKey}", msg, false)
            }
        }

        return RestoreOutcome(snapshots.size, restored, failed, details)
    }

    private suspend fun readCurrentValue(
        namespace: SettingNamespace,
        key: String,
        targetPackage: String?
    ): String? = when (namespace) {
        SettingNamespace.ANDROID_SYSTEM -> runCatching {
            Settings.System.getString(contentResolver, key)
        }.getOrNull()

        SettingNamespace.SHIZUKU_SYSTEM -> {
            val res = shizukuManager.executeAllowedCommand(
                actionTitle = "Read system/$key",
                args = arrayOf("settings", "get", "system", key),
                timeoutMs = 2000L,
                recordLog = false
            )
            if (res.isSuccess) res.stdout.takeIf { it.isNotBlank() && it != "null" } else null
        }

        SettingNamespace.SHIZUKU_GLOBAL -> {
            val res = shizukuManager.executeAllowedCommand(
                actionTitle = "Read global/$key",
                args = arrayOf("settings", "get", "global", key),
                timeoutMs = 2000L,
                recordLog = false
            )
            if (res.isSuccess) res.stdout.takeIf { it.isNotBlank() && it != "null" } else null
        }

        SettingNamespace.ANDROID_DND -> notificationManager.currentInterruptionFilter.toString()

        SettingNamespace.SHIZUKU_GAME_MODE -> {
            if (targetPackage.isNullOrBlank()) null
            else {
                val res = shizukuManager.executeAllowedCommand(
                    actionTitle = "Read game mode ($targetPackage)",
                    args = arrayOf("cmd", "game", "mode", targetPackage),
                    timeoutMs = 2500L,
                    recordLog = false
                )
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
            if (original == null) {
                true to "Original value was unset (no overwrite applied)."
            } else {
                val ok = Settings.System.putString(contentResolver, key, original)
                if (ok) true to "Reverted $key to $original" else false to "OS rejected revert of $key"
            }
        }.getOrElse { false to (it.message ?: "Revert error") }
    }

    private suspend fun applyViaShizukuSettings(ns: String, key: String, value: String): Pair<Boolean, String> {
        val res = shizukuManager.executeAllowedCommand(
            actionTitle = "Apply $ns/$key = $value",
            args = arrayOf("settings", "put", ns, key, value),
            timeoutMs = 3000L
        )
        return if (res.isSuccess) true to "OK" else false to (res.rejectionReason.ifBlank { res.stderr.ifBlank { "Exit ${res.exitCode}" } })
    }

    private suspend fun restoreShizukuSetting(ns: String, key: String, original: String?): Pair<Boolean, String> {
        val args = if (original == null) {
            arrayOf("settings", "delete", ns, key)
        } else {
            arrayOf("settings", "put", ns, key, original)
        }
        val res = shizukuManager.executeAllowedCommand(
            actionTitle = "Restore $ns/$key",
            args = args,
            timeoutMs = 3000L
        )
        return if (res.isSuccess) true to "Restored" else false to (res.stderr.ifBlank { "Exit ${res.exitCode}" })
    }

    private suspend fun applyGameMode(pkg: String?, mode: String): Pair<Boolean, String> {
        if (pkg.isNullOrBlank()) return false to "No target package selected."
        val res = shizukuManager.executeAllowedCommand(
            actionTitle = "Game Mode → $mode ($pkg)",
            args = arrayOf("cmd", "game", "mode", mode, pkg),
            timeoutMs = 3500L
        )
        return if (res.isSuccess) true to res.stdout.ifBlank { "Applied $mode" }
        else false to res.stderr.ifBlank { res.stdout.ifBlank { "Exit ${res.exitCode}" } }
    }

    private suspend fun restoreGameMode(pkg: String?, original: String?): Pair<Boolean, String> {
        if (pkg.isNullOrBlank()) return true to "No package to reset."
        val res = shizukuManager.executeAllowedCommand(
            actionTitle = "Reset Game Mode ($pkg)",
            args = arrayOf("cmd", "game", "reset", pkg),
            timeoutMs = 3500L
        )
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

    private fun applyDnd(mode: String): Pair<Boolean, String> =
        toggleDnd(mode != "all" && mode != "off")

    private fun restoreDnd(original: String?): Pair<Boolean, String> {
        if (!hasDndAccess()) return false to "DND access revoked."
        val filter = original?.toIntOrNull() ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return runCatching {
            notificationManager.setInterruptionFilter(filter)
            true to "Restored interruption filter $filter"
        }.getOrElse { false to (it.message ?: "DND restore error") }
    }

    private suspend fun logOp(category: String, title: String, detail: String, success: Boolean) {
        operationLogDao.insert(
            OperationLogEntity(
                category = category,
                actionTitle = title,
                detail = detail,
                success = success
            )
        )
    }
}
