package com.example.nexus.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import com.example.model.GameProfile
import com.example.model.NetworkScanSnapshot
import com.example.model.SystemSettingsTarget
import com.example.network.NetworkMonitor
import com.example.network.NetworkScanner
import com.example.nexus.model.AdvancedNetworkScanReport
import com.example.nexus.model.ApnDiagnosticsDetail
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.JioNetworkDiagnosticsDetail
import com.example.nexus.model.MobileSignalDiagnosticsDetail
import com.example.nexus.model.NetworkRepairCandidate
import com.example.nexus.model.NetworkRepairType
import com.example.nexus.model.WifiDiagnosticsDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Advanced Android Network Diagnostics Engine inspecting:
 * 1. IPv4 & IPv6 connectivity + dual-stack compatibility
 * 2. DNS resolution & Private DNS configuration
 * 3. APN configuration (read-only where permitted; transparent Android boundary when sandboxed)
 * 4. Gateway & routing path stability
 * 5. TCP/IP handshake connectivity
 * 6. Latency, jitter & packet loss
 * 7. Mobile network signal strength & 4G/5G stability
 * 8. Wi-Fi band, link speed & RSSI
 * 9. Jio 4G/5G connectivity & IPv6/464XLAT behavior where Jio SIM is active
 */
class AdvancedNetworkDiagnosticsEngine(
    private val context: Context,
    private val networkScanner: NetworkScanner,
    private val networkMonitor: NetworkMonitor,
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    suspend fun runAdvancedNetworkScan(): AdvancedNetworkScanReport = withContext(Dispatchers.IO) {
        val baseSnapshot = networkScanner.runCompleteScan(
            activeGame = GameProfile.GENERAL,
            onProgress = {},
        )

        val wifiDetail = inspectWifiDetail(baseSnapshot)
        val mobileDetail = inspectMobileSignalDetail(baseSnapshot)
        val apnDetail = inspectApnConfiguration(baseSnapshot, mobileDetail)
        val jioDetail = analyzeJioConnectivity(baseSnapshot, mobileDetail, apnDetail)

        val routing = baseSnapshot.routingInfo
        val iface = baseSnapshot.interfaceInfo

        val (ipv4Ipv6Status, ipv4Ipv6Evidence) = evaluateDualStack(
            hasIpv4Addr = iface.ipv4Addresses.isNotEmpty(),
            hasIpv6Addr = iface.ipv6Addresses.isNotEmpty(),
            ipv4Reachable = routing.ipv4Reachable,
            ipv6Reachable = routing.ipv6Reachable,
            ipv4Ms = routing.ipv4AvgMs,
            ipv6Ms = routing.ipv6AvgMs,
            hasMismatch = routing.hasDualStackMismatch,
        )

        val tcpOk = baseSnapshot.coreLatencyStats.probesSucceeded > 0 && baseSnapshot.isInternetValidated
        val tcpEvidence = buildString {
            append("TCP 443 probes: ${baseSnapshot.coreLatencyStats.probesSucceeded}/${baseSnapshot.coreLatencyStats.probesSent}")
            append(" · HTTP 204: ${baseSnapshot.httpProbeStatusCode ?: "No response"}")
            if (baseSnapshot.isCaptivePortal) append(" · Captive Portal Detected")
        }

        val (gatewayStatus, gatewayEvidence) = evaluateGateway(baseSnapshot)
        val (dnsStatus, dnsEvidence) = evaluateDns(baseSnapshot)

        val candidates = buildRepairCandidates(
            base = baseSnapshot,
            wifi = wifiDetail,
            mobile = mobileDetail,
            apn = apnDetail,
            jio = jioDetail,
            ipv4Ipv6Status = ipv4Ipv6Status,
            ipv4Ipv6Evidence = ipv4Ipv6Evidence,
            gatewayStatus = gatewayStatus,
            gatewayEvidence = gatewayEvidence,
            dnsStatus = dnsStatus,
            dnsEvidence = dnsEvidence,
        )

        AdvancedNetworkScanReport(
            timestampMs = System.currentTimeMillis(),
            baseSnapshot = baseSnapshot,
            wifiDetail = wifiDetail,
            mobileDetail = mobileDetail,
            apnDetail = apnDetail,
            jioDetail = jioDetail,
            tcpConnectivityOk = tcpOk,
            tcpEvidence = tcpEvidence,
            ipv4Ipv6Status = ipv4Ipv6Status,
            ipv4Ipv6Evidence = ipv4Ipv6Evidence,
            gatewayStatus = gatewayStatus,
            gatewayEvidence = gatewayEvidence,
            dnsStatus = dnsStatus,
            dnsEvidence = dnsEvidence,
            recommendedDns = baseSnapshot.recommendedDns,
            repairCandidates = candidates,
        )
    }

    private fun inspectWifiDetail(base: NetworkScanSnapshot): WifiDiagnosticsDetail {
        if (!base.interfaceInfo.isWifi) {
            return WifiDiagnosticsDetail(
                isConnected = false,
                frequencyMhz = null,
                bandLabel = "Not active",
                linkSpeedMbps = null,
                rssiDbm = null,
                signalLevelOutOf4 = null,
                status = DiagnosticStatus.HEALTHY,
                note = "Wi-Fi is not the active transport.",
            )
        }

        val wifiInfo: WifiInfo? = try {
            val activeNet = connectivityManager.activeNetwork
            val caps = activeNet?.let { connectivityManager.getNetworkCapabilities(it) }
            val fromCaps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps?.transportInfo as? WifiInfo
            } else {
                null
            }
            fromCaps ?: run {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                wm?.connectionInfo
            }
        } catch (_: Exception) {
            null
        }

        val freq = wifiInfo?.frequency?.takeIf { it > 0 }
        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
        val rssi = wifiInfo?.rssi?.takeIf { it in -120..-10 }
        val band = when {
            freq == null -> "Unknown band"
            freq >= 5925 -> "6 GHz (Wi-Fi 6E)"
            freq >= 4900 -> "5 GHz"
            freq in 2400..2500 -> "2.4 GHz"
            else -> "${freq} MHz"
        }
        val level = rssi?.let {
            when {
                it >= -55 -> 4
                it >= -65 -> 3
                it >= -75 -> 2
                it >= -85 -> 1
                else -> 0
            }
        }

        val status = when {
            rssi != null && rssi < -80 -> DiagnosticStatus.CRITICAL
            (rssi != null && rssi < -72) || (freq != null && freq < 2500 && (base.coreLatencyStats.jitterMs ?: 0) > 20) ->
                DiagnosticStatus.WARNING
            rssi == null && linkSpeed == null -> DiagnosticStatus.UNABLE_TO_INSPECT
            else -> DiagnosticStatus.HEALTHY
        }

        val note = when {
            rssi != null && rssi < -80 -> "Very weak Wi-Fi signal ($rssi dBm on $band) causing packet retries and latency spikes."
            rssi != null && rssi < -72 -> "Moderate-weak Wi-Fi signal ($rssi dBm on $band); move closer to router or prefer 5 GHz."
            freq != null && freq < 2500 -> "Connected on 2.4 GHz ($freq MHz); 5 GHz typically provides lower gaming jitter."
            rssi != null -> "Strong $band Wi-Fi link ($rssi dBm, ${linkSpeed ?: "--"} Mbps)."
            else -> "Wi-Fi active; radio signal metrics restricted by OS."
        }

        return WifiDiagnosticsDetail(
            isConnected = true,
            frequencyMhz = freq,
            bandLabel = band,
            linkSpeedMbps = linkSpeed,
            rssiDbm = rssi,
            signalLevelOutOf4 = level,
            status = status,
            note = note,
        )
    }

    private fun inspectMobileSignalDetail(base: NetworkScanSnapshot): MobileSignalDiagnosticsDetail {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val carrierName = try {
            tm?.networkOperatorName?.takeIf { it.isNotBlank() }
                ?: tm?.simOperatorName?.takeIf { it.isNotBlank() }
                ?: "Unknown Carrier"
        } catch (_: Exception) {
            "Unknown Carrier"
        }
        val mccMnc = try {
            tm?.networkOperator?.takeIf { it.isNotBlank() }
                ?: tm?.simOperator?.takeIf { it.isNotBlank() }
                ?: ""
        } catch (_: Exception) {
            ""
        }

        val signalStrength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                tm?.signalStrength
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val signalLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            signalStrength?.level?.takeIf { it in 0..4 }
        } else {
            null
        }
        val signalDbm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                signalStrength?.cellSignalStrengths?.firstOrNull()?.dbm?.takeIf { it in -145..-40 }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val isCellular = base.interfaceInfo.isCellular
        val radioGen = if (isCellular) base.radioInfo.generationLabel else "Standby (Wi-Fi active)"
        val is5g = base.radioInfo.is5gConnection
        val isUnstable = base.radioInfo.isUnstable5gSuspected ||
            (isCellular && (signalLevel != null && signalLevel <= 1)) ||
            (isCellular && base.interruptionsDuringScan > 0)

        val status = when {
            !isCellular -> DiagnosticStatus.HEALTHY
            (signalLevel != null && signalLevel <= 1) || base.coreLatencyStats.packetLossPercent >= 15 ->
                DiagnosticStatus.CRITICAL
            isUnstable -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }

        val note = when {
            !isCellular -> "SIM detected: $carrierName${if (mccMnc.isNotBlank()) " ($mccMnc)" else ""}. Mobile data currently inactive."
            base.radioInfo.unstable5gEvidence != null -> base.radioInfo.unstable5gEvidence
            signalLevel != null && signalLevel <= 1 -> "Weak cellular signal ($signalLevel/4 bars${signalDbm?.let { ", $it dBm" } ?: ""}) causing high ping & drops."
            else -> "$carrierName · $radioGen${signalLevel?.let { " · $it/4 bars" } ?: ""}${signalDbm?.let { " ($it dBm)" } ?: ""}"
        }

        return MobileSignalDiagnosticsDetail(
            isCellularActive = isCellular,
            carrierName = carrierName,
            operatorMccMnc = mccMnc,
            radioGeneration = radioGen,
            signalLevelOutOf4 = signalLevel,
            signalDbm = signalDbm,
            is5gActive = is5g,
            isUnstable = isUnstable,
            status = status,
            note = note,
        )
    }

    private fun inspectApnConfiguration(
        base: NetworkScanSnapshot,
        mobile: MobileSignalDiagnosticsDetail,
    ): ApnDiagnosticsDetail {
        val iface = base.interfaceInfo
        val ifaceName = iface.interfaceName
        val hasClat = ifaceName?.contains("v4-", ignoreCase = true) == true ||
            (iface.isCellular && iface.ipv6Addresses.isNotEmpty() && iface.ipv4Addresses.isNotEmpty())

        // Attempt read-only query of preferred APN (Android 10+ restricts this for standard apps)
        var queriedApn: String? = null
        var queriedProtocol: String? = null
        var readable = false
        try {
            val cursor = context.contentResolver.query(
                Uri.parse("content://telephony/carriers/preferapn"),
                arrayOf("apn", "protocol", "roaming_protocol"),
                null,
                null,
                null,
            )
            cursor?.use {
                if (it.moveToFirst()) {
                    readable = true
                    queriedApn = it.getString(0)
                    queriedProtocol = it.getString(1)
                }
            }
        } catch (_: SecurityException) {
            readable = false
        } catch (_: Exception) {
            readable = false
        }

        val inferredProtocol = queriedProtocol ?: when {
            iface.ipv4Addresses.isNotEmpty() && iface.ipv6Addresses.isNotEmpty() -> "IPv4/IPv6 Dual-Stack"
            iface.ipv6Addresses.isNotEmpty() -> "IPv6-Only (Check 464XLAT/IPv4)"
            iface.ipv4Addresses.isNotEmpty() -> "IPv4-Only"
            else -> "No IP assigned"
        }

        val mtu = iface.mtu
        val mtuAbnormal = mtu > 0 && (mtu < 1280 || mtu > 1500)
        val apnProblem = iface.isCellular && (
            mtuAbnormal ||
                (!base.routingInfo.ipv4Reachable && base.routingInfo.ipv6Reachable) ||
                (!base.isInternetValidated && base.hasInternetCapability)
            )

        val status = when {
            !iface.isCellular -> DiagnosticStatus.HEALTHY
            apnProblem -> DiagnosticStatus.WARNING
            !readable -> DiagnosticStatus.UNABLE_TO_INSPECT
            else -> DiagnosticStatus.HEALTHY
        }

        val evidence = buildString {
            if (readable && !queriedApn.isNullOrBlank()) {
                append("Preferred APN: $queriedApn ($inferredProtocol)")
            } else {
                append("Direct APN DB read restricted by Android (API ${Build.VERSION.SDK_INT}). Inferred stack: $inferredProtocol")
            }
            if (!ifaceName.isNullOrBlank()) append(" · Interface: $ifaceName")
            if (mtu > 0) append(" · MTU: $mtu")
        }

        val recommendation = when {
            !iface.isCellular -> "APN applies when mobile data is active."
            mtuAbnormal -> "Abnormal cellular MTU ($mtu). Reset APN to default in Android APN Settings."
            !base.routingInfo.ipv4Reachable && base.routingInfo.ipv6Reachable ->
                "IPv4 gaming routes unreachable on cellular APN. Verify APN protocol is set to IPv4/IPv6."
            !readable -> "Open Android APN Settings to verify APN protocol is IPv4/IPv6 (or use authorized ADB bridge)."
            else -> "Active APN '$queriedApn' appears properly configured."
        }

        return ApnDiagnosticsDetail(
            readableByApp = readable,
            activeApnName = queriedApn,
            apnProtocolHint = inferredProtocol,
            interfaceName = ifaceName,
            mtu = mtu,
            hasClatIpv4Translation = hasClat,
            status = status,
            evidence = evidence,
            recommendation = recommendation,
        )
    }

    private fun evaluateGateway(base: NetworkScanSnapshot): Pair<DiagnosticStatus, String> {
        val iface = base.interfaceInfo
        val routing = base.routingInfo
        return when {
            !base.hasInternetCapability ->
                DiagnosticStatus.CRITICAL to "No active network route or default gateway."
            iface.isWifi && iface.gatewayReachable == false ->
                DiagnosticStatus.CRITICAL to "Wi-Fi gateway (${iface.gatewayIp ?: "unknown"}) is unreachable."
            iface.gatewayRttMs != null && iface.gatewayRttMs > 30 ->
                DiagnosticStatus.WARNING to "High local gateway RTT (${iface.gatewayRttMs} ms to ${iface.gatewayIp ?: "router"})."
            routing.upstreamRoutingElevated ->
                DiagnosticStatus.WARNING to routing.summary
            else ->
                DiagnosticStatus.HEALTHY to "Gateway ${iface.gatewayIp ?: "carrier-managed"} · ${routing.summary}"
        }
    }

    private fun evaluateDns(base: NetworkScanSnapshot): Pair<DiagnosticStatus, String> {
        val sysMs = base.systemDnsResolveMs
        val best = base.recommendedDns
        val status = when {
            !base.systemDnsResolvedOk || sysMs == null -> DiagnosticStatus.CRITICAL
            sysMs > 120 || (best?.latencyMs != null && sysMs - best.latencyMs >= 30) -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        val evidence = buildString {
            append("Current DNS: ${sysMs?.let { "$it ms" } ?: "FAILED"}")
            append(" · Private DNS: ${base.interfaceInfo.privateDnsServerName ?: if (base.interfaceInfo.isPrivateDnsActive) "Auto" else "Off"}")
            if (best?.latencyMs != null) {
                append(" · Fastest verified: ${best.providerName} (${best.latencyMs} ms)")
            }
        }
        return status to evidence
    }

    private fun buildRepairCandidates(
        base: NetworkScanSnapshot,
        wifi: WifiDiagnosticsDetail,
        mobile: MobileSignalDiagnosticsDetail,
        apn: ApnDiagnosticsDetail,
        jio: JioNetworkDiagnosticsDetail,
        ipv4Ipv6Status: DiagnosticStatus,
        ipv4Ipv6Evidence: String,
        gatewayStatus: DiagnosticStatus,
        gatewayEvidence: String,
        dnsStatus: DiagnosticStatus,
        dnsEvidence: String,
    ): List<NetworkRepairCandidate> {
        val list = mutableListOf<NetworkRepairCandidate>()

        // 1. DNS Repair (only when genuinely failing or measurably slower than verified DNS)
        if (dnsStatus == DiagnosticStatus.CRITICAL || dnsStatus == DiagnosticStatus.WARNING) {
            val best = base.recommendedDns
            val targetHost = best?.privateDnsHostname ?: "1dot1dot1dot1.cloudflare-dns.com"
            val label = best?.providerName ?: "Cloudflare DNS"
            list.add(
                NetworkRepairCandidate(
                    id = "net_repair_dns",
                    type = NetworkRepairType.PRIVATE_DNS_CONFIG,
                    title = "Switch to Faster Verified DNS ($label)",
                    severity = dnsStatus,
                    evidence = dnsEvidence,
                    explanation = "Current DNS resolution is slow or failing, causing matchmaking delays and connection timeouts.",
                    recommendedAction = "Apply Private DNS ($targetHost) via authorized ADB bridge with automatic rollback, or copy and configure in Android Private DNS Settings.",
                    requiresPrivilegedBridge = true,
                    adbCommandPreview = "settings put global private_dns_mode hostname && settings put global private_dns_specifier $targetHost",
                    settingsTarget = SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK,
                    clipboardLabel = "Private DNS Hostname",
                    clipboardValue = targetHost,
                    targetDnsHostname = targetHost,
                ),
            )
        }

        // 2. IPv4/IPv6 Dual-Stack or Socket Reset
        if (ipv4Ipv6Status == DiagnosticStatus.CRITICAL ||
            ipv4Ipv6Status == DiagnosticStatus.WARNING ||
            base.coreLatencyStats.packetLossPercent >= 4
        ) {
            list.add(
                NetworkRepairCandidate(
                    id = "net_repair_dualstack_sockets",
                    type = NetworkRepairType.DUAL_STACK_SOCKET_RESET,
                    title = "Reset TCP/Socket Stack & Verify IPv4/IPv6",
                    severity = if (ipv4Ipv6Status == DiagnosticStatus.CRITICAL) DiagnosticStatus.CRITICAL else DiagnosticStatus.WARNING,
                    evidence = "$ipv4Ipv6Evidence · Loss: ${base.coreLatencyStats.packetLossPercent}%",
                    explanation = "Stale socket pools or IPv4/IPv6 route divergence can stall game connections and inflate ping spikes.",
                    recommendedAction = "Flush app HTTP/TCP pools, rebind to Android's active validated network, and re-verify IPv4/IPv6 connectivity.",
                    requiresPrivilegedBridge = false,
                    settingsTarget = SystemSettingsTarget.APN_SETTINGS,
                ),
            )
        }

        // 3. Jio 4G/5G & APN Configuration Repair
        if (jio.isJioDetected && (jio.status == DiagnosticStatus.WARNING || jio.status == DiagnosticStatus.CRITICAL)) {
            list.add(
                NetworkRepairCandidate(
                    id = "net_repair_jio_apn",
                    type = NetworkRepairType.JIO_4G_5G_STABILITY,
                    title = "Repair Jio 4G/5G & APN Configuration",
                    severity = jio.status,
                    evidence = jio.evidence,
                    explanation = "Jio uses IPv6-native routing with 464XLAT for IPv4 game servers, and weak 5G SA/NSA cells frequently cause severe ping jitter.",
                    recommendedAction = jio.recommendation,
                    requiresPrivilegedBridge = false,
                    settingsTarget = SystemSettingsTarget.APN_SETTINGS,
                    clipboardLabel = "Jio APN Name",
                    clipboardValue = "jionet",
                ),
            )
        } else if (apn.status == DiagnosticStatus.WARNING) {
            list.add(
                NetworkRepairCandidate(
                    id = "net_repair_apn",
                    type = NetworkRepairType.APN_CONFIG_REPAIR,
                    title = "Inspect & Reset Mobile APN Settings",
                    severity = DiagnosticStatus.WARNING,
                    evidence = apn.evidence,
                    explanation = "Detected IPv4/IPv6 or MTU anomaly on the active cellular APN.",
                    recommendedAction = apn.recommendation,
                    requiresPrivilegedBridge = false,
                    settingsTarget = SystemSettingsTarget.APN_SETTINGS,
                ),
            )
        }

        // 4. Mobile 4G/5G Radio Instability
        if (mobile.isCellularActive && (mobile.status == DiagnosticStatus.WARNING || mobile.status == DiagnosticStatus.CRITICAL)) {
            list.add(
                NetworkRepairCandidate(
                    id = "net_repair_mobile_radio",
                    type = NetworkRepairType.MOBILE_RADIO_STABILITY,
                    title = "Stabilize 4G/5G Mobile Connection",
                    severity = mobile.status,
                    evidence = mobile.note,
                    explanation = "Measured cellular instability (weak signal, high jitter, or 5G handoff swings) directly causes random game disconnects.",
                    recommendedAction = "Open Mobile Network Settings to lock Preferred Network Type to 4G LTE while gaming if 5G cell signal is weak.",
                    requiresPrivilegedBridge = false,
                    settingsTarget = SystemSettingsTarget.MOBILE_NETWORK_5G,
                ),
            )
        }

        // 5. Gateway / Wi-Fi Recovery
        if (gatewayStatus == DiagnosticStatus.CRITICAL ||
            gatewayStatus == DiagnosticStatus.WARNING ||
            (wifi.isConnected && (wifi.status == DiagnosticStatus.WARNING || wifi.status == DiagnosticStatus.CRITICAL))
        ) {
            list.add(
                NetworkRepairCandidate(
                    id = "net_repair_gateway_wifi",
                    type = NetworkRepairType.GATEWAY_WIFI_RECOVERY,
                    title = "Recover Wi-Fi / Local Gateway Route",
                    severity = if (gatewayStatus == DiagnosticStatus.CRITICAL || wifi.status == DiagnosticStatus.CRITICAL) {
                        DiagnosticStatus.CRITICAL
                    } else {
                        DiagnosticStatus.WARNING
                    },
                    evidence = if (wifi.isConnected) "${wifi.note} · $gatewayEvidence" else gatewayEvidence,
                    explanation = "Elevated local router latency, weak Wi-Fi RSSI, or unreachable gateway adds delay before packets even reach your ISP.",
                    recommendedAction = "Rebind network sockets and open Android Wi-Fi / Internet Panel to switch to 5 GHz Wi-Fi or reconnect router.",
                    requiresPrivilegedBridge = false,
                    settingsTarget = if (wifi.isConnected) SystemSettingsTarget.WIFI_SETTINGS else SystemSettingsTarget.INTERNET_PANEL,
                ),
            )
        }

        return list.sortedBy { it.severity.sortOrder }
    }

    companion object {
        // Known Reliance Jio India MCC+MNC codes (405-840, 405-854..874)
        private val JIO_MCC_MNC_PREFIXES = setOf(
            "405840", "405854", "405855", "405856", "405857", "405858", "405859",
            "405860", "405861", "405862", "405863", "405864", "405865", "405866",
            "405867", "405868", "405869", "405870", "405871", "405872", "405873", "405874",
        )

        fun isJioCarrier(carrierName: String, mccMnc: String): Boolean {
            if (mccMnc in JIO_MCC_MNC_PREFIXES) return true
            val lower = carrierName.lowercase()
            return lower.contains("jio") || lower.contains("rjil")
        }

        fun evaluateDualStack(
            hasIpv4Addr: Boolean,
            hasIpv6Addr: Boolean,
            ipv4Reachable: Boolean,
            ipv6Reachable: Boolean,
            ipv4Ms: Int?,
            ipv6Ms: Int?,
            hasMismatch: Boolean,
        ): Pair<DiagnosticStatus, String> {
            return when {
                !ipv4Reachable && !ipv6Reachable ->
                    DiagnosticStatus.CRITICAL to "Both IPv4 and IPv6 internet routes failed."
                hasIpv6Addr && !ipv6Reachable && ipv4Reachable ->
                    DiagnosticStatus.WARNING to "IPv6 assigned on interface, but IPv6 route failed (IPv4 ok in ${ipv4Ms ?: "--"} ms). Can cause 2–5s connection stalls."
                !ipv4Reachable && ipv6Reachable ->
                    DiagnosticStatus.WARNING to "IPv6 works (${ipv6Ms ?: "--"} ms), but IPv4 route unreachable. Many IPv4-only game servers require 464XLAT/IPv4 APN."
                hasMismatch ->
                    DiagnosticStatus.WARNING to "IPv4 (${ipv4Ms ?: "--"} ms) vs IPv6 (${ipv6Ms ?: "--"} ms) routing divergence detected."
                else ->
                    DiagnosticStatus.HEALTHY to buildString {
                        append("IPv4: ${if (ipv4Reachable) "${ipv4Ms ?: "--"} ms" else "Off"}")
                        append(" · IPv6: ${if (ipv6Reachable) "${ipv6Ms ?: "--"} ms" else if (hasIpv6Addr) "Failed" else "Not assigned"}")
                    }
            }
        }

        fun analyzeJioConnectivity(
            base: NetworkScanSnapshot,
            mobile: MobileSignalDiagnosticsDetail,
            apn: ApnDiagnosticsDetail,
        ): JioNetworkDiagnosticsDetail {
            val isJio = isJioCarrier(mobile.carrierName, mobile.operatorMccMnc)
            if (!isJio) {
                return JioNetworkDiagnosticsDetail(
                    isJioDetected = false,
                    carrierLabel = mobile.carrierName,
                    mccMnc = mobile.operatorMccMnc,
                    is5gTrue5gSuspected = false,
                    ipv6Operational = base.routingInfo.ipv6Reachable,
                    clatIpv4Operational = base.routingInfo.ipv4Reachable,
                    status = DiagnosticStatus.HEALTHY,
                    evidence = "Active SIM/Carrier: ${mobile.carrierName}${if (mobile.operatorMccMnc.isNotBlank()) " (${mobile.operatorMccMnc})" else ""}. Jio diagnostics activate automatically when a Jio SIM is detected.",
                    recommendation = "No Jio-specific action required.",
                )
            }

            val ipv6Ok = base.routingInfo.ipv6Reachable
            val ipv4Ok = base.routingInfo.ipv4Reachable
            val jitter = base.coreLatencyStats.jitterMs ?: 0
            val loss = base.coreLatencyStats.packetLossPercent
            val is5g = mobile.is5gActive

            val issues = mutableListOf<String>()
            if (mobile.isCellularActive && !ipv4Ok) {
                issues.add("IPv4 / 464XLAT translation unreachable (breaks IPv4 game servers)")
            }
            if (mobile.isCellularActive && !ipv6Ok) {
                issues.add("Jio native IPv6 route failed")
            }
            if (mobile.isCellularActive && is5g && (jitter >= 25 || loss >= 4 || base.interruptionsDuringScan > 0)) {
                issues.add("Jio True 5G cell instability (${jitter}ms jitter, ${loss}% loss)")
            }
            if (mobile.isCellularActive && !apn.activeApnName.isNullOrBlank() && !apn.activeApnName.equals("jionet", ignoreCase = true)) {
                issues.add("Non-standard Jio APN '${apn.activeApnName}' (expected 'jionet')")
            }

            val status = when {
                !mobile.isCellularActive -> DiagnosticStatus.HEALTHY
                !ipv4Ok || loss >= 15 -> DiagnosticStatus.CRITICAL
                issues.isNotEmpty() -> DiagnosticStatus.WARNING
                else -> DiagnosticStatus.HEALTHY
            }

            val evidence = if (!mobile.isCellularActive) {
                "Jio SIM detected (${mobile.operatorMccMnc.ifBlank { mobile.carrierName }}), currently on Wi-Fi."
            } else if (issues.isEmpty()) {
                "Jio ${mobile.radioGeneration} · IPv6 OK (${base.routingInfo.ipv6AvgMs ?: "--"}ms) · IPv4/CLAT OK (${base.routingInfo.ipv4AvgMs ?: "--"}ms) · Loss $loss%."
            } else {
                issues.joinToString(" · ")
            }

            val recommendation = when {
                !mobile.isCellularActive -> "Switch to Jio Mobile Data and re-scan to inspect live Jio 4G/5G performance."
                !ipv4Ok -> "Verify Jio APN is 'jionet' with APN Protocol set to IPv4/IPv6 (and enable 464XLAT) in Android APN Settings."
                is5g && (jitter >= 25 || loss >= 4) -> "Jio 5G signal shows high jitter. Test locking Preferred Network Type to 4G LTE during gaming sessions and verify APN='jionet'."
                issues.isNotEmpty() -> "Reset Jio APN to default ('jionet', IPv4/IPv6) in Android APN Settings."
                else -> "Jio 4G/5G dual-stack routing is healthy."
            }

            return JioNetworkDiagnosticsDetail(
                isJioDetected = true,
                carrierLabel = mobile.carrierName,
                mccMnc = mobile.operatorMccMnc,
                is5gTrue5gSuspected = is5g,
                ipv6Operational = ipv6Ok,
                clatIpv4Operational = ipv4Ok,
                status = status,
                evidence = evidence,
                recommendation = recommendation,
            )
        }
    }
}
