package com.example.nexus.engine

import android.content.Context
import android.net.ConnectivityManager
import com.example.network.NetworkScanner
import com.example.network.SystemSettingsNavigator
import com.example.nexus.model.NetworkConfigBackupRecord
import com.example.nexus.model.NetworkRepairCandidate
import com.example.nexus.model.NetworkRepairType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Automatic Network Repair Engine with Pre-Change Backup, Explicit User Confirmation,
 * Live Post-Change Verification, Automatic Rollback on Verification Failure, and Manual Rollback.
 * Never fabricates restricted Android setting changes when ADB/Shizuku privileges are absent.
 */
class NetworkAutoRepairEngine(
    private val context: Context,
    private val telemetryCollector: SystemTelemetryCollector,
    private val networkScanner: NetworkScanner,
    private val accessEngine: AdvancedAccessEngine,
) {
    private val backupDir: File
        get() = File(context.filesDir, "nexus_network_backups").apply { mkdirs() }

    suspend fun listBackups(): List<NetworkConfigBackupRecord> = withContext(Dispatchers.IO) {
        val files = backupDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: return@withContext emptyList()

        files.mapNotNull { file ->
            try {
                val json = JSONObject(file.readText())
                val dnsArr = json.optJSONArray("originalDnsServers") ?: JSONArray()
                val dnsList = buildList {
                    for (i in 0 until dnsArr.length()) {
                        add(dnsArr.optString(i))
                    }
                }
                NetworkConfigBackupRecord(
                    id = json.optString("id", file.nameWithoutExtension),
                    createdAtMs = json.optLong("createdAtMs", file.lastModified()),
                    repairId = json.optString("repairId", ""),
                    repairTitle = json.optString("repairTitle", "Network Repair"),
                    originalTransport = json.optString("originalTransport", "Unknown"),
                    originalPrivateDnsMode = json.optString("originalPrivateDnsMode").takeIf { it.isNotBlank() && it != "null" },
                    originalPrivateDnsHost = json.optString("originalPrivateDnsHost").takeIf { it.isNotBlank() && it != "null" },
                    originalDnsServers = dnsList,
                    filePath = file.absolutePath,
                    appliedViaAdb = json.optBoolean("appliedViaAdb", false),
                    autoRolledBack = json.optBoolean("autoRolledBack", false),
                    manuallyRolledBack = json.optBoolean("manuallyRolledBack", false),
                    verificationPassed = if (json.has("verificationPassed") && !json.isNull("verificationPassed")) {
                        json.optBoolean("verificationPassed")
                    } else {
                        null
                    },
                    verificationSummary = json.optString("verificationSummary", ""),
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Executes a confirmed network repair:
     * 1. Reads & saves original network configuration to local JSON backup.
     * 2. Applies ONLY genuinely supported repair (authorized ADB bridge or native Android APIs/Settings).
     * 3. Runs live post-repair connectivity/DNS probe to verify success.
     * 4. Automatically rolls back to original settings if a system-level ADB repair fails verification.
     */
    suspend fun executeConfirmedRepair(
        activityContext: Context,
        candidate: NetworkRepairCandidate,
        adbBridgeUrl: String,
        adbBridgeConnected: Boolean,
    ): NetworkConfigBackupRecord = withContext(Dispatchers.IO) {
        val telemetry = telemetryCollector.collectTelemetry()
        val backupId = "net_bak_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val now = System.currentTimeMillis()

        // Capture exact original Private DNS via ADB if bridge is connected
        val (origDnsMode, origDnsHost) = if (adbBridgeConnected) {
            accessEngine.readPrivateDnsViaBridge(adbBridgeUrl)
        } else {
            Pair(
                if (telemetry.privateDnsHost != null) "hostname" else "opportunistic",
                telemetry.privateDnsHost,
            )
        }

        val initialRecord = NetworkConfigBackupRecord(
            id = backupId,
            createdAtMs = now,
            repairId = candidate.id,
            repairTitle = candidate.title,
            originalTransport = telemetry.networkTransportLabel,
            originalPrivateDnsMode = origDnsMode,
            originalPrivateDnsHost = origDnsHost,
            originalDnsServers = telemetry.activeDnsServers,
            filePath = File(backupDir, "$backupId.json").absolutePath,
            appliedViaAdb = false,
        )
        persistRecord(initialRecord)

        val finalRecord = when (candidate.type) {
            NetworkRepairType.PRIVATE_DNS_CONFIG -> {
                val targetHost = candidate.targetDnsHostname ?: "1dot1dot1dot1.cloudflare-dns.com"
                if (adbBridgeConnected) {
                    val applyRes = accessEngine.applyPrivateDnsViaBridge(
                        endpointUrl = adbBridgeUrl,
                        hostname = targetHost,
                        userApproved = true,
                    )
                    if (applyRes.succeeded) {
                        delay(700L)
                        networkScanner.resetHttpConnectionPools()
                        val (dnsOk, dnsMs) = networkScanner.verifyDnsLookup("cloudflare.com")
                        val (connOk, _) = networkScanner.verifyConnectivityProbe()
                        val verified = dnsOk && connOk
                        if (!verified) {
                            // Automatic rollback when post-change verification fails
                            val rollbackRes = accessEngine.restorePrivateDnsViaBridge(
                                endpointUrl = adbBridgeUrl,
                                originalMode = origDnsMode,
                                originalHostname = origDnsHost,
                                userApproved = true,
                            )
                            initialRecord.copy(
                                appliedViaAdb = true,
                                autoRolledBack = rollbackRes.succeeded,
                                verificationPassed = false,
                                verificationSummary = if (rollbackRes.succeeded) {
                                    "Verification failed after setting Private DNS ($targetHost). Automatically restored original Private DNS (${origDnsMode ?: "opportunistic"})."
                                } else {
                                    "Verification failed after setting Private DNS ($targetHost), and automatic ADB rollback could not complete: ${rollbackRes.output}"
                                },
                            )
                        } else {
                            initialRecord.copy(
                                appliedViaAdb = true,
                                verificationPassed = true,
                                verificationSummary = "Verified via authorized ADB: Private DNS set to $targetHost. Live DNS lookup succeeded in ${dnsMs ?: "--"} ms. Original config saved for rollback.",
                            )
                        }
                    } else {
                        // ADB bridge failed — fall back honestly to guided Settings without claiming change
                        openGuidedSettings(activityContext, candidate)
                        initialRecord.copy(
                            appliedViaAdb = false,
                            verificationPassed = null,
                            verificationSummary = "ADB bridge declined command (${applyRes.output}). Copied '$targetHost' and opened Android Private DNS Settings for manual confirmation.",
                        )
                    }
                } else {
                    openGuidedSettings(activityContext, candidate)
                    initialRecord.copy(
                        appliedViaAdb = false,
                        verificationPassed = null,
                        verificationSummary = "Android restricts third-party apps from directly changing Private DNS without authorized ADB/Shizuku. Saved backup, copied '$targetHost', and opened Android Network Settings.",
                    )
                }
            }

            NetworkRepairType.DUAL_STACK_SOCKET_RESET -> {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val bound = try {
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
                val (connOk, rttMs) = networkScanner.verifyConnectivityProbe()
                if (!connOk) {
                    try {
                        cm?.bindProcessToNetwork(null)
                    } catch (_: Exception) {
                    }
                    initialRecord.copy(
                        autoRolledBack = true,
                        verificationPassed = false,
                        verificationSummary = "Post-reset connectivity probe failed. Automatically reverted process socket binding to Android OS default.",
                    )
                } else {
                    initialRecord.copy(
                        verificationPassed = true,
                        verificationSummary = "Verified: Flushed stale TCP/HTTP pools and rebound active socket (rebind=$bound). Live HTTP 204 probe responded in ${rttMs ?: "--"} ms.",
                    )
                }
            }

            NetworkRepairType.APN_CONFIG_REPAIR,
            NetworkRepairType.JIO_4G_5G_STABILITY,
            NetworkRepairType.MOBILE_RADIO_STABILITY,
            NetworkRepairType.GATEWAY_WIFI_RECOVERY,
            -> {
                if (candidate.type == NetworkRepairType.GATEWAY_WIFI_RECOVERY) {
                    networkScanner.resetHttpConnectionPools()
                }
                val opened = openGuidedSettings(activityContext, candidate)
                initialRecord.copy(
                    appliedViaAdb = false,
                    verificationPassed = if (opened) null else false,
                    verificationSummary = if (opened) {
                        val clipNote = candidate.clipboardValue?.let { " Copied '$it' to clipboard." }.orEmpty()
                        "Backup saved.${clipNote} Opened Android Settings because Android blocks apps from directly modifying APN/radio/Wi-Fi system settings. Re-scan after applying changes to verify."
                    } else {
                        "Could not open Android system settings screen on this ROM. Backup remains saved."
                    },
                )
            }
        }

        persistRecord(finalRecord)
        finalRecord
    }

    suspend fun rollbackBackup(
        activityContext: Context,
        record: NetworkConfigBackupRecord,
        adbBridgeUrl: String,
        adbBridgeConnected: Boolean,
    ): NetworkConfigBackupRecord = withContext(Dispatchers.IO) {
        val updated = when {
            record.appliedViaAdb && adbBridgeConnected -> {
                val res = accessEngine.restorePrivateDnsViaBridge(
                    endpointUrl = adbBridgeUrl,
                    originalMode = record.originalPrivateDnsMode,
                    originalHostname = record.originalPrivateDnsHost,
                    userApproved = true,
                )
                record.copy(
                    manuallyRolledBack = res.succeeded,
                    verificationSummary = if (res.succeeded) {
                        "Rolled back via authorized ADB to original Private DNS (${record.originalPrivateDnsMode ?: "opportunistic"} / ${record.originalPrivateDnsHost ?: "default"})."
                    } else {
                        "Rollback failed over ADB: ${res.output}"
                    },
                )
            }

            record.repairId == "net_repair_dualstack_sockets" -> {
                try {
                    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    cm?.bindProcessToNetwork(null)
                } catch (_: Exception) {
                }
                networkScanner.resetHttpConnectionPools()
                record.copy(
                    manuallyRolledBack = true,
                    verificationSummary = "Rolled back process network binding to Android OS default routing.",
                )
            }

            else -> {
                withContext(Dispatchers.Main) {
                    SystemSettingsNavigator.openSettings(
                        activityContext,
                        com.example.model.SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK,
                    )
                }
                record.copy(
                    manuallyRolledBack = true,
                    verificationSummary = "Opened Android Network Settings to restore original state (Transport: ${record.originalTransport}, Private DNS: ${record.originalPrivateDnsHost ?: record.originalPrivateDnsMode ?: "Automatic"}).",
                )
            }
        }
        persistRecord(updated)
        updated
    }

    private suspend fun openGuidedSettings(
        activityContext: Context,
        candidate: NetworkRepairCandidate,
    ): Boolean {
        if (!candidate.clipboardValue.isNullOrBlank()) {
            SystemSettingsNavigator.copyToClipboard(
                context = activityContext,
                label = candidate.clipboardLabel ?: "Nexus OS",
                value = candidate.clipboardValue,
            )
        }
        val target = candidate.settingsTarget ?: return false
        return withContext(Dispatchers.Main) {
            SystemSettingsNavigator.openSettings(activityContext, target)
        }
    }

    private fun persistRecord(record: NetworkConfigBackupRecord) {
        try {
            val json = JSONObject().apply {
                put("id", record.id)
                put("createdAtMs", record.createdAtMs)
                put("repairId", record.repairId)
                put("repairTitle", record.repairTitle)
                put("originalTransport", record.originalTransport)
                put("originalPrivateDnsMode", record.originalPrivateDnsMode ?: JSONObject.NULL)
                put("originalPrivateDnsHost", record.originalPrivateDnsHost ?: JSONObject.NULL)
                put("originalDnsServers", JSONArray(record.originalDnsServers))
                put("appliedViaAdb", record.appliedViaAdb)
                put("autoRolledBack", record.autoRolledBack)
                put("manuallyRolledBack", record.manuallyRolledBack)
                put("verificationPassed", record.verificationPassed ?: JSONObject.NULL)
                put("verificationSummary", record.verificationSummary)
            }
            File(record.filePath).writeText(json.toString(2))
        } catch (_: Exception) {
        }
    }
}
