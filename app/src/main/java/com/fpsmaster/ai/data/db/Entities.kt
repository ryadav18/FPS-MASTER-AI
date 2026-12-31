package com.fpsmaster.ai.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "games")
data class GameEntity(
    @PrimaryKey val packageName: String,
    val displayName: String,
    val versionName: String,
    val gameType: String,
    val profileType: String,
    val autoActivate: Boolean = true,
    val showFloatingPanel: Boolean = true,
    val preferredOverlayEdge: String = "RIGHT",
    val enableAutoDnd: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "profile_configs")
data class ProfileConfigEntity(
    @PrimaryKey val profileType: String,
    val optionsJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "gfx_configs")
data class GfxConfigEntity(
    @PrimaryKey val gameKey: String,
    val presetType: String,
    val graphicsQuality: String,
    val frameRateTarget: String,
    val resolutionAdvice: String,
    val antiAliasing: String,
    val textureQuality: String,
    val shadows: String,
    val batteryVsPerformanceScore: Int,
    val notes: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "game_sessions",
    indices = [Index("packageName"), Index("startedAtMs")]
)
data class GameSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val gameName: String,
    val profileUsed: String,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val avgFps: Float? = null,
    val minFps: Float? = null,
    val maxFps: Float? = null,
    val avgCpuUsage: Float? = null,
    val avgRamUsedPercent: Float? = null,
    val maxDeviceTempC: Float? = null,
    val maxBatteryTempC: Float? = null,
    val restoreSummary: String? = null,
    val active: Boolean = true
)

@Entity(
    tableName = "telemetry_samples",
    indices = [Index("sessionId"), Index("timestampMs")]
)
data class TelemetrySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long?,
    val timestampMs: Long,
    val cpuUsage: Float?,
    val cpuFreqMhz: Int?,
    val gpuUsage: Float?,
    val gpuFreqMhz: Int?,
    val ramUsedMb: Long?,
    val ramTotalMb: Long?,
    val deviceTempC: Float?,
    val batteryTempC: Float?,
    val batteryPercent: Int?,
    val refreshRateHz: Float?,
    val fps: Float?,
    val thermalStatusLevel: Int
)

@Entity(
    tableName = "setting_snapshots",
    indices = [Index("sessionId"), Index("restored")]
)
data class SettingSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long?,
    val namespace: String,
    val settingKey: String,
    val targetPackage: String? = null,
    val originalValue: String?,
    val appliedValue: String,
    val verifiedValue: String?,
    val restored: Boolean = false,
    val restoreError: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val restoredAtMs: Long? = null
)

@Entity(
    tableName = "operation_logs",
    indices = [Index("timestampMs")]
)
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val category: String,
    val actionTitle: String,
    val detail: String,
    val success: Boolean,
    val permissionStatus: String = "N/A",
    val previousValue: String? = null,
    val newValue: String? = null,
    val errorInfo: String? = null
)

@Entity(
    tableName = "profile_history",
    indices = [Index("appliedAtMs")]
)
data class ProfileHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val appliedAtMs: Long = System.currentTimeMillis(),
    val profileType: String,
    val targetPackage: String?,
    val appliedCount: Int,
    val totalCount: Int,
    val summary: String
)

@Entity(tableName = "ai_messages")
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val role: String,
    val content: String,
    val mode: String,
    val timestampMs: Long = System.currentTimeMillis()
)
