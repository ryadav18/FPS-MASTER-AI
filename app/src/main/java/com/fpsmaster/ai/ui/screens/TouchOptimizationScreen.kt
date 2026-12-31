package com.fpsmaster.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GlassCard
import com.fpsmaster.ai.ui.components.HonestNoticeBanner
import com.fpsmaster.ai.ui.components.TopHudHeader
import com.fpsmaster.ai.ui.theme.FpsColors

@Composable
fun TouchOptimizationScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val touchSpecs by vm.touchSpecs.collectAsState()
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapIntervalMs by remember { mutableLongStateOf(0L) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf("Tap pad below to test") }

    Column(modifier = Modifier.fillMaxSize()) {
        TopHudHeader(
            title = "Touch & Input",
            subtitle = "Legitimate responsiveness specs & guidance",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HonestNoticeBanner(
                text = "Fair-Play Policy: FPS MASTER AI provides NO auto-aim, recoil control, bullet redirection, macros, or automated touch injection.",
                accent = FpsColors.Emerald
            )

            GlassCard(accent = FpsColors.Cyan) {
                Text("Device Touch & Timing Specifications", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                touchSpecs?.let { s ->
                    TouchRow("Display Active / Max Hz", "${s.displayActiveRefreshHz.toInt()}Hz / ${s.displayMaxRefreshHz.toInt()}Hz")
                    TouchRow("Touch Slop Threshold", "${s.touchSlopPx} px")
                    TouchRow("Long-Press Timeout", "${s.longPressTimeoutMs} ms")
                    TouchRow("Double-Tap Window", "${s.doubleTapTimeoutMs} ms")
                    TouchRow("Distinct Multi-Touch", if (s.multiTouchDistinct) "Supported (Yes)" else "No")
                    TouchRow("5+ Finger Gaming Touch", if (s.multiTouchJazzhand) "Supported (Yes)" else "Standard")
                    Spacer(Modifier.height(6.dp))
                    Text("Digitizer Sampling Rate: ${s.touchSamplingRateInfo}", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(s.compatibilityNote, style = MaterialTheme.typography.bodySmall, color = FpsColors.Cyan)
                }
            }

            // Interactive local UI Tap Responsiveness Pad
            GlassCard(accent = FpsColors.Violet) {
                Text("Interactive Tap Response Pad", style = MaterialTheme.typography.titleSmall)
                Text("Local UI event test — measures time between consecutive taps inside this box.", style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .border(1.2.dp, FpsColors.Violet.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val now = System.currentTimeMillis()
                                if (lastTapTimeMs > 0L) {
                                    lastTapIntervalMs = now - lastTapTimeMs
                                }
                                lastTapTimeMs = now
                                tapCount++
                                lastTapPos = "x=${offset.x.toInt()}px, y=${offset.y.toInt()}px"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TAP HERE ($tapCount)", color = FpsColors.Cyan, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (lastTapIntervalMs > 0) "Interval: $lastTapIntervalMs ms · $lastTapPos" else lastTapPos,
                            color = FpsColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            GlassCard(accent = FpsColors.Amber) {
                Text("Legitimate Input-Latency Tips", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text("• Keep screen refresh at the highest supported Hz during ranked play.", style = MaterialTheme.typography.bodySmall)
                Text("• Disable 3-finger screenshot swipe inside ColorOS Settings while playing claw (4-finger/5-finger) to avoid accidental input pauses.", style = MaterialTheme.typography.bodySmall)
                Text("• Keep screen dry and remove thick matte/air-gap tempered glass if micro-swipes feel sluggish.", style = MaterialTheme.typography.bodySmall)
                Text("• Enable ColorOS Touch Optimization directly inside Realme Games Assistant if desired.", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TouchRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = FpsColors.TextMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = FpsColors.TextPrimary)
    }
}
