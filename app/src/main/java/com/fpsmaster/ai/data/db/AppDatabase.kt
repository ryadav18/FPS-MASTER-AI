package com.fpsmaster.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GameEntity::class,
        ProfileConfigEntity::class,
        GfxConfigEntity::class,
        GameSessionEntity::class,
        TelemetrySampleEntity::class,
        SettingSnapshotEntity::class,
        OperationLogEntity::class,
        AiMessageEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun profileConfigDao(): ProfileConfigDao
    abstract fun gfxConfigDao(): GfxConfigDao
    abstract fun gameSessionDao(): GameSessionDao
    abstract fun telemetrySampleDao(): TelemetrySampleDao
    abstract fun settingSnapshotDao(): SettingSnapshotDao
    abstract fun operationLogDao(): OperationLogDao
    abstract fun aiMessageDao(): AiMessageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fpsmaster_ai.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
