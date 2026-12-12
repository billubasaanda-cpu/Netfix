package com.example.network

import com.example.model.DetectedIssue
import com.example.model.IssueSeverity
import com.example.model.NetworkScanSnapshot
import com.example.model.RepairActionType
import com.example.model.RepairCapability

/**
 * Deterministic, evidence-backed issue detection engine.
 * Every issue reported strictly cites measured telemetry from NetworkScanSnapshot—no guessing or fake problems.
 */
object IssueAnalyzer {

    fun analyze(snapshot: NetworkScanSnapshot): List<DetectedIssue> {
        val issues = mutableListOf<DetectedIssue>()
        val game = snapshot.activeGame

        // 1. Offline / No Internet Capability
        if (!snapshot.hasInternetCapability) {
            issues.add(
                DetectedIssue(
                    id = "no_internet_transport",
                    title = "No Active Internet Connection",
                    severity = IssueSeverity.CRITICAL,
                    evidenceCause = "ConnectivityManager reports no active network transport with INTERNET capability.",
                    gamingImpact = "${game.displayName} cannot connect to login, matchmaking, or live game servers.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.RECHECK_REBIND_NETWORK,
                    androidRestrictionNote = "Android prohibits apps from silently toggling Wi-Fi or mobile data radios. Netfix AI will re-request an active network and open Android's Internet Panel if radios are off.",
                    technicalMetric = "Transport: Offline",
                ),
            )
            return issues
        }

        // 2. Captive Portal Detected
        if (snapshot.isCaptivePortal) {
            issues.add(
                DetectedIssue(
                    id = "captive_portal",
                    title = "Wi-Fi Sign-In (Captive Portal) Blocking Traffic",
                    severity = IssueSeverity.CRITICAL,
                    evidenceCause = "Connectivity probe returned HTTP ${snapshot.httpProbeStatusCode ?: "redirect"} instead of HTTP 204, indicating a Wi-Fi login portal.",
                    gamingImpact = "All ${game.displayName} server traffic and game authentication packets are intercepted until portal sign-in completes.",
                    repairCapability = RepairCapability.MANUAL_REQUIRED,
                    actionType = RepairActionType.CAPTIVE_PORTAL_GUIDANCE,
                    androidRestrictionNote = "Captive portal authentication requires user interaction in Android's network sign-in sheet or browser.",
                    technicalMetric = "HTTP ${snapshot.httpProbeStatusCode ?: "Portal"}",
                ),
            )
        }

        // 3. Connected Transport Without Validated Internet
        if (!snapshot.isInternetValidated && !snapshot.isCaptivePortal) {
            issues.add(
                DetectedIssue(
                    id = "unvalidated_internet",
                    title = "Connected Network Has No Validated Internet",
                    severity = IssueSeverity.CRITICAL,
                    evidenceCause = "Active transport (${snapshot.interfaceInfo.transportLabel}) failed Android NET_CAPABILITY_VALIDATED and HTTP 204 verification.",
                    gamingImpact = "Matches will time out immediately and ${game.displayName} lobby authentication will fail.",
                    repairCapability = RepairCapability.AUTO_FIXABLE,
                    actionType = RepairActionType.RECHECK_REBIND_NETWORK,
                    androidRestrictionNote = "Netfix AI can clear stale process network bindings and request a validated transport automatically; if the router/ISP link is down, a guided Internet Panel reset will be offered.",
                    technicalMetric = "HTTP 204: Failed",
                ),
            )
        }

        // 4. DNS Resolution Failure
        if (!snapshot.systemDnsResolvedOk) {
            val bestDns = snapshot.recommendedDns
            issues.add(
                DetectedIssue(
                    id = "dns_resolution_failed",
                    title = "DNS Resolution Failure",
                    severity = IssueSeverity.CRITICAL,
                    evidenceCause = "System DNS (${snapshot.interfaceInfo.activeDnsServers.firstOrNull() ?: "default"}) failed to resolve ${game.dnsTestHost}.",
                    gamingImpact = "${game.displayName} cannot translate game server hostnames into IP addresses, causing login and matchmaking errors.",
                    repairCapability = RepairCapability.AUTO_FIXABLE,
                    actionType = RepairActionType.FLUSH_APP_DNS_CACHE,
                    androidRestrictionNote = "Netfix AI can flush app-level DNS bindings and rebind to the active network. Changing system-wide Private DNS requires user confirmation in Android Settings.",
                    recommendedDnsHost = bestDns?.privateDnsHostname,
                    recommendedDnsLabel = bestDns?.let { "${it.providerName} (${it.latencyMs}ms)" },
                    technicalMetric = "DNS: Failed",
                ),
            )
        }

        // 5. Severe Packet Loss or Connection Timeouts
        val worstLoss = maxOf(
            snapshot.coreLatencyStats.packetLossPercent,
            snapshot.activeGameSummary.packetLossPercent,
        )
        val totalTimeouts = snapshot.coreLatencyStats.timeoutsCount
        if (worstLoss >= 10 || totalTimeouts >= 2) {
            issues.add(
                DetectedIssue(
                    id = "packet_loss_timeouts",
                    title = if (worstLoss >= 25) "Severe Packet Loss & Timeouts" else "Packet Loss Detected",
                    severity = if (worstLoss >= 20) IssueSeverity.CRITICAL else IssueSeverity.HIGH,
                    evidenceCause = "Measured ${worstLoss}% probe failure rate (${totalTimeouts}/${snapshot.coreLatencyStats.probesSent} timeouts on core edge; ${snapshot.activeGameSummary.packetLossPercent}% on ${game.displayName} edge).",
                    gamingImpact = "Causes rubber-banding, unregistered shots, teleporting players, and sudden disconnects in ${game.displayName}.",
                    repairCapability = RepairCapability.AUTO_FIXABLE,
                    actionType = RepairActionType.RESET_APP_CONNECTIONS,
                    androidRestrictionNote = "Netfix AI resets stale sockets/connection pools and rebinds active transport automatically. Physical signal loss may also need a guided radio refresh via Android's Internet Panel.",
                    technicalMetric = "Loss: ${worstLoss}% | Timeouts: $totalTimeouts",
                ),
            )
        }

        // 6. Active Game Server Unreachable
        if (snapshot.isInternetValidated && !snapshot.activeGameSummary.reachable) {
            issues.add(
                DetectedIssue(
                    id = "game_server_unreachable",
                    title = "${game.displayName} Service Endpoint Unreachable",
                    severity = IssueSeverity.HIGH,
                    evidenceCause = "General internet is online, but TCP/TLS probes to ${game.primaryHost}:${game.primaryPort} failed all attempts.",
                    gamingImpact = "You may be unable to sign into ${game.displayName} or join regional lobbies despite other apps working.",
                    repairCapability = RepairCapability.AUTO_FIXABLE,
                    actionType = RepairActionType.RESET_APP_CONNECTIONS,
                    androidRestrictionNote = "Netfix AI will flush DNS/socket bindings and re-probe. ISP or game-server maintenance outages cannot be overridden by any client app.",
                    technicalMetric = "${game.shortName}: Unreachable",
                ),
            )
        }

        // 7. Network Interruptions During Scan
        if (snapshot.interruptionsDuringScan > 0) {
            issues.add(
                DetectedIssue(
                    id = "network_interruptions",
                    title = "Active Network Interruptions Detected",
                    severity = IssueSeverity.HIGH,
                    evidenceCause = "ConnectivityManager observed ${snapshot.interruptionsDuringScan} network drop/reconnection event(s) during the diagnostic window.",
                    gamingImpact = "Even brief 1-second transport drops kick you out of ${game.displayName} matches and trigger reconnect loops.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.GUIDED_CONNECTIVITY_RESET,
                    androidRestrictionNote = "Netfix AI rebinds to the most stable validated network and guides a clean radio/Wi-Fi reset through Android's Internet Panel if drops persist.",
                    technicalMetric = "Drops: ${snapshot.interruptionsDuringScan}",
                ),
            )
        }

        // 8. Unstable 5G / Cellular Handoff
        if (snapshot.radioInfo.isUnstable5gSuspected) {
            issues.add(
                DetectedIssue(
                    id = "unstable_5g_handoff",
                    title = if (snapshot.radioInfo.is5gConnection) "Unstable 5G Connection" else "Unstable Mobile Data Signal",
                    severity = IssueSeverity.HIGH,
                    evidenceCause = snapshot.radioInfo.unstable5gEvidence
                        ?: "High latency swings and jitter measured on ${snapshot.radioInfo.generationLabel}.",
                    gamingImpact = "5G NSA/4G tower handoffs introduce sudden 100ms+ ping spikes during gunfights in ${game.displayName}.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.GUIDED_5G_TO_4G_SWITCH,
                    androidRestrictionNote = "Android prevents apps from silently changing 5G/4G radio mode. On devices like Redmi Note 11T 5G (MIUI/crDroid), Netfix AI opens Mobile Network Settings with your confirmation so you can test locking 4G/LTE for steadier ping.",
                    technicalMetric = snapshot.radioInfo.generationLabel,
                ),
            )
        }

        // 9. High Jitter
        val measuredJitter = maxOf(
            snapshot.coreLatencyStats.jitterMs ?: 0,
            snapshot.activeGameSummary.jitterMs ?: 0,
        )
        if (measuredJitter > game.warnJitterMs && snapshot.isInternetValidated) {
            issues.add(
                DetectedIssue(
                    id = "high_jitter",
                    title = "High Network Jitter (${measuredJitter}ms)",
                    severity = if (measuredJitter >= 35) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                    evidenceCause = "Inter-packet latency varied by ${measuredJitter}ms across consecutive probes (threshold for ${game.displayName}: ${game.warnJitterMs}ms).",
                    gamingImpact = "Inconsistent packet arrival timing causes choppy movement, delayed hit registration, and unstable aim feel in ${game.displayName}.",
                    repairCapability = RepairCapability.AUTO_FIXABLE,
                    actionType = RepairActionType.RESET_APP_CONNECTIONS,
                    androidRestrictionNote = "Netfix AI refreshes socket sessions and checks competing background traffic; router congestion or weak RF signal requires moving closer or pausing downloads.",
                    technicalMetric = "Jitter: ${measuredJitter}ms",
                ),
            )
        }

        // 10. High Ping / Latency for Active Game
        val gamePing = snapshot.activeGameSummary.pingMs ?: snapshot.coreLatencyStats.avgPingMs
        if (gamePing != null && gamePing > game.warnPingMs) {
            issues.add(
                DetectedIssue(
                    id = "high_game_ping",
                    title = "Elevated ${game.displayName} Latency (${gamePing}ms)",
                    severity = if (gamePing >= 160) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                    evidenceCause = "Average TCP handshake RTT measured ${gamePing}ms to ${game.regionLabel} (optimal target: ≤${game.goodPingMs}ms).",
                    gamingImpact = "Noticeable input-to-server delay and peeker's disadvantage during fast engagements in ${game.displayName}.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.ROUTING_OR_VPN_GUIDANCE,
                    androidRestrictionNote = "No app can artificially compress physical distance or ISP fiber latency. Netfix AI verifies DNS, clears stale bindings, and flags VPN or local gateway bottlenecks if present.",
                    technicalMetric = "Ping: ${gamePing}ms",
                ),
            )
        }

        // 11. Slow DNS Response Time (with faster benchmarked alternative)
        val sysDnsMs = snapshot.systemDnsResolveMs
        val bestAlt = snapshot.recommendedDns
        val hasMuchFasterAlt = bestAlt?.latencyMs != null && sysDnsMs != null &&
            (sysDnsMs - bestAlt.latencyMs) >= 25 && sysDnsMs >= 55
        if (snapshot.systemDnsResolvedOk && (sysDnsMs != null && sysDnsMs >= 95 || hasMuchFasterAlt)) {
            val altText = bestAlt?.let {
                " Live benchmark found ${it.providerName} (${it.resolverIp}) faster at ${it.latencyMs}ms."
            }.orEmpty()
            issues.add(
                DetectedIssue(
                    id = "slow_dns_response",
                    title = "Slow DNS Response Time (${sysDnsMs}ms)",
                    severity = if (sysDnsMs >= 180) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                    evidenceCause = "System DNS lookup took ${sysDnsMs}ms for ${game.dnsTestHost}.$altText",
                    gamingImpact = "Delays game login, lobby server handoffs, voice chat reconnects, and initial match loading.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.RECOMMEND_PRIVATE_DNS,
                    androidRestrictionNote = "Netfix AI flushes app-level DNS cache automatically, copies the fastest benchmarked Private DNS hostname for you, and opens Android Network Settings with your confirmation.",
                    recommendedDnsHost = bestAlt?.privateDnsHostname ?: "1dot1dot1dot1.cloudflare-dns.com",
                    recommendedDnsLabel = bestAlt?.let { "${it.providerName} • ${it.latencyMs}ms" } ?: "Cloudflare Private DNS",
                    technicalMetric = "DNS: ${sysDnsMs}ms",
                ),
            )
        }

        // 12. High Background Network Activity
        if (snapshot.backgroundTraffic.isHighBackgroundLoad) {
            val topApp = snapshot.backgroundTraffic.topApps.firstOrNull()
            val appDetail = if (topApp != null) {
                " Highest recent background consumer: ${topApp.appLabel} (${topApp.recentMegabytes} MB in last 20m)."
            } else {
                ""
            }
            issues.add(
                DetectedIssue(
                    id = "background_bandwidth_load",
                    title = "Competing Background Network Traffic",
                    severity = IssueSeverity.MEDIUM,
                    evidenceCause = "TrafficStats measured ${snapshot.backgroundTraffic.competingBackgroundKbps} KB/s of active traffic from other apps/services during the scan.$appDetail",
                    gamingImpact = "Background cloud backups, app updates, or video preloads saturate upload buffers and cause bufferbloat lag spikes.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.BACKGROUND_DATA_GUIDANCE,
                    androidRestrictionNote = "Android prevents third-party apps from force-killing other apps' background data. Netfix AI opens Data Usage / App Info settings with your confirmation so you can restrict heavy background apps safely.",
                    topConsumerPackage = topApp?.packageName,
                    technicalMetric = "BG Load: ${snapshot.backgroundTraffic.competingBackgroundKbps} KB/s",
                ),
            )
        }

        // 13. Local Wi-Fi Gateway Latency or Unreachable Gateway
        val gwMs = snapshot.interfaceInfo.gatewayRttMs
        if (snapshot.interfaceInfo.isWifi && (snapshot.interfaceInfo.gatewayReachable == false || (gwMs != null && gwMs >= 30))) {
            issues.add(
                DetectedIssue(
                    id = "local_gateway_issue",
                    title = if (snapshot.interfaceInfo.gatewayReachable == false) "Local Wi-Fi Gateway Probe Failed" else "High Local Wi-Fi Gateway Latency (${gwMs}ms)",
                    severity = if (gwMs != null && gwMs >= 60) IssueSeverity.HIGH else IssueSeverity.MEDIUM,
                    evidenceCause = if (gwMs != null) {
                        "Local router gateway (${snapshot.interfaceInfo.gatewayIp}) responded in ${gwMs}ms (healthy Wi-Fi LAN should be <10ms)."
                    } else {
                        "Local router gateway (${snapshot.interfaceInfo.gatewayIp ?: "unknown"}) did not answer local TCP/reachability probes."
                    },
                    gamingImpact = "Wi-Fi interference or weak router signal adds base lag and jitter before packets even reach your ISP.",
                    repairCapability = RepairCapability.PARTIAL_GUIDED,
                    actionType = RepairActionType.GUIDED_CONNECTIVITY_RESET,
                    androidRestrictionNote = "Netfix AI can re-verify Wi-Fi binding and open Android Wi-Fi Settings with your approval to switch to a 5GHz band or reconnect cleanly.",
                    technicalMetric = "Gateway: ${gwMs?.let { "${it}ms" } ?: "No Reply"}",
                ),
            )
        }

        // 14. Active VPN Tunnel Adding Gaming Overhead
        if (snapshot.interfaceInfo.isVpnActive && (gamePing == null || gamePing > game.goodPingMs || measuredJitter > 10)) {
            issues.add(
                DetectedIssue(
                    id = "vpn_gaming_overhead",
                    title = "Active VPN Transport Detected",
                    severity = IssueSeverity.LOW,
                    evidenceCause = "ConnectivityManager detected TRANSPORT_VPN active while ${game.displayName} latency measured ${gamePing ?: "--"}ms.",
                    gamingImpact = "VPN encryption and extra tunnel hops often increase ping, reduce MTU headroom, and trigger game anti-cheat region mismatches.",
                    repairCapability = RepairCapability.MANUAL_REQUIRED,
                    actionType = RepairActionType.ROUTING_OR_VPN_GUIDANCE,
                    androidRestrictionNote = "Netfix AI never silently modifies or disconnects your VPN. Pause your VPN manually if you are not using it for gaming.",
                    technicalMetric = "VPN: Active",
                ),
            )
        }

        // 15. Dual-Stack IPv6 / Upstream Routing Anomaly
        if (snapshot.routingInfo.hasDualStackMismatch || snapshot.routingInfo.upstreamRoutingElevated) {
            issues.add(
                DetectedIssue(
                    id = "routing_anomaly",
                    title = if (snapshot.routingInfo.hasDualStackMismatch) "IPv4 / IPv6 Routing Mismatch" else "Elevated Upstream Routing Latency",
                    severity = IssueSeverity.LOW,
                    evidenceCause = snapshot.routingInfo.summary,
                    gamingImpact = "Suboptimal ISP peering or broken IPv6 fallback causes extra connection setup delay when joining ${game.displayName} servers.",
                    repairCapability = RepairCapability.MANUAL_REQUIRED,
                    actionType = RepairActionType.ROUTING_OR_VPN_GUIDANCE,
                    androidRestrictionNote = "Upstream ISP routing and APN IPv4/IPv6 protocols cannot be safely modified silently without root. Netfix AI verifies path health and avoids risky APN edits.",
                    technicalMetric = "IPv4: ${snapshot.routingInfo.ipv4AvgMs ?: "--"}ms | IPv6: ${snapshot.routingInfo.ipv6AvgMs ?: "--"}ms",
                ),
            )
        }

        return issues.sortedBy { it.severity.sortOrder }
    }
}
