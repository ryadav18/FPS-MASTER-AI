package com.fpsmaster.ai.domain.model

enum class ShizukuConnectionStatus(val label: String) {
    NOT_INSTALLED("Not Installed"),
    NOT_RUNNING("Installed · Service Stopped"),
    RUNNING_UNAUTHORIZED("Running · Permission Required"),
    PERMISSION_DENIED("Permission Denied"),
    CONNECTED_BINDING("Connecting UserService…"),
    CONNECTED_READY("Connected & Ready"),
    DISCONNECTED("Service Disconnected"),
    ERROR("Connection Error")
}

data class ShizukuOperationDescriptor(
    val id: String,
    val title: String,
    val explanation: String,
    val commandPreview: String,
    val isSupported: Boolean,
    val isReadOnly: Boolean,
    val requiresTargetPackage: Boolean = false,
    val unsupportedReason: String? = null
)

data class ShizukuState(
    val status: ShizukuConnectionStatus = ShizukuConnectionStatus.NOT_INSTALLED,
    val isInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val hasPermission: Boolean = false,
    val isUserServiceBound: Boolean = false,
    val shizukuVersion: Int = -1,
    val serviceUid: Int? = null,
    val identitySummary: String = "Not connected",
    val lastOperationResult: String? = null,
    val lastOperationSuccess: Boolean? = null,
    val lastError: String? = null,
    val availableOperations: List<ShizukuOperationDescriptor> = emptyList(),
    val unsupportedOperations: List<ShizukuOperationDescriptor> = emptyList()
)

enum class SettingNamespace {
    ANDROID_SYSTEM,
    SHIZUKU_SYSTEM,
    SHIZUKU_GLOBAL,
    ANDROID_DND,
    SHIZUKU_GAME_MODE
}

data class OptimizationAction(
    val key: String,
    val label: String,
    val explanation: String,
    val namespace: SettingNamespace,
    val desiredValue: String,
    val isSupported: Boolean,
    val requiresPermissionLabel: String,
    val canRestore: Boolean = true,
    val targetPackage: String? = null,
    val statusNote: String = ""
)

data class OptimizationPlan(
    val profileType: PerformanceProfileType,
    val targetPackage: String?,
    val actions: List<OptimizationAction>,
    val unavailableNotes: List<String>
)

data class OperationApplyOutcome(
    val action: OptimizationAction,
    val originalValue: String?,
    val verifiedValue: String?,
    val success: Boolean,
    val message: String
)

data class RestoreOutcome(
    val totalAttempted: Int,
    val restoredCount: Int,
    val failedCount: Int,
    val details: List<String>
)

enum class PermissionId {
    SHIZUKU,
    USAGE_ACCESS,
    OVERLAY,
    POST_NOTIFICATIONS,
    BATTERY_OPTIMIZATION,
    WRITE_SETTINGS,
    DND_ACCESS,
    MEDIA_SAF_PICKER,
    NETWORK_INTERNET
}

data class PermissionItem(
    val id: PermissionId,
    val name: String,
    val isMandatory: Boolean,
    val isGranted: Boolean,
    val statusLabel: String,
    val whyNeeded: String,
    val dependentFeatures: String,
    val howToGrant: String,
    val howToRevoke: String
)

data class DiscoveredGame(
    val packageName: String,
    val label: String,
    val versionName: String,
    val isCategoryGame: Boolean,
    val gameType: TargetGameType,
    val isInstalled: Boolean,
    val isAddedToMyGames: Boolean = false
)

enum class BottleneckSeverity {
    GOOD,
    INFO,
    WARNING,
    CRITICAL
}

data class AiFinding(
    val title: String,
    val explanation: String,
    val recommendation: String,
    val severity: BottleneckSeverity
)

data class AiAnalysisReport(
    val summary: String,
    val findings: List<AiFinding>,
    val suggestedPreset: GfxPresetType,
    val dataLimitations: List<String>,
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class SessionComparison(
    val sessionALabel: String,
    val sessionBLabel: String,
    val avgFpsDelta: String,
    val maxTempDelta: String,
    val avgRamDelta: String,
    val summary: String
)
