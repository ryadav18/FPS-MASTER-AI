package com.fpsmaster.ai.system.game

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.fpsmaster.ai.data.db.AppDatabase
import com.fpsmaster.ai.data.db.GameEntity
import com.fpsmaster.ai.data.db.GameSessionEntity
import com.fpsmaster.ai.data.db.OperationLogEntity
import com.fpsmaster.ai.data.db.ProfileHistoryEntity
import com.fpsmaster.ai.data.db.TelemetrySampleEntity
import com.fpsmaster.ai.data.prefs.UserPreferences
import com.fpsmaster.ai.domain.engine.OptimizationPlanner
import com.fpsmaster.ai.domain.model.CustomOptimizationOptions
import com.fpsmaster.ai.domain.model.MetricValue
import com.fpsmaster.ai.domain.model.OperationApplyOutcome
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.RestoreOutcome
import com.fpsmaster.ai.domain.model.TelemetrySnapshot
import com.fpsmaster.ai.service.FloatingOverlayService
import com.fpsmaster.ai.system.optimization.SystemSettingsController
import com.fpsmaster.ai.system.shizuku.ShizukuManager
import com.fpsmaster.ai.system.telemetry.TelemetryCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

data class ActiveSessionState(
    val isActive: Boolean = false,
    val sessionId: Long? = null,
    val packageName: String? = null,
    val gameName: String? = null,
    val profileType: PerformanceProfileType = PerformanceProfileType.BALANCED,
    val startedElapsedMs: Long = 0L,
    val appliedOutcomes: List<OperationApplyOutcome> = emptyList(),
    val lastRestoreOutcome: RestoreOutcome? = null,
    val statusMessage: String = "Idle — ready for gaming session"
)

/**
 * Mutex-guarded session orchestrator preventing conflicting profile applications,
 * tracking genuine min/avg/max FPS, recording profile history, and restoring settings on exit.
 */
