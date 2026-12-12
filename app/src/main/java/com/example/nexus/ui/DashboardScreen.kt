package com.example.nexus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.LiveLatencySparklineChart
import com.example.ui.components.NexusCard
import com.example.ui.components.NexusHealthRing
import com.example.ui.components.ResourceBarMeter
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.NexusPurpleSoft
import com.example.ui.theme.TacticalOutline
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: NexusUiState,
    onRefreshTelemetry: () -> Unit,
    onRunDeepScan: () -> Unit,
    onOpenRomConfig: () -> Unit,
    onOpenTools: () -> Unit,
) {
    val t = uiState.telemetry

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            ElectricBlue.copy(alpha = 0.28f),
                                            NexusPurple.copy(alpha = 0.24f),
                                        ),
                                    ),
                                )
                                .border(
                                    1.2.dp,
                                    Brush.linearGradient(listOf(ElectricBlueBright, NexusPurpleSoft)),
                                    RoundedCornerShape(13.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeveloperBoard,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.brand_wordmark),
                                style = MaterialTheme.typography.headlineMedium,
                                color = IceWhite,
                            )
                            Text(
                                text = stringResource(R.string.brand_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright,
                            )
                        }
                    }

                    IconButton(
                        onClick = onRefreshTelemetry,
                        enabled = !uiState.isRefreshingTelemetry,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_telemetry_button"),
                    ) {
                        if (uiState.isRefreshingTelemetry) {
                            CircularProgressIndicator(
                                color = ElectricBlueBright,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.cd_refresh_telemetry),
                                tint = IceWhite,
                            )
                        }
                    }
                }
            }

            // Hero Health Gauge & Deep Scan Action
            item {
                NexusCard(
                    borderColor = ElectricBlue.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        NexusHealthRing(
                            score = t.computedHealthScore,
                            subtitle = "HEALTH",
                            size = 128.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "${t.manufacturer} ${t.model}".trim(),
                                style = MaterialTheme.typography.titleLarge,
                                color = IceWhite,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = t.customRomName,
                                style = MaterialTheme.typography.labelMedium,
                                color = NexusPurpleSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = t.healthScoreBasis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onRunDeepScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("dashboard_deep_scan_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = IceWhite,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.isScanning) "SCAN IN PROGRESS..." else stringResource(R.string.action_scan_now),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // OS, Custom ROM & Kernel Identity Card
            item {
                NexusCard {
                    SectionHeaderRow(
                        icon = Icons.Filled.PhoneAndroid,
                        title = "DEVICE, OS & CUSTOM ROM",
                        accent = ElectricBlueBright,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    KeyValueRow("Manufacturer / Model", "${t.manufacturer} ${t.model}")
                    KeyValueRow("Device / Board", "${t.deviceCodename} • ${t.hardwareBoard}")
                    KeyValueRow("Android Version", t.androidVersion)
                    KeyValueRow("Security Patch", t.securityPatch)
                    KeyValueRow("ROM / Build", "${t.customRomName} (${t.customRomBuild.ifBlank { t.buildType }})")
                    KeyValueRow("Build Type / Tags", "${t.buildType} • ${t.buildTags}")
                    KeyValueRow("Kernel Version", t.kernelVersion)
                }
            }

            // Live Resource Utilization Meters (RAM + Storage)
            item {
                NexusCard {
                    SectionHeaderRow(
                        icon = Icons.Filled.Memory,
                        title = "CPU, MEMORY & STORAGE",
                        accent = NexusPurpleSoft,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    KeyValueRow("CPU Cores / ABI", "${t.cpuCores} Cores • ${t.cpuAbis}")
                    KeyValueRow("SoC / Hardware", t.cpuHardware)
                    KeyValueRow("CPU Clock", t.cpuFreqLabel)

                    Spacer(modifier = Modifier.height(12.dp))

                    val usedRamGb = t.usedRamBytes / (1024.0 * 1024.0 * 1024.0)
                    val totalRamGb = t.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
                    val ramPct = (t.ramUsageFraction * 100f).toInt()
                    ResourceBarMeter(
                        label = "RAM USAGE",
                        valueText = "$ramPct% (${String.format(Locale.US, "%.1f", usedRamGb)} / ${String.format(Locale.US, "%.1f", totalRamGb)} GB)",
                        detailText = if (t.isLowMemory) "Android low-memory flag active" else "${t.availRamBytes / (1024L * 1024L)} MB immediately available",
                        fraction = t.ramUsageFraction,
                        accentColor = if (ramPct >= 88) CriticalCrimson else if (ramPct >= 78) HighAmber else ElectricBlueBright,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val usedStorageGb = t.usedStorageBytes / (1024.0 * 1024.0 * 1024.0)
                    val totalStorageGb = t.totalStorageBytes / (1024.0 * 1024.0 * 1024.0)
                    val freeStorageGb = t.availStorageBytes / (1024.0 * 1024.0 * 1024.0)
                    val storagePct = (t.storageUsageFraction * 100f).toInt()
                    ResourceBarMeter(
                        label = "INTERNAL STORAGE",
                        valueText = "$storagePct% (${String.format(Locale.US, "%.1f", usedStorageGb)} / ${String.format(Locale.US, "%.1f", totalStorageGb)} GB)",
                        detailText = "${String.format(Locale.US, "%.2f", freeStorageGb)} GB free on /data partition",
                        fraction = t.storageUsageFraction,
                        accentColor = if (storagePct >= 90) CriticalCrimson else if (storagePct >= 80) HighAmber else NexusPurpleSoft,
                    )
                }
            }

            // Battery & Thermal 2-Column Telemetry Grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val tempColor = when {
                        t.batteryTempC == null -> MutedSteel
                        t.batteryTempC >= 44f -> CriticalCrimson
                        t.batteryTempC >= 39f -> HighAmber
                        else -> NeonEmerald
                    }
                    DashboardMetricTile(
                        title = "BATTERY & TEMP",
                        value = "${t.batteryPercent ?: "--"}% • ${t.batteryTempC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "--"}",
                        subtitle = "${t.batteryHealthLabel} • ${t.batteryStatusLabel}",
                        accent = tempColor,
                        icon = Icons.Filled.BatteryChargingFull,
                        modifier = Modifier.weight(1f),
                    )
                    val thermalColor = when {
                        t.thermalStatusCode >= 3 -> CriticalCrimson
                        t.thermalStatusCode == 2 -> HighAmber
                        t.thermalStatusCode >= 0 -> NeonEmerald
                        else -> MutedSteel
                    }
                    DashboardMetricTile(
                        title = "THERMAL STATUS",
                        value = t.thermalStatusLabel,
                        subtitle = t.thermalHeadroom?.let { "Headroom: ${String.format(Locale.US, "%.2f", it)}" }
                            ?: if (t.isPowerSaveMode) "Power Saver Active" else "Live PowerManager",
                        accent = thermalColor,
                        icon = Icons.Filled.Thermostat,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Network Connectivity & Live Latency Sparkline
            item {
                NexusCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeaderRow(
                            icon = if (t.networkConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            title = "NETWORK & LIVE LATENCY",
                            accent = if (t.networkValidated) NeonEmerald else HighAmber,
                        )
                        Text(
                            text = t.livePingMs?.let { "$it ms" } ?: "-- ms",
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricBlueBright,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusChip(
                            label = t.networkTransportLabel,
                            color = if (t.networkConnected) ElectricBlueBright else CriticalCrimson,
                        )
                        StatusChip(
                            label = if (t.vpnActive) "VPN Active" else "Direct Route",
                            color = if (t.vpnActive) NexusPurpleSoft else NeonEmerald,
                        )
                        StatusChip(
                            label = if (t.privateDnsHost != null) "Private DNS" else "System DNS",
                            color = MutedSteel,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LiveLatencySparklineChart(samplesMs = uiState.liveLatencyHistoryMs)
                }
            }

            // Quick Utility Shortcuts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        onClick = onOpenRomConfig,
                        shape = RoundedCornerShape(16.dp),
                        color = DeepGraphite.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, NexusPurple.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("shortcut_rom_config"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = NexusPurpleSoft,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("ROM Config", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                            Text("Build props & backups", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                    }

                    Surface(
                        onClick = onOpenTools,
                        shape = RoundedCornerShape(16.dp),
                        color = DeepGraphite.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("shortcut_access_tools"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Access & Tools", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                            Text("ADB, Shizuku, VPN, OTA", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    icon: ImageVector,
    title: String,
    accent: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = IceWhite,
        )
    }
}

@Composable
private fun KeyValueRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSteel,
            modifier = Modifier.weight(0.42f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value.ifBlank { "Unavailable" },
            style = MaterialTheme.typography.labelMedium,
            color = IceWhite,
            modifier = Modifier.weight(0.58f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DashboardMetricTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    NexusCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.4f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MutedSteel)
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSteel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatusChip(
    label: String,
    color: Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
