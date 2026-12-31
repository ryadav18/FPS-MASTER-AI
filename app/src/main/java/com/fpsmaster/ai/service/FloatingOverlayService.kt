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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
 * Collapsible edge-mounted glassmorphic floating gaming control panel.
 * Supports left/right edge docking, dragging to reposition, spring expand/collapse animation,
 * live real telemetry, profile selector, DND toggle, screenshot & recorder shortcuts.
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

        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - 200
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
                var statusToast by remember { mutableStateOf<String?>(null) }

                FloatingPanelContent(
                    expanded = expanded,
                    overlayAlpha = settings.overlayAlpha,
                    overlayEdge = settings.overlayEdge,
                    telemetry = telemetry,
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
                            .coerceIn(80, screenHeight - 220)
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
                    onToggleAutoMode = {
                        scope.launch(Dispatchers.IO) {
                            val next = !settings.autoGamingModeEnabled
                            container.preferences.setAutoGamingMode(next)
                            if (next) GameMonitorService.start(this@FloatingOverlayService)
                            else GameMonitorService.stop(this@FloatingOverlayService)
                            launch(Dispatchers.Main) {
                                statusToast = if (next) "Auto Mode ON" else "Auto Mode OFF"
                            }
                        }
                    },
                    onSelectProfile = { profile ->
                        scope.launch(Dispatchers.IO) {
                            val outcomes = container.sessionManager.applyManualProfile(
                                profile = profile,
                                targetPackage = session.packageName
                            )
                            val okCount = outcomes.count { it.success }
                            launch(Dispatchers.Main) {
                                statusToast = "${profile.shortName}: $okCount/${outcomes.size} applied"
                            }
                        }
                    },
                    onScreenshot = {
                        scope.launch {
                            val (ok, msg) = container.mediaActions.takeScreenshotViaShizuku()
                            statusToast = if (ok) "Screenshot saved!" else msg.take(65)
                            Toast.makeText(this@FloatingOverlayService, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onScreenRecord = {
                        val (ok, msg) = container.mediaActions.launchScreenRecorderShortcut()
                        statusToast = if (ok) "Recorder opened" else "Use Quick Settings recorder"
                        if (!ok) Toast.makeText(this@FloatingOverlayService, msg, Toast.LENGTH_LONG).show()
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
                    onOpenApp = {
                        val open = Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(open)
                        expanded = false
                    },
                    onClose = {
                        scope.launch(Dispatchers.IO) {
                            container.preferences.setOverlayEnabled(false)
                        }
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
            .setContentText("Tap handle on screen edge to expand gaming controls")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .build()
    }

    override fun onDestroy() {
        telemetryJob?.cancel()
        composeView?.let {
            runCatching { windowManager.removeView(it) }
        }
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
private fun FloatingPanelContent(
    expanded: Boolean,
    overlayAlpha: Float,
    overlayEdge: OverlayEdge,
    telemetry: com.fpsmaster.ai.domain.model.TelemetrySnapshot,
    activeProfile: PerformanceProfileType,
    autoModeOn: Boolean,
    dndEnabled: Boolean,
    statusNote: String?,
    onToggleExpand: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onToggleAutoMode: () -> Unit,
    onSelectProfile: (PerformanceProfileType) -> Unit,
    onScreenshot: () -> Unit,
    onScreenRecord: () -> Unit,
    onToggleDnd: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit
) {
    val cyan = Color(0xFF00E5FF)
    val red = Color(0xFFFF2E54)
    val surface = Color(0xFF0A0F1A).copy(alpha = overlayAlpha)
    val borderBrush = Brush.linearGradient(
        listOf(cyan.copy(alpha = 0.7f), red.copy(alpha = 0.45f))
    )

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.85f)) togetherWith
                (fadeOut() + scaleOut(targetScale = 0.85f))
        },
        label = "overlayExpand"
    ) { isExpanded ->
        if (!isExpanded) {
            val pillShape = if (overlayEdge == OverlayEdge.RIGHT) {
                RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
            } else {
                RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
            }
            Column(
                modifier = Modifier
                    .clip(pillShape)
                    .background(surface)
                    .border(1.2.dp, borderBrush, pillShape)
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
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Open gaming panel",
                    tint = cyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = telemetry.fps.formatOrNA { "%.0f".format(it) }.let {
                        if (it == "Not Available") "HUD" else it
                    },
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = telemetry.batteryTempC.formatOrNA { "%.0f°".format(it) }.replace("Not Available", "--"),
                    color = Color(0xFFFFB300),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            val cardShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .width(262.dp)
                    .clip(cardShape)
                    .background(surface)
                    .border(1.2.dp, borderBrush, cardShape)
                    .padding(12.dp)
            ) {
                // Header with drag handle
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (autoModeOn) Color(0xFF00E676) else cyan)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "FPS MASTER AI",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Open App",
                            tint = Color.LightGray,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onOpenApp() }
                                .padding(2.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Collapse",
                            tint = red,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { onToggleExpand() }
                                .padding(2.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Real telemetry row (never fake values)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniMetric(
                        label = "FPS",
                        value = telemetry.fps.formatOrNA { "%.0f".format(it) }.replace("Not Available", "N/A"),
                        accent = cyan,
                        modifier = Modifier.weight(1f)
                    )
                    MiniMetric(
                        label = "CPU",
                        value = telemetry.cpuUsagePercent.formatOrNA { "%.0f%%".format(it) }.replace("Not Available", "N/A"),
                        accent = Color(0xFF7C4DFF),
                        modifier = Modifier.weight(1f)
                    )
                    MiniMetric(
                        label = "RAM",
                        value = telemetry.ramUsedPercent.formatOrNA { "%.0f%%".format(it) }.replace("Not Available", "N/A"),
                        accent = Color(0xFF00E676),
                        modifier = Modifier.weight(1f)
                    )
                    MiniMetric(
                        label = "TEMP",
                        value = (telemetry.deviceTempC.valueOrNull() ?: telemetry.batteryTempC.valueOrNull())
                            ?.let { "%.1f°".format(it) } ?: "N/A",
                        accent = Color(0xFFFFB300),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Profile selector row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        PerformanceProfileType.PERFORMANCE,
                        PerformanceProfileType.BALANCED,
                        PerformanceProfileType.BATTERY_SAVER
                    ).forEach { profile ->
                        val selected = profile == activeProfile
                        val accent = Color(profile.accentHex)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                                .border(
                                    1.dp,
                                    if (selected) accent else Color.White.copy(alpha = 0.14f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectProfile(profile) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = profile.shortName,
                                color = if (selected) Color.White else Color.LightGray,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Action shortcuts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OverlayActionBtn(
                        icon = Icons.Rounded.Bolt,
                        label = if (autoModeOn) "Auto ON" else "Auto",
                        tint = if (autoModeOn) Color(0xFF00E676) else Color.LightGray,
                        onClick = onToggleAutoMode
                    )
                    OverlayActionBtn(
                        icon = Icons.Rounded.Screenshot,
                        label = "Shot",
                        tint = cyan,
                        onClick = onScreenshot
                    )
                    OverlayActionBtn(
                        icon = Icons.Rounded.Videocam,
                        label = "Record",
                        tint = red,
                        onClick = onScreenRecord
                    )
                    OverlayActionBtn(
                        icon = Icons.Rounded.DoNotDisturbOn,
                        label = if (dndEnabled) "DND ON" else "DND",
                        tint = if (dndEnabled) Color(0xFFFFB300) else Color.LightGray,
                        onClick = onToggleDnd
                    )
                }

                if (!statusNote.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = statusNote,
                        color = cyan.copy(alpha = 0.9f),
                        fontSize = 9.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Close Overlay",
                        color = Color(0xFFFF8A80),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable { onClose() }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                    )
                    Text(
                        text = "Hide",
                        color = Color.LightGray,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clickable { onToggleExpand() }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = Color(0xFF9FB0C8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(text = value, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun OverlayActionBtn(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }
}
