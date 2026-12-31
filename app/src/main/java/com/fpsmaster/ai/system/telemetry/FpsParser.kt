package com.fpsmaster.ai.system.telemetry

/**
 * Pure Kotlin parser for real Android telemetry outputs.
 * Returns null whenever output is missing, malformed, or insufficient — never synthesizes values.
 */
object FpsParser {

    data class FrameMetrics(
        val fps: Float,
        val avgFrameTimeMs: Float,
        val p99FrameTimeMs: Float,
        val jankPercent: Float,
        val sampleCount: Int,
        val source: String
    )

    data class CpuStatCounters(
        val total: Long,
        val idle: Long
    )

    /**
     * Parses `dumpsys gfxinfo <pkg> framestats` CSV timestamps between PROFILEDATA markers.
     * Uses column 1 (IntendedVsync) / column 2 (Vsync) and column 13 (FrameCompleted) in nanoseconds.
     */
    fun parseGfxInfoFramestats(output: String): FrameMetrics? {
        if (output.isBlank()) return null
        val lines = output.lineSequence().map { it.trim() }.toList()
        val startIdx = lines.indexOfFirst { it.startsWith("Flags,") || it.contains("IntendedVsync") }
        if (startIdx == -1) return null

        val completedTimestampsNs = mutableListOf<Long>()
        val durationsMs = mutableListOf<Float>()

        for (i in (startIdx + 1) until lines.size) {
            val line = lines[i]
            if (line.startsWith("---PROFILEDATA---")) break
            if (line.isEmpty() || line.startsWith("0,0,")) continue
            val cols = line.split(',')
            if (cols.size < 14) continue
            val flags = cols[0].toLongOrNull() ?: continue
            if (flags != 0L) continue
            val intendedVsync = cols[1].toLongOrNull() ?: continue
            val frameCompleted = cols[13].toLongOrNull() ?: continue
            if (intendedVsync <= 0L || frameCompleted <= intendedVsync) continue
            val durationMs = (frameCompleted - intendedVsync) / 1_000_000f
            if (durationMs in 0.5f..500f) {
                completedTimestampsNs += frameCompleted
                durationsMs += durationMs
            }
        }

        return computeMetricsFromTimestamps(
            timestampsNs = completedTimestampsNs,
            frameDurationsMs = durationsMs,
            source = "dumpsys gfxinfo"
        )
    }

    /**
     * Parses `dumpsys SurfaceFlinger --latency <layer>` where line 0 is refresh period (ns)
     * and subsequent lines are `desiredPresent\tactualPresent\tframeReady` in nanoseconds.
     */
    fun parseSurfaceFlingerLatency(output: String): FrameMetrics? {
        if (output.isBlank()) return null
        val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 5) return null
        val refreshPeriodNs = lines[0].toLongOrNull() ?: return null
        if (refreshPeriodNs <= 0L) return null

        val actualPresentNs = mutableListOf<Long>()
        for (i in 1 until lines.size) {
            val cols = lines[i].split(Regex("\\s+"))
            if (cols.size < 3) continue
            val actual = cols[1].toLongOrNull() ?: continue
            if (actual <= 0L || actual == Long.MAX_VALUE) continue
            actualPresentNs += actual
        }