class GameSessionManager(
    context: Context,
    private val database: AppDatabase,
    private val preferences: UserPreferences,
    private val shizukuManager: ShizukuManager,
    private val telemetryCollector: TelemetryCollector,
    private val settingsController: SystemSettingsController
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val profileMutex = Mutex()

    private val _activeSession = MutableStateFlow(ActiveSessionState())
    val activeSession: StateFlow<ActiveSessionState> = _activeSession.asStateFlow()

    private val _latestTelemetry = MutableStateFlow(TelemetrySnapshot())
    val latestTelemetry: StateFlow<TelemetrySnapshot> = _latestTelemetry.asStateFlow()

    private val _telemetryHistory = MutableStateFlow<List<TelemetrySnapshot>>(emptyList())
    val telemetryHistory: StateFlow<List<TelemetrySnapshot>> = _telemetryHistory.asStateFlow()

    private val sessionFps = mutableListOf<Float>()
    private val sessionCpu = mutableListOf<Float>()
    private val sessionRamPct = mutableListOf<Float>()
    private var sessionMaxDeviceTemp: Float? = null
    private var sessionMaxBatteryTemp: Float? = null

    suspend fun sampleTelemetryNow(persistIfActive: Boolean = true): TelemetrySnapshot {
        val current = _activeSession.value
        val appSettings = preferences.settingsFlow.first()
        val duration = if (current.isActive && current.startedElapsedMs > 0L) {
            (SystemClock.elapsedRealtime() - current.startedElapsedMs).coerceAtLeast(0L)
        } else 0L

        val rawSnap = telemetryCollector.collectSnapshot(
            activeGamePackage = current.packageName,
            sessionDurationMs = duration,
            samplingIntervalMs = appSettings.telemetryIntervalMs,
            allowShizukuProbes = shizukuManager.isReady
        )

        if (current.isActive) {
            rawSnap.fps.valueOrNull()?.let { sessionFps += it }
            rawSnap.cpuUsagePercent.valueOrNull()?.let { sessionCpu += it }
            rawSnap.ramUsedPercent.valueOrNull()?.let { sessionRamPct += it }
            rawSnap.deviceTempC.valueOrNull()?.let { t -> sessionMaxDeviceTemp = maxOf(sessionMaxDeviceTemp ?: t, t) }
            rawSnap.batteryTempC.valueOrNull()?.let { t -> sessionMaxBatteryTemp = maxOf(sessionMaxBatteryTemp ?: t, t) }
        }

        // Attach genuine session/window min/avg/max FPS when available
        val historyFps = if (current.isActive && sessionFps.isNotEmpty()) {
            sessionFps
        } else {
            (_telemetryHistory.value.mapNotNull { it.fps.valueOrNull() } + listOfNotNull(rawSnap.fps.valueOrNull()))
        }
        val enriched = if (historyFps.isNotEmpty()) {
            rawSnap.copy(
                fpsAvg = MetricValue.Available(historyFps.average().toFloat(), "Measured"),
                fpsMin = MetricValue.Available(historyFps.minOrNull() ?: 0f, "Measured"),
                fpsMax = MetricValue.Available(historyFps.maxOrNull() ?: 0f, "Measured")
            )
        } else rawSnap

        _latestTelemetry.value = enriched
        _telemetryHistory.update { list -> (list + enriched).takeLast(MAX_HISTORY_POINTS) }

        if (current.isActive && persistIfActive && current.sessionId != null) {
            database.telemetrySampleDao().insert(
                TelemetrySampleEntity(
                    sessionId = current.sessionId,
                    timestampMs = enriched.timestampMs,
                    cpuUsage = enriched.cpuUsagePercent.valueOrNull(),
                    cpuFreqMhz = enriched.cpuFrequencyMhz.valueOrNull(),
                    gpuUsage = enriched.gpuUsagePercent.valueOrNull(),
                    gpuFreqMhz = enriched.gpuFrequencyMhz.valueOrNull(),
                    ramUsedMb = enriched.ramUsedMb.valueOrNull(),
                    ramTotalMb = enriched.ramTotalMb.valueOrNull(),
                    deviceTempC = enriched.deviceTempC.valueOrNull(),
                    batteryTempC = enriched.batteryTempC.valueOrNull(),
                    batteryPercent = enriched.batteryPercent.valueOrNull(),
                    refreshRateHz = enriched.refreshRateHz.valueOrNull(),
                    fps = enriched.fps.valueOrNull(),
                    thermalStatusLevel = enriched.thermalStatusLevel
                )
            )
        }
        return enriched
    }

    suspend fun startSession(game: GameEntity, triggeredAutomatically: Boolean) = profileMutex.withLock {
        val current = _activeSession.value
        if (current.isActive && current.packageName == game.packageName) return@withLock
        if (current.isActive) {
            endActiveSessionUnlocked("Switched game")
        }

        val profile = runCatching { PerformanceProfileType.valueOf(game.profileType) }
            .getOrDefault(PerformanceProfileType.BALANCED)
        val appSettings = preferences.settingsFlow.first()
        val customOptions = loadCustomOptions(profile).let {
            if (game.enableAutoDnd || appSettings.autoDndEnabled) it.copy(enableDndDuringSession = true) else it
        }

        sessionFps.clear()
        sessionCpu.clear()
        sessionRamPct.clear()
        sessionMaxDeviceTemp = null
        sessionMaxBatteryTemp = null

        val sessionId = database.gameSessionDao().insert(
            GameSessionEntity(
                packageName = game.packageName,
                gameName = game.displayName,
                profileUsed = profile.displayName,
                startedAtMs = System.currentTimeMillis(),
                active = true
            )
        )

        val plan = OptimizationPlanner.buildPlan(
            profile = profile,
            targetPackage = game.packageName,
            deviceInfo = telemetryCollector.readDeviceInfo(),
            shizukuReady = shizukuManager.isReady,
            hasWriteSettings = settingsController.canWriteSystemSettings(),
            hasDndAccess = settingsController.hasDndAccess(),
            customOptions = customOptions
        )

        val outcomes = settingsController.applyPlan(plan, sessionId)
        val appliedCount = outcomes.count { it.success }
        val modeWord = if (triggeredAutomatically) "Auto-activated" else "Started"
        val statusMsg = "$modeWord ${game.displayName} (${profile.shortName}) · $appliedCount/${outcomes.size} actions succeeded"

        database.profileHistoryDao().insert(
            ProfileHistoryEntity(
                profileType = profile.displayName,
                targetPackage = game.packageName,
                appliedCount = appliedCount,
                totalCount = outcomes.size,
                summary = statusMsg
            )
        )

        _activeSession.value = ActiveSessionState(
            isActive = true,
            sessionId = sessionId,
            packageName = game.packageName,
            gameName = game.displayName,
            profileType = profile,
            startedElapsedMs = SystemClock.elapsedRealtime(),
            appliedOutcomes = outcomes,
            statusMessage = statusMsg
        )

        database.operationLogDao().insert(
            OperationLogEntity(
                category = "SESSION",
                actionTitle = "Session Started: ${game.displayName}",
                detail = statusMsg,
                success = true,
                permissionStatus = if (shizukuManager.isReady) "Shizuku Ready" else "Standard Mode"
            )
        )

        if (game.showFloatingPanel && appSettings.overlayAutoShowOnGame && Settings.canDrawOverlays(appContext)) {
            startOverlaySafely()
        }
    }

    suspend fun applyManualProfile(
        profile: PerformanceProfileType,
        targetPackage: String?,
        customOptions: CustomOptimizationOptions? = null
    ): List<OperationApplyOutcome> = profileMutex.withLock {
        val options = customOptions ?: loadCustomOptions(profile)
        val plan = OptimizationPlanner.buildPlan(
            profile = profile,
            targetPackage = targetPackage,
            deviceInfo = telemetryCollector.readDeviceInfo(),
            shizukuReady = shizukuManager.isReady,
            hasWriteSettings = settingsController.canWriteSystemSettings(),
            hasDndAccess = settingsController.hasDndAccess(),
            customOptions = options
        )
        val sessionId = _activeSession.value.sessionId
        val outcomes = settingsController.applyPlan(plan, sessionId)
        val okCount = outcomes.count { it.success }
        preferences.setSelectedProfile(profile)

        database.profileHistoryDao().insert(
            ProfileHistoryEntity(
                profileType = profile.displayName,
                targetPackage = targetPackage,
                appliedCount = okCount,
                totalCount = outcomes.size,
                summary = "Manual apply: $okCount/${outcomes.size} succeeded"
            )
        )

        _activeSession.update {
            it.copy(
                profileType = profile,
                appliedOutcomes = outcomes,
                statusMessage = "${profile.shortName} applied · $okCount/${outcomes.size} succeeded"
            )
        }
        outcomes
    }

    suspend fun endActiveSession(reason: String = "Game closed"): RestoreOutcome = profileMutex.withLock {
        endActiveSessionUnlocked(reason)
    }

    private suspend fun endActiveSessionUnlocked(reason: String): RestoreOutcome {
        val current = _activeSession.value
        val restoreOutcome = settingsController.restorePendingForSession(current.sessionId)

        if (current.sessionId != null) {
            val activeEntity = database.gameSessionDao().getActiveSession()
            if (activeEntity != null && activeEntity.id == current.sessionId) {
                database.gameSessionDao().update(
                    activeEntity.copy(
                        endedAtMs = System.currentTimeMillis(),
                        avgFps = sessionFps.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
                        minFps = sessionFps.minOrNull(),
                        maxFps = sessionFps.maxOrNull(),
                        avgCpuUsage = sessionCpu.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
                        avgRamUsedPercent = sessionRamPct.takeIf { it.isNotEmpty() }?.average()?.toFloat(),
                        maxDeviceTempC = sessionMaxDeviceTemp,
                        maxBatteryTempC = sessionMaxBatteryTemp,
                        restoreSummary = "Restored ${restoreOutcome.restoredCount}/${restoreOutcome.totalAttempted} (failed ${restoreOutcome.failedCount})",
                        active = false
                    )
                )
            }
        }

        database.operationLogDao().insert(
            OperationLogEntity(
                category = "SESSION",
                actionTitle = "Session Ended ($reason)",
                detail = "Restored ${restoreOutcome.restoredCount}/${restoreOutcome.totalAttempted} setting(s). Failed: ${restoreOutcome.failedCount}.",
                success = restoreOutcome.failedCount == 0
            )
        )

        _activeSession.value = ActiveSessionState(
            isActive = false,
            lastRestoreOutcome = restoreOutcome,
            statusMessage = "Session ended ($reason). Restored ${restoreOutcome.restoredCount}/${restoreOutcome.totalAttempted} settings."
        )

        stopOverlaySafely()
        return restoreOutcome
    }

    suspend fun restoreAllManually(): RestoreOutcome = profileMutex.withLock {
        val outcome = settingsController.restoreAllPending()
        _activeSession.update {
            it.copy(
                lastRestoreOutcome = outcome,
                statusMessage = "Restore complete: ${outcome.restoredCount}/${outcome.totalAttempted} reverted (${outcome.failedCount} failed)"
            )
        }
        outcome
    }

    suspend fun loadCustomOptions(profile: PerformanceProfileType): CustomOptimizationOptions {
        val raw = database.profileConfigDao().getByType(profile.name)?.optionsJson
        return if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<CustomOptimizationOptions>(raw) }
                .getOrDefault(CustomOptimizationOptions())
        } else {
            CustomOptimizationOptions()
        }
    }

    fun startOverlaySafely() {
        if (!Settings.canDrawOverlays(appContext)) return
        val intent = Intent(appContext, FloatingOverlayService::class.java)
        runCatching {
            appContext.startForegroundService(intent)
            scope.launch { preferences.setOverlayEnabled(true) }
        }
    }

    fun stopOverlaySafely() {
        runCatching {
            appContext.stopService(Intent(appContext, FloatingOverlayService::class.java))
            scope.launch { preferences.setOverlayEnabled(false) }
        }
    }

    companion object {
        private const val MAX_HISTORY_POINTS = 60
    }
}
