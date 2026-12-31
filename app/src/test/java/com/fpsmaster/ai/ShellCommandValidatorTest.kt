package com.fpsmaster.ai

import com.fpsmaster.ai.system.shizuku.ShellCommandValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellCommandValidatorTest {

    @Test
    fun allowsSafeAllowlistedCommands() {
        assertTrue(ShellCommandValidator.validate(arrayOf("id")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("settings", "get", "system", "peak_refresh_rate")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("settings", "put", "system", "peak_refresh_rate", "144")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("settings", "put", "global", "window_animation_scale", "0.5")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("settings", "delete", "global", "window_animation_scale")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("cmd", "game", "mode", "performance", "com.pubg.imobile")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("cmd", "game", "reset", "com.krafton.bgmilite")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("dumpsys", "gfxinfo", "com.pubg.imobile", "framestats")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("dumpsys", "thermalservice")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("cat", "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("screencap", "-p", "/sdcard/Pictures/FPSMasterAI/fpsmaster_20261231_140000.png")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("cmd", "game", "set", "--mode", "2", "--downscale", "0.85", "com.pubg.imobile")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("cmd", "game", "downscale", "0.8", "com.krafton.bgmilite")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("cmd", "thermalservice", "headroom", "10")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("dumpsys", "gpu")).allowed)
        assertTrue(ShellCommandValidator.validate(arrayOf("wm", "size")).allowed)
    }

    @Test
    fun blocksInjectionAndDestructiveCommands() {
        assertFalse(ShellCommandValidator.validate(arrayOf("rm", "-rf", "/sdcard/Android")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("am", "force-stop", "com.android.systemui")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("pm", "disable-user", "com.android.phone")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("settings", "put", "secure", "adb_enabled", "0")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("settings", "put", "system", "peak_refresh_rate", "144;reboot")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("cat", "/sdcard/Android/data/com.pubg.imobile/files/UE4Game")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("screencap", "-p", "/sdcard/evil.png")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("cmd", "game", "mode", "hack", "com.pubg.imobile")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("cmd", "game", "set", "--downscale", "0.1", "com.pubg.imobile")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("wm", "size", "720x1600")).allowed)
        assertFalse(ShellCommandValidator.validate(arrayOf("sh", "-c", "id")).allowed)
        assertFalse(ShellCommandValidator.validate(emptyArray()).allowed)
    }
}