        if (actualPresentNs.size < 4) return null
        val sorted = actualPresentNs.sorted()
        val deltasMs = mutableListOf<Float>()
        for (i in 1 until sorted.size) {
            val delta = (sorted[i] - sorted[i - 1]) / 1_000_000f
            if (delta in 1.0f..500f) deltasMs += delta
        }
        return computeMetricsFromTimestamps(
            timestampsNs = sorted,
            frameDurationsMs = deltasMs,
            source = "SurfaceFlinger latency",
            jankThresholdMs = (refreshPeriodNs / 1_000_000f) * 1.5f
        )
    }

    private fun computeMetricsFromTimestamps(
        timestampsNs: List<Long>,
        frameDurationsMs: List<Float>,
        source: String,
        jankThresholdMs: Float = 20.0f
    ): FrameMetrics? {
        if (timestampsNs.size < 4 || frameDurationsMs.isEmpty()) return null
        val sortedTs = timestampsNs.sorted()
        // Focus on the most recent 2 seconds if more data is present
        val latest = sortedTs.last()
        val windowTs = sortedTs.filter { latest - it <= 2_500_000_000L }
        if (windowTs.size < 3) return null

        val spanSeconds = (windowTs.last() - windowTs.first()) / 1_000_000_000.0
        if (spanSeconds < 0.05) return null

        val fps = ((windowTs.size - 1) / spanSeconds).toFloat().coerceIn(0f, 240f)
        val sortedDur = frameDurationsMs.sorted()
        val avgMs = frameDurationsMs.average().toFloat()
        val p99Idx = ((sortedDur.size - 1) * 0.99).toInt().coerceIn(0, sortedDur.lastIndex)
        val p99Ms = sortedDur[p99Idx]
        val jankCount = frameDurationsMs.count { it > jankThresholdMs }
        val jankPct = (jankCount * 100f) / frameDurationsMs.size

        return FrameMetrics(
            fps = fps,
            avgFrameTimeMs = avgMs,
            p99FrameTimeMs = p99Ms,
            jankPercent = jankPct,
            sampleCount = windowTs.size,
            source = source
        )
    }

    /**
     * Parses first aggregate `cpu ...` line from `/proc/stat`.
     */
    fun parseProcStat(content: String): CpuStatCounters? {
        val cpuLine = content.lineSequence().firstOrNull { it.startsWith("cpu ") } ?: return null
        val parts = cpuLine.trim().split(Regex("\\s+"))
        if (parts.size < 5) return null
        val nums = parts.drop(1).mapNotNull { it.toLongOrNull() }
        if (nums.size < 4) return null
        val total = nums.sum()
        val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
        return CpuStatCounters(total = total, idle = idle)
    }

    fun computeCpuUsagePercent(prev: CpuStatCounters, curr: CpuStatCounters): Float? {
        val totalDelta = curr.total - prev.total
        val idleDelta = curr.idle - prev.idle
        if (totalDelta <= 0L || idleDelta < 0L || idleDelta > totalDelta) return null
        return (((totalDelta - idleDelta).toDouble() / totalDelta.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
    }

    /**
     * Extracts skin/CPU/GPU temperature from `dumpsys thermalservice` output when available.
     */
    fun parseThermalServiceMaxTempC(output: String): Float? =
        parseThermalZones(output)
            .filter { it.typeLabel in setOf("CPU", "GPU", "Skin") }
            .maxOfOrNull { it.valueC }

    /**
     * Extracts all valid individual thermal zone readings from `dumpsys thermalservice`.
     */
    fun parseThermalZones(output: String): List<com.fpsmaster.ai.domain.model.ThermalZoneReading> {
        if (output.isBlank()) return emptyList()
        val regex = Regex("""mValue=([0-9]+(?:\.[0-9]+)?),\s*mType=([0-9]+),\s*mName=([^,\s}]+)(?:,\s*mStatus=([0-9]+))?""")
        val zones = mutableListOf<com.fpsmaster.ai.domain.model.ThermalZoneReading>()
        val seen = mutableSetOf<String>()
        for (match in regex.findAll(output)) {
            val value = match.groupValues[1].toFloatOrNull() ?: continue
            val type = match.groupValues[2].toIntOrNull() ?: continue
            val name = match.groupValues[3]
            val status = match.groupValues.getOrNull(4)?.toIntOrNull() ?: 0
            if (value !in 10f..115f) continue
            val typeLabel = when (type) {
                0 -> "CPU"
                1 -> "GPU"
                2 -> "Battery"
                3 -> "Skin"
                4 -> "USB"
                5 -> "Power"
                6 -> "BCL"
                9 -> "NPU"
                else -> "Sensor"
            }
            if (seen.add("$name:$type")) {
                zones += com.fpsmaster.ai.domain.model.ThermalZoneReading(
                    name = name,
                    typeLabel = typeLabel,
                    valueC = value,
                    statusCode = status
                )
            }
        }
        return zones.sortedByDescending { it.valueC }
    }
}
