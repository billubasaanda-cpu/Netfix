package com.example.nexus.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.RepairSessionStep
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.NexusCard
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
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline

@Composable
fun RepairCenterScreen(
    uiState: NexusUiState,
    onRunDeepScan: () -> Unit,
    onPrepareRepair: (DiagnosticFinding) -> Unit,
    onRollbackRepair: (RepairSessionStep) -> Unit,
) {
    val actionableFindings = uiState.latestScanResult?.findings
        ?.filter { !it.repairActionId.isNullOrBlank() }
        .orEmpty()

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
                Column {
                    Text(
                        text = "SYSTEM REPAIR ENGINE",
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceWhite,
                    )
                    Text(
                        text = "7-Step Protocol: Read → Explain → Backup → Confirm → Apply → Verify → Rollback",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricBlueBright,
                    )
                }
            }

            // Safety Guarantee Card
            item {
                NexusCard(borderColor = NeonEmerald.copy(alpha = 0.4f)) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Every repair reads current live state, creates a local JSON backup snapshot, requires explicit confirmation, and verifies results afterward. Protected system files are never overwritten without verified privileges.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                    }
                }
            }

            if (uiState.latestScanResult == null) {
                item {
                    NexusCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "Run Deep Scan to Populate Repairs",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite,
                            )
                            Text(
                                text = "Repair buttons are only shown for genuinely detected issues that have a real, verifiable Android implementation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = onRunDeepScan,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricBlue,
                                    contentColor = IceWhite,
                                ),
                                modifier = Modifier.testTag("repair_run_scan_button"),
                            ) {
                                Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("RUN DEEP SCAN", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            } else if (actionableFindings.isEmpty()) {
                item {
                    NexusCard(borderColor = NeonEmerald.copy(alpha = 0.45f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonEmerald)
                            Column {
                                Text("No Urgent Repairs Required", style = MaterialTheme.typography.titleMedium, color = IceWhite)
                                Text("All inspectable subsystems passed without requiring intervention.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                            }
                        }
                    }
                }
            } else {
                item {
                    Text(
                        text = "AVAILABLE VERIFIED REPAIRS (${actionableFindings.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MutedSteel,
                    )
                }

                items(actionableFindings, key = { it.id }) { finding ->
                    DiagnosticFindingCard(
                        finding = finding,
                        onLaunchRepair = { onPrepareRepair(finding) },
                    )
                }
            }

            if (uiState.completedRepairs.isNotEmpty()) {
                item {
                    Text(
                        text = "REPAIR AUDIT & ROLLBACK LOG (${uiState.completedRepairs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = NexusPurpleSoft,
                    )
                }

                items(uiState.completedRepairs, key = { "${it.finding.id}_${it.backupFilePath}" }) { record ->
                    NexusCard(
                        borderColor = when (record.verificationPassed) {
                            true -> NeonEmerald.copy(alpha = 0.5f)
                            false -> CriticalCrimson.copy(alpha = 0.5f)
                            null -> ElectricBlue.copy(alpha = 0.45f)
                        },
                    ) {
                        Text(record.finding.title, style = MaterialTheme.typography.titleMedium, color = IceWhite)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = record.verificationSummary ?: "Completed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel,
                        )
                        if (!record.backupFilePath.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Backup: ${record.backupFilePath.substringAfterLast("/")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright,
                            )
                        }
                        if (record.canRollback && !record.rolledBack) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onRollbackRepair(record) },
                                border = BorderStroke(1.dp, HighAmber.copy(alpha = 0.6f)),
                                modifier = Modifier.testTag("rollback_${record.finding.id}"),
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, tint = HighAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ROLLBACK FROM BACKUP", style = MaterialTheme.typography.labelSmall, color = HighAmber)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafeRepairWorkflowSheet(
    session: RepairSessionStep,
    onConfirmAndApply: () -> Unit,
    onRollback: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        contentColor = IceWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "SAFE REPAIR PROTOCOL",
                style = MaterialTheme.typography.titleSmall,
                color = ElectricBlueBright,
            )
            Text(
                text = session.finding.title,
                style = MaterialTheme.typography.titleLarge,
                color = IceWhite,
            )

            ProtocolStepCard("1. EXISTING CONFIGURATION READ", session.existingConfigRead)
            ProtocolStepCard("2. PROPOSED AUTHORIZED CHANGE", session.proposedChange)
            ProtocolStepCard(
                "3. PRE-CHANGE BACKUP SNAPSHOT",
                session.backupFilePath?.let { "Saved locally: ${it.substringAfterLast("/")}" }
                    ?: "Local JSON backup unavailable for this action.",
            )

            if (session.isCompleted || session.verificationSummary != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DeepGraphite,
                    border = BorderStroke(
                        1.dp,
                        when (session.verificationPassed) {
                            true -> NeonEmerald
                            false -> CriticalCrimson
                            null -> ElectricBlueBright
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = when (session.verificationPassed) {
                                true -> "6. VERIFICATION PASSED"
                                false -> "6. VERIFICATION FAILED"
                                null -> "6. GUIDED ACTION LAUNCHED"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when (session.verificationPassed) {
                                true -> NeonEmerald
                                false -> CriticalCrimson
                                null -> ElectricBlueBright
                            },
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = session.verificationSummary.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = IceWhite,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (session.isCompleted && session.canRollback && !session.rolledBack) {
                    OutlinedButton(
                        onClick = onRollback,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("sheet_rollback_button"),
                        border = BorderStroke(1.dp, HighAmber),
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, tint = HighAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ROLLBACK", style = MaterialTheme.typography.labelLarge, color = HighAmber)
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = IceWhite),
                    ) {
                        Text("DONE", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(0.42f)
                            .height(50.dp),
                        border = BorderStroke(1.dp, TacticalOutline),
                    ) {
                        Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = IceWhite)
                    }
                    Button(
                        onClick = onConfirmAndApply,
                        enabled = !session.isApplying,
                        modifier = Modifier
                            .weight(0.58f)
                            .height(50.dp)
                            .testTag("sheet_confirm_repair_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = IceWhite),
                    ) {
                        if (session.isApplying) {
                            CircularProgressIndicator(
                                color = IceWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("VERIFYING...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Text("CONFIRM & APPLY", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtocolStepCard(
    header: String,
    detail: String,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DeepGraphite.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(header, style = MaterialTheme.typography.labelSmall, color = NexusPurpleSoft)
            Spacer(modifier = Modifier.height(4.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = IceWhite)
        }
    }
}
