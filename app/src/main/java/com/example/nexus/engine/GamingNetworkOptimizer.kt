package com.example.nexus.engine

import android.content.Context
import android.net.ConnectivityManager
import com.example.model.GameProfile
import com.example.network.NetworkMonitor
import com.example.network.NetworkScanner
import com.example.nexus.model.GamingNetworkMetrics
import com.example.nexus.model.GamingOptimizationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Dedicated Gaming Network Optimization & Diagnostics Engine.
 * Measures real ping stability, jitter, packet loss, connection drops, DNS response time,
 * and network route stability.
 *
 * Strictly enforces honest measurement: NEVER claims ping was reduced unless a genuine
 * before-vs-after improvement is mathematically measured.
 */
class GamingNetworkOptimizer(
    private val context: Context,
    private val networkScanner: NetworkScanner,
    private val networkMonitor: NetworkMonitor,
) {
    suspend fun measureGamingNetworkMetrics(): GamingNetworkMetrics = withContext(Dispatchers.IO) {
        networkMonitor.resetScanInterruptionCounter()
        val snap = networkScanner.runCompleteScan(
            activeGame = GameProfile.GENERAL,
            onProgress = {},
        )
        val latency = snap.coreLatencyStats
        val spread = if (latency.minPingMs != null && latency.maxPingMs != null) {
            (latency.maxPingMs - latency.minPingMs).coerceAtLeast(0)
        } else {
            null
        }
        val routeStable = !snap.routingInfo.hasDualStackMismatch &&
            !snap.routingInfo.upstreamRoutingElevated &&
            snap.interruptionsDuringScan == 0 &&
            latency.packetLossPercent < 4

        GamingNetworkMetrics(
            timestampMs = System.currentTimeMillis(),
            avgPingMs = latency.avgPingMs,
            minPingMs = latency.minPingMs,
            maxPingMs = latency.maxPingMs,
            pingSpreadMs = spread,
            jitterMs = latency.jitterMs,
            packetLossPercent = latency.packetLossPercent,
            connectionDrops = snap.interruptionsDuringScan,
            dnsResponseMs = snap.systemDnsResolveMs,
            routeStabilityLabel = snap.routingInfo.summary,
            routeStable = routeStable,
            transportLabel = snap.interfaceInfo.transportLabel,
            rawLatencyStats = latency,
        )
    }

    /**
     * Runs a genuine baseline measurement, performs non-destructive transport optimization
     * (evicts stale connection pools and rebinds active validated network socket),
     * then runs an identical post-optimization measurement to compute true measured delta.
     */
    suspend fun runOptimizeAndVerify(): GamingOptimizationResult = withContext(Dispatchers.IO) {
        val baseline = measureGamingNetworkMetrics()

        // Apply only genuinely supported local transport cleanup
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val rebound = try {
            val active = cm?.activeNetwork
            if (active != null) {
                cm.bindProcessToNetwork(null)
                cm.bindProcessToNetwork(active)
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
        networkScanner.resetHttpConnectionPools()
        delay(350L)

        val after = measureGamingNetworkMetrics()

        // If verification showed regression (higher loss or unreachable), revert binding
        if (after.avgPingMs == null || after.packetLossPercent > baseline.packetLossPercent + 10) {
            try {
                cm?.bindProcessToNetwork(null)
            } catch (_: Exception) {
            }
        }

        evaluateOptimizationDelta(
            baseline = baseline,
            after = after,
            actionTaken = "Evicted stale TCP/HTTP connection pools and rebound active network socket (rebind=$rebound).",
        )
    }

    companion object {
        /**
         * Pure mathematical comparison of Before vs After gaming network telemetry.
         * Never claims ping reduction unless an actual improvement (>= 3 ms ping drop,
         * >= 3 ms jitter drop, or lower packet loss) was measured.
         */
        fun evaluateOptimizationDelta(
            baseline: GamingNetworkMetrics,
            after: GamingNetworkMetrics,
            actionTaken: String,
        ): GamingOptimizationResult {
            val pingDelta = if (baseline.avgPingMs != null && after.avgPingMs != null) {
                after.avgPingMs - baseline.avgPingMs
            } else {
                null
            }
            val jitterDelta = if (baseline.jitterMs != null && after.jitterMs != null) {
                after.jitterMs - baseline.jitterMs
            } else {
                null
            }
            val lossDelta = after.packetLossPercent - baseline.packetLossPercent

            val pingImproved = pingDelta != null && pingDelta <= -3
            val jitterImproved = jitterDelta != null && jitterDelta <= -3
            val lossImproved = lossDelta < 0
            val noMajorRegression = (pingDelta == null || pingDelta <= 5) && lossDelta <= 0

            val measuredImprovement = (pingImproved || jitterImproved || lossImproved) && noMajorRegression

            val honestVerdict = when {
                after.avgPingMs == null ->
                    "Connection unreachable during verification. No improvement measured."
                measuredImprovement -> buildString {
                    append("Measured improvement: ")
                    val parts = mutableListOf<String>()
                    if (pingImproved) {
                        parts.add("Ping ${baseline.avgPingMs}ms → ${after.avgPingMs}ms (${pingDelta}ms)")
                    }
                    if (jitterImproved) {
                        parts.add("Jitter ${baseline.jitterMs}ms → ${after.jitterMs}ms (${jitterDelta}ms)")
                    }
                    if (lossImproved) {
                        parts.add("Packet loss ${baseline.packetLossPercent}% → ${after.packetLossPercent}%")
                    }
                    append(parts.joinToString(", "))
                    append(".")
                }
                else ->
                    "No ping reduction measured (Ping ${baseline.avgPingMs ?: "--"}ms → ${after.avgPingMs}ms, Jitter ${baseline.jitterMs ?: "--"}ms → ${after.jitterMs ?: "--"}ms, Loss ${baseline.packetLossPercent}% → ${after.packetLossPercent}%). Remaining latency is governed by your cellular/Wi-Fi radio or ISP route."
            }

            return GamingOptimizationResult(
                baseline = baseline,
                after = after,
                actionTaken = actionTaken,
                pingDeltaMs = pingDelta,
                jitterDeltaMs = jitterDelta,
                lossDeltaPercent = lossDelta,
                measuredImprovement = measuredImprovement,
                honestVerdict = honestVerdict,
            )
        }
    }
}
