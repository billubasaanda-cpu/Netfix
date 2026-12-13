package com.example.model

enum class GameProfile(
    val id: String,
    val displayName: String,
    val shortName: String,
    val regionLabel: String,
    val primaryHost: String,
    val primaryPort: Int,
    val secondaryHost: String,
    val secondaryPort: Int,
    val dnsTestHost: String,
    val goodPingMs: Int,
    val warnPingMs: Int,
    val warnJitterMs: Int,
) {
    BGMI(
        id = "bgmi",
        displayName = "BGMI",
        shortName = "BGMI",
        regionLabel = "India / South Asia Edge",
        primaryHost = "dynamodb.ap-south-1.amazonaws.com",
        primaryPort = 443,
        secondaryHost = "dynamodb.ap-southeast-1.amazonaws.com",
        secondaryPort = 443,
        dnsTestHost = "www.battlegroundsmobileindia.com",
        goodPingMs = 55,
        warnPingMs = 95,
        warnJitterMs = 15,
    ),
    MINECRAFT(
        id = "minecraft",
        displayName = "Minecraft",
        shortName = "Minecraft",
        regionLabel = "Mojang / Xbox Live Services",
        primaryHost = "sessionserver.mojang.com",
        primaryPort = 443,
        secondaryHost = "api.minecraftservices.com",
        secondaryPort = 443,
        dnsTestHost = "sessionserver.mojang.com",
        goodPingMs = 70,
        warnPingMs = 120,
        warnJitterMs = 20,
    ),
    VALORANT(
        id = "valorant",
        displayName = "Valorant",
        shortName = "Valorant",
        regionLabel = "Riot Games Auth / Edge",
        primaryHost = "auth.riotgames.com",
        primaryPort = 443,
        secondaryHost = "clientconfig.rpg.riotgames.com",
        secondaryPort = 443,
        dnsTestHost = "auth.riotgames.com",
        goodPingMs = 50,
        warnPingMs = 85,
        warnJitterMs = 12,
    ),
    GENERAL(
        id = "general",
        displayName = "Multiplayer",
        shortName = "All Games",
        regionLabel = "Global Anycast Gaming Edge",
        primaryHost = "1.1.1.1",
        primaryPort = 443,
        secondaryHost = "8.8.8.8",
        secondaryPort = 443,
        dnsTestHost = "cloudflare.com",
        goodPingMs = 45,
        warnPingMs = 90,
        warnJitterMs = 15,
    );

    companion object {
        fun fromId(id: String): GameProfile =
            entries.firstOrNull { it.id == id } ?: BGMI
    }
}

enum class ScanStage(val label: String, val detail: String) {
    CONNECTIVITY("Internet Validation", "Probing active transport & HTTP 204 reachability"),
    INTERFACE_GATEWAY("Interface & Gateway", "Inspecting link properties, MTU, DNS & local gateway"),
    CELLULAR_5G("4G/5G Radio Stability", "Checking mobile data state & radio transition stability"),
    DNS_BENCHMARK("DNS Resolution & Latency", "Benchmarking system DNS vs Cloudflare, Google & Quad9"),
    LATENCY_JITTER("Ping, Jitter & Packet Loss", "Running multi-sample TCP RTT & timeout probes"),
    ROUTING_PATH("Routing & Dual-Stack", "Comparing IPv4/IPv6 & local-to-regional hop deltas"),
    BACKGROUND_TRAFFIC("Background Activity", "Sampling competing device network throughput"),
    ACTIVE_GAME("Active Game Diagnostics", "Deep-probing selected game service endpoints"),
    MULTI_GAME("Multi-Game Quick Check", "Verifying BGMI, Minecraft, Valorant & global edge"),
    ANALYZING("Issue Classification", "Analyzing measured telemetry & preparing safe repairs"),
}

data class ScanProgress(
    val currentStage: ScanStage,
    val completedStages: List<ScanStage>,
    val progressFraction: Float,
    val liveLogLine: String,
)

