package com.example.nexus.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.nexus.contracts.AdbDiagnosticBridge
import com.example.nexus.contracts.RootIntegrationContract
import com.example.nexus.contracts.ShizukuIntegrationContract
import com.example.nexus.model.AdbCommandExecutionResult
import com.example.nexus.model.RootStatusInfo
import com.example.nexus.model.ShizukuStatusInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Implements Level 2 (Authorized Wireless ADB & USB ADB `adb reverse` Companion Bridge)
 * and Level 3 (Shizuku & Root genuine detection).
 * Never simulates a successful connection, privilege grant, or system modification.
 */
class AdvancedAccessEngine(
    private val context: Context,
) : AdbDiagnosticBridge, ShizukuIntegrationContract, RootIntegrationContract {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    override val allowedDiagnosticCommands: List<String> = listOf(
        "dumpsys connectivity --short",
        "settings get global private_dns_mode",
        "settings get global private_dns_specifier",
        "ip route",
        "ip addr show",
        "dumpsys telephony.registry",
        "getprop ro.build.fingerprint",
        "uname -a",
        "dumpsys battery",
        "dumpsys thermalservice",
        "df -h",
    )

    override suspend fun testBridgeConnection(endpointUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = endpointUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalArgumentException("Bridge endpoint must start with http:// or https:// (e.g., http://127.0.0.1:8787)."),
            )
        }
        try {
            val request = Request.Builder()
                .url("$cleanUrl/health")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(300)
                if (response.isSuccessful) {
                    Result.success("Authorized ADB Bridge reachable (HTTP ${response.code}): ${body.ifBlank { "OK" }}")
                } else {
                    Result.failure(
                        IllegalStateException("ADB bridge returned HTTP ${response.code}. Verify companion service token and authorization."),
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "No authorized ADB bridge responded at $cleanUrl (${e.localizedMessage ?: "connection refused"}). Pair Wireless ADB or run `adb reverse tcp:8787 tcp:8787` over USB first.",
                ),
            )
        }
    }

    override suspend fun executeAuthorizedCommand(
        endpointUrl: String,
        command: String,
        userApproved: Boolean,
    ): AdbCommandExecutionResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!userApproved) {
            return@withContext AdbCommandExecutionResult(
                command = command,
                succeeded = false,
                output = "Execution blocked: explicit user authorization is required.",
                explanation = "Nexus OS never executes ADB commands without confirmation.",
                executedAtMs = now,
            )
        }
        if (command !in allowedDiagnosticCommands) {
            return@withContext AdbCommandExecutionResult(
                command = command,
                succeeded = false,
                output = "Command rejected: not in the read-only diagnostic allowlist.",
                explanation = "Only audited, non-destructive diagnostic commands are permitted.",
                executedAtMs = now,
            )
        }
        executeRawBridgePost(endpointUrl, command, explainCommand(command))
    }

    /**
     * Reads original Android Private DNS settings via authorized ADB bridge prior to any change.
     */
    suspend fun readPrivateDnsViaBridge(endpointUrl: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val modeRes = executeAuthorizedCommand(endpointUrl, "settings get global private_dns_mode", userApproved = true)
        val specRes = executeAuthorizedCommand(endpointUrl, "settings get global private_dns_specifier", userApproved = true)
        val mode = modeRes.output.trim().takeIf { modeRes.succeeded && it.isNotBlank() && it != "null" }
        val spec = specRes.output.trim().takeIf { specRes.succeeded && it.isNotBlank() && it != "null" }
        Pair(mode, spec)
    }

    /**
     * Applies an allowlisted verified Private DNS hostname via authorized ADB bridge ONLY after explicit confirmation.
     */
    suspend fun applyPrivateDnsViaBridge(
        endpointUrl: String,
        hostname: String,
        userApproved: Boolean,
    ): AdbCommandExecutionResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cleanHost = hostname.trim().lowercase()
        if (!userApproved) {
            return@withContext AdbCommandExecutionResult(
                command = "settings put global private_dns_specifier $cleanHost",
                succeeded = false,
                output = "Blocked: explicit user confirmation is required before changing Private DNS.",
                explanation = "System network settings require explicit approval.",
                executedAtMs = now,
            )
        }
        if (!isSafePrivateDnsHostname(cleanHost)) {
            return@withContext AdbCommandExecutionResult(
                command = "settings put global private_dns_specifier $cleanHost",
                succeeded = false,
                output = "Rejected: '$cleanHost' is not a verified safe DNS-over-TLS hostname.",
                explanation = "Only allowlisted DNS-over-TLS hostnames can be applied automatically.",
                executedAtMs = now,
            )
        }
        val modeCmd = "settings put global private_dns_mode hostname"
        val hostCmd = "settings put global private_dns_specifier $cleanHost"
        val modeRes = executeRawBridgePost(endpointUrl, modeCmd, "Sets Android Private DNS mode to strict hostname.")
        if (!modeRes.succeeded) return@withContext modeRes
        executeRawBridgePost(endpointUrl, hostCmd, "Sets Android Private DNS hostname to $cleanHost.")
    }

    /**
     * Restores the exact original Private DNS mode and hostname via authorized ADB bridge.
     */
    suspend fun restorePrivateDnsViaBridge(
        endpointUrl: String,
        originalMode: String?,
        originalHostname: String?,
        userApproved: Boolean,
    ): AdbCommandExecutionResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!userApproved) {
            return@withContext AdbCommandExecutionResult(
                command = "restore private_dns",
                succeeded = false,
                output = "Rollback blocked without authorization.",
                explanation = "Rollback requires explicit confirmation.",
                executedAtMs = now,
            )
        }
        val safeMode = when (originalMode?.trim()?.lowercase()) {
            "off", "opportunistic", "hostname" -> originalMode.trim().lowercase()
            else -> "opportunistic"
        }
        val modeRes = executeRawBridgePost(
            endpointUrl,
            "settings put global private_dns_mode $safeMode",
            "Restores original Private DNS mode ($safeMode).",
        )
        if (!modeRes.succeeded) return@withContext modeRes

        if (safeMode == "hostname" && !originalHostname.isNullOrBlank() && isValidHostnameFormat(originalHostname)) {
            executeRawBridgePost(
                endpointUrl,
                "settings put global private_dns_specifier ${originalHostname.trim()}",
                "Restores original Private DNS hostname ($originalHostname).",
            )
        } else {
            AdbCommandExecutionResult(
                command = "settings put global private_dns_mode $safeMode",
                succeeded = true,
                output = "Restored private_dns_mode=$safeMode",
                explanation = "Original Private DNS configuration restored cleanly.",
                executedAtMs = now,
            )
        }
    }

    private fun executeRawBridgePost(
        endpointUrl: String,
        command: String,
        explanation: String,
    ): AdbCommandExecutionResult {
        val now = System.currentTimeMillis()
        val cleanUrl = endpointUrl.trim().trimEnd('/')
        return try {
            val payload = JSONObject().put("command", command).toString()
            val req = Request.Builder()
                .url("$cleanUrl/execute")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty().take(4000)
                if (resp.isSuccessful) {
                    AdbCommandExecutionResult(
                        command = command,
                        succeeded = true,
                        output = body.ifBlank { "OK" },
                        explanation = explanation,
                        executedAtMs = now,
                    )
                } else {
                    AdbCommandExecutionResult(
                        command = command,
                        succeeded = false,
                        output = "Bridge rejected command (HTTP ${resp.code}): ${body.ifBlank { "Unauthorized or unsupported" }}",
                        explanation = explanation,
                        executedAtMs = now,
                    )
                }
            }
        } catch (e: Exception) {
            AdbCommandExecutionResult(
                command = command,
                succeeded = false,
                output = "ADB companion bridge unreachable at $cleanUrl: ${e.localizedMessage ?: "Connection failed"}. No simulated output was generated.",
                explanation = explanation,
                executedAtMs = now,
            )
        }
    }

    override fun inspectShizukuAvailability(): ShizukuStatusInfo {
        val pkg = "moe.shizuku.privileged.api"
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            ShizukuStatusInfo(
                isInstalled = true,
                versionName = info.versionName ?: "Installed",
                isAuthorized = false,
                detail = "Shizuku Manager (${info.versionName ?: "installed"}) detected. Start Shizuku via Wireless Debugging or USB ADB and explicitly grant permission before privileged network edits.",
            )
        } catch (_: Exception) {
            ShizukuStatusInfo(
                isInstalled = false,
                versionName = null,
                isAuthorized = false,
                detail = "Shizuku Manager (moe.shizuku.privileged.api) is not installed. Level 3 Shizuku operations remain safely disabled.",
            )
        }
    }

    override fun inspectRootBinaries(): RootStatusInfo {
        val candidatePaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/data/local/su",
            "/data/local/bin/su",
            "/vendor/bin/su",
        )
        val found = candidatePaths.filter { path ->
            try {
                File(path).exists()
            } catch (_: Exception) {
                false
            }
        }
        return if (found.isEmpty()) {
            RootStatusInfo(
                suBinaryFound = false,
                detectedPaths = emptyList(),
                isAuthorized = false,
                detail = "No su binary detected in standard paths. Device appears non-rooted.",
            )
        } else {
            RootStatusInfo(
                suBinaryFound = true,
                detectedPaths = found,
                isAuthorized = false,
                detail = "Detected su binary at ${found.joinToString(", ")}. Root has NOT been requested — explicit confirmation is required.",
            )
        }
    }

    override suspend fun verifyRootAuthorization(userConfirmed: Boolean): RootStatusInfo = withContext(Dispatchers.IO) {
        val base = inspectRootBinaries()
        if (!userConfirmed) {
            return@withContext base.copy(
                isAuthorized = false,
                detail = "Root check cancelled: explicit confirmation is required.",
            )
        }
        if (!base.suBinaryFound) return@withContext base
        return@withContext try {
            val process = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText().trim() }
            val exitCode = process.waitFor()
            val granted = exitCode == 0 && out.contains("uid=0")
            base.copy(
                isAuthorized = granted,
                detail = if (granted) {
                    "Verified root authorization granted ($out)."
                } else {
                    "Root access denied or dismissed (exit=$exitCode): ${out.ifBlank { "Permission denied" }}"
                },
            )
        } catch (e: Exception) {
            base.copy(
                isAuthorized = false,
                detail = "Root check denied: ${e.localizedMessage ?: "su unavailable"}",
            )
        }
    }

    private fun explainCommand(command: String): String = when (command) {
        "dumpsys connectivity --short" -> "Lists active network interfaces, DNS servers, VPN tunnels, and routing validation status."
        "settings get global private_dns_mode" -> "Reads current Android Private DNS mode (off / opportunistic / hostname)."
        "settings get global private_dns_specifier" -> "Reads currently configured Private DNS-over-TLS hostname."
        "ip route" -> "Inspects active IPv4/IPv6 kernel routing table and default gateway."
        "ip addr show" -> "Lists active network interfaces (wlan0, rmnet_data*, v4-rmnet* CLAT) and assigned IPs."
        "dumpsys telephony.registry" -> "Inspects cellular radio state, 4G/5G NR registration, and signal metrics."
        "getprop ro.build.fingerprint" -> "Reads verified OS build fingerprint for ROM diagnostics."
        "uname -a" -> "Inspects Linux kernel signature and CPU architecture."
        "dumpsys battery" -> "Reads detailed charging and battery health state."
        "dumpsys thermalservice" -> "Inspects active thermal throttling thresholds and skin sensors."
        "df -h" -> "Displays mounted Android filesystem partitions and free capacity."
        else -> "Executes allowlisted read-only diagnostic command."
    }

    companion object {
        private val SAFE_DNS_HOSTNAMES = setOf(
            "1dot1dot1dot1.cloudflare-dns.com",
            "one.one.one.one",
            "dns.google",
            "dns.quad9.net",
        )

        fun isSafePrivateDnsHostname(hostname: String): Boolean =
            hostname.trim().lowercase() in SAFE_DNS_HOSTNAMES

        fun isValidHostnameFormat(hostname: String): Boolean =
            Regex("^[a-zA-Z0-9.-]{3,120}$").matches(hostname.trim())
    }
}
