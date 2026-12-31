package com.fpsmaster.ai.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fpsmaster.ai.FpsMasterApp
import com.fpsmaster.ai.data.db.AiMessageEntity
import com.fpsmaster.ai.data.db.GameEntity
import com.fpsmaster.ai.data.db.GfxConfigEntity
import com.fpsmaster.ai.data.db.ProfileConfigEntity
import com.fpsmaster.ai.data.prefs.AppSettings
import com.fpsmaster.ai.domain.engine.GfxRecommendationEngine
import com.fpsmaster.ai.domain.model.AiAnalysisReport
import com.fpsmaster.ai.domain.model.CpuHardwareInfo
import com.fpsmaster.ai.domain.model.CustomOptimizationOptions
import com.fpsmaster.ai.domain.model.DeviceInfo
import com.fpsmaster.ai.domain.model.DiscoveredGame
import com.fpsmaster.ai.domain.model.GfxPresetType
import com.fpsmaster.ai.domain.model.GfxRecommendation
import com.fpsmaster.ai.domain.model.GpuHardwareInfo
import com.fpsmaster.ai.domain.model.NetworkMetrics
import com.fpsmaster.ai.domain.model.OperationApplyOutcome
import com.fpsmaster.ai.domain.model.OptimizationAction
import com.fpsmaster.ai.domain.model.OverlayEdge
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.PermissionId
import com.fpsmaster.ai.domain.model.PermissionItem
import com.fpsmaster.ai.domain.model.PrimaryGamingStatusReport
import com.fpsmaster.ai.domain.model.RestoreOutcome
import com.fpsmaster.ai.domain.model.SettingNamespace
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.domain.model.TargetGameType
import com.fpsmaster.ai.domain.model.TouchSpecs
import com.fpsmaster.ai.service.GameMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as FpsMasterApp).container
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val settings: StateFlow<AppSettings> = container.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val shizukuState = container.shizukuManager.state
    val activeSession = container.sessionManager.activeSession
    val latestTelemetry = container.sessionManager.latestTelemetry
    val telemetryHistory = container.sessionManager.telemetryHistory

    val myGames = container.database.gameDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentSessions = container.database.gameSessionDao().observeRecent()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val profileHistory = container.database.profileHistoryDao().observeRecent()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val gfxConfigs = container.database.gfxConfigDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pendingRestores = container.database.settingSnapshotDao().observePendingRestores()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allSnapshots = container.database.settingSnapshotDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val operationLogs = container.database.operationLogDao().observeRecent()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val aiMessages = container.database.aiMessageDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val deviceInfo: DeviceInfo = container.telemetryCollector.readDeviceInfo()

    private val _cpuInfo = MutableStateFlow<CpuHardwareInfo?>(null)
    val cpuInfo: StateFlow<CpuHardwareInfo?> = _cpuInfo.asStateFlow()

    private val _gpuInfo = MutableStateFlow<GpuHardwareInfo?>(null)
    val gpuInfo: StateFlow<GpuHardwareInfo?> = _gpuInfo.asStateFlow()

    private val _touchSpecs = MutableStateFlow<TouchSpecs?>(null)
    val touchSpecs: StateFlow<TouchSpecs?> = _touchSpecs.asStateFlow()

    private val _networkMetrics = MutableStateFlow(container.networkMonitor.readCurrentNetwork())
    val networkMetrics: StateFlow<NetworkMetrics> = _networkMetrics.asStateFlow()

    private val _networkTesting = MutableStateFlow(false)
    val networkTesting: StateFlow<Boolean> = _networkTesting.asStateFlow()

    private val _permissions = MutableStateFlow(container.permissionManager.getAllPermissions())
    val permissions: StateFlow<List<PermissionItem>> = _permissions.asStateFlow()

    private val _discoveredApps = MutableStateFlow<List<DiscoveredGame>>(emptyList())
    val discoveredApps: StateFlow<List<DiscoveredGame>> = _discoveredApps.asStateFlow()

    private val _lastApplyOutcomes = MutableStateFlow<List<OperationApplyOutcome>>(emptyList())
    val lastApplyOutcomes: StateFlow<List<OperationApplyOutcome>> = _lastApplyOutcomes.asStateFlow()

    private val _lastRestoreOutcome = MutableStateFlow<RestoreOutcome?>(null)
    val lastRestoreOutcome: StateFlow<RestoreOutcome?> = _lastRestoreOutcome.asStateFlow()

    private val _aiReport = MutableStateFlow<AiAnalysisReport?>(null)
    val aiReport: StateFlow<AiAnalysisReport?> = _aiReport.asStateFlow()

    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    private val _apiKeyPreview = MutableStateFlow<String?>(null)
    val apiKeyPreview: StateFlow<String?> = _apiKeyPreview.asStateFlow()

    private val _customOptions = MutableStateFlow(CustomOptimizationOptions())
    val customOptions: StateFlow<CustomOptimizationOptions> = _customOptions.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            refreshPermissions()
            refreshInstalledGames()
            refreshHardwareInfo()
            _touchSpecs.value = container.hardwareInfoCollector.readTouchSpecs()
            _apiKeyPreview.value = container.apiKeyStore.getMaskedPreview()
            _customOptions.value = container.sessionManager.loadCustomOptions(PerformanceProfileType.CUSTOM)
        }
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                container.sessionManager.sampleTelemetryNow(persistIfActive = false)
                delay(settings.value.telemetryIntervalMs.toLong().coerceAtLeast(1500L))
            }
        }
    }

    fun clearBanner() { _statusBanner.value = null }

    fun refreshPermissions() {
        container.shizukuManager.refreshStatus(autoBindIfAuthorized = false)
        _permissions.value = container.permissionManager.getAllPermissions()
    }

    fun refreshHardwareInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _cpuInfo.value = container.hardwareInfoCollector.readCpuInfo()
            _gpuInfo.value = container.hardwareInfoCollector.readGpuInfo()
            _touchSpecs.value = container.hardwareInfoCollector.readTouchSpecs()
        }
    }

    fun refreshNetworkStatus() {
        _networkMetrics.value = container.networkMonitor.readCurrentNetwork()
    }

    fun runNetworkPingTest(host: String = "1.1.1.1") {
        if (_networkTesting.value) return
        viewModelScope.launch {
            _networkTesting.value = true
            _networkMetrics.value = container.networkMonitor.measureTcpLatency(host = host, probes = 5)
            _networkTesting.value = false
        }
    }

    fun evaluatePrimaryGamingStatus(): PrimaryGamingStatusReport =
        container.primaryGamingManager.evaluateStatus(
            userConfiguredPrimary = settings.value.primaryGamingConfigured,
            autoGamingModeEnabled = settings.value.autoGamingModeEnabled,
            hasOverlayPermission = android.provider.Settings.canDrawOverlays(getApplication()),
            addedGamesCount = myGames.value.size,
            activeGameSessionRunning = activeSession.value.isActive,
            shizukuReady = shizukuState.value.status == ShizukuConnectionStatus.CONNECTED_READY
        )

    fun setPrimaryGamingConfigured(configured: Boolean) {
        viewModelScope.launch {
            container.preferences.setPrimaryGamingConfigured(configured)
            _statusBanner.value = if (configured) {
                "Primary Gaming Hub preference saved (note: OEM Game Assistant remains system-managed)."
            } else {
                "Primary Gaming Hub preference disabled."
            }
        }
    }

    fun openDefaultAppsSettings(): Intent =
        container.primaryGamingManager.getDefaultAppsSettingsIntent()

    fun setAvoidDuplicateOverlay(avoid: Boolean) {
        viewModelScope.launch { container.preferences.setAvoidDuplicateOverlay(avoid) }
    }

    fun setRespectOemProfile(respect: Boolean) {
        viewModelScope.launch { container.preferences.setRespectOemProfile(respect) }
    }

    fun permissionIntent(id: PermissionId): Intent? = container.permissionManager.buildSettingsIntent(id)

    fun completeOnboarding() {
        viewModelScope.launch { container.preferences.setOnboardingCompleted(true) }
    }

    fun refreshInstalledGames() {
        viewModelScope.launch(Dispatchers.IO) {
            val addedPkgs = myGames.value.map { it.packageName }.toSet()
            _discoveredApps.value = container.gameDiscovery.discoverInstalledApps(addedPkgs)
        }
    }

    fun addGame(discovered: DiscoveredGame) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.gameDao().upsert(
                GameEntity(
                    packageName = discovered.packageName,
                    displayName = discovered.label,
                    versionName = discovered.versionName,
                    gameType = discovered.gameType.name,
                    profileType = PerformanceProfileType.PERFORMANCE.name,
                    autoActivate = true,
                    showFloatingPanel = true,
                    preferredOverlayEdge = settings.value.overlayEdge.name
                )
            )
            refreshInstalledGames()
            _statusBanner.value = "Added ${discovered.label} (${discovered.packageName}) to My Games."
        }
    }

    fun removeGame(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.gameDao().deleteByPackage(pkg)
            refreshInstalledGames()
            _statusBanner.value = "Removed $pkg from My Games."
        }
    }

    fun updateGame(game: GameEntity) {
        viewModelScope.launch(Dispatchers.IO) { container.database.gameDao().upsert(game) }
    }

    fun launchGame(game: GameEntity) {
        val intent = container.gameDiscovery.getLaunchIntent(game.packageName)
        if (intent == null) {
            _statusBanner.value = "${game.displayName} is not currently installed or launchable."
            return
        }
        viewModelScope.launch {
            container.sessionManager.startSession(game, triggeredAutomatically = false)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { getApplication<Application>().startActivity(intent) }
                .onFailure { _statusBanner.value = "Could not launch ${game.displayName}: ${it.message}" }
        }
    }

    fun toggleAutoGamingMode(enable: Boolean) {
        viewModelScope.launch {
            if (enable && !container.foregroundDetector.hasUsageAccess()) {
                _statusBanner.value = "Grant Usage Access first so Auto Gaming Mode can detect BGMI / BGMI AIR."
                return@launch
            }
            container.preferences.setAutoGamingMode(enable)
            if (enable) {
                GameMonitorService.start(getApplication())
                _statusBanner.value = "Auto Gaming Mode started."
            } else {
                if (activeSession.value.isActive) {
                    val outcome = container.sessionManager.endActiveSession("Auto Mode turned off")
                    _lastRestoreOutcome.value = outcome
                }
                GameMonitorService.stop(getApplication())
                _statusBanner.value = "Auto Gaming Mode stopped and settings restored."
            }
        }
    }

    fun saveCustomOptions(options: CustomOptimizationOptions) {
        _customOptions.value = options
        viewModelScope.launch(Dispatchers.IO) {
            container.database.profileConfigDao().upsert(
                ProfileConfigEntity(
                    profileType = PerformanceProfileType.CUSTOM.name,
                    optionsJson = json.encodeToString(options)
                )
            )
        }
    }

    fun resetProfileDefaults() {
        val def = CustomOptimizationOptions()
        saveCustomOptions(def)
        _statusBanner.value = "Custom profile restored to safe defaults."
    }

    fun applyProfile(profile: PerformanceProfileType, targetPkg: String? = null) {
        viewModelScope.launch {
            val pkg = targetPkg ?: myGames.value.firstOrNull()?.packageName
            val outcomes = container.sessionManager.applyManualProfile(
                profile = profile,
                targetPackage = pkg,
                customOptions = if (profile == PerformanceProfileType.CUSTOM || profile == PerformanceProfileType.HIGH_PERFORMANCE) _customOptions.value else null
            )
            _lastApplyOutcomes.value = outcomes
            _statusBanner.value = "Applied ${profile.displayName}: ${outcomes.count { it.success }}/${outcomes.size} succeeded."
        }
    }

    fun applyQuickRefreshRate(hz: Float) {
        viewModelScope.launch {
            val outcome = container.settingsController.applyQuickRefreshRate(hz, activeSession.value.sessionId)
            _statusBanner.value = "${outcome.action.label}: ${outcome.message}"
        }
    }

    fun applyQuickBrightness(percent: Int) {
        viewModelScope.launch {
            val outcome = container.settingsController.applyQuickBrightnessPercent(percent, activeSession.value.sessionId)
            _statusBanner.value = "${outcome.action.label}: ${outcome.message}"
        }
    }

    fun applyPerAppDownscale(pkg: String, ratio: Float) {
        viewModelScope.launch {
            val ratioStr = "%.2f".format(ratio).trimEnd('0').trimEnd('.')
            val action = OptimizationAction(
                key = "game_downscale",
                label = "Render Scale ${(ratio * 100).toInt()}% ($pkg)",
                explanation = "Per-app Android Game Mode downscale (does not affect phone UI).",
                namespace = SettingNamespace.SHIZUKU_GAME_MODE,
                desiredValue = "downscale:$ratioStr",
                isSupported = shizukuState.value.status == ShizukuConnectionStatus.CONNECTED_READY,
                requiresPermissionLabel = "Shizuku",
                targetPackage = pkg,
                statusNote = if (shizukuState.value.status == ShizukuConnectionStatus.CONNECTED_READY) "Ready" else "Requires Shizuku"
            )
            val outcome = container.settingsController.applyAction(action, activeSession.value.sessionId)
            _statusBanner.value = outcome.message
        }
    }

    fun resetGameMode(pkg: String) {
        viewModelScope.launch {
            val (ok, msg) = container.settingsController.resetGameModeForPackage(pkg)
            _statusBanner.value = if (ok) "Reset complete: $msg" else "Reset failed: $msg"
        }
    }

    fun restoreAllSettings() {
        viewModelScope.launch {
            val outcome = container.sessionManager.restoreAllManually()
            _lastRestoreOutcome.value = outcome
            _statusBanner.value = "Restored ${outcome.restoredCount}/${outcome.totalAttempted} settings (${outcome.failedCount} failed)."
        }
    }

    fun clearOperationLogs() {
        viewModelScope.launch(Dispatchers.IO) { container.database.operationLogDao().clearAll() }
    }

    fun saveGfxConfig(rec: GfxRecommendation) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.gfxConfigDao().upsert(
                GfxConfigEntity(
                    gameKey = rec.gameType.name,
                    presetType = rec.preset.name,
                    graphicsQuality = rec.graphicsQuality,
                    frameRateTarget = rec.frameRateTarget,
                    resolutionAdvice = rec.resolutionAdvice,
                    antiAliasing = rec.antiAliasing,
                    textureQuality = rec.textureQuality,
                    shadows = rec.shadows,
                    batteryVsPerformanceScore = rec.batteryVsPerformanceScore,
                    notes = "Recommendation saved. Apply manually inside ${rec.gameType.displayName}."
                )
            )
            _statusBanner.value = "Saved ${rec.preset.displayName} checklist for ${rec.gameType.displayName}."
        }
    }

    fun buildGfxPreview(
        gameType: TargetGameType,
        preset: GfxPresetType,
        customGraphics: String? = null,
        customFps: String? = null,
        customResolution: String? = null,
        customAa: String? = null,
        customTexture: String? = null,
        customShadows: String? = null,
        customScore: Int? = null
    ): GfxRecommendation = GfxRecommendationEngine.buildRecommendation(
        gameType = gameType,
        preset = preset,
        deviceInfo = deviceInfo,
        customGraphics = customGraphics,
        customFps = customFps,
        customResolution = customResolution,
        customAa = customAa,
        customTexture = customTexture,
        customShadows = customShadows,
        customBalanceScore = customScore
    )

    // Shizuku actions
    fun refreshShizuku() {
        container.shizukuManager.refreshStatus(autoBindIfAuthorized = true)
        refreshPermissions()
    }

    fun requestShizukuPermission() { container.shizukuManager.requestPermission() }
    fun reconnectShizuku() { container.shizukuManager.reconnectSafely() }

    fun runShizukuTestIdentity() {
        viewModelScope.launch {
            val res = container.shizukuManager.executeAllowedCommand("Verify Identity (`id`)", arrayOf("id"))
            _statusBanner.value = if (res.isSuccess) "Shizuku OK: ${res.stdout}" else "Failed: ${res.stderr.ifBlank { res.rejectionReason }}"
        }
    }

    fun runShizukuThermalCheck() {
        viewModelScope.launch {
            val res = container.shizukuManager.executeAllowedCommand("Query Thermal Service", arrayOf("dumpsys", "thermalservice"), 3000L)
            _statusBanner.value = if (res.isSuccess) "Thermalservice responded (${res.stdout.length} bytes)." else "Thermal check failed: ${res.stderr.ifBlank { res.rejectionReason }}"
        }
    }

    // Overlay controls
    fun setOverlayEnabled(enabled: Boolean) {
        if (enabled && !android.provider.Settings.canDrawOverlays(getApplication())) {
            _statusBanner.value = "Grant 'Display over other apps' permission before enabling the floating panel."
            return
        }
        if (enabled) container.sessionManager.startOverlaySafely()
        else container.sessionManager.stopOverlaySafely()
    }

    fun setOverlayEdge(edge: OverlayEdge) { viewModelScope.launch { container.preferences.setOverlayEdge(edge) } }
    fun setOverlayAlpha(alpha: Float) { viewModelScope.launch { container.preferences.setOverlayAlpha(alpha) } }
    fun setOverlayAutoShow(autoShow: Boolean) { viewModelScope.launch { container.preferences.setOverlayAutoShow(autoShow) } }
    fun setAutoDnd(enabled: Boolean) { viewModelScope.launch { container.preferences.setAutoDnd(enabled) } }
    fun setHinglish(enabled: Boolean) { viewModelScope.launch { container.preferences.setHinglishResponses(enabled) } }

    // AI Assistant
    fun runLocalAiAnalysis() {
        _aiReport.value = container.aiAssistantService.runLocalAnalysis(
            telemetryHistory.value,
            settings.value.hinglishResponses
        )
    }

    fun sendAiMessage(prompt: String) {
        if (prompt.isBlank() || _aiBusy.value) return
        viewModelScope.launch {
            _aiBusy.value = true
            container.database.aiMessageDao().insert(AiMessageEntity(role = "user", content = prompt.trim(), mode = "user"))
            val (reply, mode) = container.aiAssistantService.askAssistant(
                userPrompt = prompt.trim(),
                samples = telemetryHistory.value,
                recentSessions = recentSessions.value,
                appSettings = settings.value
            )
            container.database.aiMessageDao().insert(AiMessageEntity(role = "assistant", content = reply, mode = mode))
            _aiBusy.value = false
        }
    }

    fun clearAiChat() { viewModelScope.launch(Dispatchers.IO) { container.database.aiMessageDao().clearAll() } }

    fun saveAiSettings(provider: String, endpointUrl: String, modelName: String, newApiKey: String) {
        viewModelScope.launch {
            container.preferences.setAiConfig(provider, endpointUrl, modelName)
            if (newApiKey.isNotBlank()) container.apiKeyStore.saveApiKey(newApiKey)
            _apiKeyPreview.value = container.apiKeyStore.getMaskedPreview()
            _statusBanner.value = "AI API key encrypted and saved in Android Keystore."
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            container.apiKeyStore.clearApiKey()
            _apiKeyPreview.value = null
            _statusBanner.value = "API key cleared from Keystore."
        }
    }

    suspend fun exportProfilesJson(): String {
        val games = container.database.gameDao().getAll().map {
            "${it.packageName}|${it.displayName}|${it.profileType}|${it.autoActivate}"
        }
        val payload = mapOf(
            "app" to "FPS MASTER AI",
            "version" to "2.0.0",
            "selectedProfile" to settings.value.selectedProfile.name,
            "overlayEdge" to settings.value.overlayEdge.name,
            "games" to games.joinToString("\n")
        )
        return json.encodeToString(payload)
    }

    fun importProfilesJson(rawJson: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val map = json.decodeFromString<Map<String, String>>(rawJson)
                map["selectedProfile"]?.let { name ->
                    runCatching { PerformanceProfileType.valueOf(name) }.getOrNull()?.let { container.preferences.setSelectedProfile(it) }
                }
                map["overlayEdge"]?.let { edge ->
                    runCatching { OverlayEdge.valueOf(edge) }.getOrNull()?.let { container.preferences.setOverlayEdge(it) }
                }
                _statusBanner.value = "Imported profile preferences safely (no API keys included)."
            }.onFailure { _statusBanner.value = "Invalid backup JSON: ${it.message}" }
        }
    }
}