data class LiveNetworkStatus(
    val isConnected: Boolean = false,
    val isValidated: Boolean = false,
    val isCaptivePortal: Boolean = false,
    val transportLabel: String = "Checking...",
    val isCellular: Boolean = false,
    val isWifi: Boolean = false,
    val isVpnActive: Boolean = false,
    val livePingMs: Int? = null,
    val estimatedHealthPercent: Int = 0,
    val interruptionsObserved: Int = 0,
    val lastUpdatedMs: Long = 0L,
)

data class DnsBenchmarkResult(
    val providerName: String,
    val resolverIp: String,
    val privateDnsHostname: String?,
    val reachable: Boolean,
    val latencyMs: Int?,
    val resolvedAddress: String?,
    val isSystemDefault: Boolean = false,
)

data class LatencyProbeStats(
    val targetName: String,
    val host: String,
    val port: Int,
    val probesSent: Int,
    val probesSucceeded: Int,
    val avgPingMs: Int?,
    val minPingMs: Int?,
    val maxPingMs: Int?,
    val jitterMs: Int?,
    val packetLossPercent: Int,
    val timeoutsCount: Int,
    val sampleRttsMs: List<Int>,
)

data class GameProbeSummary(
    val profile: GameProfile,
    val reachable: Boolean,
    val pingMs: Int?,
    val jitterMs: Int?,
    val packetLossPercent: Int,
    val dnsResponseMs: Int?,
    val stabilityScore: Int,
    val statusLabel: String,
    val sampleRttsMs: List<Int> = emptyList(),
)

data class InterfaceDiagnostics(
    val interfaceName: String?,
    val transportLabel: String,
    val isWifi: Boolean,
    val isCellular: Boolean,
    val isMetered: Boolean,
    val isVpnActive: Boolean,
    val isRoaming: Boolean,
    val ipv4Addresses: List<String>,
    val ipv6Addresses: List<String>,
    val mtu: Int,
    val activeDnsServers: List<String>,
    val isPrivateDnsActive: Boolean,
    val privateDnsServerName: String?,
    val gatewayIp: String?,
    val gatewayReachable: Boolean?,
    val gatewayRttMs: Int?,
)

data class RadioStabilityInfo(
    val generationLabel: String,
    val isMobileDataActive: Boolean,
    val is5gConnection: Boolean,
    val isUnstable5gSuspected: Boolean,
    val unstable5gEvidence: String?,
    val hasPhoneStatePermission: Boolean,
    val signalNote: String,
)

data class BackgroundAppUsage(
    val packageName: String,
    val appLabel: String,
    val recentMegabytes: Double,
)

data class BackgroundTrafficInfo(
    val totalDeviceKbps: Double,
    val thisAppKbps: Double,
    val competingBackgroundKbps: Double,
    val isHighBackgroundLoad: Boolean,
    val hasUsageStatsAccess: Boolean,
    val topApps: List<BackgroundAppUsage>,
)

data class RoutingDiagnostics(
    val ipv4Reachable: Boolean,
    val ipv6Reachable: Boolean,
    val ipv4AvgMs: Int?,
    val ipv6AvgMs: Int?,
    val hasDualStackMismatch: Boolean,
    val localGatewayMs: Int?,
    val anycastEdgeMs: Int?,
    val gameEndpointMs: Int?,
    val upstreamRoutingElevated: Boolean,
    val summary: String,
)

data class NetworkScanSnapshot(
    val timestampMs: Long,
    val activeGame: GameProfile,
    val hasInternetCapability: Boolean,
    val isInternetValidated: Boolean,
    val isCaptivePortal: Boolean,
    val httpProbeStatusCode: Int?,
    val httpProbeRttMs: Int?,
    val interfaceInfo: InterfaceDiagnostics,
    val radioInfo: RadioStabilityInfo,
    val systemDnsResolveMs: Int?,
    val systemDnsResolvedOk: Boolean,
    val dnsBenchmarks: List<DnsBenchmarkResult>,
    val recommendedDns: DnsBenchmarkResult?,
    val coreLatencyStats: LatencyProbeStats,
    val routingInfo: RoutingDiagnostics,
    val backgroundTraffic: BackgroundTrafficInfo,
    val interruptionsDuringScan: Int,
    val activeGameSummary: GameProbeSummary,
    val allGameSummaries: List<GameProbeSummary>,
    val healthScore: Int,
)

