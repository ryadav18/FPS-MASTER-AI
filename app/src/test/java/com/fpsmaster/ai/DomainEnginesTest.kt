package com.fpsmaster.ai

import com.fpsmaster.ai.data.db.GameSessionEntity
import com.fpsmaster.ai.data.security.ApiKeyStore
import com.fpsmaster.ai.domain.engine.GfxRecommendationEngine
import com.fpsmaster.ai.domain.engine.OptimizationPlanner
import com.fpsmaster.ai.domain.engine.TelemetryAnalyzer
import com.fpsmaster.ai.domain.model.BottleneckSeverity
import com.fpsmaster.ai.domain.model.DeviceInfo
import com.fpsmaster.ai.domain.model.GfxPresetType
import com.fpsmaster.ai.domain.model.MetricValue
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.TargetGameType
import com.fpsmaster.ai.domain.model.TelemetrySnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainEnginesTest {

    private val realmeP4Mock = DeviceInfo(
        manufacturer = "realme",
        model = "RMX_P4_POWER",
        marketHint = "Realme P4 Series",
        androidVersion = "17",
        sdkInt = 37,
        socHardware = "MediaTek Dimensity 7400 Ultra",
        board = "mt6878",
        supportedAbis = listOf("arm64-v8a"),
        isRealmeOrOplus = true,
        isColorOsFamily = true,
        maxSupportedRefreshRateHz = 144f,
        supportedRefreshRatesHz = listOf(60f, 90f, 120f, 144f),
        screenResolution = "1280 × 2800",
        totalRamMb = 8192L,
        availableProcessors = 8
    )

    @Test
    fun gfxRecommendationsNeverClaimDirectGameModification() {
        TargetGameType.entries.filter { it != TargetGameType.OTHER }.forEach { game ->
            GfxPresetType.entries.forEach { preset ->
                val rec = GfxRecommendationEngine.buildRecommendation(game, preset, realmeP4Mock)
                assertFalse("GFX must never claim appliedByApp=true", rec.appliedByApp)
                assertTrue(rec.manualApplySteps.isNotEmpty())
            }
        }
    }

    @Test
    fun optimizationPlannerRespectsPermissionsAndHonesty() {
        val noPermPlan = OptimizationPlanner.buildPlan(
            profile = PerformanceProfileType.PERFORMANCE,
            targetPackage = "com.pubg.imobile",
            deviceInfo = realmeP4Mock,
            shizukuReady = false,
            hasWriteSettings = false,
            hasDndAccess = false,
            sdkInt = 36
        )
        assertTrue(noPermPlan.actions.none { it.isSupported })
        assertTrue(noPermPlan.unavailableNotes.any { it.contains("overclocking", ignoreCase = true) })

        val shizukuPlan = OptimizationPlanner.buildPlan(
            profile = PerformanceProfileType.PERFORMANCE,
            targetPackage = "com.pubg.imobile",
            deviceInfo = realmeP4Mock,
            shizukuReady = true,
            hasWriteSettings = false,
            hasDndAccess = false,
            sdkInt = 36
        )
        assertTrue(shizukuPlan.actions.any { it.key == "peak_refresh_rate" && it.desiredValue == "120" && it.isSupported })
        assertTrue(shizukuPlan.actions.any { it.key == "game_mode" && it.desiredValue == "performance" && it.isSupported })

        val highPerfPlan = OptimizationPlanner.buildPlan(
            profile = PerformanceProfileType.HIGH_PERFORMANCE,
            targetPackage = "com.krafton.bgmilite",
            deviceInfo = realmeP4Mock,
            shizukuReady = true,
            hasWriteSettings = false,
            hasDndAccess = true,
            customOptions = com.fpsmaster.ai.domain.model.CustomOptimizationOptions(downscaleRatio = 0.85f),
            sdkInt = 36
        )
        assertTrue(highPerfPlan.actions.any { it.key == "peak_refresh_rate" && it.desiredValue == "144" && it.isSupported })
        assertTrue(highPerfPlan.actions.any { it.key == "game_downscale" && it.desiredValue == "downscale:0.85" && it.isSupported })
        assertTrue(highPerfPlan.actions.any { it.key == "dnd_priority" && it.isSupported })
    }

    @Test
    fun telemetryAnalyzerDetectsThermalThrottlingAndReportsMissingMetrics() {
        val samples = listOf(
            TelemetrySnapshot(batteryTempC = MetricValue.Available(44.2f, "BatteryManager"), thermalStatusLevel = 3, ramUsedPercent = MetricValue.Available(90f, "ActivityManager")),
            TelemetrySnapshot(batteryTempC = MetricValue.Available(44.6f, "BatteryManager"), thermalStatusLevel = 3, ramUsedPercent = MetricValue.Available(91f, "ActivityManager"))
        )
        val report = TelemetryAnalyzer.analyzeSnapshots(samples, hinglish = false)
        assertEquals(GfxPresetType.BATTERY_EFFICIENT, report.suggestedPreset)
        assertTrue(report.findings.any { it.severity == BottleneckSeverity.CRITICAL })
        assertTrue(report.dataLimitations.any { it.contains("FPS", ignoreCase = true) })
        assertTrue(report.dataLimitations.any { it.contains("GPU", ignoreCase = true) })
    }

    @Test
    fun sessionComparisonCalculatesDeltasCorrectly() {
        val a = GameSessionEntity(id = 2, packageName = "com.pubg.imobile", gameName = "BGMI", profileUsed = "Performance", startedAtMs = 2000, avgFps = 88.0f, maxBatteryTempC = 41.0f, avgRamUsedPercent = 72f, active = false)
        val b = GameSessionEntity(id = 1, packageName = "com.pubg.imobile", gameName = "BGMI", profileUsed = "Balanced", startedAtMs = 1000, avgFps = 60.0f, maxBatteryTempC = 38.0f, avgRamUsedPercent = 68f, active = false)
        val cmp = TelemetryAnalyzer.compareSessions(a, b)
        assertTrue(cmp.avgFpsDelta.contains("+28.0"))
        assertTrue(cmp.maxTempDelta.contains("+3.0"))
    }

    @Test
    fun apiKeyRedactionScrubsSecrets() {
        val fakeKey = "sk-testsecretvalue1234567890"
        val scrubbed = ApiKeyStore.redactKey("Header failed with $fakeKey", fakeKey)
        assertFalse(scrubbed.contains(fakeKey))
        assertTrue(scrubbed.contains("[REDACTED]"))
    }
}
