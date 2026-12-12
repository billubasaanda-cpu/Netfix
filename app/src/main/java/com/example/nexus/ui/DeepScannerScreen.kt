package com.example.nexus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.ScanModuleType
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.MinimalCard
import com.example.ui.components.MinimalProgressBar
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalNexusColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeepScannerScreen(
    uiState: NexusUiState,
    onStartFullScan: () -> Unit,
    onRunModuleScan: (ScanModuleType) -> Unit,
    onSelectInstalledGame: (String?) -> Unit,
    onRefreshInstalledGames: () -> Unit,
    onRepairFinding: (DiagnosticFinding) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedStatusFilter by remember { mutableStateOf<DiagnosticStatus?>(null) }
    var selectedModuleFilter by remember { mutableStateOf<ScanModuleType?>(null) }

    val scan = uiState.latestScanResult
    val filteredFindings = remember(scan, selectedStatusFilter, selectedModuleFilter) {
        scan?.findings.orEmpty().filter { finding ->
            (selectedStatusFilter == null || finding.status == selectedStatusFilter) &&
                (selectedModuleFilter == null || finding.module == selectedModuleFilter)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column {
                Text(
                    text = "System Scanner",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Run a complete diagnostic audit or inspect System, Network, Custom ROM, Gaming, and Storage independently.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Primary Full Scan + Independent Module Runners
        item {
            MinimalCard {
                Button(
                    onClick = onStartFullScan,
                    enabled = !uiState.isScanning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("start_full_deep_scan_button"),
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
                        text = if (uiState.isScanning && uiState.activeModuleScanning == null) {
                            "Running Full Scan..."
                        } else {
                            "Run All 5 Modules"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "INDEPENDENT MODULE INSPECTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScanModuleType.entries.forEach { module ->
                        val isThisRunning = uiState.isScanning && uiState.activeModuleScanning == module
                        OutlinedButton(
                            onClick = { onRunModuleScan(module) },
                            enabled = !uiState.isScanning,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("run_module_${module.name.lowercase()}"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isThisRunning) "${module.shortLabel}..." else module.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                val progress = uiState.scanProgress
                if (uiState.isScanning && progress != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = LocalNexusColors.current.hairline)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = progress.currentModule.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${(progress.progressFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    MinimalProgressBar(fraction = progress.progressFraction)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = progress.logLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // User-Selected Game Diagnostics (Zero Hardcoded Games)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "Game Diagnostics",
                    trailing = "${uiState.installedGames.size} DETECTED",
                )
                MinimalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SportsEsports,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Select Installed Game",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = onRefreshInstalledGames,
                            modifier = Modifier.testTag("refresh_games_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh installed games list",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = "Games are never pre-added automatically. Select any installed game detected by Android to inspect thermal, RAM, network stability, and compatibility without touching game files or anti-cheat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (uiState.installedGames.isEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, LocalNexusColors.current.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "No installed games tagged CATEGORY_GAME were found on this device. Device-level thermal, RAM, and network gaming checks remain available.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = uiState.selectedGamePackage == null,
                                onClick = { onSelectInstalledGame(null) },
                                label = { Text("Device Only", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                            uiState.installedGames.forEach { game ->
                                FilterChip(
                                    selected = uiState.selectedGamePackage == game.packageName,
                                    onClick = { onSelectInstalledGame(game.packageName) },
                                    label = {
                                        Text(
                                            text = "${game.displayName} (v${game.versionName})",
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { onRunModuleScan(ScanModuleType.GAMING) },
                        enabled = !uiState.isScanning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("run_game_diagnostics_button"),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = if (uiState.selectedGamePackage != null) {
                                "Run Selected Game Diagnostics"
                            } else {
                                "Run Device Gaming Diagnostics"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        // Evidence Findings Filters & List
        if (scan != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Diagnostic Evidence",
                        trailing = "${filteredFindings.size} / ${scan.findings.size}",
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = selectedStatusFilter == null,
                            onClick = { selectedStatusFilter = null },
                            label = { Text("All (${scan.findings.size})", style = MaterialTheme.typography.labelSmall) },
                        )
                        DiagnosticStatus.entries.forEach { status ->
                            val count = scan.findings.count { it.status == status }
                            FilterChip(
                                selected = selectedStatusFilter == status,
                                onClick = {
                                    selectedStatusFilter = if (selectedStatusFilter == status) null else status
                                },
                                label = { Text("${status.label} ($count)", style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ScanModuleType.entries.forEach { mod ->
                            FilterChip(
                                selected = selectedModuleFilter == mod,
                                onClick = {
                                    selectedModuleFilter = if (selectedModuleFilter == mod) null else mod
                                },
                                label = { Text(mod.shortLabel, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }

            items(filteredFindings, key = { it.id }) { finding ->
                MinimalFindingCard(
                    finding = finding,
                    onRepairClick = { onRepairFinding(finding) },
                )
            }
        } else if (!uiState.isScanning) {
            item {
                MinimalCard {
                    Text(
                        text = "No scan results yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Trigger a full scan or any individual module above. Every result displays real measured evidence directly from Android APIs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun MinimalFindingCard(
    finding: DiagnosticFinding,
    onRepairClick: () -> Unit,
) {
    val semantic = LocalNexusColors.current
    MinimalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonospaceBadge(text = finding.module.shortLabel.uppercase())
            StatusPill(status = finding.status)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = finding.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = finding.technicalExplanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, semantic.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = finding.evidence,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(10.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Recommendation: ${finding.recommendedFix}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (finding.requiresAdvancedPermission && !finding.advancedPermissionNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Permission required: ${finding.advancedPermissionNote}",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.warning,
            )
        }
        if (finding.repairActionId != null && !finding.repairButtonLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRepairClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("finding_repair_${finding.id}"),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = finding.repairButtonLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
