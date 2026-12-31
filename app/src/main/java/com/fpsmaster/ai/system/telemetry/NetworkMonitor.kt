package com.fpsmaster.ai.system.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Build
import com.fpsmaster.ai.domain.model.NetworkMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs

/**
 * Genuine Android ConnectivityManager status and user-triggered TCP RTT ping probe.
 * Never fabricates ping or packet loss numbers.
 */
class NetworkMonitor(context: Context) {

    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun readCurrentNetwork(): NetworkMetrics {
        val network = cm.activeNetwork
        val caps = if (network != null) cm.getNetworkCapabilities(network) else null
        if (caps == null) {
            return NetworkMetrics(
                connected = false,
                transportLabel = "Offline",
                isValidated = false,
                downstreamKbps = null,
                upstreamKbps = null,
                wifiRssiDbm = null,
                wifiLinkSpeedMbps = null,
                stabilityLabel = "Offline"
            )
        }

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular / 5G"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }

        val wifiInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            caps.transportInfo as? WifiInfo
        } else null

        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return NetworkMetrics(
            connected = true,
            transportLabel = transport,
            isValidated = validated,
            downstreamKbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 },
            upstreamKbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 },
            wifiRssiDbm = wifiInfo?.rssi?.takeIf { it in -120..-1 },
            wifiLinkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
            stabilityLabel = if (validated) "Online · Tap Ping Test" else "No Internet"
        )
    }

    /**
     * Measures genuine TCP handshake RTT across [probes] attempts to [host]:[port] (default Cloudflare 1.1.1.1:443).
     * Never simulates latency.
     */
    suspend fun measureTcpLatency(
        host: String = "1.1.1.1",
        port: Int = 443,
        probes: Int = 5
    ): NetworkMetrics = withContext(Dispatchers.IO) {
        val base = readCurrentNetwork()
        if (!base.connected) return@withContext base

        val rtts = mutableListOf<Float>()
        var failures = 0

        repeat(probes.coerceIn(1, 8)) {
            val startNs = System.nanoTime()
            val ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 1800)
                }
            }.isSuccess
            if (ok) {
                rtts += (System.nanoTime() - startNs) / 1_000_000f
            } else {
                failures++
            }
        }

        if (rtts.isEmpty()) {
            return@withContext base.copy(
                pingTargetHost = "$host:$port",
                packetLossPct = 100f,
                stabilityLabel = "Unreachable (100% loss)"
            )
        }

        val avg = rtts.average().toFloat()
        val min = rtts.minOrNull() ?: avg
        val max = rtts.maxOrNull() ?: avg
        val jitter = if (rtts.size >= 2) {
            (1 until rtts.size).map { abs(rtts[it] - rtts[it - 1]) }.average().toFloat()
        } else 0f
        val lossPct = (failures * 100f) / probes.coerceIn(1, 8)
        val grade = when {
            lossPct >= 20f || avg >= 150f -> "Poor (Lag Risk)"
            avg >= 80f || jitter >= 25f -> "Fair"
            avg >= 40f -> "Good"
            else -> "Excellent"
        }

        base.copy(
            pingAvgMs = avg,
            pingMinMs = min,
            pingMaxMs = max,
            jitterMs = jitter,
            packetLossPct = lossPct,
            pingTargetHost = "$host:$port",
            stabilityLabel = grade
        )
    }
}
