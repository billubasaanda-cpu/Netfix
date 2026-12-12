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
 * Implements Level 2 (Authorized Wireless ADB Companion Bridge) and Level 3
 * (Shizuku & Root genuine detection). Never simulates a successful connection or privilege.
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
        "getprop ro.build.fingerprint",
        "uname -a",
        "dumpsys battery",
        "dumpsys thermalservice",
        "df -h",
        "dumpsys connectivity --short",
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
                        IllegalStateException("ADB bridge returned HTTP ${response.code}. Verify companion service token and status."),
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "No authorized ADB companion bridge responded at $cleanUrl (${e.localizedMessage ?: "connection refused"}). Start your PC/Termux ADB bridge and pair Wireless Debugging first.",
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

        val cleanUrl = endpointUrl.trim().trimEnd('/')
        val explanation = explainCommand(command)
        try {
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
                        output = body.ifBlank { "(empty output)" },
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
                output = "Companion bridge unreachable at $cleanUrl: ${e.localizedMessage ?: "Connection failed"}.\nNo simulated output was generated.",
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
                detail = "Shizuku Manager (${info.versionName ?: "installed"}) detected on device. Start Shizuku via Wireless Debugging and grant Nexus OS binder permission before running privileged operations.",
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
                detail = "No su binary detected in standard paths. Device appears non-rooted; Level 3 Root operations are unavailable.",
            )
        } else {
            RootStatusInfo(
                suBinaryFound = true,
                detectedPaths = found,
                isAuthorized = false,
                detail = "Detected su binary at ${found.joinToString(", ")}. Root access has NOT been requested yet — explicit confirmation is required to check Magisk/KernelSU grant.",
            )
        }
    }

    override suspend fun verifyRootAuthorization(userConfirmed: Boolean): RootStatusInfo = withContext(Dispatchers.IO) {
        val base = inspectRootBinaries()
        if (!userConfirmed) {
            return@withContext base.copy(
                isAuthorized = false,
                detail = "Root check cancelled: explicit user confirmation is required.",
            )
        }
        if (!base.suBinaryFound) {
            return@withContext base
        }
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
                    "Root access denied or prompt dismissed (exit=$exitCode): ${out.ifBlank { "Permission denied" }}"
                },
            )
        } catch (e: Exception) {
            base.copy(
                isAuthorized = false,
                detail = "Root privilege check denied: ${e.localizedMessage ?: "su unavailable"}",
            )
        }
    }

    private fun explainCommand(command: String): String = when (command) {
        "getprop ro.build.fingerprint" -> "Reads the complete verified OS build fingerprint for ROM & Play Integrity diagnostics."
        "uname -a" -> "Inspects full Linux kernel build string, compiler timestamp, and CPU architecture."
        "dumpsys battery" -> "Reads detailed charging current, cycle/health flags, and battery service state."
        "dumpsys thermalservice" -> "Inspects active Android thermal cooling devices, skin temperature sensors, and throttling thresholds."
        "df -h" -> "Displays mounted Android filesystem partitions (/data, /system, /vendor) and exact available space."
        "dumpsys connectivity --short" -> "Lists active network interfaces, DNS servers, VPN tunnels, and routing validation status."
        else -> "Executes allowlisted read-only Android diagnostic inspection."
    }
}
