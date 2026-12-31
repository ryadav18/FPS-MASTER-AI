package com.fpsmaster.ai.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.fpsmaster.ai.FpsMasterApp
import com.fpsmaster.ai.MainActivity
import com.fpsmaster.ai.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * User-enabled Foreground Service that monitors My Games via UsageStatsManager,
 * activates gaming profiles automatically, samples real telemetry during sessions,
 * and restores temporary settings when the game closes.
 */
class GameMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var nonGameStreak = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                val container = (application as FpsMasterApp).container
                if (container.sessionManager.activeSession.value.isActive) {
                    container.sessionManager.endActiveSession("Stopped from notification")
                }
                container.preferences.setAutoGamingMode(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val notif = buildNotification("Auto Gaming Mode Active", "Monitoring added games via Usage Access")
        val startedOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }.isSuccess

        if (!startedOk) {
            stopSelf()
            return START_NOT_STICKY
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        val container = (application as FpsMasterApp).container

        monitorJob = scope.launch {
            while (isActive) {
                val settings = container.preferences.settingsFlow.first()
                if (!settings.autoGamingModeEnabled) {
                    if (container.sessionManager.activeSession.value.isActive) {
                        container.sessionManager.endActiveSession("Auto Mode disabled")
                    }
                    break
                }

                if (container.foregroundDetector.hasUsageAccess()) {
                    val myGames = container.database.gameDao().getAll()
                    val autoGames = myGames.filter { it.autoActivate }.associateBy { it.packageName }
                    val fgPkg = container.foregroundDetector.getForegroundPackage(lookbackMs = 20_000L)
                    val active = container.sessionManager.activeSession.value

                    if (fgPkg != null && fgPkg in autoGames) {
                        nonGameStreak = 0
                        val matchedGame = autoGames.getValue(fgPkg)
                        if (!active.isActive || active.packageName != fgPkg) {
                            container.sessionManager.startSession(matchedGame, triggeredAutomatically = true)
                            updateNotification(
                                "Gaming Session: ${matchedGame.displayName}",
                                "Profile active · Temporary settings will restore on exit"
                            )
                        }
                        container.sessionManager.sampleTelemetryNow(persistIfActive = true)
                    } else if (active.isActive && fgPkg != null && fgPkg != packageName) {
                        // Debounce briefly so quick notification shade pulls don't end a match
                        nonGameStreak++
                        if (nonGameStreak >= EXIT_DEBOUNCE_TICKS) {
                            val outcome = container.sessionManager.endActiveSession("Game closed")
                            updateNotification(
                                "Auto Gaming Mode Active",
                                "Restored ${outcome.restoredCount}/${outcome.totalAttempted} settings"
                            )
                            nonGameStreak = 0
                        }
                    } else if (active.isActive) {
                        container.sessionManager.sampleTelemetryNow(persistIfActive = true)
                    }
                }

                val delayMs = if (container.sessionManager.activeSession.value.isActive) {
                    settings.telemetryIntervalMs.toLong()
                } else {
                    2500L
                }
                delay(delayMs)
            }
            stopSelf()
        }
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIF_ID, buildNotification(title, text)) }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, GameMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, FpsMasterApp.CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat_fps)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.fpsmaster.ai.action.STOP_MONITOR"
        private const val NOTIF_ID = 2001
        private const val EXIT_DEBOUNCE_TICKS = 3

        fun start(context: Context) {
            val intent = Intent(context, GameMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GameMonitorService::class.java))
        }
    }
}
