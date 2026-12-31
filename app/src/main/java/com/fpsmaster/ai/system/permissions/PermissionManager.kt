package com.fpsmaster.ai.system.permissions

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.fpsmaster.ai.domain.model.PermissionId
import com.fpsmaster.ai.domain.model.PermissionItem
import com.fpsmaster.ai.system.game.ForegroundGameDetector
import com.fpsmaster.ai.system.shizuku.ShizukuManager

/**
 * Transparent permission manager checking live status across all 9 documented permissions
 * and building official Android Settings intents. Never imitates system dialogs.
 */
class PermissionManager(
    context: Context,
    private val shizukuManager: ShizukuManager,
    private val foregroundGameDetector: ForegroundGameDetector
) {
    private val appContext = context.applicationContext

    fun getAllPermissions(): List<PermissionItem> {
        val shizukuState = shizukuManager.state.value
        val usageGranted = foregroundGameDetector.hasUsageAccess()
        val overlayGranted = Settings.canDrawOverlays(appContext)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        val batteryExempt = (appContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(appContext.packageName)
        val writeSettingsGranted = Settings.System.canWrite(appContext)
        val dndGranted = (appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted

        return listOf(
            PermissionItem(
                id = PermissionId.SHIZUKU,
                name = "Shizuku Authorization",
                isMandatory = false,
                isGranted = shizukuState.hasPermission && shizukuState.isBinderAlive,
                statusLabel = shizukuState.status.label,
                whyNeeded = "Enables documented ADB-shell (UID 2000) operations such as Game Mode hints, refresh rate preferences, UI animation scales, and read-only gfxinfo/thermal telemetry. Shizuku is NOT root.",
                dependentFeatures = "Android Game Mode hints, animation scale toggles, live gfxinfo/SurfaceFlinger FPS, thermalservice temp, shell screenshot shortcut.",
                howToGrant = "Install Shizuku, start it via Wireless Debugging (Android 11+) or ADB, then tap Authorize in Shizuku Control Center.",
                howToRevoke = "Open Shizuku → Authorized applications → disable FPS MASTER AI."
            ),
            PermissionItem(
                id = PermissionId.USAGE_ACCESS,
                name = "Usage Access",
                isMandatory = true,
                isGranted = usageGranted,
                statusLabel = if (usageGranted) "Granted" else "Not Granted",
                whyNeeded = "Detects when BGMI or BGMI AIR moves to the foreground so your gaming profile activates and restores automatically.",
                dependentFeatures = "Auto Gaming Mode, automatic session tracking, automatic setting restore when leaving a game.",
                howToGrant = "Open Android Settings → Apps → Special App Access → Usage Access → FPS MASTER AI → Allow.",
                howToRevoke = "Turn off the toggle in Usage Access settings at any time."
            ),
            PermissionItem(
                id = PermissionId.OVERLAY,
                name = "Display Over Other Apps",
                isMandatory = false,
                isGranted = overlayGranted,
                statusLabel = if (overlayGranted) "Granted" else "Not Granted",
                whyNeeded = "Allows the small edge-mounted floating gaming panel to render over BGMI / BGMI AIR for quick live telemetry and profile controls.",
                dependentFeatures = "Floating Gaming Panel overlay.",
                howToGrant = "Settings → Apps → Special App Access → Display over other apps → FPS MASTER AI → Allow.",
                howToRevoke = "Disable Display over other apps for FPS MASTER AI."
            ),
            PermissionItem(
                id = PermissionId.POST_NOTIFICATIONS,
                name = "Notification Permission",
                isMandatory = true,
                isGranted = notifGranted,
                statusLabel = if (notifGranted) "Granted" else "Not Granted",
                whyNeeded = "Required on Android 13+ so active gaming session monitoring notifications, stop buttons, and restore alerts remain visible.",
                dependentFeatures = "Foreground session notification, Stop Gaming Mode quick action, restore failure alerts.",
                howToGrant = "Approve the standard Android notification prompt or enable in App Info → Notifications.",
                howToRevoke = "App Info → Notifications → disable."
            ),
            PermissionItem(
                id = PermissionId.BATTERY_OPTIMIZATION,
                name = "Battery Optimization Exemption",
                isMandatory = false,
                isGranted = batteryExempt,
                statusLabel = if (batteryExempt) "Exempted" else "Optimized (Standard)",
                whyNeeded = "Helps prevent ColorOS/Android from killing Auto Gaming Mode monitoring while you play long BGMI matches. May slightly increase standby power usage when Auto Mode is turned on.",
                dependentFeatures = "Long-session background stability for Auto Gaming Mode.",
                howToGrant = "Optional: choose 'Allow without restrictions' in Battery settings.",
                howToRevoke = "App Info → Battery usage → switch back to Optimized."
            ),
            PermissionItem(
                id = PermissionId.WRITE_SETTINGS,
                name = "Modify System Settings",
                isMandatory = false,
                isGranted = writeSettingsGranted,
                statusLabel = if (writeSettingsGranted) "Granted" else "Not Granted",
                whyNeeded = "Fallback for reversible brightness, screen-off timeout, and refresh rate requests when Shizuku is not connected.",
                dependentFeatures = "Manual brightness lock, screen timeout control, non-Shizuku display setting attempts.",
                howToGrant = "Settings → Special App Access → Modify system settings → FPS MASTER AI → Allow.",
                howToRevoke = "Disable the toggle in Modify system settings."
            ),
            PermissionItem(
                id = PermissionId.DND_ACCESS,
                name = "Do Not Disturb Access",
                isMandatory = false,
                isGranted = dndGranted,
                statusLabel = if (dndGranted) "Granted" else "Not Granted",
                whyNeeded = "Lets you toggle Do Not Disturb from the floating gaming panel or optionally mute pop-ups during a session (restored when session ends).",
                dependentFeatures = "Floating panel DND button and optional Auto-DND.",
                howToGrant = "Settings → Special App Access → Do Not Disturb access → FPS MASTER AI → Allow.",
                howToRevoke = "Disable FPS MASTER AI in Do Not Disturb access settings."
            ),
            PermissionItem(
                id = PermissionId.MEDIA_SAF_PICKER,
                name = "Media Access (Photo Picker / SAF)",
                isMandatory = false,
                isGranted = true,
                statusLabel = "Scoped (No broad storage needed)",
                whyNeeded = "Uses Android's privacy-safe Storage Access Framework & Photo Picker only when you export/import profiles or pick screenshots. Broad storage permissions are NOT requested.",
                dependentFeatures = "Profile JSON export/import and user-picked media sharing.",
                howToGrant = "No permanent grant required; choose files per action in Android's system picker.",
                howToRevoke = "Nothing permanent is stored."
            ),
            PermissionItem(
                id = PermissionId.NETWORK_INTERNET,
                name = "Network (Internet)",
                isMandatory = false,
                isGranted = true,
                statusLabel = "Normal Android Permission",
                whyNeeded = "Used strictly if you configure your own AI API key in AI Assistant. Local offline telemetry analysis works with zero network traffic.",
                dependentFeatures = "Cloud AI Assistant queries only.",
                howToGrant = "Granted automatically at install; clear or omit your AI API key to stay 100% offline.",
                howToRevoke = "Disable app network access in ColorOS App Info → Data usage."
            )
        )
    }

    fun buildSettingsIntent(id: PermissionId): Intent? {
        val pkgUri = Uri.fromParts("package", appContext.packageName, null)
        return when (id) {
            PermissionId.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            PermissionId.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            PermissionId.WRITE_SETTINGS -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)
            PermissionId.DND_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            PermissionId.BATTERY_OPTIMIZATION -> Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                pkgUri
            )
            PermissionId.POST_NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            }
            PermissionId.SHIZUKU -> appContext.packageManager.getLaunchIntentForPackage(ShizukuManager.SHIZUKU_PACKAGE)
            PermissionId.MEDIA_SAF_PICKER, PermissionId.NETWORK_INTERNET ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
