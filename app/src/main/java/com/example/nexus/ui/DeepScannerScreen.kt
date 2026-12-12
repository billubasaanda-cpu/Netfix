package com.example.nexus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.ScanModuleType
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.DiagnosticStatusBadge
import com.example.ui.components.NexusCard
import com.example.ui.components.NexusHealthRing
import com.example.ui.components.diagnosticStatusColor
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.InspectSlate
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.NexusPurpleSoft
import com.example.ui.theme.TacticalOutline

@Composable
fun DeepScannerScreen(
    uiState: NexusUiState,
    isSignedIn: Boolean,
    onRunScan: () -> Unit,
    onLaunchRepairForFinding: (DiagnosticFinding) -> Unit,
    onSaveSummaryToCloud: () -> Unit,
    onOpenToolsCloudSignIn: () -> Unit,
) {
    var selectedModule by remember { mutableStateOf<ScanModuleType?>(null) }
    var selectedStatus by remember { mutableStateOf<DiagnosticStatus?>(null) }

    val result = uiState.latestScanResult
    val filteredFindings = remember(result, selectedModule, selectedStatus) {
        result?.findings.orEmpty().filter { finding ->
            (selectedModule == null || finding.module == selectedModule) &&
                (selectedStatus == null || finding.status == selectedStatus)
        }
    }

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
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DEEP SYSTEM SCANNER",
                            style = MaterialTheme.typography.headlineMedium,
                            color = IceWhite,
                        )
                        Text(
                            text = "5-Module Android, Custom ROM, Network, Gaming & Storage Audit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onRunScan,
                        enabled = !uiState.isScanning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = IceWhite,
                        ),
                        modifier = Modifier.testTag("scanner_run_button"),
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (result == null) "SCAN" else "RE-SCAN", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Active Scan Progress Card
            if (uiState.isScanning) {
                item {
                    val prog = uiState.scanProgress
                    NexusCard(borderColor = ElectricBlueBright.copy(alpha = 0.6f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                color = ElectricBlueBright,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp),
                            )
                            Column {
                                Text(
                                    text = prog?.currentModule?.label ?: "Initializing Diagnostic Engine...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IceWhite,
                                )
                                Text(
                                    text = prog?.logLine ?: "Collecting genuine Android system telemetry...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ElectricBlueBright,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { prog?.progressFraction ?: 0.08f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp),
                            color = ElectricBlueBright,
                            trackColor = DeepGraphite,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ScanModuleType.entries.forEach { mod ->
                                val done = prog?.completedModules?.contains(mod) == true
                                val active = prog?.currentModule == mod
                                val color = when {
                                    done -> NeonEmerald
                                    active -> ElectricBlueBright
                                    else -> MutedSteel
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = color.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                                ) {
                                    Text(
                                        text = mod.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (result == null && !uiState.isScanning) {
                item {
                    NexusCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radar,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = "Ready for Full System Audit",
                                style = MaterialTheme.typography.titleLarge,
                                color = IceWhite,
                            )
                            Text(
                                text = "Executes real diagnostics across Android System, Custom ROM properties, DNS/Latency/Packet Loss, Installed Games & Storage headroom. No synthetic or mock results are ever generated.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSteel,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else if (result != null) {
                // Result Summary Hero
                item {
                    NexusCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            NexusHealthRing(
                                score = result.healthScore,
                                subtitle = "SCORE",
                                size = 108.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ScanCountTile("HEALTHY", result.healthyCount, NeonEmerald, Modifier.weight(1f))
                                    ScanCountTile("WARNING", result.warningCount, HighAmber, Modifier.weight(1f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ScanCountTile("CRITICAL", result.criticalCount, CriticalCrimson, Modifier.weight(1f))
                                    ScanCountTile("UNABLE", result.unableToInspectCount, InspectSlate, Modifier.weight(1f))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Consent-gated Cloud Backup action
                        if (isSignedIn) {
                            OutlinedButton(
                                onClick = onSaveSummaryToCloud,
                                enabled = !uiState.isUploadingCloudBackup,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_scan_cloud_button"),
                                border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.55f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudUpload,
                                    contentDescription = null,
                                    tint = ElectricBlueBright,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (uiState.isUploadingCloudBackup) "SAVING TO CLOUD..." else "SAVE SUMMARY TO FIREBASE CLOUD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricBlueBright,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOpenToolsCloudSignIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("prompt_cloud_signin_button"),
                                border = BorderStroke(1.dp, TacticalOutline),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudUpload,
                                    contentDescription = null,
                                    tint = MutedSteel,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "OPTIONAL: SIGN IN TO BACK UP REPORTS TO CLOUD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedSteel,
                                )
                            }
                        }
                    }
                }

                // Detected Games Card (if any detected)
                if (result.installedGames.isNotEmpty()) {
                    item {
                        NexusCard(borderColor = NexusPurple.copy(alpha = 0.45f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SportsEsports,
                                    contentDescription = null,
                                    tint = NexusPurpleSoft,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "INSTALLED GAMES DETECTED (${result.installedGames.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = IceWhite,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                result.installedGames.forEach { game ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = DeepGraphite,
                                        border = BorderStroke(1.dp, NexusPurple.copy(alpha = 0.45f)),
                                    ) {
                                        Text(
                                            text = "${game.displayName} (${game.versionName})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IceWhite,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Module & Status Filter Chips
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = selectedModule == null,
                                onClick = { selectedModule = null },
                                label = { Text("All Modules", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                                    selectedLabelColor = ElectricBlueBright,
                                ),
                            )
                            ScanModuleType.entries.forEach { mod ->
                                FilterChip(
                                    selected = selectedModule == mod,
                                    onClick = { selectedModule = if (selectedModule == mod) null else mod },
                                    label = { Text(mod.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                                        selectedLabelColor = ElectricBlueBright,
                                    ),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DiagnosticStatus.entries.forEach { status ->
                                val c = diagnosticStatusColor(status)
                                FilterChip(
                                    selected = selectedStatus == status,
                                    onClick = { selectedStatus = if (selectedStatus == status) null else status },
                                    label = { Text(status.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = c.copy(alpha = 0.2f),
                                        selectedLabelColor = c,
                                    ),
                                )
                            }
                        }
                    }
                }

                // Categorized Findings List
                items(filteredFindings, key = { it.id }) { finding ->
                    DiagnosticFindingCard(
                        finding = finding,
                        onLaunchRepair = { onLaunchRepairForFinding(finding) },
                    )
                }
            }
        }
    }
}

@Composable
fun DiagnosticFindingCard(
    finding: DiagnosticFinding,
    onLaunchRepair: () -> Unit,
) {
    val statusColor = diagnosticStatusColor(finding.status)
    NexusCard(
        borderColor = statusColor.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${finding.module.shortLabel.uppercase()} • ${finding.category.label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBlueBright,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = finding.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            DiagnosticStatusBadge(status = finding.status)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = finding.technicalExplanation,
            style = MaterialTheme.typography.bodySmall,
            color = IceWhite.copy(alpha = 0.9f),
        )

        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = DeepGraphite.copy(alpha = 0.72f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("EVIDENCE: ${finding.evidence}", style = MaterialTheme.typography.labelSmall, color = ElectricBlueBright)
                Text("CAUSE: ${finding.possibleCause}", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                Text("RECOMMENDED FIX: ${finding.recommendedFix}", style = MaterialTheme.typography.bodySmall, color = NeonEmerald)
            }
        }

        if (finding.requiresAdvancedPermission && !finding.advancedPermissionNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = HighAmber,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = finding.advancedPermissionNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = HighAmber,
                )
            }
        }

        // Fix Button ONLY when a genuine implementation exists
        if (!finding.repairActionId.isNullOrBlank() && !finding.repairButtonLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onLaunchRepair,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlue,
                    contentColor = IceWhite,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("repair_action_${finding.id}"),
            ) {
                Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = finding.repairButtonLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ScanCountTile(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = DeepGraphite.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("$count", style = MaterialTheme.typography.titleLarge, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MutedSteel)
        }
    }
}