enum class IssueSeverity(val label: String, val sortOrder: Int) {
    CRITICAL("CRITICAL ISSUE", 0),
    HIGH("HIGH PRIORITY", 1),
    MEDIUM("MEDIUM ISSUE", 2),
    LOW("LOW ISSUE", 3),
}

enum class RepairCapability(val badgeLabel: String) {
    AUTO_FIXABLE("Auto-Fixable"),
    PARTIAL_GUIDED("Guided Fix"),
    MANUAL_REQUIRED("Manual Action"),
}

enum class RepairActionType {
    RECHECK_REBIND_NETWORK,
    RESET_APP_CONNECTIONS,
    FLUSH_APP_DNS_CACHE,
    RECOMMEND_PRIVATE_DNS,
    GUIDED_5G_TO_4G_SWITCH,
    GUIDED_CONNECTIVITY_RESET,
    BACKGROUND_DATA_GUIDANCE,
    ROUTING_OR_VPN_GUIDANCE,
    CAPTIVE_PORTAL_GUIDANCE,
}

data class DetectedIssue(
    val id: String,
    val title: String,
    val severity: IssueSeverity,
    val evidenceCause: String,
    val gamingImpact: String,
    val repairCapability: RepairCapability,
    val actionType: RepairActionType,
    val androidRestrictionNote: String?,
    val recommendedDnsHost: String? = null,
    val recommendedDnsLabel: String? = null,
    val topConsumerPackage: String? = null,
    val technicalMetric: String,
)

enum class RepairOutcome(val label: String) {
    PENDING("Queued"),
    RUNNING("Repairing"),
    AWAITING_USER_ACTION("Needs Approval"),
    VERIFYING("Verifying"),
    FIXED("Verified Fixed"),
    PARTIALLY_FIXED("Partially Fixed"),
    MANUAL_REQUIRED("Manual Action"),
    CANNOT_FIX("Cannot Fix"),
}

enum class SystemSettingsTarget {
    INTERNET_PANEL,
    PRIVATE_DNS_OR_NETWORK,
    MOBILE_NETWORK_5G,
    WIFI_SETTINGS,
    DATA_USAGE,
    USAGE_ACCESS,
    APP_DETAILS,
    DEVELOPER_OPTIONS,
    STORAGE_SETTINGS,
    BATTERY_SETTINGS,
    VPN_SETTINGS,
    SECURITY_SETTINGS,
    DEVICE_INFO,
    APN_SETTINGS,
}

data class SettingsConfirmationRequest(
    val issueId: String,
    val title: String,
    val explanation: String,
    val androidRestriction: String,
    val actionButtonLabel: String,
    val settingsTarget: SystemSettingsTarget,
    val clipboardValue: String? = null,
    val clipboardLabel: String? = null,
    val targetPackageName: String? = null,
)

data class RepairStepState(
    val issue: DetectedIssue,
    val outcome: RepairOutcome,
    val statusLog: String,
    val verificationDetail: String? = null,
)

data class RepairReport(
    val reportId: String = "",
    val timestampMs: Long,
    val gameProfile: GameProfile,
    val beforeSnapshot: NetworkScanSnapshot,
    val afterSnapshot: NetworkScanSnapshot,
    val steps: List<RepairStepState>,
    val totalDetected: Int,
    val fixedCount: Int,
    val partialCount: Int,
    val manualCount: Int,
    val cannotFixCount: Int,
    val aiBriefSummary: String? = null,
)

sealed interface AiBriefState {
    data object Idle : AiBriefState
    data object Offline : AiBriefState
    data object Loading : AiBriefState
    data class Streaming(val text: String) : AiBriefState
    data class Success(val text: String) : AiBriefState
    data class Error(val message: String) : AiBriefState
}
