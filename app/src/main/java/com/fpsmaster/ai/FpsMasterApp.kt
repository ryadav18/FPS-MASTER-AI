package com.fpsmaster.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.fpsmaster.ai.data.db.AppDatabase
import com.fpsmaster.ai.data.prefs.UserPreferences
import com.fpsmaster.ai.data.security.ApiKeyStore
import com.fpsmaster.ai.system.ai.AiAssistantService
import com.fpsmaster.ai.system.game.ForegroundGameDetector
import com.fpsmaster.ai.system.game.GameDiscovery
import com.fpsmaster.ai.system.game.GameSessionManager
import com.fpsmaster.ai.system.game.PrimaryGamingManager
import com.fpsmaster.ai.system.media.MediaActions
import com.fpsmaster.ai.system.optimization.SystemSettingsController
import com.fpsmaster.ai.system.permissions.PermissionManager
import com.fpsmaster.ai.system.shizuku.ShizukuManager
import com.fpsmaster.ai.system.telemetry.HardwareInfoCollector
import com.fpsmaster.ai.system.telemetry.NetworkMonitor
import com.fpsmaster.ai.system.telemetry.TelemetryCollector

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.getInstance(context)
    val preferences: UserPreferences = UserPreferences(context)
    val apiKeyStore: ApiKeyStore = ApiKeyStore(context)
    val shizukuManager: ShizukuManager = ShizukuManager(context, database.operationLogDao())
    val telemetryCollector: TelemetryCollector = TelemetryCollector(context, shizukuManager)
    val hardwareInfoCollector: HardwareInfoCollector = HardwareInfoCollector(context, shizukuManager)
    val networkMonitor: NetworkMonitor = NetworkMonitor(context)
    val gameDiscovery: GameDiscovery = GameDiscovery(context)
    val foregroundDetector: ForegroundGameDetector = ForegroundGameDetector(context)
    val primaryGamingManager: PrimaryGamingManager = PrimaryGamingManager(context, foregroundDetector)
    val settingsController: SystemSettingsController = SystemSettingsController(
        context = context,
        shizukuManager = shizukuManager,
        snapshotDao = database.settingSnapshotDao(),
        operationLogDao = database.operationLogDao()
    )
    val sessionManager: GameSessionManager = GameSessionManager(
        context = context,
        database = database,
        preferences = preferences,
        shizukuManager = shizukuManager,
        telemetryCollector = telemetryCollector,
        settingsController = settingsController
    )
    val permissionManager: PermissionManager = PermissionManager(
        context = context,
        shizukuManager = shizukuManager,
        foregroundGameDetector = foregroundDetector
    )
    val mediaActions: MediaActions = MediaActions(context, shizukuManager)
    val aiAssistantService: AiAssistantService = AiAssistantService(apiKeyStore)
}

class FpsMasterApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannels()
        container.shizukuManager.initialize()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val sessionChannel = NotificationChannel(
            CHANNEL_SESSION,
            getString(R.string.notif_channel_session_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_session_desc)
            setShowBadge(false)
        }

        val restoreChannel = NotificationChannel(
            CHANNEL_RESTORE,
            getString(R.string.notif_channel_restore_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.notif_channel_restore_desc)
        }

        nm.createNotificationChannel(sessionChannel)
        nm.createNotificationChannel(restoreChannel)
    }

    companion object {
        const val CHANNEL_SESSION = "gaming_session_monitor"
        const val CHANNEL_RESTORE = "setting_restore_alerts"
    }
}
