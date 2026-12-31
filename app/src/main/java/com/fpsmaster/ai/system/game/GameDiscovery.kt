package com.fpsmaster.ai.system.game

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.fpsmaster.ai.domain.model.DiscoveredGame
import com.fpsmaster.ai.domain.model.TargetGameType

/**
 * Discovers and validates installed games on the device using PackageManager and <queries>.
 * Never assumes BGMI or BGMI AIR are installed or uses unverified hardcoded metadata.
 */
class GameDiscovery(context: Context) {

    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    fun discoverInstalledApps(addedPackages: Set<String> = emptySet()): List<DiscoveredGame> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seen = mutableSetOf<String>()
        val results = mutableListOf<DiscoveredGame>()

        for (ri in resolveInfos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == appContext.packageName || !seen.add(pkg)) continue
            val appInfo = runCatching { getApplicationInfoCompat(pkg) }.getOrNull() ?: continue
            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
            val versionName = runCatching { getVersionNameCompat(pkg) }.getOrDefault("Unknown")
            val isGame = (appInfo.category == ApplicationInfo.CATEGORY_GAME) ||
                looksLikeTargetGame(pkg, label)
            val gameType = classifyGameType(pkg, label)
            results += DiscoveredGame(
                packageName = pkg,
                label = label,
                versionName = versionName,
                isCategoryGame = isGame,
                gameType = gameType,
                isInstalled = true,
                isAddedToMyGames = pkg in addedPackages
            )
        }

        return results.sortedWith(
            compareByDescending<DiscoveredGame> { it.gameType != TargetGameType.OTHER }
                .thenByDescending { it.isCategoryGame }
                .thenBy { it.label.lowercase() }
        )
    }

    fun inspectTargetGame(targetType: TargetGameType, addedPackages: Set<String>): List<DiscoveredGame> {
        val found = mutableListOf<DiscoveredGame>()
        for (hintPkg in targetType.knownPackageHints) {
            val appInfo = runCatching { getApplicationInfoCompat(hintPkg) }.getOrNull() ?: continue
            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(targetType.displayName)
            val versionName = runCatching { getVersionNameCompat(hintPkg) }.getOrDefault("Unknown")
            found += DiscoveredGame(
                packageName = hintPkg,
                label = label,
                versionName = versionName,
                isCategoryGame = true,
                gameType = targetType,
                isInstalled = true,
                isAddedToMyGames = hintPkg in addedPackages
            )
        }
        return found
    }

    fun isPackageInstalled(packageName: String): Boolean =
        runCatching { getApplicationInfoCompat(packageName) }.isSuccess

    fun getLaunchIntent(packageName: String): Intent? =
        pm.getLaunchIntentForPackage(packageName)

    private fun getApplicationInfoCompat(pkg: String): ApplicationInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }

    private fun getVersionNameCompat(pkg: String): String {
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
        }
        return pi.versionName ?: "Unknown"
    }

    private fun classifyGameType(pkg: String, label: String): TargetGameType = when {
        pkg == "com.krafton.bgmilite" ||
            label.contains("BGMI Air", ignoreCase = true) ||
            label.contains("BGMI Lite", ignoreCase = true) -> TargetGameType.BGMI_AIR
        pkg == "com.pubg.imobile" ||
            label.equals("BGMI", ignoreCase = true) ||
            label.contains("Battlegrounds Mobile India", ignoreCase = true) -> TargetGameType.BGMI
        else -> TargetGameType.OTHER
    }

    private fun looksLikeTargetGame(pkg: String, label: String): Boolean {
        val lower = "$pkg $label".lowercase()
        return lower.contains("bgmi") ||
            lower.contains("pubg") ||
            lower.contains("battlegrounds") ||
            lower.contains("krafton") ||
            lower.contains("free fire") ||
            lower.contains("call of duty") ||
            lower.contains("genshin")
    }
}
