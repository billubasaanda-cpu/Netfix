package com.example.nexus.model

import com.example.model.NetworkScanSnapshot
import com.example.model.SystemSettingsTarget
import com.example.nexus.contracts.DiagnosticResultContract

enum class DiagnosticStatus(val label: String, val sortOrder: Int) {
    CRITICAL("Critical", 0),
    WARNING("Warning", 1),
    UNABLE_TO_INSPECT("Unable to inspect", 2),
    HEALTHY("Healthy", 3),
}

enum class ScanModuleType(val label: String, val shortLabel: String) {
    ANDROID_SYSTEM("System", "System"),
    NETWORK("Network", "Network"),
    CUSTOM_ROM("Custom ROM", "ROM"),
    GAMING("Gaming", "Gaming"),
    STORAGE("Storage", "Storage"),
}

enum class RepairCategory(val label: String) {
    NETWORK("Network Repair"),
    DNS("DNS Troubleshooting"),
    STORAGE("Storage Cleanup"),
    APP_COMPATIBILITY("App Compatibility"),
    BATTERY("Battery Optimization"),
    THERMAL("Thermal Troubleshooting"),
    ANDROID_CONFIG("Android Config Repair"),
    CUSTOM_ROM("Custom ROM Diagnostics"),
}

enum class AccessLevel(val levelNumber: Int, val title: String) {
    NORMAL(1, "Normal Access"),
    WIRELESS_ADB(2, "ADB Access"),
    SHIZUKU_ROOT(3, "Shizuku / Root"),
}

