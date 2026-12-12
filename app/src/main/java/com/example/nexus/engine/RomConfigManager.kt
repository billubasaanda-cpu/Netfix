package com.example.nexus.engine

import android.content.Context
import com.example.nexus.contracts.ConfigBackupManagerContract
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.RomBackupSnapshot
import com.example.nexus.model.RomConfigFileInfo
import com.example.nexus.model.RomPropertyEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Custom ROM Configuration Inspector & Local Backup Manager.
 * Reads real accessible system files & live `getprop` properties without fabricating entries.
 * Never assumes a custom ROM deviation from AOSP defaults is broken.
 */
class RomConfigManager(
    private val context: Context,
    private val telemetryCollector: SystemTelemetryCollector,
) : ConfigBackupManagerContract {

    private val backupDir: File
        get() = File(context.filesDir, "nexus_rom_backups").apply { mkdirs() }

    private data class PropertySpec(
        val key: String,
        val safeReferenceDefault: String,
        val explanation: String,
        val suspiciousCheck: (String) -> Pair<DiagnosticStatus, String>,
    )

    private val trackedSpecs = listOf(
        PropertySpec(
            key = "ro.build.type",
            safeReferenceDefault = "user",
            explanation = "Defines Android build variant (user for production, userdebug/eng for debugging).",
            suspiciousCheck = { v ->
                when (v.lowercase()) {
                    "user" -> DiagnosticStatus.HEALTHY to "Production release build variant."
                    "userdebug" -> DiagnosticStatus.HEALTHY to "Common on custom ROMs (crDroid/LineageOS); differs from stock AOSP 'user' but is normal for custom ROMs."
                    "eng" -> DiagnosticStatus.WARNING to "Engineering build leaves extra debug services active and may reduce battery/Play Integrity."
                    else -> DiagnosticStatus.WARNING to "Unusual build variant value."
                }
            },
        ),
        PropertySpec(
            key = "ro.build.tags",
            safeReferenceDefault = "release-keys",
            explanation = "Indicates signing key category used when building the ROM.",
            suspiciousCheck = { v ->
                when {
                    v.contains("release-keys", ignoreCase = true) ->
                        DiagnosticStatus.HEALTHY to "Signed with release-keys."
                    v.contains("test-keys", ignoreCase = true) ->
                        DiagnosticStatus.WARNING to "Signed with test-keys; some banking or Play Integrity apps flag test-keys builds."
                    else ->
                        DiagnosticStatus.HEALTHY to "Custom signing tag ($v)."
                }
            },
        ),
        PropertySpec(
            key = "ro.boot.verifiedbootstate",
            safeReferenceDefault = "green",
            explanation = "Android Verified Boot (AVB) chain-of-trust state reported by bootloader.",
            suspiciousCheck = { v ->
                when (v.lowercase()) {
                    "green" -> DiagnosticStatus.HEALTHY to "Verified Boot locked and intact."
                    "yellow" -> DiagnosticStatus.HEALTHY to "Custom signing key verified (common on self-signed custom ROMs)."
                    "orange" -> DiagnosticStatus.WARNING to "Unlocked bootloader state; normal for crDroid/LineageOS, though strict DRM/banking apps may notice."
                    "red" -> DiagnosticStatus.CRITICAL to "Bootloader reported integrity failure state."
                    else -> DiagnosticStatus.HEALTHY to "Reported state: $v"
                }
            },
        ),
        PropertySpec(
            key = "ro.sf.lcd_density",
            safeReferenceDefault = "320–480 dpi",
            explanation = "Hardware display density scaling factor used by SurfaceFlinger.",
            suspiciousCheck = { v ->
                val dpi = v.toIntOrNull()
                when {
                    dpi == null -> DiagnosticStatus.HEALTHY to "Custom density token ($v)."
                    dpi in 160..640 -> DiagnosticStatus.HEALTHY to "Within normal Android display density range ($dpi dpi)."
                    else -> DiagnosticStatus.WARNING to "Unusual LCD density ($dpi dpi) may cause UI scaling glitches."
                }
            },
        ),
        PropertySpec(
            key = "dalvik.vm.heapgrowthlimit",
            safeReferenceDefault = "192m–384m",
            explanation = "Standard per-app ART heap memory ceiling before OutOfMemoryError.",
            suspiciousCheck = { v ->
                val mb = v.lowercase().removeSuffix("m").toIntOrNull()
                when {
                    mb == null -> DiagnosticStatus.HEALTHY to "Configured heap ceiling: $v."
                    mb in 128..512 -> DiagnosticStatus.HEALTHY to "Balanced ART heap growth ceiling ($v)."
                    mb < 128 -> DiagnosticStatus.WARNING to "Low heap ceiling ($v) can trigger app crashes on modern apps."
                    else -> DiagnosticStatus.HEALTHY to "High custom heap ceiling ($v); tuned for high-RAM devices."
                }
            },
        ),
        PropertySpec(
            key = "dalvik.vm.heapsize",
            safeReferenceDefault = "384m–512m",
            explanation = "Maximum ART heap allocated to apps requesting android:largeHeap.",
            suspiciousCheck = { v ->
                DiagnosticStatus.HEALTHY to "Configured large-heap limit: $v."
            },
        ),
        PropertySpec(
            key = "persist.sys.timezone",
            safeReferenceDefault = "IANA Timezone",
            explanation = "System timezone identifier used by TLS certificate validation and scheduling.",
            suspiciousCheck = { v ->
                if (v.contains("/")) DiagnosticStatus.HEALTHY to "Valid IANA timezone ($v)."
                else DiagnosticStatus.WARNING to "Non-standard timezone string ($v)."
            },
        ),
        PropertySpec(
            key = "ro.debuggable",
            safeReferenceDefault = "0",
            explanation = "Controls whether non-debuggable apps can be inspected via JDWP/ADB.",
            suspiciousCheck = { v ->
                when (v) {
                    "0" -> DiagnosticStatus.HEALTHY to "Production security setting (0)."
                    "1" -> DiagnosticStatus.WARNING to "Global debugging enabled (1); normal on userdebug custom ROMs, slightly higher attack surface."
                    else -> DiagnosticStatus.HEALTHY to "Value: $v"
                }
            },
        ),
        PropertySpec(
            key = "ro.crdroid.version",
            safeReferenceDefault = "N/A on Stock",
            explanation = "crDroid Android custom ROM version identifier.",
            suspiciousCheck = { v -> DiagnosticStatus.HEALTHY to "crDroid build detected ($v)." },
        ),
        PropertySpec(
            key = "ro.lineage.version",
            safeReferenceDefault = "N/A on Stock",
            explanation = "LineageOS custom ROM version identifier.",
            suspiciousCheck = { v -> DiagnosticStatus.HEALTHY to "LineageOS build detected ($v)." },
        ),
        PropertySpec(
            key = "ro.pixelos.version",
            safeReferenceDefault = "N/A on Stock",
            explanation = "PixelOS custom ROM version identifier.",
            suspiciousCheck = { v -> DiagnosticStatus.HEALTHY to "PixelOS build detected ($v)." },
        ),
        PropertySpec(
            key = "ro.build.display.id",
            safeReferenceDefault = "ROM Build ID",
            explanation = "Human-readable OS build identifier shown in About Phone.",
            suspiciousCheck = { v -> DiagnosticStatus.HEALTHY to "Active display build ID: $v." },
        ),
    )

    private val candidateFiles = listOf(
        "/system/build.prop" to "System Build Properties",
        "/vendor/build.prop" to "Vendor Build Properties",
        "/product/build.prop" to "Product Build Properties",
        "/system/etc/hosts" to "System Hosts Mapping",
        "/proc/version" to "Kernel Procfs Signature",
        "/proc/sys/vm/swappiness" to "VM Swappiness Parameter",
    )

    override suspend fun inspectConfigFiles(): List<RomConfigFileInfo> = withContext(Dispatchers.IO) {
        candidateFiles.map { (path, label) ->
            val file = File(path)
            try {
                if (!file.exists()) {
                    RomConfigFileInfo(
                        path = path,
                        label = label,
                        accessible = false,
                        writable = false,
                        sizeBytes = 0L,
                        lineCount = 0,
                        contentPreview = "",
                        accessError = "File does not exist on this Android partition layout.",
                    )
                } else if (!file.canRead()) {
                    RomConfigFileInfo(
                        path = path,
                        label = label,
                        accessible = false,
                        writable = false,
                        sizeBytes = 0L,
                        lineCount = 0,
                        contentPreview = "",
                        accessError = "SELinux / permission denied in Level 1 Normal mode. Requires Level 2 ADB or Level 3 Shizuku/Root.",
                    )
                } else {
                    val lines = file.readLines()
                    val preview = lines.take(60).joinToString("\n")
                    RomConfigFileInfo(
                        path = path,
                        label = label,
                        accessible = true,
                        writable = file.canWrite(),
                        sizeBytes = file.length(),
                        lineCount = lines.size,
                        contentPreview = preview,
                    )
                }
            } catch (e: Exception) {
                RomConfigFileInfo(
                    path = path,
                    label = label,
                    accessible = false,
                    writable = false,
                    sizeBytes = 0L,
                    lineCount = 0,
                    contentPreview = "",
                    accessError = "Protected by Android sandbox: ${e.localizedMessage ?: "Permission denied"}",
                )
            }
        }
    }

    override suspend fun inspectRomProperties(): List<RomPropertyEntry> = withContext(Dispatchers.IO) {
        val results = mutableListOf<RomPropertyEntry>()
        for (spec in trackedSpecs) {
            val value = telemetryCollector.readSystemProperty(spec.key)
            if (value == null) {
                // Skip ROM-specific keys that simply aren't present on other ROMs
                if (spec.key.startsWith("ro.crdroid") || spec.key.startsWith("ro.lineage") || spec.key.startsWith("ro.pixelos")) {
                    continue
                }
                results.add(
                    RomPropertyEntry(
                        key = spec.key,
                        currentValue = "Unable to inspect",
                        safeReferenceDefault = spec.safeReferenceDefault,
                        status = DiagnosticStatus.UNABLE_TO_INSPECT,
                        explanation = spec.explanation,
                        differsFromAospDefault = false,
                        note = "Property not exposed by getprop on this device/SELinux policy.",
                    ),
                )
            } else {
                val (status, note) = spec.suspiciousCheck(value)
                val differs = spec.safeReferenceDefault != "ROM Build ID" &&
                    spec.safeReferenceDefault != "IANA Timezone" &&
                    !spec.safeReferenceDefault.startsWith("N/A") &&
                    !spec.safeReferenceDefault.contains("–") &&
                    !value.equals(spec.safeReferenceDefault, ignoreCase = true)
                results.add(
                    RomPropertyEntry(
                        key = spec.key,
                        currentValue = value,
                        safeReferenceDefault = spec.safeReferenceDefault,
                        status = status,
                        explanation = spec.explanation,
                        differsFromAospDefault = differs,
                        note = note,
                    ),
                )
            }
        }
        results
    }

    override suspend fun createBackup(
        romLabel: String,
        properties: List<RomPropertyEntry>,
    ): Result<RomBackupSnapshot> = withContext(Dispatchers.IO) {
        try {
            val id = "rom_bak_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            val now = System.currentTimeMillis()
            val propsObj = JSONObject()
            val propsMap = linkedMapOf<String, String>()
            properties.filter { it.status != DiagnosticStatus.UNABLE_TO_INSPECT }.forEach { entry ->
                propsObj.put(entry.key, entry.currentValue)
                propsMap[entry.key] = entry.currentValue
            }
            val root = JSONObject().apply {
                put("id", id)
                put("createdAtMs", now)
                put("romLabel", romLabel)
                put("properties", propsObj)
            }
            val file = File(backupDir, "$id.json")
            file.writeText(root.toString(2))
            Result.success(
                RomBackupSnapshot(
                    id = id,
                    createdAtMs = now,
                    romLabel = romLabel,
                    propertyCount = propsMap.size,
                    filePath = file.absolutePath,
                    propertiesMap = propsMap,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun listBackups(): List<RomBackupSnapshot> = withContext(Dispatchers.IO) {
        val files = backupDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: return@withContext emptyList()

        files.mapNotNull { file ->
            try {
                val json = JSONObject(file.readText())
                val propsJson = json.optJSONObject("properties") ?: JSONObject()
                val map = linkedMapOf<String, String>()
                val keys = propsJson.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = propsJson.optString(k)
                }
                RomBackupSnapshot(
                    id = json.optString("id", file.nameWithoutExtension),
                    createdAtMs = json.optLong("createdAtMs", file.lastModified()),
                    romLabel = json.optString("romLabel", "Android Build"),
                    propertyCount = map.size,
                    filePath = file.absolutePath,
                    propertiesMap = map,
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun deleteBackup(backupId: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = backupId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        val file = File(backupDir, "$safeName.json")
        file.exists() && file.delete()
    }
}
