package com.example.nexus.model

import com.example.model.DnsBenchmarkResult
import com.example.model.LatencyProbeStats
import com.example.model.NetworkScanSnapshot
import com.example.model.SystemSettingsTarget

data class WifiDiagnosticsDetail(
    val isConnected: Boolean,
    val frequencyMhz: Int?,
    val bandLabel: String,
    val linkSpeedMbps: Int?,
    val rssiDbm: Int?,
    val signalLevelOutOf4: Int?,
    val status: DiagnosticStatus,
    val note: String,
)

data class MobileSignalDiagnosticsDetail(
    val isCellularActive: Boolean,
    val carrierName: String,
    val operatorMccMnc: String,
    val radioGeneration: String,
    val signalLevelOutOf4: Int?,
    val signalDbm: Int?,
    val is5gActive: Boolean,
    val isUnstable: Boolean,
    val status: DiagnosticStatus,
    val note: String,
)

data class ApnDiagnosticsDetail(
    val readableByApp: Boolean,
    val activeApnName: String?,
    val apnProtocolHint: String,
    val interfaceName: String?,
    val mtu: Int,
    val hasClatIpv4Translation: Boolean,
    val status: DiagnosticStatus,
    val evidence: String,
    val recommendation: String,
)

data class JioNetworkDiagnosticsDetail(
    val isJioDetected: Boolean,
    val carrierLabel: String,
    val mccMnc: String,
    val is5gTrue5gSuspected: Boolean,
    val ipv6Operational: Boolean,
    val clatIpv4Operational: Boolean,
    val status: DiagnosticStatus,
    val evidence: String,
    val recommendation: String,
)

enum class NetworkRepairType(val label: String) {
    PRIVATE_DNS_CONFIG("DNS Configuration"),
    DUAL_STACK_SOCKET_RESET("IPv4/IPv6 & TCP Socket Reset"),
    APN_CONFIG_REPAIR("APN Configuration"),
    JIO_4G_5G_STABILITY("Jio 4G/5G Stability"),
    GATEWAY_WIFI_RECOVERY("Gateway & Wi-Fi Recovery"),
    MOBILE_RADIO_STABILITY("4G/5G Radio Stability"),
}

data class NetworkRepairCandidate(
    val id: String,
    val type: NetworkRepairType,
    val title: String,
    val severity: DiagnosticStatus,
    val evidence: String,
    val explanation: String,
    val recommendedAction: String,
    val requiresPrivilegedBridge: Boolean,
    val adbCommandPreview: String? = null,
    val settingsTarget: SystemSettingsTarget? = null,
    val clipboardLabel: String? = null,
    val clipboardValue: String? = null,
    val targetDnsHostname: String? = null,
)

data class NetworkConfigBackupRecord(
    val id: String,
    val createdAtMs: Long,
    val repairId: String,
    val repairTitle: String,
    val originalTransport: String,
    val originalPrivateDnsMode: String?,
    val originalPrivateDnsHost: String?,
    val originalDnsServers: List<String>,
    val filePath: String,
    val appliedViaAdb: Boolean,
    val autoRolledBack: Boolean = false,
    val manuallyRolledBack: Boolean = false,
    val verificationPassed: Boolean? = null,
    val verificationSummary: String = "",
)

data class AdvancedNetworkScanReport(
    val timestampMs: Long,
    val baseSnapshot: NetworkScanSnapshot,
    val wifiDetail: WifiDiagnosticsDetail,
    val mobileDetail: MobileSignalDiagnosticsDetail,
    val apnDetail: ApnDiagnosticsDetail,
    val jioDetail: JioNetworkDiagnosticsDetail,
    val tcpConnectivityOk: Boolean,
    val tcpEvidence: String,
    val ipv4Ipv6Status: DiagnosticStatus,
    val ipv4Ipv6Evidence: String,
    val gatewayStatus: DiagnosticStatus,
    val gatewayEvidence: String,
    val dnsStatus: DiagnosticStatus,
    val dnsEvidence: String,
    val recommendedDns: DnsBenchmarkResult?,
    val repairCandidates: List<NetworkRepairCandidate>,
)

data class GamingNetworkMetrics(
    val timestampMs: Long,
    val avgPingMs: Int?,
    val minPingMs: Int?,
    val maxPingMs: Int?,
    val pingSpreadMs: Int?,
    val jitterMs: Int?,
    val packetLossPercent: Int,
    val connectionDrops: Int,
    val dnsResponseMs: Int?,
    val routeStabilityLabel: String,
    val routeStable: Boolean,
    val transportLabel: String,
    val rawLatencyStats: LatencyProbeStats,
)

data class GamingOptimizationResult(
    val baseline: GamingNetworkMetrics,
    val after: GamingNetworkMetrics,
    val actionTaken: String,
    val pingDeltaMs: Int?, // negative means improvement (lower ping)
    val jitterDeltaMs: Int?,
    val lossDeltaPercent: Int,
    val measuredImprovement: Boolean,
    val honestVerdict: String,
)
