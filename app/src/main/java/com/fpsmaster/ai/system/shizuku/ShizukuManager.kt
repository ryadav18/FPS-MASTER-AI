package com.fpsmaster.ai.system.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import com.fpsmaster.ai.BuildConfig
import com.fpsmaster.ai.data.db.OperationLogDao
import com.fpsmaster.ai.data.db.OperationLogEntity
import com.fpsmaster.ai.domain.model.ShizukuConnectionStatus
import com.fpsmaster.ai.domain.model.ShizukuOperationDescriptor
import com.fpsmaster.ai.domain.model.ShizukuState
import com.fpsmaster.ai.shizuku.CommandResult
import com.fpsmaster.ai.shizuku.IShellUserService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * Manages genuine Shizuku detection, authorization, UserService lifecycle, reconnection,
 * error reporting, and audited allowlisted command execution.
 *
 * IMPORTANT: Never silently executes commands and never claims Shizuku equals root access.
 */
class ShizukuManager(
    context: Context,
    private val operationLogDao: OperationLogDao
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(
        ShizukuState(
            availableOperations = buildAvailableOperations(),
            unsupportedOperations = buildUnsupportedOperations()
        )
    )
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile
    private var userService: IShellUserService? = null

    @Volatile
    private var bindingInProgress = false

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("fpsmaster_shell")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)
        .tag("fpsmaster-shell-service")

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        scope.launch {
            refreshStatus(autoBindIfAuthorized = true)
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        bindingInProgress = false
        _state.update {
            it.copy(
                status = ShizukuConnectionStatus.DISCONNECTED,
                isBinderAlive = false,
                isUserServiceBound = false,
                serviceUid = null,
                identitySummary = "Disconnected from Shizuku binder",
                lastError = "Shizuku service stopped or disconnected. Restart Shizuku via Wireless Debugging or ADB, then tap Reconnect."
            )
        }
        logAudit("Shizuku Disconnected", "Binder died; privileged operations paused until reconnection.", false)
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                _state.update {
                    it.copy(
                        hasPermission = true,
                        lastError = null,
                        lastOperationResult = "Shizuku authorization granted by user.",
                        lastOperationSuccess = true
                    )
                }
                logAudit("Shizuku Authorized", "User approved Shizuku permission.", true)
                bindUserServiceIfNeeded()
            } else {
                _state.update {
                    it.copy(
                        status = ShizukuConnectionStatus.PERMISSION_DENIED,
                        hasPermission = false,
                        isUserServiceBound = false,
                        lastOperationResult = "Shizuku authorization denied.",
                        lastOperationSuccess = false,
                        lastError = "Permission was denied. You can still use FPS MASTER AI in standard non-Shizuku mode or grant permission later in the Shizuku app."
                    )
                }
                logAudit("Shizuku Denied", "User declined Shizuku authorization dialog.", false)
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            bindingInProgress = false
            if (service == null || !service.pingBinder()) {
                _state.update {
                    it.copy(
                        status = ShizukuConnectionStatus.ERROR,
                        isUserServiceBound = false,
                        lastError = "UserService returned an invalid binder."
                    )
                }
                return
            }
            val stub = IShellUserService.Stub.asInterface(service)
            userService = stub
            scope.launch {
                val uid = runCatching { stub.processUid }.getOrNull()
                val identity = runCatching { stub.identityInfo }.getOrDefault("Connected (UID unknown)")
                val idResult = runCatching { stub.execCommand(arrayOf("id"), 3000L) }.getOrNull()
                _state.update {
                    it.copy(
                        status = ShizukuConnectionStatus.CONNECTED_READY,
                        isBinderAlive = true,
                        hasPermission = true,
                        isUserServiceBound = true,
                        serviceUid = uid,
                        identitySummary = identity,
                        lastError = null,
                        lastOperationResult = idResult?.let { r ->
                            if (r.isSuccess) "UserService ready: ${r.stdout}" else "UserService bound (id check returned ${r.exitCode})"
                        } ?: "UserService bound",
                        lastOperationSuccess = true
                    )
                }
                logAudit("UserService Bound", identity, true)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            bindingInProgress = false
            val alive = isBinderAliveSafe()
            _state.update {
                it.copy(
                    status = if (alive) ShizukuConnectionStatus.DISCONNECTED else ShizukuConnectionStatus.NOT_RUNNING,
                    isBinderAlive = alive,
                    isUserServiceBound = false,
                    serviceUid = null,
                    identitySummary = "UserService disconnected"
                )
            }
        }
    }

    private var listenersRegistered = false

    fun initialize() {
        if (!listenersRegistered) {
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionListener)
                listenersRegistered = true
            }
        }
        scope.launch { refreshStatus(autoBindIfAuthorized = true) }
    }

    fun release() {
        if (listenersRegistered) {
            runCatching {
                Shizuku.removeBinderReceivedListener(binderReceivedListener)
                Shizuku.removeBinderDeadListener(binderDeadListener)
                Shizuku.removeRequestPermissionResultListener(permissionListener)
            }
            listenersRegistered = false
        }
        unbindUserService()
    }

    fun isShizukuInstalled(): Boolean = try {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: Throwable) {
        false
    }

    private fun isBinderAliveSafe(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun refreshStatus(autoBindIfAuthorized: Boolean = false) {
        val installed = isShizukuInstalled()
        val alive = isBinderAliveSafe()

        if (!installed && !alive) {
            userService = null
            _state.update {
                it.copy(
                    status = ShizukuConnectionStatus.NOT_INSTALLED,
                    isInstalled = false,
                    isBinderAlive = false,
                    hasPermission = false,
                    isUserServiceBound = false,
                    serviceUid = null,
                    identitySummary = "Shizuku app not installed",
                    shizukuVersion = -1
                )
            }
            return
        }

        if (!alive) {
            userService = null
            _state.update {
                it.copy(
                    status = ShizukuConnectionStatus.NOT_RUNNING,
                    isInstalled = installed,
                    isBinderAlive = false,
                    hasPermission = false,
                    isUserServiceBound = false,
                    serviceUid = null,
                    identitySummary = "Shizuku installed but service is stopped"
                )
            }
            return
        }

        val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
        if (version < 11) {
            _state.update {
                it.copy(
                    status = ShizukuConnectionStatus.ERROR,
                    isInstalled = installed,
                    isBinderAlive = true,
                    shizukuVersion = version,
                    lastError = "Unsupported Shizuku API version ($version). Update Shizuku to v11 or newer."
                )
            }
            return
        }

        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        val wasPreviouslyGranted = _state.value.hasPermission
        if (!granted) {
            if (wasPreviouslyGranted) {
                logAudit("Shizuku Permission Revoked", "Authorization was removed externally inside Shizuku. Privileged actions halted.", false)
                unbindUserService()
            }
            _state.update {
                it.copy(
                    status = if (wasPreviouslyGranted) ShizukuConnectionStatus.PERMISSION_DENIED else ShizukuConnectionStatus.RUNNING_UNAUTHORIZED,
                    isInstalled = installed,
                    isBinderAlive = true,
                    hasPermission = false,
                    isUserServiceBound = false,
                    shizukuVersion = version,
                    identitySummary = if (wasPreviouslyGranted) "Permission revoked" else "Waiting for user authorization",
                    lastError = if (wasPreviouslyGranted) "Shizuku permission was revoked. Re-authorize in Shizuku Control Center." else it.lastError
                )
            }
            return
        }

        val boundAlive = runCatching { userService?.ping() == true }.getOrDefault(false)
        _state.update {
            it.copy(
                status = if (boundAlive) ShizukuConnectionStatus.CONNECTED_READY else ShizukuConnectionStatus.CONNECTED_BINDING,
                isInstalled = installed,
                isBinderAlive = true,
                hasPermission = true,
                isUserServiceBound = boundAlive,
                shizukuVersion = version
            )
        }

        if (!boundAlive && autoBindIfAuthorized) {
            bindUserServiceIfNeeded()
        }
    }

    fun requestPermission() {
        val alive = isBinderAliveSafe()
        if (!alive) {
            refreshStatus(false)
            _state.update {
                it.copy(
                    lastError = "Shizuku service is not running yet. Open Shizuku and start it using Wireless Debugging or ADB first."
                )
            }
            return
        }

        runCatching {
            if (Shizuku.isPreV11()) {
                _state.update {
                    it.copy(
                        status = ShizukuConnectionStatus.ERROR,
                        lastError = "Shizuku pre-v11 is unsupported."
                    )
                }
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshStatus(autoBindIfAuthorized = true)
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                _state.update {
                    it.copy(
                        status = ShizukuConnectionStatus.PERMISSION_DENIED,
                        lastError = "Shizuku permission was permanently denied. Open the Shizuku app → Authorized applications → enable FPS MASTER AI."
                    )
                }
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    status = ShizukuConnectionStatus.ERROR,
                    lastError = "Failed to request Shizuku permission: ${err.message}"
                )
            }
            logAudit("Request Permission Failed", err.message ?: "Unknown error", false)
        }
    }

    fun bindUserServiceIfNeeded() {
        if (bindingInProgress) return
        if (!isBinderAliveSafe()) return
        val granted = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        if (!granted) return
        if (runCatching { userService?.ping() == true }.getOrDefault(false)) return

        bindingInProgress = true
        _state.update { it.copy(status = ShizukuConnectionStatus.CONNECTED_BINDING) }
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure { err ->
            bindingInProgress = false
            _state.update {
                it.copy(
                    status = ShizukuConnectionStatus.ERROR,
                    isUserServiceBound = false,
                    lastError = "Could not bind Shizuku UserService: ${err.message}"
                )
            }
            logAudit("Bind UserService Failed", err.message ?: "Unknown error", false)
        }
    }

    fun reconnectSafely() {
        scope.launch {
            unbindUserService()
            delay(250L)
            refreshStatus(autoBindIfAuthorized = true)
        }
    }

    fun unbindUserService() {
        runCatching {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
        userService = null
        bindingInProgress = false
    }

    val isReady: Boolean
        get() = _state.value.status == ShizukuConnectionStatus.CONNECTED_READY &&
            runCatching { userService?.ping() == true }.getOrDefault(false)

    suspend fun executeAllowedCommand(
        actionTitle: String,
        args: Array<String>,
        timeoutMs: Long = 5000L,
        recordLog: Boolean = true
    ): CommandResult = withContext(Dispatchers.IO) {
        val localCheck = ShellCommandValidator.validate(args)
        if (!localCheck.allowed) {
            val res = CommandResult(-1, "", "", rejected = true, rejectionReason = localCheck.reason)
            if (recordLog) {
                recordOutcome(actionTitle, "Rejected: ${localCheck.reason}", false)
            }
            return@withContext res
        }

        val svc = userService
        if (svc == null || runCatching { !svc.ping() }.getOrDefault(true)) {
            refreshStatus(autoBindIfAuthorized = true)
            val res = CommandResult(-4, "", "Shizuku UserService is not connected or authorized.")
            if (recordLog) {
                recordOutcome(actionTitle, res.stderr, false)
            }
            return@withContext res
        }

        val result = try {
            svc.execCommand(args, timeoutMs)
        } catch (t: Throwable) {
            userService = null
            refreshStatus(autoBindIfAuthorized = false)
            CommandResult(-5, "", "Binder error: ${t.message ?: t.javaClass.simpleName}")
        }

        if (recordLog) {
            val summary = when {
                result.rejected -> "Rejected: ${result.rejectionReason}"
                result.isSuccess -> result.stdout.ifBlank { "Exit 0 (OK)" }.take(220)
                else -> "Exit ${result.exitCode}: ${result.stderr.ifBlank { result.stdout }}".take(220)
            }
            recordOutcome(actionTitle, summary, result.isSuccess)
        }

        result
    }

    private suspend fun recordOutcome(title: String, detail: String, success: Boolean) {
        _state.update {
            it.copy(
                lastOperationResult = "$title → $detail",
                lastOperationSuccess = success,
                lastError = if (success) it.lastError else detail
            )
        }
        operationLogDao.insert(
            OperationLogEntity(
                category = "SHIZUKU",
                actionTitle = title,
                detail = detail,
                success = success
            )
        )
        operationLogDao.trimOldLogs()
    }

    private fun logAudit(title: String, detail: String, success: Boolean) {
        scope.launch {
            operationLogDao.insert(
                OperationLogEntity(
                    category = "SHIZUKU",
                    actionTitle = title,
                    detail = detail,
                    success = success
                )
            )
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 1409

        private fun buildAvailableOperations(): List<ShizukuOperationDescriptor> = listOf(
            ShizukuOperationDescriptor(
                id = "identity_check",
                title = "Verify Shell Identity (`id`)",
                explanation = "Confirms Shizuku runs as ADB shell (UID 2000, not root) unless rooted via Sui.",
                commandPreview = "id",
                isSupported = true,
                isReadOnly = true
            ),
            ShizukuOperationDescriptor(
                id = "read_refresh_settings",
                title = "Display Refresh Settings",
                explanation = "Reads/sets allowlisted `peak_refresh_rate` and `min_refresh_rate` (fully reversible; ROM may override).",
                commandPreview = "settings get|put system peak_refresh_rate <Hz>",
                isSupported = true,
                isReadOnly = false
            ),
            ShizukuOperationDescriptor(
                id = "game_mode",
                title = "Android Game Mode Hint",
                explanation = "Calls Android's documented `cmd game mode` API (Android 12+). Games/OEM ROMs decide whether to honor it.",
                commandPreview = "cmd game mode performance|standard|battery <pkg>",
                isSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                isReadOnly = false,
                requiresTargetPackage = true,
                unsupportedReason = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) "Requires Android 12 (API 31)+" else null
            ),
            ShizukuOperationDescriptor(
                id = "animation_scales",
                title = "System Animation Scales",
                explanation = "Adjusts global UI transition scales (0.5x / 1.0x) for snappier app switching. Restored after session.",
                commandPreview = "settings put global window_animation_scale <scale>",
                isSupported = true,
                isReadOnly = false
            ),
            ShizukuOperationDescriptor(
                id = "gfxinfo_fps",
                title = "Frame Telemetry (`gfxinfo` / `SurfaceFlinger`)",
                explanation = "Read-only frame timestamp sampling for real FPS & jank measurement when exposed by the active game layer.",
                commandPreview = "dumpsys gfxinfo <pkg> framestats",
                isSupported = true,
                isReadOnly = true,
                requiresTargetPackage = true
            ),
            ShizukuOperationDescriptor(
                id = "thermal_dump",
                title = "Thermal Service Snapshot",
                explanation = "Read-only query of Android thermal zones and throttling status.",
                commandPreview = "dumpsys thermalservice",
                isSupported = true,
                isReadOnly = true
            ),
            ShizukuOperationDescriptor(
                id = "sysfs_read",
                title = "CPU / GPU Clock Probes (Read-Only)",
                explanation = "Reads allowlisted `/proc/stat`, CPU freq, and GPU utilization nodes if kernel permits.",
                commandPreview = "cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq",
                isSupported = true,
                isReadOnly = true
            ),
            ShizukuOperationDescriptor(
                id = "screencap",
                title = "Manual Screenshot Capture",
                explanation = "Triggered only when you tap Screenshot in the floating panel; saves PNG to Pictures/FPSMasterAI.",
                commandPreview = "screencap -p /sdcard/Pictures/FPSMasterAI/...",
                isSupported = true,
                isReadOnly = false
            )
        )

        private fun buildUnsupportedOperations(): List<ShizukuOperationDescriptor> = listOf(
            ShizukuOperationDescriptor(
                id = "cpu_gpu_oc",
                title = "CPU / GPU Overclocking & Undervolting",
                explanation = "Requires kernel-level root access and unlocked vendor governors; unsafe and unavailable via Shizuku.",
                commandPreview = "Blocked by design",
                isSupported = false,
                isReadOnly = false,
                unsupportedReason = "Not supported without kernel/root support"
            ),
            ShizukuOperationDescriptor(
                id = "game_file_mod",
                title = "BGMI / BGMI AIR File & Anti-Cheat Modification",
                explanation = "FPS MASTER AI never reads, writes, or injects into game config/memory/anti-cheat files.",
                commandPreview = "Blocked by design",
                isSupported = false,
                isReadOnly = false,
                unsupportedReason = "Unsafe & violates game integrity"
            ),
            ShizukuOperationDescriptor(
                id = "oem_hyperboost",
                title = "Replace ColorOS Games / Hyper Vision+ AI Chip",
                explanation = "No public Android or ADB shell API exists to replace OEM game engines or drive proprietary interpolation chips.",
                commandPreview = "OEM restricted",
                isSupported = false,
                isReadOnly = false,
                unsupportedReason = "No supported Android API"
            ),
            ShizukuOperationDescriptor(
                id = "force_stop_apps",
                title = "Force-Stopping Unrelated / System Apps",
                explanation = "Intentionally blocked to preserve notifications, stability, and system reliability.",
                commandPreview = "Blocked by design",
                isSupported = false,
                isReadOnly = false,
                unsupportedReason = "Disallowed by safety policy"
            )
        )
    }
}
