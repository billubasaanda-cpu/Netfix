package com.example.nexus.contracts

import com.example.nexus.model.AdbCommandExecutionResult
import com.example.nexus.model.DeviceTelemetrySnapshot
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.RomBackupSnapshot
import com.example.nexus.model.RomConfigFileInfo
import com.example.nexus.model.RomPropertyEntry
import com.example.nexus.model.RootStatusInfo
import com.example.nexus.model.ShizukuStatusInfo

/**
 * Contract for collecting real, non-fabricated Android device, OS, ROM, kernel, thermal,
 * battery, memory, storage, and connectivity telemetry.
 */
interface DeviceInfoProvider {
    suspend fun collectTelemetry(): DeviceTelemetrySnapshot
    fun readSystemProperty(key: String): String?
}

/**
 * Contract for Level 2 authorized Wireless ADB / Companion Diagnostic Bridge communication.
 * Implementations must only execute explicitly allowlisted, user-approved diagnostic commands
 * and must never simulate a successful connection when the bridge endpoint is unreachable.
 */
interface AdbDiagnosticBridge {
    val allowedDiagnosticCommands: List<String>
    suspend fun testBridgeConnection(endpointUrl: String): Result<String>
    suspend fun executeAuthorizedCommand(
        endpointUrl: String,
        command: String,
        userApproved: Boolean,
    ): AdbCommandExecutionResult
}

/**
 * Contract for Level 3 optional Shizuku privileged API integration.
 * Checks genuine Shizuku package/binder availability before exposing advanced operations.
 */
interface ShizukuIntegrationContract {
    fun inspectShizukuAvailability(): ShizukuStatusInfo
}

/**
 * Contract for Level 3 optional Root access integration.
 * Never assumes root exists; requires explicit user confirmation prior to privilege check.
 */
interface RootIntegrationContract {
    fun inspectRootBinaries(): RootStatusInfo
    suspend fun verifyRootAuthorization(userConfirmed: Boolean): RootStatusInfo
}

/**
 * Contract for structured, evidence-backed diagnostic findings and deterministic health scoring.
 */
interface DiagnosticResultContract {
    val findings: List<DiagnosticFinding>
    val healthScore: Int
}

/**
 * Contract for Custom ROM configuration inspection, backup creation, diffing, and restoration.
 */
interface ConfigBackupManagerContract {
    suspend fun inspectConfigFiles(): List<RomConfigFileInfo>
    suspend fun inspectRomProperties(): List<RomPropertyEntry>
    suspend fun createBackup(romLabel: String, properties: List<RomPropertyEntry>): Result<RomBackupSnapshot>
    suspend fun listBackups(): List<RomBackupSnapshot>
    suspend fun deleteBackup(backupId: String): Boolean
}
