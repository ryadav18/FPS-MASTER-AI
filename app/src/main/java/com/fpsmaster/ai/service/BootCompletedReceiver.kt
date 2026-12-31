package com.fpsmaster.ai.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fpsmaster.ai.FpsMasterApp
import com.fpsmaster.ai.MainActivity
import com.fpsmaster.ai.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Safety receiver triggered after reboot ONLY to detect interrupted gaming sessions
 * with un-restored temporary settings and notify the user transparently.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.applicationContext as? FpsMasterApp ?: run {
            pending.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val active = app.container.database.gameSessionDao().getActiveSession()
                if (active != null) {
                    app.container.database.gameSessionDao().update(
                        active.copy(
                            active = false,
                            endedAtMs = System.currentTimeMillis(),
                            restoreSummary = "Interrupted by device reboot"
                        )
                    )
                }
                val pendingCount = app.container.database.settingSnapshotDao().countPendingRestores()
                if (pendingCount > 0) {
                    val openIntent = PendingIntent.getActivity(
                        context,
                        3001,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    val notification = NotificationCompat.Builder(context, FpsMasterApp.CHANNEL_RESTORE)
                        .setSmallIcon(R.drawable.ic_stat_fps)
                        .setContentTitle("Restore Previous Gaming Settings")
                        .setContentText("$pendingCount temporary setting(s) remained from an interrupted session. Tap to review and restore.")
                        .setAutoCancel(true)
                        .setContentIntent(openIntent)
                        .build()
                    runCatching {
                        NotificationManagerCompat.from(context).notify(3001, notification)
                    }
                }
            }
            pending.finish()
        }
    }
}
