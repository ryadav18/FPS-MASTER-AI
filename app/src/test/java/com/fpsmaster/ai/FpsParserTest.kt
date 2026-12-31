package com.fpsmaster.ai

import com.fpsmaster.ai.system.telemetry.FpsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FpsParserTest {

    @Test
    fun parsesGfxInfoFramestatsAtApprox60Fps() {
        val header = "Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,HandleInputStart,AnimationStart,PerformTraversalsStart,DrawStart,SyncQueued,SyncStart,IssueDrawCommandsStart,SwapBuffers,FrameCompleted"
        val baseNs = 1_000_000_000_000L
        val stepNs = 16_666_667L // ~60 FPS
        val rows = (0 until 20).joinToString("\n") { i ->
            val intended = baseNs + i * stepNs
            val completed = intended + 12_000_000L // 12ms frame time
            "0,$intended,$intended,0,0,0,0,0,0,0,0,0,0,$completed"
        }
        val sample = "---PROFILEDATA---\n$header\n$rows\n---PROFILEDATA---"

        val parsed = FpsParser.parseGfxInfoFramestats(sample)
        assertNotNull(parsed)
        assertEquals(60f, parsed!!.fps, 3.0f)
        assertEquals(12f, parsed.avgFrameTimeMs, 0.5f)
        assertEquals(0f, parsed.jankPercent, 0.1f)
    }

    @Test
    fun returnsNullOnEmptyOrMalformedGfxInfo() {
        assertNull(FpsParser.parseGfxInfoFramestats(""))
        assertNull(FpsParser.parseGfxInfoFramestats("No frames available"))
    }

    @Test
    fun parsesSurfaceFlingerLatencyAtApprox90Fps() {
        val refreshNs = 11_111_111L // 90Hz
        val base = 50_000_000_000L
        val lines = buildString {
            appendLine(refreshNs)
            for (i in 0 until 15) {
                val t = base + i * refreshNs
                appendLine("$t\t$t\t${t + 2_000_000L}")
            }
        }
        val parsed = FpsParser.parseSurfaceFlingerLatency(lines)
        assertNotNull(parsed)
        assertEquals(90f, parsed!!.fps, 3.0f)
    }

    @Test
    fun parsesProcStatAndComputesUsage() {
        val s1 = FpsParser.parseProcStat("cpu  1000 100 500 8000 400 0 0 0 0 0")
        val s2 = FpsParser.parseProcStat("cpu  1300 100 700 8500 400 0 0 0 0 0")
        assertNotNull(s1)
        assertNotNull(s2)
        val usage = FpsParser.computeCpuUsagePercent(s1!!, s2!!)
        assertNotNull(usage)
        assertTrue(usage!! in 49f..51f) // 500 busy out of 1000 total delta
    }

    @Test
    fun parsesThermalServiceMaxValidTemp() {
        val dump = """
            Current temperatures from HAL:
            Temperature{mValue=41.8, mType=3, mName=SKIN}
            Temperature{mValue=54.2, mType=0, mName=CPU0}
            Temperature{mValue=250.0, mType=0, mName=BAD}
        """.trimIndent()
        val temp = FpsParser.parseThermalServiceMaxTempC(dump)
        assertNotNull(temp)
        assertEquals(54.2f, temp!!, 0.05f)
        val zones = FpsParser.parseThermalZones(dump)
        assertEquals(2, zones.size)
        assertEquals("CPU", zones[0].typeLabel)
        assertEquals("Skin", zones[1].typeLabel)
    }
}
