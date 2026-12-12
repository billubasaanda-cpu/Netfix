package com.example.nexus.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import com.example.model.GameProfile
import com.example.model.NetworkScanSnapshot
import com.example.model.SystemSettingsTarget
import com.example.network.NetworkMonitor
import com.example.network.NetworkScanner
import com.example.nexus.model.DeepScanProgress
import com.example.nexus.model.DeepScanResult
import com.example.nexus.model.DeviceTelemetrySnapshot
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.InstalledGameInfo
import com.example.nexus.model.RepairCategory
import com.example.nexus.model.ScanModuleType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Multi-module Android System Diagnostic Engine.
 * Supports full-device scans and independent per-module scans across:
 * - SYSTEM (RAM, storage, battery, thermal, security patch)
 * - NETWORK (DNS, connectivity, latency, packet loss, stability)
 * - CUSTOM ROM (ROM detection, build properties, config access, kernel)
 * - GAMING (user-selected genuinely installed games only — never auto-adds games or touches game files)
 * - STORAGE (StatFs headroom, accessible app cache, scoped storage boundaries)
 */
class DeepSystemScanner(
    private val context: Context,
    private val telemetryCollector: SystemTelemetryCollector,
    private val networkScanner: NetworkScanner,
    private val networkMonitor: NetworkMonitor,
) {

    /**
     * Discovers genuinely installed games on this device using Android's standard
     * launcher intent query + ApplicationInfo.CATEGORY_GAME metadata.
     * Never pre-adds or hardcodes BGMI, Valorant, or any other title.
     */
    fun detectInstalledGames(): List<InstalledGameInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val seen = linkedSetOf<String>()
        val games = mutableListOf<InstalledGameInfo>()
        for (info in resolved) {
            val appInfo = info.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue

            val isGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appInfo.category == ApplicationInfo.CATEGORY_GAME
            } else {
                @Suppress("DEPRECATION")
                (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            }
            if (!isGame) continue

            val label = try {
                pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
            } catch (_: Exception) {
                pkg
            }
            val versionName = try {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                pkgInfo.versionName ?: "Installed"
            } catch (_: Exception) {
                "Installed"
            }

            games.add(
                InstalledGameInfo(
                    packageName = pkg,
                    displayName = label,
                    versionName = versionName,
                    targetSdk = appInfo.targetSdkVersion,
                    isCategoryGame = true,
                ),
            )
        }
        return games.sortedBy { it.displayName.lowercase(Locale.US) }
    }

    suspend fun runFullDeepScan(
        selectedGamePackage: String? = null,
        onProgress: (DeepScanProgress) -> Unit,
    ): DeepScanResult = withContext(Dispatchers.IO) {
        val completed = mutableListOf<ScanModuleType>()
        val findings = mutableListOf<DiagnosticFinding>()

        // 1. SYSTEM
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.ANDROID_SYSTEM,
                completedModules = completed.toList(),
                progressFraction = 0.10f,
                logLine = "Inspecting memory, battery, thermal status, and Android security level...",
            ),
        )
        val telemetry = telemetryCollector.collectTelemetry()
        findings.addAll(analyzeAndroidSystem(telemetry))
        completed.add(ScanModuleType.ANDROID_SYSTEM)

        // 2. NETWORK
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.NETWORK,
                completedModules = completed.toList(),
                progressFraction = 0.30f,
                logLine = "Running DNS resolution, TCP RTT latency, jitter, and packet loss tests...",
            ),
        )
        val networkSnapshot = runNetworkProbe { netProg ->
            val scaled = 0.30f + (netProg.progressFraction * 0.25f)
            onProgress(
                DeepScanProgress(
                    currentModule = ScanModuleType.NETWORK,
                    completedModules = completed.toList(),
                    progressFraction = scaled.coerceIn(0.30f, 0.55f),
                    logLine = netProg.liveLogLine,
                ),
            )
        }
        findings.addAll(analyzeNetwork(telemetry, networkSnapshot))
        completed.add(ScanModuleType.NETWORK)

        // 3. CUSTOM ROM
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.CUSTOM_ROM,
                completedModules = completed.toList(),
                progressFraction = 0.65f,
                logLine = "Auditing ${telemetry.customRomName} build properties, kernel, and config permissions...",
            ),
        )
        findings.addAll(analyzeCustomRom(telemetry))
        completed.add(ScanModuleType.CUSTOM_ROM)

        // 4. GAMING
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.GAMING,
                completedModules = completed.toList(),
                progressFraction = 0.80f,
                logLine = "Checking thermal headroom, RAM pressure, network stability, and selected game compatibility...",
            ),
        )
        val installedGames = detectInstalledGames()
        val selectedGame = installedGames.firstOrNull { it.packageName == selectedGamePackage }
        findings.addAll(analyzeGamingReadiness(telemetry, networkSnapshot, installedGames, selectedGame))
        completed.add(ScanModuleType.GAMING)

        // 5. STORAGE
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.STORAGE,
                completedModules = completed.toList(),
                progressFraction = 0.92f,
                logLine = "Measuring internal storage headroom and accessible app cache...",
            ),
        )
        val reclaimableCacheBytes = calculateAppCacheBytes()
        findings.addAll(analyzeStorage(telemetry, reclaimableCacheBytes))
        completed.add(ScanModuleType.STORAGE)

        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.STORAGE,
                completedModules = completed.toList(),
                progressFraction = 1f,
                logLine = "Scan complete. Computed deterministic health score from verified evidence.",
            ),
        )

        buildResult(
            telemetry = telemetry,
            networkSnapshot = networkSnapshot,
            findings = findings,
            installedGames = installedGames,
            reclaimableCacheBytes = reclaimableCacheBytes,
            selectedGamePackage = selectedGame?.packageName,
        )
    }

    /**
     * Independently inspects a single diagnostic module and merges its fresh evidence
     * into the current scan result without inventing unrelated module metrics.
     */
    suspend fun runModuleScan(
        module: ScanModuleType,
        selectedGamePackage: String? = null,
        previousResult: DeepScanResult? = null,
        onProgress: (DeepScanProgress) -> Unit,
    ): DeepScanResult = withContext(Dispatchers.IO) {
        onProgress(
            DeepScanProgress(
                currentModule = module,
                completedModules = emptyList(),
                progressFraction = 0.25f,
                logLine = "Running independent ${module.label} inspection...",
            ),
        )

        val telemetry = telemetryCollector.collectTelemetry()
        var networkSnapshot = previousResult?.networkSnapshot
        var installedGames = previousResult?.installedGames ?: detectInstalledGames()
        var cacheBytes = previousResult?.reclaimableAppCacheBytes ?: calculateAppCacheBytes()

        val moduleFindings = when (module) {
            ScanModuleType.ANDROID_SYSTEM -> analyzeAndroidSystem(telemetry)
            ScanModuleType.CUSTOM_ROM -> analyzeCustomRom(telemetry)
            ScanModuleType.NETWORK -> {
                networkSnapshot = runNetworkProbe { netProg ->
                    onProgress(
                        DeepScanProgress(
                            currentModule = ScanModuleType.NETWORK,
                            completedModules = emptyList(),
                            progressFraction = (0.25f + netProg.progressFraction * 0.65f).coerceIn(0.25f, 0.90f),
                            logLine = netProg.liveLogLine,
                        ),
                    )
                }
                analyzeNetwork(telemetry, networkSnapshot)
            }
            ScanModuleType.GAMING -> {
                installedGames = detectInstalledGames()
                if (networkSnapshot == null && telemetry.networkConnected) {
                    networkSnapshot = runNetworkProbe {}
                }
                val selectedGame = installedGames.firstOrNull { it.packageName == selectedGamePackage }
                analyzeGamingReadiness(telemetry, networkSnapshot, installedGames, selectedGame)
            }
            ScanModuleType.STORAGE -> {
                cacheBytes = calculateAppCacheBytes()
                analyzeStorage(telemetry, cacheBytes)
            }
        }

        onProgress(
            DeepScanProgress(
                currentModule = module,
                completedModules = listOf(module),
                progressFraction = 1f,
                logLine = "${module.label} inspection completed.",
            ),
        )

        val retainedFindings = previousResult?.findings
            ?.filterNot { it.module == module }
            .orEmpty()

        val combined = retainedFindings + moduleFindings

        buildResult(
            telemetry = telemetry,
            networkSnapshot = networkSnapshot,
            findings = combined,
            installedGames = installedGames,
            reclaimableCacheBytes = cacheBytes,
            selectedGamePackage = selectedGamePackage,
        )
    }

    private suspend fun runNetworkProbe(
        onProgress: (com.example.model.ScanProgress) -> Unit,
    ): NetworkScanSnapshot? {
        return try {
            networkScanner.runCompleteScan(
                activeGame = GameProfile.GENERAL,
                onProgress = onProgress,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun buildResult(
        telemetry: DeviceTelemetrySnapshot,
        networkSnapshot: NetworkScanSnapshot?,
        findings: List<DiagnosticFinding>,
        installedGames: List<InstalledGameInfo>,
        reclaimableCacheBytes: Long,
        selectedGamePackage: String?,
    ): DeepScanResult {
        val sortedFindings = findings.sortedBy { it.status.sortOrder }
        val healthScore = calculateEvidenceHealthScore(sortedFindings)
        val basis = "${sortedFindings.count { it.status == DiagnosticStatus.HEALTHY }} healthy · " +
            "${sortedFindings.count { it.status == DiagnosticStatus.WARNING }} warning · " +
            "${sortedFindings.count { it.status == DiagnosticStatus.CRITICAL }} critical"
        return DeepScanResult(
            timestampMs = System.currentTimeMillis(),
            deviceSnapshot = telemetry.copy(
                livePingMs = networkSnapshot?.coreLatencyStats?.avgPingMs ?: telemetry.livePingMs,
                computedHealthScore = healthScore,
                healthScoreBasis = basis,
            ),
            networkSnapshot = networkSnapshot,
            findings = sortedFindings,
            healthScore = healthScore,
            installedGames = installedGames,
            reclaimableAppCacheBytes = reclaimableCacheBytes,
            inspectedGamePackage = selectedGamePackage,
        )
    }

    private fun analyzeAndroidSystem(t: DeviceTelemetrySnapshot): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()

        // 1. RAM Pressure
        val freeRamMb = t.availRamBytes / (1024L * 1024L)
        val totalRamMb = t.totalRamBytes / (1024L * 1024L)
        val ramPct = (t.ramUsageFraction * 100f).toInt()
        val ramStatus = when {
            t.totalRamBytes == 0L -> DiagnosticStatus.UNABLE_TO_INSPECT
            t.isLowMemory || ramPct >= 92 -> DiagnosticStatus.CRITICAL
            ramPct >= 82 -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        list.add(
            DiagnosticFinding(
                id = "sys_ram_pressure",
                module = ScanModuleType.ANDROID_SYSTEM,
                category = RepairCategory.ANDROID_CONFIG,
                title = when (ramStatus) {
                    DiagnosticStatus.CRITICAL -> "Critical Memory Pressure ($ramPct% Used)"
                    DiagnosticStatus.WARNING -> "Elevated RAM Usage ($ramPct% Used)"
                    DiagnosticStatus.HEALTHY -> "Memory Headroom Nominal ($ramPct% Used)"
                    DiagnosticStatus.UNABLE_TO_INSPECT -> "RAM Telemetry Unavailable"
                },
                status = ramStatus,
                technicalExplanation = "ActivityManager reports $freeRamMb MB available of $totalRamMb MB total RAM (lowMemory=${t.isLowMemory}).",
                evidence = "Available: $freeRamMb MB / Total: $totalRamMb MB ($ramPct% used)",
                possibleCause = if (ramStatus == DiagnosticStatus.HEALTHY) "Background memory allocation is balanced." else "Persistent background services or heavy foreground tasks reducing available memory.",
                recommendedFix = if (ramStatus == DiagnosticStatus.HEALTHY) "No action required." else "Review running services in Developer Options or restrict unused background apps in Settings.",
                repairActionId = if (ramStatus == DiagnosticStatus.WARNING || ramStatus == DiagnosticStatus.CRITICAL) "open_dev_or_apps" else null,
                repairButtonLabel = if (ramStatus == DiagnosticStatus.WARNING || ramStatus == DiagnosticStatus.CRITICAL) "Inspect Data & Apps" else null,
                settingsTarget = if (ramStatus == DiagnosticStatus.WARNING || ramStatus == DiagnosticStatus.CRITICAL) SystemSettingsTarget.DATA_USAGE else null,
            ),
        )

        // 2. Battery Health & Temperature
        val temp = t.batteryTempC
        val batStatus = when {
            temp == null && t.batteryPercent == null -> DiagnosticStatus.UNABLE_TO_INSPECT
            t.batteryHealthLabel in setOf("Overheat", "Dead", "Over Voltage", "Failure Detected") -> DiagnosticStatus.CRITICAL
            temp != null && temp >= 45f -> DiagnosticStatus.CRITICAL
            temp != null && temp >= 40f -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        list.add(
            DiagnosticFinding(
                id = "sys_battery_health",
                module = ScanModuleType.ANDROID_SYSTEM,
                category = RepairCategory.BATTERY,
                title = when (batStatus) {
                    DiagnosticStatus.CRITICAL -> "Battery Thermal or Health Alert"
                    DiagnosticStatus.WARNING -> "Elevated Battery Temperature (${String.format(Locale.US, "%.1f", temp ?: 0f)}°C)"
                    DiagnosticStatus.HEALTHY -> "Battery Health Nominal (${t.batteryHealthLabel})"
                    DiagnosticStatus.UNABLE_TO_INSPECT -> "Battery Sensor Unavailable"
                },
                status = batStatus,
                technicalExplanation = "BatteryManager reports health=${t.batteryHealthLabel}, status=${t.batteryStatusLabel}, level=${t.batteryPercent ?: "--"}%, voltage=${t.batteryVoltageMv ?: "--"} mV.",
                evidence = "Health: ${t.batteryHealthLabel} · Temp: ${temp?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"} · Level: ${t.batteryPercent ?: "--"}%",
                possibleCause = if (batStatus == DiagnosticStatus.HEALTHY) "Battery pack temperature and health flags are within safe bounds." else "Charging during heavy load, high ambient temperature, or sustained wakelocks.",
                recommendedFix = if (batStatus == DiagnosticStatus.HEALTHY) "No action required." else "Pause heavy load while charging and review high-drain apps in Android Battery Settings.",
                repairActionId = if (batStatus != DiagnosticStatus.HEALTHY && batStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "open_battery_settings" else null,
                repairButtonLabel = if (batStatus != DiagnosticStatus.HEALTHY && batStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "Open Battery Settings" else null,
                settingsTarget = if (batStatus != DiagnosticStatus.HEALTHY && batStatus != DiagnosticStatus.UNABLE_TO_INSPECT) SystemSettingsTarget.BATTERY_SETTINGS else null,
            ),
        )

        // 3. Thermal Status
        val thermalStatus = when {
            t.thermalStatusCode < 0 -> DiagnosticStatus.UNABLE_TO_INSPECT
            t.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE -> DiagnosticStatus.CRITICAL
            t.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        list.add(
            DiagnosticFinding(
                id = "sys_thermal_state",
                module = ScanModuleType.ANDROID_SYSTEM,
                category = RepairCategory.THERMAL,
                title = "Thermal State: ${t.thermalStatusLabel}",
                status = thermalStatus,
                technicalExplanation = "PowerManager thermal service reports severity code ${t.thermalStatusCode} (${t.thermalStatusLabel}).",
                evidence = "Thermal API: ${t.thermalStatusLabel}" + (t.thermalHeadroom?.let { " · Headroom: ${String.format(Locale.US, "%.2f", it)}" } ?: ""),
                possibleCause = if (thermalStatus == DiagnosticStatus.HEALTHY) "No active thermal mitigation." else "Sustained CPU/GPU/modem heat triggering Android thermal throttling.",
                recommendedFix = if (thermalStatus == DiagnosticStatus.HEALTHY) "No thermal action needed." else "Reduce display brightness, pause background downloads, and allow the chassis to cool.",
                repairActionId = if (thermalStatus == DiagnosticStatus.WARNING || thermalStatus == DiagnosticStatus.CRITICAL) "open_battery_thermal" else null,
                repairButtonLabel = if (thermalStatus == DiagnosticStatus.WARNING || thermalStatus == DiagnosticStatus.CRITICAL) "Inspect Battery Usage" else null,
                settingsTarget = if (thermalStatus == DiagnosticStatus.WARNING || thermalStatus == DiagnosticStatus.CRITICAL) SystemSettingsTarget.BATTERY_SETTINGS else null,
            ),
        )

        // 4. Device Compatibility & Security Patch
        val patchAgeDays = parseSecurityPatchAgeDays(t.securityPatch)
        val patchStatus = when {
            patchAgeDays == null -> DiagnosticStatus.UNABLE_TO_INSPECT
            patchAgeDays > 365 -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        list.add(
            DiagnosticFinding(
                id = "sys_security_patch",
                module = ScanModuleType.ANDROID_SYSTEM,
                category = RepairCategory.APP_COMPATIBILITY,
                title = if (patchStatus == DiagnosticStatus.WARNING) "Outdated Security Patch (${t.securityPatch})" else "OS & Security Patch (${t.securityPatch})",
                status = patchStatus,
                technicalExplanation = "Running ${t.androidVersion} (API ${t.sdkInt}) on ${t.cpuAbis} with security patch ${t.securityPatch}.",
                evidence = "SDK ${t.sdkInt} · ABI: ${t.cpuAbis} · Patch: ${t.securityPatch}" + (patchAgeDays?.let { " (~$it days)" } ?: ""),
                possibleCause = if (patchStatus == DiagnosticStatus.WARNING) "Firmware or custom ROM security bulletin is over 12 months old." else "System platform and security patch level are current.",
                recommendedFix = if (patchStatus == DiagnosticStatus.WARNING) "Check your OEM or ROM maintainer for newer signed OTA builds." else "No action required.",
                repairActionId = if (patchStatus == DiagnosticStatus.WARNING) "open_device_info" else null,
                repairButtonLabel = if (patchStatus == DiagnosticStatus.WARNING) "Open System Info" else null,
                settingsTarget = if (patchStatus == DiagnosticStatus.WARNING) SystemSettingsTarget.DEVICE_INFO else null,
            ),
        )

        return list
    }

    private fun analyzeCustomRom(t: DeviceTelemetrySnapshot): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()

        val isNonRelease = t.buildType.equals("eng", ignoreCase = true) ||
            t.buildTags.contains("test-keys", ignoreCase = true)
        val romStatus = if (isNonRelease) DiagnosticStatus.WARNING else DiagnosticStatus.HEALTHY
        list.add(
            DiagnosticFinding(
                id = "rom_build_identity",
                module = ScanModuleType.CUSTOM_ROM,
                category = RepairCategory.CUSTOM_ROM,
                title = "${t.customRomName} Build Profile",
                status = romStatus,
                technicalExplanation = "Detected OS '${t.customRomName}' (${t.customRomBuild}), type=${t.buildType}, tags=${t.buildTags}. Custom ROMs such as crDroid, LineageOS, and PixelOS are valid environments; only test-keys or eng flags typically affect integrity checks.",
                evidence = "ROM: ${t.customRomName} · Type: ${t.buildType} · Tags: ${t.buildTags} · AVB: ${t.verifiedBootState ?: "Not exposed"}",
                possibleCause = if (isNonRelease) "Build signed with test-keys or compiled as engineering build." else "Standard release-keys or clean custom ROM build metadata.",
                recommendedFix = if (isNonRelease) "Verify if an official signed release build is published by your ROM maintainer." else "No build profile repair needed.",
            ),
        )

        list.add(
            DiagnosticFinding(
                id = "rom_kernel_inspect",
                module = ScanModuleType.CUSTOM_ROM,
                category = RepairCategory.CUSTOM_ROM,
                title = if (t.kernelAccessible) "Kernel Metadata Accessible" else "Kernel /proc/version Restricted",
                status = if (t.kernelAccessible) DiagnosticStatus.HEALTHY else DiagnosticStatus.UNABLE_TO_INSPECT,
                technicalExplanation = if (t.kernelAccessible) "Read kernel version string from Android runtime / procfs." else "SELinux restricted direct access to /proc/version in standard app mode.",
                evidence = t.kernelVersion,
                possibleCause = if (t.kernelAccessible) "Read-only kernel signature exposed normally." else "Android SELinux sandboxing restricts raw procfs nodes.",
                recommendedFix = if (t.kernelAccessible) "No action required." else "Use the authorized ADB bridge (`uname -a`) in Lab & Access to inspect full kernel metadata.",
                requiresAdvancedPermission = !t.kernelAccessible,
                advancedPermissionNote = if (!t.kernelAccessible) "Requires Level 2 ADB or Level 3 Shizuku/Root" else null,
            ),
        )

        val configPaths = listOf("/system/build.prop", "/vendor/build.prop", "/product/build.prop", "/system/etc/hosts")
        val readablePaths = configPaths.filter { path ->
            try {
                File(path).canRead()
            } catch (_: Exception) {
                false
            }
        }
        val syntaxIssueCount = readablePaths.sumOf { path ->
            try {
                val lines = File(path).readLines()
                RomConfigManager.inspectConfigFileSyntax(path, lines).size
            } catch (_: Exception) {
                0
            }
        }
        val configStatus = when {
            syntaxIssueCount > 0 -> DiagnosticStatus.WARNING
            readablePaths.isNotEmpty() -> DiagnosticStatus.HEALTHY
            else -> DiagnosticStatus.UNABLE_TO_INSPECT
        }
        list.add(
            DiagnosticFinding(
                id = "rom_config_access",
                module = ScanModuleType.CUSTOM_ROM,
                category = RepairCategory.CUSTOM_ROM,
                title = when {
                    syntaxIssueCount > 0 -> "Config Syntax Anomalies ($syntaxIssueCount detected)"
                    readablePaths.isNotEmpty() -> "ROM Config Files Inspected (${readablePaths.size}/${configPaths.size} readable)"
                    else -> "System Config Files Protected (SELinux)"
                },
                status = configStatus,
                technicalExplanation = "Inspected readable system configuration files for malformed entries or duplicate keys. Protected partitions are never modified without explicit authorization.",
                evidence = "Readable: ${readablePaths.size}/${configPaths.size} · Syntax issues found: $syntaxIssueCount",
                possibleCause = if (syntaxIssueCount > 0) "Manual build.prop edits or overlapping overlay entries." else "Android Verified Boot & SELinux govern read/write permissions on system partitions.",
                recommendedFix = "Open the Config tab to inspect actual file contents, compare safe references, and create a local JSON backup.",
                requiresAdvancedPermission = readablePaths.isEmpty(),
                advancedPermissionNote = "Direct modification of protected files requires authorized ADB or Root privileges",
            ),
        )

        return list
    }

    private fun analyzeNetwork(
        t: DeviceTelemetrySnapshot,
        net: NetworkScanSnapshot?,
    ): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()

        if (!t.networkConnected || net == null) {
            list.add(
                DiagnosticFinding(
                    id = "net_offline",
                    module = ScanModuleType.NETWORK,
                    category = RepairCategory.NETWORK,
                    title = "No Validated Internet Connection",
                    status = DiagnosticStatus.CRITICAL,
                    technicalExplanation = "ConnectivityManager reports no active validated network transport.",
                    evidence = "Transport: ${t.networkTransportLabel} · Validated: ${t.networkValidated}",
                    possibleCause = "Wi-Fi disconnected, mobile data disabled, Airplane Mode enabled, or captive portal login pending.",
                    recommendedFix = "Open Android Internet Panel to reconnect Wi-Fi or mobile data.",
                    repairActionId = "open_internet_panel",
                    repairButtonLabel = "Open Internet Panel",
                    settingsTarget = SystemSettingsTarget.INTERNET_PANEL,
                ),
            )
            return list
        }

        val sysDns = net.systemDnsResolveMs
        val bestDns = net.recommendedDns
        val dnsStatus = when {
            !net.systemDnsResolvedOk || sysDns == null -> DiagnosticStatus.CRITICAL
            sysDns > 120 -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        list.add(
            DiagnosticFinding(
                id = "net_dns_resolution",
                module = ScanModuleType.NETWORK,
                category = RepairCategory.DNS,
                title = when (dnsStatus) {
                    DiagnosticStatus.CRITICAL -> "System DNS Resolution Failing"
                    DiagnosticStatus.WARNING -> "Slow DNS Resolution ($sysDns ms)"
                    else -> "DNS Resolution Healthy ($sysDns ms)"
                },
                status = dnsStatus,
                technicalExplanation = "Measured live system DNS resolution against Cloudflare (1.1.1.1), Google (8.8.8.8), and Quad9 (9.9.9.9). Active Private DNS: ${t.privateDnsHost ?: "Automatic/Off"}.",
                evidence = "System DNS: ${sysDns?.let { "$it ms" } ?: "FAILED"} · Servers: ${t.activeDnsServers.take(2).joinToString(", ").ifBlank { "System default" }}" +
                    (bestDns?.let { " · Fastest: ${it.providerName} (${it.latencyMs} ms)" } ?: ""),
                possibleCause = if (dnsStatus == DiagnosticStatus.HEALTHY) "DNS queries resolve without delay." else "Slow ISP resolver or misconfigured Private DNS hostname.",
                recommendedFix = if (dnsStatus == DiagnosticStatus.HEALTHY) "No DNS change needed." else "Configure Android Private DNS to ${bestDns?.privateDnsHostname ?: "one.one.one.one"} in Network Settings.",
                repairActionId = if (dnsStatus != DiagnosticStatus.HEALTHY) "repair_dns_guided" else null,
                repairButtonLabel = if (dnsStatus != DiagnosticStatus.HEALTHY) "Configure Private DNS" else null,
                settingsTarget = if (dnsStatus != DiagnosticStatus.HEALTHY) SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK else null,
                clipboardValue = if (dnsStatus != DiagnosticStatus.HEALTHY) (bestDns?.privateDnsHostname ?: "one.one.one.one") else null,
            ),
        )

        val avgPing = net.coreLatencyStats.avgPingMs
        val jitter = net.coreLatencyStats.jitterMs
        val loss = net.coreLatencyStats.packetLossPercent
        val latStatus = when {
            avgPing == null || loss >= 15 -> DiagnosticStatus.CRITICAL
            loss >= 4 || avgPing > 120 || (jitter != null && jitter > 25) -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }
        list.add(
            DiagnosticFinding(
                id = "net_latency_stability",
                module = ScanModuleType.NETWORK,
                category = RepairCategory.NETWORK,
                title = when (latStatus) {
                    DiagnosticStatus.CRITICAL -> "Severe Latency or Packet Loss ($loss% loss)"
                    DiagnosticStatus.WARNING -> "Elevated Latency or Jitter (${avgPing ?: "--"} ms / ${jitter ?: "--"} ms jitter)"
                    else -> "Connection Stability Nominal ($avgPing ms · $loss% loss)"
                },
                status = latStatus,
                technicalExplanation = "Multi-sample TCP RTT benchmark over ${net.interfaceInfo.transportLabel} (VPN active: ${net.interfaceInfo.isVpnActive}).",
                evidence = "Avg: ${avgPing ?: "--"} ms · Jitter: ${jitter ?: "--"} ms · Loss: $loss% · Dual-Stack Mismatch: ${net.routingInfo.hasDualStackMismatch}",
                possibleCause = if (latStatus == DiagnosticStatus.HEALTHY) "Stable routing path and low variance." else "Weak Wi-Fi/cellular signal, congested upstream hop, or VPN tunnel overhead.",
                recommendedFix = if (latStatus == DiagnosticStatus.HEALTHY) "No repair required." else "Rebind app sockets and clear stale connection pools, or verify Wi-Fi/mobile radio settings.",
                repairActionId = if (latStatus != DiagnosticStatus.HEALTHY) "repair_rebind_sockets" else null,
                repairButtonLabel = if (latStatus != DiagnosticStatus.HEALTHY) "Reset Sockets & Rebind" else null,
            ),
        )

        return list
    }

    private fun analyzeGamingReadiness(
        t: DeviceTelemetrySnapshot,
        net: NetworkScanSnapshot?,
        installedGames: List<InstalledGameInfo>,
        selectedGame: InstalledGameInfo?,
    ): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()
        val freeRamMb = t.availRamBytes / (1024L * 1024L)
        val ping = net?.coreLatencyStats?.avgPingMs
        val jitter = net?.coreLatencyStats?.jitterMs
        val loss = net?.coreLatencyStats?.packetLossPercent ?: 0
        val bgKbps = net?.backgroundTraffic?.competingBackgroundKbps ?: 0.0

        val bottlenecks = mutableListOf<String>()
        if (t.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE || (t.batteryTempC ?: 0f) >= 40f) {
            bottlenecks.add("thermal load (${t.thermalStatusLabel})")
        }
        if (t.totalRamBytes > 0L && freeRamMb < 1200L) {
            bottlenecks.add("low available RAM ($freeRamMb MB)")
        }
        if (loss >= 4 || (ping != null && ping > 110) || (jitter != null && jitter > 25)) {
            bottlenecks.add("network instability (${ping ?: "--"} ms, $loss% loss)")
        }
        if (bgKbps > 200.0) {
            bottlenecks.add("background throughput (${bgKbps.toInt()} KB/s)")
        }
        if (t.vpnActive) {
            bottlenecks.add("active VPN tunnel (may add latency)")
        }

        val status = when {
            bottlenecks.size >= 2 || loss >= 15 || t.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE -> DiagnosticStatus.CRITICAL
            bottlenecks.isNotEmpty() -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }

        val scopeLabel = if (selectedGame != null) {
            "Selected game: ${selectedGame.displayName} (v${selectedGame.versionName}, targetSdk ${selectedGame.targetSdk})."
        } else if (installedGames.isEmpty()) {
            "Device-level gaming check (0 games tagged CATEGORY_GAME detected on device)."
        } else {
            "Device-level gaming check (${installedGames.size} installed game(s) available for user selection)."
        }

        list.add(
            DiagnosticFinding(
                id = "gaming_readiness",
                module = ScanModuleType.GAMING,
                category = if (t.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE) RepairCategory.THERMAL else RepairCategory.NETWORK,
                title = when (status) {
                    DiagnosticStatus.CRITICAL -> "Gaming Bottlenecks Detected"
                    DiagnosticStatus.WARNING -> "Gaming Advisory: ${bottlenecks.firstOrNull() ?: "Check Conditions"}"
                    else -> if (selectedGame != null) "${selectedGame.displayName}: Environment Ready" else "Device Gaming Readiness Nominal"
                },
                status = status,
                technicalExplanation = "$scopeLabel Audited thermal state, free RAM ($freeRamMb MB), competing background traffic (${bgKbps.toInt()} KB/s), and network RTT (${ping ?: "--"} ms). Nexus OS never modifies game memory, files, or anti-cheat systems.",
                evidence = if (bottlenecks.isEmpty()) {
                    "Thermal: ${t.thermalStatusLabel} · Free RAM: $freeRamMb MB · RTT: ${ping ?: "--"} ms · Loss: $loss%"
                } else {
                    "Bottlenecks: ${bottlenecks.joinToString(" · ")}"
                },
                possibleCause = if (bottlenecks.isEmpty()) "Thermal, memory, and network conditions are stable." else "Thermal throttling, competing background transfers, low free RAM, or VPN overhead.",
                recommendedFix = if (bottlenecks.isEmpty()) "No adjustments required." else "Pause background downloads, review VPN routing (VPNs do not automatically lower ping), and allow device cooling.",
                repairActionId = if (t.vpnActive) "open_vpn_settings" else if (bgKbps > 200.0) "open_data_usage" else null,
                repairButtonLabel = if (t.vpnActive) "Open VPN Settings" else if (bgKbps > 200.0) "Inspect Data Usage" else null,
                settingsTarget = if (t.vpnActive) SystemSettingsTarget.VPN_SETTINGS else if (bgKbps > 200.0) SystemSettingsTarget.DATA_USAGE else null,
            ),
        )

        if (selectedGame != null && selectedGame.targetSdk > 0) {
            val compatStatus = if (selectedGame.targetSdk < 28) DiagnosticStatus.WARNING else DiagnosticStatus.HEALTHY
            list.add(
                DiagnosticFinding(
                    id = "gaming_selected_compat",
                    module = ScanModuleType.GAMING,
                    category = RepairCategory.APP_COMPATIBILITY,
                    title = "${selectedGame.displayName} Compatibility Check",
                    status = compatStatus,
                    technicalExplanation = "Inspected package metadata for ${selectedGame.packageName} without modifying files or runtime memory. Target SDK ${selectedGame.targetSdk} on Android ${t.androidVersion} (API ${t.sdkInt}, ABIs: ${t.cpuAbis}).",
                    evidence = "Package: ${selectedGame.packageName} · Version: ${selectedGame.versionName} · targetSdk: ${selectedGame.targetSdk}",
                    possibleCause = if (compatStatus == DiagnosticStatus.WARNING) "Older target SDK may trigger legacy compatibility shims on newer Android versions." else "Target API level is aligned with modern Android runtime behavior.",
                    recommendedFix = if (compatStatus == DiagnosticStatus.WARNING) "Check Play Store or publisher for a newer update." else "No compatibility issues detected.",
                ),
            )
        }

        return list
    }

    private fun analyzeStorage(
        t: DeviceTelemetrySnapshot,
        appCacheBytes: Long,
    ): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()
        val freeGb = t.availStorageBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = t.totalStorageBytes / (1024.0 * 1024.0 * 1024.0)
        val freePct = if (t.totalStorageBytes > 0L) ((t.availStorageBytes * 100L) / t.totalStorageBytes).toInt() else -1

        val storageStatus = when {
            freePct < 0 -> DiagnosticStatus.UNABLE_TO_INSPECT
            freePct < 10 -> DiagnosticStatus.CRITICAL
            freePct < 20 -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }

        list.add(
            DiagnosticFinding(
                id = "storage_pressure",
                module = ScanModuleType.STORAGE,
                category = RepairCategory.STORAGE,
                title = when (storageStatus) {
                    DiagnosticStatus.CRITICAL -> "Critical Storage Pressure ($freePct% Free)"
                    DiagnosticStatus.WARNING -> "Low Storage Headroom ($freePct% Free)"
                    DiagnosticStatus.HEALTHY -> "Internal Storage Nominal ($freePct% Free)"
                    DiagnosticStatus.UNABLE_TO_INSPECT -> "Storage Stats Unavailable"
                },
                status = storageStatus,
                technicalExplanation = "StatFs measured ${String.format(Locale.US, "%.2f", freeGb)} GB free out of ${String.format(Locale.US, "%.2f", totalGb)} GB total internal storage.",
                evidence = "Free: ${String.format(Locale.US, "%.2f", freeGb)} GB / Total: ${String.format(Locale.US, "%.2f", totalGb)} GB ($freePct% free)",
                possibleCause = if (storageStatus == DiagnosticStatus.HEALTHY) "Adequate free flash blocks for normal I/O." else "Large media archives, game packages, or cached app data.",
                recommendedFix = if (storageStatus == DiagnosticStatus.HEALTHY) "No cleanup required." else "Open Android Storage Manager to review large files and caches safely.",
                repairActionId = if (storageStatus != DiagnosticStatus.HEALTHY && storageStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "open_storage_settings" else null,
                repairButtonLabel = if (storageStatus != DiagnosticStatus.HEALTHY && storageStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "Open Storage Settings" else null,
                settingsTarget = if (storageStatus != DiagnosticStatus.HEALTHY && storageStatus != DiagnosticStatus.UNABLE_TO_INSPECT) SystemSettingsTarget.STORAGE_SETTINGS else null,
            ),
        )

        val cacheKb = appCacheBytes / 1024L
        list.add(
            DiagnosticFinding(
                id = "storage_app_cache",
                module = ScanModuleType.STORAGE,
                category = RepairCategory.STORAGE,
                title = "App Diagnostic Cache ($cacheKb KB)",
                status = if (appCacheBytes > 25L * 1024L * 1024L) DiagnosticStatus.WARNING else DiagnosticStatus.HEALTHY,
                technicalExplanation = "Measured accessible cache inside Nexus OS sandbox. Other apps' private /data caches are protected by Android scoped storage.",
                evidence = "Nexus OS cache: $cacheKb KB · Third-party caches: Sandboxed by Android",
                possibleCause = "Temporary HTTP responses and diagnostic buffers.",
                recommendedFix = if (cacheKb > 0L) "Clear Nexus OS temporary cache safely, or open Android Storage Settings for system-wide cleanup." else "Cache is already minimal.",
                repairActionId = if (cacheKb > 0L) "clear_app_cache" else "open_storage_settings",
                repairButtonLabel = if (cacheKb > 0L) "Clear App Cache" else "Open Storage Settings",
                settingsTarget = if (cacheKb <= 0L) SystemSettingsTarget.STORAGE_SETTINGS else null,
            ),
        )

        list.add(
            DiagnosticFinding(
                id = "storage_third_party_sandbox",
                module = ScanModuleType.STORAGE,
                category = RepairCategory.STORAGE,
                title = "Scoped Storage Boundary",
                status = DiagnosticStatus.UNABLE_TO_INSPECT,
                technicalExplanation = "Android API ${Build.VERSION.SDK_INT} isolates other apps' private directories and personal files. Nexus OS follows least-privilege privacy and never requests broad storage permissions.",
                evidence = "Scoped Storage Active (API ${Build.VERSION.SDK_INT})",
                possibleCause = "Standard Android security sandboxing.",
                recommendedFix = "Use Android's native Storage Settings to review large files or clear third-party caches.",
                repairActionId = "open_storage_settings",
                repairButtonLabel = "Open System Storage",
                settingsTarget = SystemSettingsTarget.STORAGE_SETTINGS,
            ),
        )

        return list
    }

    private fun calculateAppCacheBytes(): Long {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            return try {
                dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            } catch (_: Exception) {
                0L
            }
        }
        return dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
    }

    private fun parseSecurityPatchAgeDays(patch: String): Long? {
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = fmt.parse(patch) ?: return null
            val diffMs = Date().time - date.time
            (diffMs / (1000L * 60L * 60L * 24L)).coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        /**
         * Deterministic, evidence-only health score derived strictly from inspected findings.
         * Never generates random percentages or penalizes UNABLE_TO_INSPECT sandboxed items.
         */
        fun calculateEvidenceHealthScore(findings: List<DiagnosticFinding>): Int {
            val inspected = findings.filter { it.status != DiagnosticStatus.UNABLE_TO_INSPECT }
            if (inspected.isEmpty()) return 50
            var score = 100
            inspected.forEach { finding ->
                when (finding.status) {
                    DiagnosticStatus.CRITICAL -> score -= 22
                    DiagnosticStatus.WARNING -> score -= 10
                    DiagnosticStatus.HEALTHY -> Unit
                    DiagnosticStatus.UNABLE_TO_INSPECT -> Unit
                }
            }
            return score.coerceIn(10, 100)
        }
    }
}
