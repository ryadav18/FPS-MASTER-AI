package com.fpsmaster.ai.system.game

import android.app.GameManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import com.fpsmaster.ai.domain.model.OemGameServiceInfo
import com.fpsmaster.ai.domain.model.PrimaryGamingState
import com.fpsmaster.ai.domain.model.PrimaryGamingStatusReport

/**
 * Evaluates Section 17 Primary Gaming Control status truthfully without disabling OEM apps
 * or pretending Android lets third-party apps replace ColorOS Game Assistant.
 */
class PrimaryGamingManager(
    context: Context,
    private val foregroundDetector: ForegroundGameDetector
) {
    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    fun evaluateStatus(
        userConfiguredPrimary: Boolean,
        autoGamingModeEnabled: Boolean,
        hasOverlayPermission: Boolean,
        addedGamesCount: Int,
        activeGameSessionRunning: Boolean,
        shizukuReady: Boolean
    ): PrimaryGamingStatusReport {
        val gameManagerAvailable = runCatching {
            appContext.getSystemService(Context.GAME_SERVICE) as? GameManager != null
        }.getOrDefault(false)

        val defaultAppsIntent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        val defaultAppsAvailable = defaultAppsIntent.resolveActivity(pm) != null

        val knownOemPackages = listOf(
            "com.oplus.games" to "ColorOS / Realme Games",
            "com.oplus.gamespace" to "Oplus Game Space",
            "com.coloros.gamespace" to "ColorOS Game Space",
            "com.coloros.gamespaceui" to "ColorOS Game Assistant UI",
            "com.realme.games" to "Realme Games",
            "com.heytap.gamespace" to "HeyTap Game Space",
            "com.asus.gamecenter" to "ASUS Armoury Crate",
            "com.samsung.android.game.gamehome" to "Samsung Gaming Hub"
        )

        val detectedOem = knownOemPackages.mapNotNull { (pkg, label) ->
            if (isInstalled(pkg)) OemGameServiceInfo(pkg, label, true) else null
        }

        val hasUsage = foregroundDetector.hasUsageAccess()

        val state = when {
            activeGameSessionRunning && autoGamingModeEnabled ->
                PrimaryGamingState.PRIMARY_GAMING_CONTROL_ACTIVE

            userConfiguredPrimary && hasUsage && autoGamingModeEnabled && addedGamesCount > 0 && hasOverlayPermission ->
                PrimaryGamingState.PRIMARY_CONTROL_CONFIGURED

            detectedOem.isNotEmpty() && !userConfiguredPrimary ->
                PrimaryGamingState.SYSTEM_DEFAULT_REPLACEMENT_NOT_SUPPORTED

            !hasUsage || !hasOverlayPermission || !shizukuReady ->
                PrimaryGamingState.COMPATIBILITY_LIMITED

            else ->
                PrimaryGamingState.SYSTEM_DEFAULT_REPLACEMENT_NOT_SUPPORTED
        }

        val notes = mutableListOf<String>()
        if (detectedOem.isNotEmpty()) {
            notes += "Detected OEM service: ${detectedOem.joinToString { it.displayName }}. Android does not expose a public API to replace it — keep it intact and turn off duplicate pop-ups inside its own settings if desired."
        }
        if (gameManagerAvailable) {
            notes += "Android GameManager API is present on this device (read-only mode inspection for normal apps; `cmd game` overrides require Shizuku)."
        }
        if (!hasUsage) {
            notes += "Usage Access is missing — Auto Gaming Mode cannot detect BGMI / BGMI AIR launches."
        }
        if (!hasOverlayPermission) {
            notes += "Display Over Other Apps is missing — floating gaming widget will stay disabled."
        }
        if (!shizukuReady) {
            notes += "Shizuku is not connected — Game Mode hints, per-app downscale, and live gfxinfo FPS remain unavailable."
        }

        val diffText = "Primary User-Facing Hub vs System Game Mode Provider: FPS MASTER AI can act as your main dashboard, auto-detect BGMI/BGMI AIR, launch its own overlay, and apply reversible settings. However, Android/ColorOS restricts the internal system 'Game Mode Provider' role exclusively to OEM/system apps."

        return PrimaryGamingStatusReport(
            state = state,
            systemGameManagerAvailable = gameManagerAvailable,
            defaultAppsSettingsAvailable = defaultAppsAvailable,
            detectedOemServices = detectedOem,
            canReplaceSystemGameAssistant = false,
            differenceExplanation = diffText,
            compatibilityNotes = notes
        )
    }

    fun getDefaultAppsSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Public Android SDK only exposes the calling app's own Game Mode via [GameManager.getGameMode].
     * Reading another game's active mode requires Shizuku `cmd game mode <pkg>`.
     */
    fun readOwnAppGameMode(): Int? = runCatching {
        val gm = appContext.getSystemService(Context.GAME_SERVICE) as? GameManager
        gm?.getGameMode()
    }.getOrNull()

    private fun isInstalled(pkg: String): Boolean = runCatching {
        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
    }.isSuccess
}
