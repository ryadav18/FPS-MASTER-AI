package com.fpsmaster.ai.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.fpsmaster.ai.FpsMasterApp
import com.fpsmaster.ai.MainActivity
import com.fpsmaster.ai.R
import com.fpsmaster.ai.domain.model.OverlayEdge
import com.fpsmaster.ai.domain.model.PerformanceProfileType
import com.fpsmaster.ai.domain.model.TelemetrySnapshot
import com.fpsmaster.ai.ui.components.CircularSpeedometerGauge
import com.fpsmaster.ai.ui.components.GaugeColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Upgraded v2.0.0 Edge-Mounted Glassmorphic Floating Gaming Overlay:
 * - Vertical compact edge pill (draggable, snaps left/right, minimal obstruction).
 * - Expanded panel with FPS MASTER AI header, current game name, Gaming Mode status,
 *   THREE live animated circular speedometers (CPU / GPU / FPS),
 *   Temp / RAM / Refresh Rate / Session Duration strip,
 *   and 8 fully functional quick action icons.
 */
class FloatingOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var telemetryJob: Job? = null

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null
    private lateinit var overlayParams: WindowManager.LayoutParams

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildOverlayNotification()
        val fgOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }.isSuccess
        if (!fgOk) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (composeView == null) {
            attachOverlay()
        }
        startTelemetryTicker()
        return START_STICKY
    }

    private fun attachOverlay() {
        val container = (application as FpsMasterApp).container
        val dm = resources.displayMetrics
        val screenWidth = dm.widthPixels
        val screenHeight = dm.heightPixels
        val supportedRates = container.telemetryCollector.readDeviceInfo().supportedRefreshRatesHz.ifEmpty { listOf(60f) }

        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 0
            y = (screenHeight * 0.28f).roundToInt()
        }

        scope.launch {
            val settings = container.preferences.settingsFlow.first()
            overlayParams.gravity = Gravity.TOP or
                if (settings.overlayEdge == OverlayEdge.LEFT) Gravity.START else Gravity.END
            overlayParams.x = 0
            overlayParams.y = (screenHeight * settings.overlayYFraction).roundToInt()
            composeView?.let { runCatching { windowManager.updateViewLayout(it, overlayParams) } }
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingOverlayService)
            setViewTreeViewModelStoreOwner(this@FloatingOverlayService)
            setViewTreeSavedStateRegistryOwner(this@FloatingOverlayService)
            setContent {
                val settings by container.preferences.settingsFlow.collectAsState(
                    initial = com.fpsmaster.ai.data.prefs.AppSettings()
                )
                val telemetry by container.sessionManager.latestTelemetry.collectAsState()
                val session by container.sessionManager.activeSession.collectAsState()
                var expanded by remember { mutableStateOf(false) }
                var dndOn by remember { mutableStateOf(container.settingsController.isDndEnabled()) }
                var brightnessStep by remember { mutableIntStateOf(75) }
                var hzIdx by remember { mutableIntStateOf(supportedRates.lastIndex.coerceAtLeast(0)) }
                var statusToast by remember { mutableStateOf<String?>(null) }

                FloatingPanelV2(
                    expanded = expanded,
                    overlayAlpha = settings.overlayAlpha,
                    overlayEdge = settings.overlayEdge,
                    telemetry = telemetry,
                    gameName = session.gameName ?: "Ready · No Active Game",
                    activeProfile = session.profileType,
                    autoModeOn = settings.autoGamingModeEnabled,
                    dndEnabled = dndOn,
                    statusNote = statusToast,
                    onToggleExpand = { expanded = !expanded },
                    onDrag = { dx, dy ->
                        val isEnd = (overlayParams.gravity and Gravity.END) == Gravity.END
                        overlayParams.x = if (isEnd) {
                            (overlayParams.x - dx.roundToInt()).coerceIn(0, screenWidth / 2)
                        } else {
                            (overlayParams.x + dx.roundToInt()).coerceIn(0, screenWidth / 2)
                        }
                        overlayParams.y = (overlayParams.y + dy.roundToInt())
                            .coerceIn(72, screenHeight - 240)
                        composeView?.let { runCatching { windowManager.updateViewLayout(it, overlayParams) } }
                    },
                    onDragEnd = {
                        val snapToRight = settings.overlayEdge == OverlayEdge.RIGHT
                        overlayParams.x = 0
                        overlayParams.gravity = Gravity.TOP or if (snapToRight) Gravity.END else Gravity.START
                        composeView?.let { runCatching { windowManager.updateViewLayout(it, overlayParams) } }
                        scope.launch(Dispatchers.IO) {
                            container.preferences.setOverlayYFraction(
                                (overlayParams.y.toFloat() / screenHeight.toFloat()).coerceIn(0.08f, 0.85f)
                            )
                        }
                    },
                    onToggleGamingMode = {
                        scope.launch(Dispatchers.IO) {
                            val next = !settings.autoGamingModeEnabled
                            container.preferences.setAutoGamingMode(next)
                            if (next) GameMonitorService.start(this@FloatingOverlayService)
                            else GameMonitorService.stop(this@FloatingOverlayService)
                            launch(Dispatchers.Main) {
                                statusToast = if (next) "Gaming Mode Monitor ON" else "Gaming Mode Monitor OFF"
                            }
                        }
                    },
                    onCycleProfile = {
                        val entries = listOf(
                            PerformanceProfileType.BALANCED,
                            PerformanceProfileType.PERFORMANCE,
                            PerformanceProfileType.HIGH_PERFORMANCE,
                            PerformanceProfileType.BATTERY_SAVER
                        )
                        val nextIdx = (entries.indexOf(session.profileType) + 1) % entries.size
                        val nextProfile = entries[nextIdx]
                        scope.launch(Dispatchers.IO) {
                            val outcomes = container.sessionManager.applyManualProfile(
                                profile = nextProfile,
                                targetPackage = session.packageName
                            )
                            val okCount = outcomes.count { it.success }
                            launch(Dispatchers.Main) {
                                statusToast = "${nextProfile.displayName}: $okCount/${outcomes.size} applied"
                            }
                        }
                    },
                    onCycleBrightness = {
                        brightnessStep = when {
                            brightnessStep < 45 -> 60
                            brightnessStep < 75 -> 85
                            brightnessStep < 95 -> 100
                            else -> 35
                        }
                        scope.launch(Dispatchers.IO) {
                            val res = container.settingsController.applyQuickBrightnessPercent(brightnessStep, session.sessionId)
                            launch(Dispatchers.Main) {
                                statusToast = if (res.success) "Brightness → $brightnessStep%" else res.message.take(64)
                            }
                        }
                    },
                    onCycleRefreshRate = {
                        hzIdx = (hzIdx + 1) % supportedRates.size
                        val targetHz = supportedRates[hzIdx]
                        scope.launch(Dispatchers.IO) {
                            val res = container.settingsController.applyQuickRefreshRate(targetHz, session.sessionId)
                            launch(Dispatchers.Main) {
                                statusToast = if (res.success) "Refresh → ${targetHz.toInt()}Hz (req)" else res.message.take(64)
                            }
                        }
                    },
                    onToggleDnd = {
                        val (ok, msg) = container.settingsController.toggleDnd(!dndOn)
                        if (ok) {
                            dndOn = !dndOn
                            statusToast = msg
                        } else {
                            statusToast = "Grant DND Access first"
                            Toast.makeText(this@FloatingOverlayService, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onPingTest = {
                        statusToast = "Measuring TCP RTT…"
                        scope.launch {
                            val net = container.networkMonitor.measureTcpLatency(probes = 3)
                            statusToast = if (net.pingAvgMs != null) {
                                "${net.transportLabel}: %.0f ms (jitter %.0f ms, loss %.0f%%)".format(
                                    net.pingAvgMs, net.jitterMs ?: 0f, net.packetLossPct ?: 0f
                                )
                            } else {
                                "${net.transportLabel}: ${net.stabilityLabel}"
                            }
                        }
                    },
                    onScreenshot = {
                        scope.launch {
                            val (ok, msg) = container.mediaActions.takeScreenshotViaShizuku()
                            statusToast = if (ok) "Screenshot saved!" else msg.take(64)
                            Toast.makeText(this@FloatingOverlayService, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onExpandDashboard = {
                        val open = Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(open)
                        expanded = false
                    },
                    onClose = {
                        scope.launch(Dispatchers.IO) { container.preferences.setOverlayEnabled(false) }
                        stopSelf()
                    }
                )
            }
        }

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        runCatching {
            windowManager.addView(view, overlayParams)
            composeView = view
        }.onFailure {
            stopSelf()
        }
    }

    private fun startTelemetryTicker() {
        if (telemetryJob?.isActive == true) return
        val container = (application as FpsMasterApp).container
        telemetryJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                container.sessionManager.sampleTelemetryNow(persistIfActive = false)
                delay(1800L)
            }
        }
    }

    private fun buildOverlayNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, FpsMasterApp.CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat_fps)
            .setContentTitle("FPS MASTER AI Overlay Active")
            .setContentText("Tap vertical edge pill to open live gaming speedometers & controls")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .build()
    }

    override fun onDestroy() {
        telemetryJob?.cancel()
        composeView?.let { runCatching { windowManager.removeView(it) } }
        composeView = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF_ID = 2002
    }
}

