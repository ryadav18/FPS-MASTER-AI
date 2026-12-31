package com.fpsmaster.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GameEntity::class,
        ProfileConfigEntity::class,
        ProfileHistoryEntity::class,
        GfxConfigEntity::class,
        GameSessionEntity::class,
        TelemetrySampleEntity::class,
        SettingSnapshotEntity::class,
        OperationLogEntity::class,
        AiMessageEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun profileConfigDao(): ProfileConfigDao
    abstract fun profileHistoryDao(): ProfileHistoryDao
    abstract fun gfxConfigDao(): GfxConfigDao
    abstract fun gameSessionDao(): GameSessionDao
    abstract fun telemetrySampleDao(): TelemetrySampleDao
    abstract fun settingSnapshotDao(): SettingSnapshotDao
    abstract fun operationLogDao(): OperationLogDao
    abstract fun aiMessageDao(): AiMessageDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE operation_logs ADD COLUMN permissionStatus TEXT NOT NULL DEFAULT 'N/A'")
                db.execSQL("ALTER TABLE operation_logs ADD COLUMN previousValue TEXT")
                db.execSQL("ALTER TABLE operation_logs ADD COLUMN newValue TEXT")
                db.execSQL("ALTER TABLE operation_logs ADD COLUMN errorInfo TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS profile_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        appliedAtMs INTEGER NOT NULL,
                        profileType TEXT NOT NULL,
                        targetPackage TEXT,
                        appliedCount INTEGER NOT NULL,
                        totalCount INTEGER NOT NULL,
                        summary TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_profile_history_appliedAtMs ON profile_history (appliedAtMs)")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fpsmaster_ai.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
