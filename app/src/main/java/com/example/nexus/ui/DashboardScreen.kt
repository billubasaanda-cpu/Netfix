package com.example.nexus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.MinimalCard
import com.example.ui.components.MinimalProgressBar
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.LocalNexusColors
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: NexusUiState,
    onToggleTheme: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onStartFullScan: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenRepairCenter: () -> Unit,
    onOpenRomConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = uiState.telemetry
    val semantic = LocalNexusColors.current

    val scoreColor = when (val s = t.computedHealthScore) {
        null -> MaterialTheme.colorScheme.onSurfaceVariant
        in 80..100 -> semantic.healthy
        in 55..79 -> semantic.warning
        else -> semantic.critical
    }

    val freeRamGb = t.availRamBytes / (1024.0 * 1024.0 * 1024.0)
    val totalRamGb = t.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
    val usedStorageGb = t.usedStorageBytes / (1024.0 * 1024.0 * 1024.0)
    val totalStorageGb = t.totalStorageBytes / (1024.0 * 1024.0 * 1024.0)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Minimalist Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NEXUS OS",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "System Diagnostics & Maintenance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("toggle_theme_button"),
                    ) {
                        Icon(
                            imageVector = if (uiState.isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (uiState.isDarkTheme) "Switch to off-white theme" else "Switch to pure black theme",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onRefreshTelemetry,
                        enabled = !uiState.isRefreshingTelemetry,
                        modifier = Modifier.testTag("refresh_telemetry_button"),
                    ) {
                        if (uiState.isRefreshingTelemetry) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 1.8.dp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh live telemetry",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // System Health Summary — Clean Numeric Readout, Zero Neon Rings
        item {
            MinimalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SYSTEM HEALTH",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = t.computedHealthScore?.toString() ?: "--",
                                style = MaterialTheme.typography.displayLarge,
                                color = scoreColor,
                            )
                            Text(
                                text = "/ 100",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                    MonospaceBadge(
                        text = if (uiState.latestScanResult != null) "SCANNED" else "LIVE TELEMETRY",
                        accentColor = scoreColor,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = t.healthScoreBasis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(14.dp))
                MinimalProgressBar(
                    fraction = (t.computedHealthScore ?: 0) / 100f,
                    color = scoreColor,
                )

                val scan = uiState.latestScanResult
                if (scan != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MonospaceBadge(
                            text = "${scan.criticalCount} CRITICAL",
                            accentColor = if (scan.criticalCount > 0) semantic.critical else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MonospaceBadge(
                            text = "${scan.warningCount} WARN",
                            accentColor = if (scan.warningCount > 0) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MonospaceBadge(
                            text = "${scan.healthyCount} OK",
                            accentColor = semantic.healthy,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            onStartFullScan()
                            onOpenScanner()
                        },
                        enabled = !uiState.isScanning,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_run_scan_button"),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.isScanning) "Scanning..." else "Run Diagnostic Scan",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                val actionableCount = scan?.findings?.count {
                    it.status == DiagnosticStatus.CRITICAL || it.status == DiagnosticStatus.WARNING
                } ?: 0
                if (actionableCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenRepairCenter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_open_repair_button"),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = "Open Repair Center ($actionableCount issue${if (actionableCount == 1) "" else "s"})",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        // Hardware & OS Identity (Apple System Settings table)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Device & Build",
                    trailing = if (t.isCustomRom) "CUSTOM ROM" else "STOCK OS",
                )
                MinimalCard {
                    TelemetryRow(
                        label = "Device Model",
                        value = "${t.manufacturer} ${t.model}".trim(),
                    )
                    TelemetryRow(
                        label = "Android Version",
                        value = "${t.androidVersion} (API ${t.sdkInt})",
                    )
                    TelemetryRow(
                        label = "ROM Name",
                        value = t.customRomName,
                    )
                    TelemetryRow(
                        label = "Kernel Version",
                        value = if (t.kernelAccessible) t.kernelVersion else "Restricted by SELinux",
                    )
                    TelemetryRow(
                        label = "CPU Architecture",
                        value = "${t.cpuAbis.ifBlank { "Unknown" }} · ${t.cpuCores} cores",
                        showDivider = false,
                    )
                }
            }
        }

        // Memory & Storage Utilization
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Memory & Storage")
                MinimalCard {
                    // RAM
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Available RAM",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (t.totalRamBytes > 0L) {
                                String.format(Locale.US, "%.2f GB free / %.2f GB", freeRamGb, totalRamGb)
                            } else {
                                "Unavailable"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (t.isLowMemory) semantic.critical else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    MinimalProgressBar(
                        fraction = t.ramUsageFraction,
                        color = when {
                            t.isLowMemory || t.ramUsageFraction >= 0.90f -> semantic.critical
                            t.ramUsageFraction >= 0.80f -> semantic.warning
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Storage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Storage Usage",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (t.totalStorageBytes > 0L) {
                                String.format(Locale.US, "%.1f GB / %.1f GB", usedStorageGb, totalStorageGb)
                            } else {
                                "Unavailable"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    MinimalProgressBar(
                        fraction = t.storageUsageFraction,
                        color = when {
                            t.storageUsageFraction >= 0.90f -> semantic.critical
                            t.storageUsageFraction >= 0.80f -> semantic.warning
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
        }

        // Power, Thermal & Network Live Status
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Power, Thermal & Network")
                MinimalCard {
                    TelemetryRow(
                        label = "Battery Level",
                        value = "${t.batteryPercent?.let { "$it%" } ?: "Unavailable"} · ${t.batteryStatusLabel} (${t.batteryHealthLabel})",
                    )
                    TelemetryRow(
                        label = "Battery Temperature",
                        value = t.batteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable",
                        valueColor = when {
                            (t.batteryTempC ?: 0f) >= 44f -> semantic.critical
                            (t.batteryTempC ?: 0f) >= 40f -> semantic.warning
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    TelemetryRow(
                        label = "Thermal Status",
                        value = t.thermalStatusLabel,
                    )
                    TelemetryRow(
                        label = "Network Status",
                        value = buildString {
                            append(if (t.networkConnected) t.networkTransportLabel else "Offline")
                            if (t.networkConnected) {
                                append(if (t.networkValidated) " · Validated" else " · Unvalidated")
                            }
                            if (t.livePingMs != null) {
                                append(" · ${t.livePingMs} ms")
                            }
                        },
                        valueColor = if (t.networkConnected && t.networkValidated) {
                            semantic.healthy
                        } else if (!t.networkConnected) {
                            semantic.critical
                        } else {
                            semantic.warning
                        },
                        showDivider = false,
                    )
                }
            }
        }

        // Custom ROM Quick Action
        item {
            MinimalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ROM Configuration Inspector",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Audit ${t.customRomName} build properties, syntax integrity, and local JSON backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = onOpenRomConfig,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dashboard_open_rom_config_button"),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Inspect", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