@Composable
private fun FloatingPanelV2(
    expanded: Boolean,
    overlayAlpha: Float,
    overlayEdge: OverlayEdge,
    telemetry: TelemetrySnapshot,
    gameName: String,
    activeProfile: PerformanceProfileType,
    autoModeOn: Boolean,
    dndEnabled: Boolean,
    statusNote: String?,
    onToggleExpand: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onToggleGamingMode: () -> Unit,
    onCycleProfile: () -> Unit,
    onCycleBrightness: () -> Unit,
    onCycleRefreshRate: () -> Unit,
    onToggleDnd: () -> Unit,
    onPingTest: () -> Unit,
    onScreenshot: () -> Unit,
    onExpandDashboard: () -> Unit,
    onClose: () -> Unit
) {
    val cyan = Color(0xFF00E5FF)
    val red = Color(0xFFFF2E54)
    val surface = Color(0xFF080C16).copy(alpha = overlayAlpha)
    val borderBrush = Brush.linearGradient(
        listOf(cyan.copy(alpha = 0.72f), red.copy(alpha = 0.48f))
    )

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.86f)) togetherWith
                (fadeOut() + scaleOut(targetScale = 0.86f))
        },
        label = "overlayExpandV2"
    ) { isExpanded ->
        if (!isExpanded) {
            // Compact vertical edge pill
            val pillShape = if (overlayEdge == OverlayEdge.RIGHT) {
                RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
            } else {
                RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
            }
            Column(
                modifier = Modifier
                    .clip(pillShape)
                    .background(surface)
                    .border(1.3.dp, borderBrush, pillShape)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { onDragEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.x, dragAmount.y)
                            }
                        )
                    }
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 8.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (autoModeOn) Color(0xFF00E676) else cyan)
                )
                Spacer(Modifier.height(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Expand gaming panel",
                    tint = cyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = telemetry.fps.valueOrNull()?.let { "%.0f".format(it) } ?: "FPS",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = telemetry.batteryTempC.valueOrNull()?.let { "%.0f°".format(it) } ?: "--",
                    color = Color(0xFFFFB300),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            val cardShape = RoundedCornerShape(20.dp)
            val cpuVal = telemetry.cpuUsagePercent.valueOrNull()
            val gpuVal = telemetry.gpuUsagePercent.valueOrNull()
            val fpsVal = telemetry.fps.valueOrNull()
            val maxHz = telemetry.supportedRefreshRatesHz.maxOrNull() ?: 60f
            val secs = telemetry.sessionDurationMs / 1000L
            val durText = if (secs > 0) "%02d:%02d".format(secs / 60, secs % 60) else "--:--"

            Column(
                modifier = Modifier
                    .width(292.dp)
                    .clip(cardShape)
                    .background(surface)
                    .border(1.3.dp, borderBrush, cardShape)
                    .padding(12.dp)
            ) {
                // Top section: logo, current game, mode status, drag handle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { onDragEnd() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    onDrag(dragAmount.x, dragAmount.y)
                                }
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(cyan.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = cyan, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(7.dp))
                        Column {
                            Text(
                                text = "FPS MASTER AI",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.7.sp
                            )
                            Text(
                                text = "$gameName · ${if (autoModeOn) "AUTO ON" else "MANUAL"}",
                                color = if (autoModeOn) Color(0xFF00E676) else cyan.copy(alpha = 0.85f),
                                fontSize = 8.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Expand Dashboard",
                            tint = Color.LightGray,
                            modifier = Modifier.size(20.dp).clickable { onExpandDashboard() }.padding(2.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Collapse",
                            tint = red,
                            modifier = Modifier.size(20.dp).clickable { onToggleExpand() }.padding(2.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // THREE circular speedometer gauges: CPU, GPU, FPS
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CircularSpeedometerGauge(
                        label = "CPU",
                        value = cpuVal,
                        maxValue = 100f,
                        unit = "%",
                        sourceNote = if (cpuVal != null) telemetry.cpuFrequencyMhz.valueOrNull()?.let { "${it}MHz" } ?: "proc" else "Restricted",
                        accentColor = GaugeColors.forLoadPercent(cpuVal),
                        size = 82.dp,
                        strokeWidth = 6.dp,
                        valueFontSize = 15.sp,
                        compact = true
                    )
                    CircularSpeedometerGauge(
                        label = "GPU",
                        value = gpuVal,
                        maxValue = 100f,
                        unit = "%",
                        sourceNote = if (gpuVal != null) telemetry.gpuFrequencyMhz.valueOrNull()?.let { "${it}MHz" } ?: "sysfs" else "N/A",
                        accentColor = GaugeColors.forLoadPercent(gpuVal),
                        size = 82.dp,
                        strokeWidth = 6.dp,
                        valueFontSize = 15.sp,
                        compact = true
                    )
                    CircularSpeedometerGauge(
                        label = "FPS",
                        value = fpsVal,
                        maxValue = maxHz.coerceAtLeast(60f),
                        unit = "fps",
                        sourceNote = if (fpsVal != null) telemetry.fps.sourceOrReason() else "Shizuku",
                        accentColor = GaugeColors.forFps(fpsVal, maxHz),
                        size = 82.dp,
                        strokeWidth = 6.dp,
                        valueFontSize = 15.sp,
                        compact = true
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Strip below gauges: Temp, RAM, Refresh Rate, Session Duration
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    StripCell("TEMP", (telemetry.deviceTempC.valueOrNull() ?: telemetry.batteryTempC.valueOrNull())?.let { "%.1f°C".format(it) } ?: "N/A", Color(0xFFFFB300), Modifier.weight(1f))
                    StripCell("RAM", telemetry.ramUsedPercent.valueOrNull()?.let { "%.0f%%".format(it) } ?: "N/A", Color(0xFF00E676), Modifier.weight(1f))
                    StripCell("RATE", telemetry.refreshRateHz.valueOrNull()?.let { "${it.toInt()}Hz" } ?: "N/A", cyan, Modifier.weight(1f))
                    StripCell("TIME", durText, Color(0xFF8B5CF6), Modifier.weight(1f))
                }

                Spacer(Modifier.height(10.dp))

                // 8 functional Quick Action Icons (2 rows x 4)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    QuickIconBtn(Icons.Rounded.Bolt, if (autoModeOn) "Mode ON" else "Mode", if (autoModeOn) Color(0xFF00E676) else Color.LightGray, Modifier.weight(1f), onToggleGamingMode)
                    QuickIconBtn(Icons.Rounded.Tune, activeProfile.shortName, Color(activeProfile.accentHex), Modifier.weight(1f), onCycleProfile)
                    QuickIconBtn(Icons.Rounded.Brightness6, "Bright", Color(0xFFFFD600), Modifier.weight(1f), onCycleBrightness)
                    QuickIconBtn(Icons.Rounded.Speed, "Hz", cyan, Modifier.weight(1f), onCycleRefreshRate)
                }
                Spacer(Modifier.height(5.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    QuickIconBtn(Icons.Rounded.DoNotDisturbOn, if (dndEnabled) "DND ON" else "DND", if (dndEnabled) Color(0xFFFFB300) else Color.LightGray, Modifier.weight(1f), onToggleDnd)
                    QuickIconBtn(Icons.Rounded.NetworkCheck, "Ping", Color(0xFF3B82F6), Modifier.weight(1f), onPingTest)
                    QuickIconBtn(Icons.Rounded.Screenshot, "Shot", cyan, Modifier.weight(1f), onScreenshot)
                    QuickIconBtn(Icons.AutoMirrored.Rounded.OpenInNew, "Dash", Color(0xFF8B5CF6), Modifier.weight(1f), onExpandDashboard)
                }

                if (!statusNote.isNullOrBlank()) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = statusNote,
                        color = cyan.copy(alpha = 0.92f),
                        fontSize = 9.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Close Overlay",
                        color = Color(0xFFFF8A80),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onClose() }.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "Collapse",
                        color = Color.LightGray,
                        fontSize = 9.5.sp,
                        modifier = Modifier.clickable { onToggleExpand() }.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StripCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(vertical = 5.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun QuickIconBtn(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = Color.White, fontSize = 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