data class DeviceTelemetrySnapshot(
    val manufacturer: String = "Reading...",
    val model: String = "Reading...",
    val deviceCodename: String = "",
    val hardwareBoard: String = "",
    val androidVersion: String = "",
    val sdkInt: Int = 0,
    val securityPatch: String = "",
    val customRomName: String = "Detecting...",
    val customRomBuild: String = "",
    val isCustomRom: Boolean = false,
    val buildType: String = "",
    val buildTags: String = "",
    val verifiedBootState: String? = null,
    val kernelVersion: String = "Inspecting...",
    val kernelAccessible: Boolean = false,
    val cpuCores: Int = 0,
    val cpuAbis: String = "",
    val cpuHardware: String = "Unavailable",
    val cpuFreqLabel: String = "Unavailable",
    val totalRamBytes: Long = 0L,
    val availRamBytes: Long = 0L,
    val isLowMemory: Boolean = false,
    val totalStorageBytes: Long = 0L,
    val availStorageBytes: Long = 0L,
    val batteryPercent: Int? = null,
    val batteryHealthLabel: String = "Unavailable",
    val batteryTempC: Float? = null,
    val batteryVoltageMv: Int? = null,
    val batteryStatusLabel: String = "Unavailable",
    val thermalStatusLabel: String = "Unavailable",
    val thermalStatusCode: Int = -1,
    val thermalHeadroom: Float? = null,
    val isPowerSaveMode: Boolean = false,
    val adbEnabled: Boolean = false,
    val developerOptionsEnabled: Boolean = false,
    val networkConnected: Boolean = false,
    val networkValidated: Boolean = false,
    val networkTransportLabel: String = "Checking...",
    val vpnActive: Boolean = false,
    val activeDnsServers: List<String> = emptyList(),
    val privateDnsHost: String? = null,
    val livePingMs: Int? = null,
    val computedHealthScore: Int? = null,
    val healthScoreBasis: String = "Collecting real telemetry...",
    val sampledAtMs: Long = 0L,
) {
    val usedRamBytes: Long get() = (totalRamBytes - availRamBytes).coerceAtLeast(0L)
    val ramUsageFraction: Float
        get() = if (totalRamBytes > 0L) (usedRamBytes.toFloat() / totalRamBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val usedStorageBytes: Long get() = (totalStorageBytes - availStorageBytes).coerceAtLeast(0L)
    val storageUsageFraction: Float
        get() = if (totalStorageBytes > 0L) (usedStorageBytes.toFloat() / totalStorageBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class InstalledGameInfo(
    val packageName: String,
    val displayName: String,
    val versionName: String,
    val targetSdk: Int = 0,
    val isCategoryGame: Boolean = true,
)

data class DiagnosticFinding(
    val id: String,
    val module: ScanModuleType,
    val category: RepairCategory,
    val title: String,
    val status: DiagnosticStatus,
    val technicalExplanation: String,
    val evidence: String,
    val possibleCause: String,
    val recommendedFix: String,
    val requiresAdvancedPermission: Boolean = false,
    val advancedPermissionNote: String? = null,
    val repairActionId: String? = null,
    val repairButtonLabel: String? = null,
    val settingsTarget: SystemSettingsTarget? = null,
    val clipboardValue: String? = null,
    val targetPropertyKey: String? = null,
)

data class DeepScanProgress(
    val currentModule: ScanModuleType,
    val completedModules: List<ScanModuleType>,
    val progressFraction: Float,
    val logLine: String,
)

data class DeepScanResult(
    val timestampMs: Long,
    val deviceSnapshot: DeviceTelemetrySnapshot,
    val networkSnapshot: NetworkScanSnapshot?,
    override val findings: List<DiagnosticFinding>,
    override val healthScore: Int,
    val installedGames: List<InstalledGameInfo>,
    val reclaimableAppCacheBytes: Long,
    val inspectedGamePackage: String? = null,
) : DiagnosticResultContract {
    val criticalCount: Int get() = findings.count { it.status == DiagnosticStatus.CRITICAL }
    val warningCount: Int get() = findings.count { it.status == DiagnosticStatus.WARNING }
    val healthyCount: Int get() = findings.count { it.status == DiagnosticStatus.HEALTHY }
    val unableToInspectCount: Int get() = findings.count { it.status == DiagnosticStatus.UNABLE_TO_INSPECT }
}

data class ConfigSyntaxIssue(
    val lineNumber: Int,
    val issueType: String,
    val detail: String,
    val rawLine: String,
)

data class RomConfigFileInfo(
    val path: String,
    val label: String,
    val accessible: Boolean,
    val writable: Boolean,
    val sizeBytes: Long,
    val lineCount: Int,
    val contentPreview: String,
    val accessError: String? = null,
    val syntaxIssues: List<ConfigSyntaxIssue> = emptyList(),
)

data class RomPropertyEntry(
    val key: String,
    val currentValue: String,
    val safeReferenceDefault: String,
    val status: DiagnosticStatus,
    val explanation: String,
    val differsFromAospDefault: Boolean,
    val note: String,
)

data class RomBackupSnapshot(
    val id: String,
    val createdAtMs: Long,
    val romLabel: String,
    val propertyCount: Int,
    val filePath: String,
    val propertiesMap: Map<String, String>,
)

data class RomBackupDiffItem(
    val key: String,
    val backupValue: String,
    val liveValue: String,
    val changed: Boolean,
)

data class AdbCommandExecutionResult(
    val command: String,
    val succeeded: Boolean,
    val output: String,
    val explanation: String,
    val executedAtMs: Long,
)

data class ShizukuStatusInfo(
    val isInstalled: Boolean,
    val versionName: String?,
    val isAuthorized: Boolean,
    val detail: String,
)

data class RootStatusInfo(
    val suBinaryFound: Boolean,
    val detectedPaths: List<String>,
    val isAuthorized: Boolean,
    val detail: String,
)

data class RepairSessionStep(
    val finding: DiagnosticFinding,
    val existingConfigRead: String,
    val proposedChange: String,
    val backupFilePath: String?,
    val isConfirmed: Boolean = false,
    val isApplying: Boolean = false,
    val isCompleted: Boolean = false,
    val verificationPassed: Boolean? = null,
    val verificationSummary: String? = null,
    val canRollback: Boolean = false,
    val rolledBack: Boolean = false,
)

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR,
}

data class ChangelogEntry(
    val version: String,
    val date: String,
    val notes: List<String>,
)

data class UpdateCenterState(
    val currentVersionName: String = "1.0",
    val currentVersionCode: Long = 1L,
    val status: UpdateStatus = UpdateStatus.IDLE,
    val statusMessage: String = "Tap Check for Updates to query the verified release endpoint.",
    val latestVersionName: String? = null,
    val latestReleaseUrl: String? = null,
    val lastCheckedMs: Long? = null,
    val changelog: List<ChangelogEntry> = defaultChangelog(),
)

fun defaultChangelog(): List<ChangelogEntry> = listOf(
    ChangelogEntry(
        version = "1.0.0",
        date = "Current Build",
        notes = listOf(
            "Minimalist Pure Black & Soft Off-White system utility interface.",
            "Independent module scanning across System, Network, Custom ROM, Gaming, and Storage.",
            "crDroid & Custom ROM Configuration Inspector with syntax validation, safe-reference comparison, and local JSON backup diffing.",
            "User-selected installed Game Diagnostics (no pre-loaded games; never modifies game memory or files).",
            "Network Lab with real DNS, TCP RTT latency, packet loss, Wi-Fi, mobile radio, stability, and honest VPN diagnostics.",
            "7-step safe repair workflow (Scan → Detect → Explain → Backup → Confirm → Repair → Verify) with rollback.",
        ),
    ),
)
