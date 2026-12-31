package com.fpsmaster.ai.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY addedAtMs ASC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games")
    suspend fun getAll(): List<GameEntity>

    @Query("SELECT * FROM games WHERE packageName = :pkg LIMIT 1")
    suspend fun getByPackage(pkg: String): GameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(game: GameEntity)

    @Query("DELETE FROM games WHERE packageName = :pkg")
    suspend fun deleteByPackage(pkg: String)
}

@Dao
interface ProfileConfigDao {
    @Query("SELECT * FROM profile_configs")
    fun observeAll(): Flow<List<ProfileConfigEntity>>

    @Query("SELECT * FROM profile_configs WHERE profileType = :type LIMIT 1")
    suspend fun getByType(type: String): ProfileConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: ProfileConfigEntity)
}

@Dao
interface ProfileHistoryDao {
    @Query("SELECT * FROM profile_history ORDER BY appliedAtMs DESC LIMIT 40")
    fun observeRecent(): Flow<List<ProfileHistoryEntity>>

    @Insert
    suspend fun insert(entry: ProfileHistoryEntity)
}

@Dao
interface GfxConfigDao {
    @Query("SELECT * FROM gfx_configs")
    fun observeAll(): Flow<List<GfxConfigEntity>>

    @Query("SELECT * FROM gfx_configs WHERE gameKey = :gameKey LIMIT 1")
    suspend fun getByGameKey(gameKey: String): GfxConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: GfxConfigEntity)
}

@Dao
interface GameSessionDao {
    @Query("SELECT * FROM game_sessions ORDER BY startedAtMs DESC LIMIT 50")
    fun observeRecent(): Flow<List<GameSessionEntity>>

    @Query("SELECT * FROM game_sessions WHERE packageName = :pkg ORDER BY startedAtMs DESC LIMIT 25")
    fun observeByPackage(pkg: String): Flow<List<GameSessionEntity>>

    @Query("SELECT * FROM game_sessions WHERE active = 1 ORDER BY startedAtMs DESC LIMIT 1")
    suspend fun getActiveSession(): GameSessionEntity?

    @Query("SELECT * FROM game_sessions ORDER BY startedAtMs DESC LIMIT 20")
    suspend fun getRecent(): List<GameSessionEntity>

    @Insert
    suspend fun insert(session: GameSessionEntity): Long

    @Update
    suspend fun update(session: GameSessionEntity)
}

@Dao
interface TelemetrySampleDao {
    @Query("SELECT * FROM telemetry_samples WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    suspend fun getForSession(sessionId: Long): List<TelemetrySampleEntity>

    @Query("SELECT * FROM telemetry_samples ORDER BY timestampMs DESC LIMIT 120")
    fun observeLatest(): Flow<List<TelemetrySampleEntity>>

    @Insert
    suspend fun insert(sample: TelemetrySampleEntity)

    @Query("DELETE FROM telemetry_samples WHERE timestampMs < :olderThanMs")
    suspend fun pruneOlderThan(olderThanMs: Long)
}

@Dao
interface SettingSnapshotDao {
    @Query("SELECT * FROM setting_snapshots ORDER BY createdAtMs DESC LIMIT 100")
    fun observeAll(): Flow<List<SettingSnapshotEntity>>

    @Query("SELECT * FROM setting_snapshots WHERE restored = 0 ORDER BY createdAtMs ASC")
    suspend fun getPendingRestores(): List<SettingSnapshotEntity>

    @Query("SELECT * FROM setting_snapshots WHERE restored = 0 AND sessionId = :sessionId ORDER BY createdAtMs ASC")
    suspend fun getPendingForSession(sessionId: Long): List<SettingSnapshotEntity>

    @Query("SELECT * FROM setting_snapshots WHERE restored = 0")
    fun observePendingRestores(): Flow<List<SettingSnapshotEntity>>

    @Insert
    suspend fun insert(snapshot: SettingSnapshotEntity): Long

    @Update
    suspend fun update(snapshot: SettingSnapshotEntity)

    @Query("SELECT COUNT(*) FROM setting_snapshots WHERE restored = 0")
    suspend fun countPendingRestores(): Int
}

@Dao
interface OperationLogDao {
    @Query("SELECT * FROM operation_logs ORDER BY timestampMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<OperationLogEntity>>

    @Insert
    suspend fun insert(entry: OperationLogEntity)

    @Query("DELETE FROM operation_logs")
    suspend fun clearAll()

    @Query("DELETE FROM operation_logs WHERE id NOT IN (SELECT id FROM operation_logs ORDER BY timestampMs DESC LIMIT 500)")
    suspend fun trimOldLogs()
}

@Dao
interface AiMessageDao {
    @Query("SELECT * FROM ai_messages ORDER BY timestampMs ASC")
    fun observeAll(): Flow<List<AiMessageEntity>>

    @Insert
    suspend fun insert(message: AiMessageEntity)

    @Query("DELETE FROM ai_messages")
    suspend fun clearAll()
}
