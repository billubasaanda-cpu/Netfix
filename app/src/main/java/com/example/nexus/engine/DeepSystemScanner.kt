package com.example.nexus.engine

import android.content.Context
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
 * 5-Module Deep Android System Scanner:
 * A. Android System Scan
 * B. Custom ROM Scan
 * C. Network Scan (real DNS, TCP RTT ping/jitter/packet loss, transport, VPN)
 * D. Gaming Scan (installed games via Play-policy-safe <queries>, thermal, RAM, latency)
 * E. Storage Scan (StatFs headroom, accessible app cache, transparent SELinux boundaries)
 */
class DeepSystemScanner(
    private val context: Context,
    private val telemetryCollector: SystemTelemetryCollector,
    private val networkScanner: NetworkScanner,
    private val networkMonitor: NetworkMonitor,
) {
    private val knownGamePackages = listOf(
        "com.pubg.imobile" to "BGMI (Battlegrounds Mobile India)",
        "com.tencent.ig" to "PUBG Mobile",
        "com.mojang.minecraftpe" to "Minecraft",
        "com.activision.callofduty.shooter" to "Call of Duty: Mobile",
        "com.dts.freefireth" to "Free Fire",
        "com.dts.freefiremax" to "Free Fire MAX",
        "com.miHoYo.GenshinImpact" to "Genshin Impact",
        "com.mobile.legends" to "Mobile Legends: Bang Bang",
        "com.roblox.client" to "Roblox",
        "com.supercell.clashroyale" to "Clash Royale",
        "com.supercell.brawlstars" to "Brawl Stars",
        "com.gameloft.android.ANMP.GloftA9HM" to "Asphalt Legends",
        "com.riotgames.league.wildrift" to "League of Legends: Wild Rift",
    )

    suspend fun runFullDeepScan(
        onProgress: (DeepScanProgress) -> Unit,
    ): DeepScanResult = withContext(Dispatchers.IO) {
        val completed = mutableListOf<ScanModuleType>()
        val findings = mutableListOf<DiagnosticFinding>()

        // MODULE A: ANDROID SYSTEM SCAN
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.ANDROID_SYSTEM,
                completedModules = completed.toList(),
                progressFraction = 0.08f,
                logLine = "Collecting live memory, storage, battery, thermal & security patch telemetry...",
            ),
        )
        val telemetry = telemetryCollector.collectTelemetry()
        findings.addAll(analyzeAndroidSystem(telemetry))
        completed.add(ScanModuleType.ANDROID_SYSTEM)

        // MODULE B: CUSTOM ROM SCAN
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.CUSTOM_ROM,
                completedModules = completed.toList(),
                progressFraction = 0.28f,
                logLine = "Inspecting ${telemetry.customRomName} build properties, kernel & config file permissions...",
            ),
        )
        findings.addAll(analyzeCustomRom(telemetry))
        completed.add(ScanModuleType.CUSTOM_ROM)

        // MODULE C: NETWORK SCAN
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.NETWORK,
                completedModules = completed.toList(),
                progressFraction = 0.45f,
                logLine = "Running real DNS resolution, TCP RTT latency, jitter & packet loss probes...",
            ),
        )
        val networkSnapshot: NetworkScanSnapshot? = try {
            networkScanner.runCompleteScan(
                activeGame = GameProfile.GENERAL,
                onProgress = { netProg ->
                    val scaled = 0.45f + (netProg.progressFraction * 0.25f)
                    onProgress(
                        DeepScanProgress(
                            currentModule = ScanModuleType.NETWORK,
                            completedModules = completed.toList(),
                            progressFraction = scaled.coerceIn(0.45f, 0.70f),
                            logLine = "Network: ${netProg.liveLogLine}",
                        ),
                    )
                },
            )
        } catch (_: Exception) {
            null
        }
        findings.addAll(analyzeNetwork(telemetry, networkSnapshot))
        completed.add(ScanModuleType.NETWORK)

        // MODULE D: GAMING SCAN
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.GAMING,
                completedModules = completed.toList(),
                progressFraction = 0.76f,
                logLine = "Scanning installed gaming packages, thermal headroom, RAM & background traffic...",
            ),
        )
        val installedGames = detectInstalledGames()
        findings.addAll(analyzeGamingReadiness(telemetry, networkSnapshot, installedGames))
        completed.add(ScanModuleType.GAMING)

        // MODULE E: STORAGE SCAN
        onProgress(
            DeepScanProgress(
                currentModule = ScanModuleType.STORAGE,
                completedModules = completed.toList(),
                progressFraction = 0.90f,
                logLine = "Inspecting internal storage pressure & accessible application cache...",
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
                logLine = "Deep scan complete. Calculating evidence-based system health score...",
            ),
        )

        val sortedFindings = findings.sortedBy { it.status.sortOrder }
        val healthScore = calculateEvidenceHealthScore(sortedFindings)

        DeepScanResult(
            timestampMs = System.currentTimeMillis(),
            deviceSnapshot = telemetry.copy(
                livePingMs = networkSnapshot?.coreLatencyStats?.avgPingMs,
                computedHealthScore = healthScore,
                healthScoreBasis = "${sortedFindings.count { it.status == DiagnosticStatus.HEALTHY }} healthy, " +
                    "${sortedFindings.count { it.status == DiagnosticStatus.WARNING }} warning, " +
                    "${sortedFindings.count { it.status == DiagnosticStatus.CRITICAL }} critical",
            ),
            networkSnapshot = networkSnapshot,
            findings = sortedFindings,
            healthScore = healthScore,
            installedGames = installedGames,
            reclaimableAppCacheBytes = reclaimableCacheBytes,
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
                    DiagnosticStatus.HEALTHY -> "Memory Headroom Healthy ($ramPct% Used)"
                    DiagnosticStatus.UNABLE_TO_INSPECT -> "RAM Telemetry Unavailable"
                },
                status = ramStatus,
                technicalExplanation = "Android's ActivityManager reports ${freeRamMb} MB available out of ${totalRamMb} MB total RAM (lowMemory=${t.isLowMemory}).",
                evidence = "Available: ${freeRamMb} MB / Total: ${totalRamMb} MB ($ramPct% used)",
                possibleCause = if (ramStatus == DiagnosticStatus.HEALTHY) "Background memory allocation is balanced." else "Heavy background services, cached apps, or memory-intensive launchers consuming RAM.",
                recommendedFix = if (ramStatus == DiagnosticStatus.HEALTHY) "No action required." else "Close unused background apps or inspect Running Services in Developer Options / App Settings.",
                repairActionId = if (ramStatus == DiagnosticStatus.WARNING || ramStatus == DiagnosticStatus.CRITICAL) "open_dev_or_apps" else null,
                repairButtonLabel = if (ramStatus == DiagnosticStatus.WARNING || ramStatus == DiagnosticStatus.CRITICAL) "Inspect System Apps" else null,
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
                evidence = "Health: ${t.batteryHealthLabel} • Temp: ${temp?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"} • Charge: ${t.batteryPercent ?: "--"}%",
                possibleCause = if (batStatus == DiagnosticStatus.HEALTHY) "Battery pack temperature and health flags are within safe bounds." else "Fast charging during heavy load, high ambient heat, or high-drain background wakelocks.",
                recommendedFix = if (batStatus == DiagnosticStatus.HEALTHY) "No action required." else "Unplug fast charger while under heavy load and review top battery consumers in Android Battery Settings.",
                repairActionId = if (batStatus != DiagnosticStatus.HEALTHY && batStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "open_battery_settings" else null,
                repairButtonLabel = if (batStatus != DiagnosticStatus.HEALTHY && batStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "Open Battery Settings" else null,
                settingsTarget = if (batStatus != DiagnosticStatus.HEALTHY && batStatus != DiagnosticStatus.UNABLE_TO_INSPECT) SystemSettingsTarget.BATTERY_SETTINGS else null,
            ),
        )

        // 3. Thermal Throttling Status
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
                title = "Thermal Status: ${t.thermalStatusLabel}",
                status = thermalStatus,
                technicalExplanation = "PowerManager thermal API reports severity code ${t.thermalStatusCode} (${t.thermalStatusLabel}).",
                evidence = "Thermal API: ${t.thermalStatusLabel}" + (t.thermalHeadroom?.let { " • Headroom: ${String.format(Locale.US, "%.2f", it)}" } ?: ""),
                possibleCause = if (thermalStatus == DiagnosticStatus.HEALTHY) "SoC thermals are cool with no active throttling." else "Sustained CPU/GPU/5G modem heat triggering Android thermal mitigation.",
                recommendedFix = if (thermalStatus == DiagnosticStatus.HEALTHY) "No thermal mitigation needed." else "Lower screen brightness, pause background downloads, remove thick thermal-trapping case, and let device cool for 5 minutes.",
                repairActionId = if (thermalStatus == DiagnosticStatus.WARNING || thermalStatus == DiagnosticStatus.CRITICAL) "open_battery_thermal" else null,
                repairButtonLabel = if (thermalStatus == DiagnosticStatus.WARNING || thermalStatus == DiagnosticStatus.CRITICAL) "Review High-Drain Apps" else null,
                settingsTarget = if (thermalStatus == DiagnosticStatus.WARNING || thermalStatus == DiagnosticStatus.CRITICAL) SystemSettingsTarget.BATTERY_SETTINGS else null,
            ),
        )

        // 4. Security Patch Age & Compatibility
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
                title = if (patchStatus == DiagnosticStatus.WARNING) "Outdated Security Patch (${t.securityPatch})" else "Android Security Patch (${t.securityPatch})",
                status = patchStatus,
                technicalExplanation = "Device runs ${t.androidVersion} with security patch level ${t.securityPatch}.",
                evidence = "SDK ${t.sdkInt} • Security Patch: ${t.securityPatch}" + (patchAgeDays?.let { " (~$it days old)" } ?: ""),
                possibleCause = if (patchStatus == DiagnosticStatus.WARNING) "Device firmware or custom ROM has not received recent Android security bulletins." else "System security patch level is current.",
                recommendedFix = if (patchStatus == DiagnosticStatus.WARNING) "Check your device manufacturer or custom ROM maintainer for newer OTA security builds." else "No action required.",
                repairActionId = if (patchStatus == DiagnosticStatus.WARNING) "open_device_info" else null,
                repairButtonLabel = if (patchStatus == DiagnosticStatus.WARNING) "Open System Info" else null,
                settingsTarget = if (patchStatus == DiagnosticStatus.WARNING) SystemSettingsTarget.DEVICE_INFO else null,
            ),
        )

        return list
    }

    private fun analyzeCustomRom(t: DeviceTelemetrySnapshot): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()

        // 1. ROM Identity & Build Environment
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
                technicalExplanation = "Detected OS build '${t.customRomName}' (${t.customRomBuild}), type=${t.buildType}, tags=${t.buildTags}. Custom ROMs like crDroid, LineageOS, and PixelOS are valid configurations; only test-keys or eng builds commonly affect banking/Play Integrity compatibility.",
                evidence = "ROM: ${t.customRomName} • Type: ${t.buildType} • Tags: ${t.buildTags} • Boot: ${t.verifiedBootState ?: "Not exposed"}",
                possibleCause = if (isNonRelease) "Build signed with test-keys or compiled as engineering build." else "Standard release-keys or properly configured ROM build.",
                recommendedFix = if (isNonRelease) "If banking or Play Integrity apps fail, verify whether an official signed release build exists from your ROM maintainer." else "No build profile repair needed.",
            ),
        )

        // 2. Kernel & Thermal Config Accessibility
        list.add(
            DiagnosticFinding(
                id = "rom_kernel_inspect",
                module = ScanModuleType.CUSTOM_ROM,
                category = RepairCategory.CUSTOM_ROM,
                title = if (t.kernelAccessible) "Kernel Signature Inspected" else "Kernel /proc/version Restricted",
                status = if (t.kernelAccessible) DiagnosticStatus.HEALTHY else DiagnosticStatus.UNABLE_TO_INSPECT,
                technicalExplanation = if (t.kernelAccessible) "Successfully read kernel version string from Android runtime/procfs." else "SELinux enforcing policies prevented direct reading of /proc/version without elevated access.",
                evidence = t.kernelVersion,
                possibleCause = if (t.kernelAccessible) "Standard read-only kernel visibility." else "Android SELinux sandboxing restricts raw kernel procfs nodes for standard apps.",
                recommendedFix = if (t.kernelAccessible) "No action required." else "Use Level 2 Wireless ADB bridge (`uname -a`) in Advanced Access Center to inspect full kernel metadata.",
                requiresAdvancedPermission = !t.kernelAccessible,
                advancedPermissionNote = if (!t.kernelAccessible) "Requires Level 2 ADB bridge or Level 3 Shizuku/Root" else null,
            ),
        )

        // 3. System Config File Accessibility Audit
        val configPaths = listOf("/system/build.prop", "/vendor/build.prop", "/system/etc/hosts")
        val readableCount = configPaths.count { path ->
            try {
                File(path).canRead()
            } catch (_: Exception) {
                false
            }
        }
        val thermalDirReadable = try {
            File("/sys/class/thermal").listFiles()?.isNotEmpty() == true
        } catch (_: Exception) {
            false
        }
        val configStatus = when {
            readableCount > 0 -> DiagnosticStatus.HEALTHY
            else -> DiagnosticStatus.UNABLE_TO_INSPECT
        }
        list.add(
            DiagnosticFinding(
                id = "rom_config_access",
                module = ScanModuleType.CUSTOM_ROM,
                category = RepairCategory.CUSTOM_ROM,
                title = if (readableCount > 0) "ROM Config Files Accessible ($readableCount/${configPaths.size} Read-Only)" else "Protected System Config Files (SELinux)",
                status = configStatus,
                technicalExplanation = "Checked direct read access to /system/build.prop, /vendor/build.prop, /system/etc/hosts, and /sys/class/thermal. Direct writes to system partitions remain safely blocked unless verified Level 3 privilege is granted.",
                evidence = "Readable config files: $readableCount/${configPaths.size} • Thermal sysfs readable: $thermalDirReadable",
                possibleCause = "Android Verified Boot & SELinux restrict direct file system access on modern Android versions.",
                recommendedFix = "Inspect live read-only build properties in the ROM Config Manager tab, or create a JSON backup snapshot before any privileged modifications.",
                requiresAdvancedPermission = readableCount == 0,
                advancedPermissionNote = "Write/direct-file inspection requires Level 2 ADB or Level 3 Shizuku/Root",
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
                    technicalExplanation = "ConnectivityManager reports active network is disconnected or unreachable during probe.",
                    evidence = "Transport: ${t.networkTransportLabel} • Validated: ${t.networkValidated}",
                    possibleCause = "Wi-Fi disconnected, mobile data disabled, Airplane Mode active, or captive portal login required.",
                    recommendedFix = "Open Android Internet Connectivity panel to reconnect Wi-Fi or toggle mobile data.",
                    repairActionId = "open_internet_panel",
                    repairButtonLabel = "Open Internet Panel",
                    settingsTarget = SystemSettingsTarget.INTERNET_PANEL,
                ),
            )
            return list
        }

        // 1. DNS Resolution Diagnostic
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
                    DiagnosticStatus.WARNING -> "Slow DNS Resolution (${sysDns} ms)"
                    else -> "DNS Resolution Healthy (${sysDns} ms)"
                },
                status = dnsStatus,
                technicalExplanation = "Measured system resolver latency against Cloudflare (1.1.1.1), Google (8.8.8.8), and Quad9 (9.9.9.9). Active Private DNS: ${t.privateDnsHost ?: "Automatic/Off"}.",
                evidence = "System DNS: ${sysDns?.let { "${it} ms" } ?: "FAILED"} • Active Servers: ${t.activeDnsServers.take(2).joinToString(", ").ifBlank { "System default" }}" +
                    (bestDns?.let { " • Fastest: ${it.providerName} (${it.latencyMs} ms)" } ?: ""),
                possibleCause = if (dnsStatus == DiagnosticStatus.HEALTHY) "DNS lookups resolve rapidly." else "Congested ISP resolver or unreachable custom Private DNS hostname.",
                recommendedFix = if (dnsStatus == DiagnosticStatus.HEALTHY) "No DNS change needed." else "Switch Android Private DNS to ${bestDns?.privateDnsHostname ?: "one.one.one.one"} or flush app DNS sockets.",
                repairActionId = if (dnsStatus != DiagnosticStatus.HEALTHY) "repair_dns_guided" else null,
                repairButtonLabel = if (dnsStatus != DiagnosticStatus.HEALTHY) "Configure Private DNS" else null,
                settingsTarget = if (dnsStatus != DiagnosticStatus.HEALTHY) SystemSettingsTarget.PRIVATE_DNS_OR_NETWORK else null,
                clipboardValue = if (dnsStatus != DiagnosticStatus.HEALTHY) (bestDns?.privateDnsHostname ?: "one.one.one.one") else null,
            ),
        )

        // 2. Latency, Jitter & Packet Loss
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
                    DiagnosticStatus.CRITICAL -> "Severe Latency or Packet Loss ($loss% Loss)"
                    DiagnosticStatus.WARNING -> "Unstable Network Latency (${avgPing ?: "--"} ms / ${jitter ?: "--"} ms jitter)"
                    else -> "Network Stability Healthy (${avgPing} ms, ${loss}% loss)"
                },
                status = latStatus,
                technicalExplanation = "Multi-sample TCP RTT benchmark on ${net.interfaceInfo.transportLabel} (VPN active: ${net.interfaceInfo.isVpnActive}).",
                evidence = "Avg Ping: ${avgPing ?: "--"} ms • Jitter: ${jitter ?: "--"} ms • Packet Loss: $loss% • Dual-Stack Mismatch: ${net.routingInfo.hasDualStackMismatch}",
                possibleCause = if (latStatus == DiagnosticStatus.HEALTHY) "Clean routing with low packet jitter." else "Weak Wi-Fi/5G signal, congested ISP hop, or active VPN routing overhead.",
                recommendedFix = if (latStatus == DiagnosticStatus.HEALTHY) "No repair required." else "Rebind app network sockets and reset stale connection pools, or check Wi-Fi/5G/VPN settings.",
                repairActionId = if (latStatus != DiagnosticStatus.HEALTHY) "repair_rebind_sockets" else null,
                repairButtonLabel = if (latStatus != DiagnosticStatus.HEALTHY) "Reset Sockets & Rebind" else null,
            ),
        )

        return list
    }

    private fun detectInstalledGames(): List<InstalledGameInfo> {
        val pm = context.packageManager
        val found = mutableListOf<InstalledGameInfo>()
        for ((pkg, friendlyName) in knownGamePackages) {
            try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                found.add(
                    InstalledGameInfo(
                        packageName = pkg,
                        displayName = friendlyName,
                        versionName = info.versionName ?: "Installed",
                    ),
                )
            } catch (_: Exception) {
                // Not installed on this device
            }
        }
        return found
    }

    private fun analyzeGamingReadiness(
        t: DeviceTelemetrySnapshot,
        net: NetworkScanSnapshot?,
        installedGames: List<InstalledGameInfo>,
    ): List<DiagnosticFinding> {
        val list = mutableListOf<DiagnosticFinding>()
        val freeRamMb = t.availRamBytes / (1024L * 1024L)
        val ping = net?.coreLatencyStats?.avgPingMs
        val loss = net?.coreLatencyStats?.packetLossPercent ?: 0
        val bgKbps = net?.backgroundTraffic?.competingBackgroundKbps ?: 0.0

        val bottlenecks = mutableListOf<String>()
        if (t.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE || (t.batteryTempC ?: 0f) >= 40f) {
            bottlenecks.add("thermal load (${t.thermalStatusLabel})")
        }
        if (t.totalRamBytes > 0L && freeRamMb < 1200L) {
            bottlenecks.add("low free RAM (${freeRamMb} MB)")
        }
        if (loss >= 4 || (ping != null && ping > 110)) {
            bottlenecks.add("network latency/loss (${ping ?: "--"} ms, $loss% loss)")
        }
        if (bgKbps > 200.0) {
            bottlenecks.add("competing background traffic (${bgKbps.toInt()} KB/s)")
        }
        if (t.vpnActive) {
            bottlenecks.add("active VPN tunnel (may add routing hops)")
        }

        val status = when {
            bottlenecks.size >= 2 || loss >= 15 || t.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE -> DiagnosticStatus.CRITICAL
            bottlenecks.isNotEmpty() -> DiagnosticStatus.WARNING
            else -> DiagnosticStatus.HEALTHY
        }

        val gamesSummary = if (installedGames.isEmpty()) {
            "0 tracked competitive games detected via targeted package query."
        } else {
            "Detected ${installedGames.size} installed game(s): ${installedGames.joinToString(", ") { it.displayName }}."
        }

        list.add(
            DiagnosticFinding(
                id = "gaming_readiness",
                module = ScanModuleType.GAMING,
                category = if (t.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE) RepairCategory.THERMAL else RepairCategory.NETWORK,
                title = when (status) {
                    DiagnosticStatus.CRITICAL -> "Multiple Gaming Performance Bottlenecks"
                    DiagnosticStatus.WARNING -> "Gaming Advisory: ${bottlenecks.firstOrNull() ?: "Optimization Available"}"
                    else -> "Gaming Environment Ready"
                },
                status = status,
                technicalExplanation = "$gamesSummary Evaluated thermal headroom, free RAM (${freeRamMb} MB), background network load (${bgKbps.toInt()} KB/s), and live RTT (${ping ?: "--"} ms).",
                evidence = if (bottlenecks.isEmpty()) "No thermal, memory, or network bottlenecks found." else "Bottlenecks: ${bottlenecks.joinToString(" • ")}",
                possibleCause = if (bottlenecks.isEmpty()) "Device resources and connectivity are optimal for online matches." else "Competing background data, thermal throttling, or VPN/high-jitter routing.",
                recommendedFix = if (bottlenecks.isEmpty()) "Ready to launch games." else "Close background downloaders, disable VPN if ping is elevated, and ensure adequate cooling before launching matches.",
                repairActionId = if (t.vpnActive) "open_vpn_settings" else if (bgKbps > 200.0) "open_data_usage" else null,
                repairButtonLabel = if (t.vpnActive) "Review VPN Settings" else if (bgKbps > 200.0) "Inspect Data Usage" else null,
                settingsTarget = if (t.vpnActive) SystemSettingsTarget.VPN_SETTINGS else if (bgKbps > 200.0) SystemSettingsTarget.DATA_USAGE else null,
            ),
        )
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
                    DiagnosticStatus.CRITICAL -> "Critical Internal Storage Pressure ($freePct% Free)"
                    DiagnosticStatus.WARNING -> "Low Storage Headroom ($freePct% Free)"
                    DiagnosticStatus.HEALTHY -> "Internal Storage Healthy ($freePct% Free)"
                    DiagnosticStatus.UNABLE_TO_INSPECT -> "Storage Stats Unavailable"
                },
                status = storageStatus,
                technicalExplanation = "StatFs measured ${String.format(Locale.US, "%.2f", freeGb)} GB free out of ${String.format(Locale.US, "%.2f", totalGb)} GB internal storage. Flash storage slows down significantly below 10–15% free space.",
                evidence = "Free: ${String.format(Locale.US, "%.2f", freeGb)} GB / Total: ${String.format(Locale.US, "%.2f", totalGb)} GB ($freePct% free)",
                possibleCause = if (storageStatus == DiagnosticStatus.HEALTHY) "Sufficient free flash storage blocks for OS and app caches." else "Large media downloads, game OBB assets, or accumulated third-party app caches.",
                recommendedFix = if (storageStatus == DiagnosticStatus.HEALTHY) "No cleanup urgent." else "Open Android Storage Manager to safely remove unused files and clear large app caches.",
                repairActionId = if (storageStatus != DiagnosticStatus.HEALTHY && storageStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "open_storage_settings" else null,
                repairButtonLabel = if (storageStatus != DiagnosticStatus.HEALTHY && storageStatus != DiagnosticStatus.UNABLE_TO_INSPECT) "Open Storage Manager" else null,
                settingsTarget = if (storageStatus != DiagnosticStatus.HEALTHY && storageStatus != DiagnosticStatus.UNABLE_TO_INSPECT) SystemSettingsTarget.STORAGE_SETTINGS else null,
            ),
        )

        val cacheKb = appCacheBytes / 1024L
        list.add(
            DiagnosticFinding(
                id = "storage_app_cache",
                module = ScanModuleType.STORAGE,
                category = RepairCategory.STORAGE,
                title = "Accessible App Cache (${cacheKb} KB)",
                status = if (appCacheBytes > 25L * 1024L * 1024L) DiagnosticStatus.WARNING else DiagnosticStatus.HEALTHY,
                technicalExplanation = "Inspected this app's internal and external cache directories. Third-party app private caches in /data/data are sandboxed by Android and cannot be wiped without system storage manager or elevated privileges.",
                evidence = "Accessible diagnostic cache: $cacheKb KB • External third-party /data caches: Sandboxed",
                possibleCause = "Normal temporary HTTP and diagnostic cache files.",
                recommendedFix = if (cacheKb > 0L) "You can safely clear Nexus OS temporary cache here, or open Android Storage Settings for device-wide cache cleanup." else "Cache directory is already clean.",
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
                title = "Third-Party Large Files & App Caches",
                status = DiagnosticStatus.UNABLE_TO_INSPECT,
                technicalExplanation = "Android scoped storage protects other apps' private directories and personal user files. Nexus OS follows strict least-privilege privacy and never requests broad storage permissions.",
                evidence = "Scoped Storage Enforced (API ${Build.VERSION.SDK_INT}) • Personal files untouched",
                possibleCause = "Standard Android privacy architecture.",
                recommendedFix = "Use Android's built-in Storage Settings to inspect and clean large media or third-party app caches safely.",
                requiresAdvancedPermission = false,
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

    private fun calculateEvidenceHealthScore(findings: List<DiagnosticFinding>): Int {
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
