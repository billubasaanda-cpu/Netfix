package com.example.nexus.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import com.example.nexus.contracts.DeviceInfoProvider
import com.example.nexus.model.DeviceTelemetrySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale

/**
 * Collects genuine hardware, Android OS, Custom ROM, kernel, CPU, RAM, storage, battery,
 * thermal, and connectivity telemetry directly from Android SDK APIs and accessible procfs/getprop.
 * Never fabricates values when restricted by SELinux or OEM policies.
 */
class SystemTelemetryCollector(
    private val context: Context,
) : DeviceInfoProvider {

    override fun readSystemProperty(key: String): String? {
        return try {
            val process = ProcessBuilder("/system/bin/getprop", key)
                .redirectErrorStream(true)
                .start()
            val value = BufferedReader(InputStreamReader(process.inputStream)).use { it.readLine() }
            process.waitFor()
            value?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun collectTelemetry(): DeviceTelemetrySnapshot = withContext(Dispatchers.IO) {
        val manufacturer = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        val model = Build.MODEL.orEmpty()
        val deviceCodename = Build.DEVICE.orEmpty()
        val hardwareBoard = listOfNotNull(
            Build.HARDWARE?.takeIf { it.isNotBlank() },
            Build.BOARD?.takeIf { it.isNotBlank() && it != Build.HARDWARE },
        ).joinToString(" / ")

        val androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH.ifBlank { "Not reported" }
        } else {
            "Not available (< API 23)"
        }

        // Real Custom ROM Detection via getprop & Build metadata
        val (romName, romBuild, isCustomRom) = detectRomInfo()
        val buildType = readSystemProperty("ro.build.type") ?: Build.TYPE.orEmpty()
        val buildTags = readSystemProperty("ro.build.tags") ?: Build.TAGS.orEmpty()
        val verifiedBootState = readSystemProperty("ro.boot.verifiedbootstate")

        // Real Kernel Version
        val (kernelVersion, kernelAccessible) = readKernelVersion()

        // Real CPU Information
        val cpuCores = Runtime.getRuntime().availableProcessors()
        val cpuAbis = Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "Unknown" }
        val cpuHardware = readCpuHardwareInfo()
        val cpuFreqLabel = readCpuFrequencyLabel()

        // Real RAM via ActivityManager
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        // Real Internal Storage via StatFs
        val (totalStorage, availStorage) = readInternalStorageBytes()

        // Real Battery Telemetry via Sticky Broadcast
        val batteryInfo = readBatteryInfo()

        // Real Thermal Telemetry via PowerManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            powerManager.currentThermalStatus
        } else {
            -1
        }
        val thermalLabel = mapThermalStatus(thermalCode)
        val thermalHeadroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && powerManager != null) {
            try {
                powerManager.getThermalHeadroom(10).takeIf { !it.isNaN() && it >= 0f }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val powerSave = powerManager?.isPowerSaveMode == true

        // Real Developer Options & ADB Enabled state
        val devEnabled = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
        val adbEnabled = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }

        // Real Network & VPN State
        val netState = readConnectivityState()

        val partial = DeviceTelemetrySnapshot(
            manufacturer = manufacturer,
            model = model,
            deviceCodename = deviceCodename,
            hardwareBoard = hardwareBoard,
            androidVersion = androidVersion,
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = securityPatch,
            customRomName = romName,
            customRomBuild = romBuild,
            isCustomRom = isCustomRom,
            buildType = buildType,
            buildTags = buildTags,
            verifiedBootState = verifiedBootState,
            kernelVersion = kernelVersion,
            kernelAccessible = kernelAccessible,
            cpuCores = cpuCores,
            cpuAbis = cpuAbis,
            cpuHardware = cpuHardware,
            cpuFreqLabel = cpuFreqLabel,
            totalRamBytes = memInfo.totalMem,
            availRamBytes = memInfo.availMem,
            isLowMemory = memInfo.lowMemory,
            totalStorageBytes = totalStorage,
            availStorageBytes = availStorage,
            batteryPercent = batteryInfo.percent,
            batteryHealthLabel = batteryInfo.healthLabel,
            batteryTempC = batteryInfo.tempC,
            batteryVoltageMv = batteryInfo.voltageMv,
            batteryStatusLabel = batteryInfo.statusLabel,
            thermalStatusLabel = thermalLabel,
            thermalStatusCode = thermalCode,
            thermalHeadroom = thermalHeadroom,
            isPowerSaveMode = powerSave,
            adbEnabled = adbEnabled,
            developerOptionsEnabled = devEnabled,
            networkConnected = netState.connected,
            networkValidated = netState.validated,
            networkTransportLabel = netState.transportLabel,
            vpnActive = netState.vpnActive,
            activeDnsServers = netState.dnsServers,
            privateDnsHost = netState.privateDnsHost,
            sampledAtMs = System.currentTimeMillis(),
        )

        val (score, basis) = computeBaselineHealthScore(partial)
        partial.copy(computedHealthScore = score, healthScoreBasis = basis)
    }

    private fun detectRomInfo(): Triple<String, String, Boolean> {
        val crDroid = readSystemProperty("ro.crdroid.version")
            ?: readSystemProperty("ro.crdroid.display.version")
        if (!crDroid.isNullOrBlank()) {
            return Triple("crDroid Android", crDroid, true)
        }
        val lineage = readSystemProperty("ro.lineage.version")
            ?: readSystemProperty("ro.lineage.display.version")
        if (!lineage.isNullOrBlank()) {
            return Triple("LineageOS", lineage, true)
        }
        val pixelOs = readSystemProperty("ro.pixelos.version")
            ?: readSystemProperty("org.pixelos.version")
        if (!pixelOs.isNullOrBlank()) {
            return Triple("PixelOS", pixelOs, true)
        }
        val evolution = readSystemProperty("ro.evolution.version")
            ?: readSystemProperty("ro.evolution.build_version")
        if (!evolution.isNullOrBlank()) {
            return Triple("Evolution X", evolution, true)
        }
        val arrow = readSystemProperty("ro.arrow.version")
        if (!arrow.isNullOrBlank()) {
            return Triple("ArrowOS", arrow, true)
        }
        val paranoid = readSystemProperty("ro.aospa.version")
        if (!paranoid.isNullOrBlank()) {
            return Triple("Paranoid Android (AOSPA)", paranoid, true)
        }
        val modVersion = readSystemProperty("ro.modversion")
        if (!modVersion.isNullOrBlank()) {
            return Triple("Custom ROM", modVersion, true)
        }
        val hyperOs = readSystemProperty("ro.mi.os.version.name")
        if (!hyperOs.isNullOrBlank()) {
            return Triple("Xiaomi HyperOS", hyperOs, false)
        }
        val miui = readSystemProperty("ro.miui.ui.version.name")
        if (!miui.isNullOrBlank()) {
            return Triple("MIUI $miui", Build.VERSION.INCREMENTAL.orEmpty(), false)
        }
        val oneUi = readSystemProperty("ro.build.version.oneui")
        if (!oneUi.isNullOrBlank()) {
            return Triple("Samsung One UI", Build.DISPLAY.orEmpty(), false)
        }
        val display = Build.DISPLAY.orEmpty()
        val lowerDisplay = display.lowercase(Locale.US)
        return when {
            lowerDisplay.contains("crdroid") -> Triple("crDroid Android", display, true)
            lowerDisplay.contains("lineage") -> Triple("LineageOS", display, true)
            lowerDisplay.contains("pixelos") -> Triple("PixelOS", display, true)
            lowerDisplay.contains("aosp") -> Triple("AOSP Custom Build", display, true)
            else -> Triple("Stock / AOSP (${Build.BRAND})", display.ifBlank { Build.ID }, false)
        }
    }

    private fun readKernelVersion(): Pair<String, Boolean> {
        return try {
            val file = File("/proc/version")
            if (file.canRead()) {
                val line = file.bufferedReader().use { it.readLine() }?.trim()
                if (!line.isNullOrBlank()) {
                    return Pair(line.take(140), true)
                }
            }
            val prop = System.getProperty("os.version")?.trim()
            if (!prop.isNullOrBlank()) {
                Pair("Linux $prop", true)
            } else {
                Pair("Unable to inspect (SELinux restricted)", false)
            }
        } catch (_: Exception) {
            val prop = System.getProperty("os.version")?.trim()
            if (!prop.isNullOrBlank()) {
                Pair("Linux $prop", true)
            } else {
                Pair("Unable to inspect (SELinux restricted)", false)
            }
        }
    }

    private fun readCpuHardwareInfo(): String {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
        } else {
            null
        }
        if (!soc.isNullOrBlank()) return soc

        try {
            val cpuInfo = File("/proc/cpuinfo")
            if (cpuInfo.canRead()) {
                cpuInfo.useLines { lines ->
                    val hw = lines.firstOrNull {
                        it.startsWith("Hardware", ignoreCase = true) ||
                            it.startsWith("model name", ignoreCase = true)
                    }
                    if (!hw.isNullOrBlank()) {
                        return hw.substringAfter(":").trim().ifBlank { Build.HARDWARE }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return Build.HARDWARE.ifBlank { "Restricted by SELinux" }
    }

    private fun readCpuFrequencyLabel(): String {
        val paths = listOf(
            "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq",
            "/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq",
        )
        for (path in paths) {
            try {
                val file = File(path)
                if (file.canRead()) {
                    val khz = file.readText().trim().toLongOrNull()
                    if (khz != null && khz > 0L) {
                        val mhz = khz / 1000L
                        val label = if (path.contains("cur")) "Current" else "Max"
                        return "$mhz MHz ($label, cpu0)"
                    }
                }
            } catch (_: Exception) {
            }
        }
        return "Restricted by SELinux"
    }

    private fun readInternalStorageBytes(): Pair<Long, Long> {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            Pair(stat.totalBytes, stat.availableBytes)
        } catch (_: Exception) {
            Pair(0L, 0L)
        }
    }

    private data class BatterySnapshot(
        val percent: Int?,
        val healthLabel: String,
        val tempC: Float?,
        val voltageMv: Int?,
        val statusLabel: String,
    )

    private fun readBatteryInfo(): BatterySnapshot {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return BatterySnapshot(null, "Unavailable", null, null, "Unavailable")
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (level >= 0 && scale > 0) ((level * 100) / scale) else null

            val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            val tempC = if (tempTenths != Int.MIN_VALUE && tempTenths > -500) tempTenths / 10f else null

            val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1).takeIf { it > 0 }

            val health = when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
                BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
                BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
                BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
                BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure Detected"
                else -> "Unknown"
            }

            val status = when (intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
                BatteryManager.BATTERY_STATUS_FULL -> "Full"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
                else -> "Unknown"
            }

            BatterySnapshot(pct, health, tempC, voltage, status)
        } catch (_: Exception) {
            BatterySnapshot(null, "Unavailable", null, null, "Unavailable")
        }
    }

    private fun mapThermalStatus(code: Int): String = when (code) {
        PowerManager.THERMAL_STATUS_NONE -> "Nominal (Cool)"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light Warmth"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate Load"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe Throttling"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical Heat"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Thermal Shutdown"
        else -> "Not supported (< Android 10)"
    }

    private data class ConnectivityState(
        val connected: Boolean,
        val validated: Boolean,
        val transportLabel: String,
        val vpnActive: Boolean,
        val dnsServers: List<String>,
        val privateDnsHost: String?,
    )

    private fun readConnectivityState(): ConnectivityState {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return ConnectivityState(false, false, "Unavailable", false, emptyList(), null)
            val active = cm.activeNetwork
                ?: return ConnectivityState(false, false, "Disconnected", false, emptyList(), null)
            val caps = cm.getNetworkCapabilities(active)
                ?: return ConnectivityState(false, false, "Disconnected", false, emptyList(), null)
            val links = cm.getLinkProperties(active)

            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            val label = buildList {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Mobile Data")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
                if (vpn) add("VPN Tunnel")
            }.joinToString(" + ").ifBlank { "Active Network" }

            val dns = links?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
            val privateDns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                links?.privateDnsServerName
            } else {
                null
            }

            ConnectivityState(hasInternet, validated, label, vpn, dns, privateDns)
        } catch (_: Exception) {
            ConnectivityState(false, false, "Unavailable", false, emptyList(), null)
        }
    }

    private fun computeBaselineHealthScore(s: DeviceTelemetrySnapshot): Pair<Int, String> {
        var score = 100
        val deductions = mutableListOf<String>()

        if (s.totalRamBytes > 0L) {
            val usedPct = s.ramUsageFraction * 100f
            when {
                s.isLowMemory || usedPct >= 92f -> {
                    score -= 22
                    deductions.add("high RAM pressure")
                }
                usedPct >= 82f -> {
                    score -= 10
                    deductions.add("elevated RAM usage")
                }
            }
        }

        if (s.totalStorageBytes > 0L) {
            val freePct = 100f - (s.storageUsageFraction * 100f)
            when {
                freePct < 8f -> {
                    score -= 24
                    deductions.add("critical storage space")
                }
                freePct < 18f -> {
                    score -= 12
                    deductions.add("low storage headroom")
                }
            }
        }

        val temp = s.batteryTempC
        when {
            s.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE || (temp != null && temp >= 45f) -> {
                score -= 25
                deductions.add("severe thermal state")
            }
            s.thermalStatusCode == PowerManager.THERMAL_STATUS_MODERATE || (temp != null && temp >= 40f) -> {
                score -= 12
                deductions.add("elevated battery temperature")
            }
        }

        if (s.batteryHealthLabel in setOf("Overheat", "Dead", "Over Voltage", "Failure Detected")) {
            score -= 20
            deductions.add("battery health alert")
        }

        if (!s.networkConnected) {
            score -= 12
            deductions.add("offline network")
        } else if (!s.networkValidated) {
            score -= 8
            deductions.add("unvalidated connectivity")
        }

        val finalScore = score.coerceIn(10, 100)
        val basis = if (deductions.isEmpty()) {
            "Calculated from live RAM, storage, battery, thermal & network metrics"
        } else {
            "Affected by: ${deductions.joinToString(", ")}"
        }
        return Pair(finalScore, basis)
    }
}
