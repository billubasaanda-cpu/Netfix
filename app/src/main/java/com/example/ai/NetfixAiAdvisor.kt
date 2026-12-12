package com.example.ai

import android.util.Log
import com.example.model.DetectedIssue
import com.example.model.NetworkScanSnapshot
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "NetfixAiAdvisor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Optional Gemini AI network diagnostic advisor powered by Firebase AI Logic.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) and real streaming output.
 */
class NetfixAiAdvisor {

    private val sharedSystemInstruction = content {
        text(
            "You are NETFIX AI, an honest, non-root Android gaming network engineer. " +
                "Analyze ONLY the real telemetry provided. Never invent metrics, never promise " +
                "artificial ping reduction, and respect Android security limits (no silent APN, " +
                "radio band, or VPN edits). Output a concise 3-part gaming brief in plain text " +
                "(max 120 words total): 1) Verdict for the active game, 2) Primary bottleneck " +
                "supported by the numbers, 3) Highest-impact safe action.",
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamDiagnosticBrief(
        snapshot: NetworkScanSnapshot,
        issues: List<DetectedIssue>,
        onStreamingText: (String) -> Unit,
    ): String {
        val prompt = buildTelemetryPrompt(snapshot, issues)
        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStreamingText(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    private fun buildTelemetryPrompt(
        snapshot: NetworkScanSnapshot,
        issues: List<DetectedIssue>,
    ): String {
        val issueSummary = if (issues.isEmpty()) {
            "None detected (connection looks healthy)."
        } else {
            issues.joinToString("\n") {
                "- [${it.severity.label}] ${it.title}: ${it.evidenceCause} (${it.repairCapability.badgeLabel})"
            }
        }
        val bestDns = snapshot.recommendedDns?.let {
            "${it.providerName} (${it.latencyMs}ms, Private DNS: ${it.privateDnsHostname})"
        } ?: "None faster than current"

        return """
            Active Game: ${snapshot.activeGame.displayName} (${snapshot.activeGame.regionLabel})
            Health Score: ${snapshot.healthScore}%
            Transport: ${snapshot.interfaceInfo.transportLabel} (Radio: ${snapshot.radioInfo.generationLabel}, VPN: ${snapshot.interfaceInfo.isVpnActive})
            Internet Validated: ${snapshot.isInternetValidated}, Captive Portal: ${snapshot.isCaptivePortal}
            Active Game Metrics: Ping=${snapshot.activeGameSummary.pingMs ?: "N/A"}ms, Jitter=${snapshot.activeGameSummary.jitterMs ?: "N/A"}ms, PacketLoss=${snapshot.activeGameSummary.packetLossPercent}%, Stability=${snapshot.activeGameSummary.stabilityScore}%
            Core Edge: Ping=${snapshot.coreLatencyStats.avgPingMs ?: "N/A"}ms, Jitter=${snapshot.coreLatencyStats.jitterMs ?: "N/A"}ms, Loss=${snapshot.coreLatencyStats.packetLossPercent}%, Timeouts=${snapshot.coreLatencyStats.timeoutsCount}
            DNS: System=${snapshot.systemDnsResolveMs ?: "Failed"}ms, Fastest Alternative=$bestDns
            Gateway RTT: ${snapshot.interfaceInfo.gatewayRttMs ?: "N/A"}ms, Routing: ${snapshot.routingInfo.summary}
            Competing Background Traffic: ${snapshot.backgroundTraffic.competingBackgroundKbps} KB/s
            Interruptions During Scan: ${snapshot.interruptionsDuringScan}
            Detected Issues:
            $issueSummary
        """.trimIndent()
    }
}
