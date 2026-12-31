package com.fpsmaster.ai.system.shizuku

import android.content.Context
import android.os.Process
import androidx.annotation.Keep
import com.fpsmaster.ai.shizuku.CommandResult
import com.fpsmaster.ai.shizuku.IShellUserService
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Official Shizuku v13 UserService implementation running in Shizuku's privileged process
 * (typically UID 2000 ADB shell — NOT root unless the user runs Sui/root).
 *
 * Every command is re-validated against [ShellCommandValidator] inside this process boundary.
 */
@Keep
class ShellUserService : IShellUserService.Stub {

    @Suppress("unused")
    constructor()

    @Suppress("unused")
    constructor(@Suppress("UNUSED_PARAMETER") context: Context)

    override fun destroy() {
        exitProcess(0)
    }

    override fun ping(): Boolean = true

    override fun getProcessUid(): Int = Process.myUid()

    override fun getIdentityInfo(): String {
        val uid = Process.myUid()
        return when (uid) {
            0 -> "UID 0 (Root via Shizuku/Sui)"
            2000 -> "UID 2000 (ADB Shell · Not Root)"
            else -> "UID $uid (Privileged UserService)"
        }
    }

    override fun execCommand(args: Array<String>, timeoutMs: Long): CommandResult {
        val validation = ShellCommandValidator.validate(args)
        if (!validation.allowed) {
            return CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "",
                rejected = true,
                rejectionReason = validation.reason
            )
        }

        val clampedTimeout = timeoutMs.coerceIn(500L, 12_000L)
        return try {
            val process = ProcessBuilder(*args)
                .redirectErrorStream(false)
                .start()

            val stdoutBuf = ByteArrayOutputStream()
            val stderrBuf = ByteArrayOutputStream()

            val outThread = Thread {
                runCatching {
                    process.inputStream.use { stream ->
                        val chunk = ByteArray(4096)
                        var total = 0
                        while (total < MAX_OUTPUT_BYTES) {
                            val read = stream.read(chunk)
                            if (read <= 0) break
                            val allowed = (MAX_OUTPUT_BYTES - total).coerceAtMost(read)
                            stdoutBuf.write(chunk, 0, allowed)
                            total += allowed
                        }
                    }
                }
            }
            val errThread = Thread {
                runCatching {
                    process.errorStream.use { stream ->
                        val chunk = ByteArray(2048)
                        var total = 0
                        while (total < MAX_ERROR_BYTES) {
                            val read = stream.read(chunk)
                            if (read <= 0) break
                            val allowed = (MAX_ERROR_BYTES - total).coerceAtMost(read)
                            stderrBuf.write(chunk, 0, allowed)
                            total += allowed
                        }
                    }
                }
            }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(clampedTimeout, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                outThread.join(300)
                errThread.join(300)
                return CommandResult(
                    exitCode = -2,
                    stdout = stdoutBuf.toString(Charsets.UTF_8.name()),
                    stderr = "Command timed out after ${clampedTimeout}ms"
                )
            }

            outThread.join(500)
            errThread.join(500)

            CommandResult(
                exitCode = process.exitValue(),
                stdout = stdoutBuf.toString(Charsets.UTF_8.name()).trim(),
                stderr = stderrBuf.toString(Charsets.UTF_8.name()).trim()
            )
        } catch (t: Throwable) {
            CommandResult(
                exitCode = -3,
                stdout = "",
                stderr = t.message ?: t.javaClass.simpleName
            )
        }
    }

    companion object {
        private const val MAX_OUTPUT_BYTES = 128 * 1024
        private const val MAX_ERROR_BYTES = 16 * 1024
    }
}
