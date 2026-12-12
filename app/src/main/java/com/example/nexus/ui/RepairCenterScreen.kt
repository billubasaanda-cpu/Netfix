package com.example.nexus.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nexus.model.DiagnosticFinding
import com.example.nexus.model.DiagnosticStatus
import com.example.nexus.model.RepairSessionStep
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.MinimalCard
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalNexusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepairCenterScreen(
    uiState: NexusUiState,
    onRunScanFirst: () -> Unit,
    onPrepareRepair: (DiagnosticFinding) -> Unit,
    onConfirmAndExecute: () -> Unit,
    onDismissSession: () -> Unit,
    onRollbackRepair: (RepairSessionStep) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalNexusColors.current
    val scan = uiState.latestScanResult
    val issues = scan?.findings?.filter {
        it.status == DiagnosticStatus.CRITICAL ||
            it.status == DiagnosticStatus.WARNING ||
            it.repairActionId != null
    }.orEmpty()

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
                    text = "Repair Center",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Verified workflow: SCAN → DETECT → EXPLAIN → BACKUP → CONFIRM → REPAIR → VERIFY.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Strict Safety Guarantee Card
        item {
            MinimalCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Zero Fake Repairs",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "A Repair button appears only when an actual implementation exists. When Android restricts direct modification, Nexus OS explains the OS boundary and opens the exact System Settings screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (scan == null) {
            item {
                MinimalCard {
                    Text(
                        text = "Run a diagnostic scan first",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Repair tasks are generated exclusively from measured diagnostic evidence.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onRunScanFirst,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("repair_run_scan_button"),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text("Run Diagnostic Scan", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else if (issues.isEmpty()) {
            item {
                MinimalCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = semantic.healthy,
                        )
                        Column {
                            Text(
                                text = "No repairs required",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "All inspected subsystems reported nominal readings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            item {
                SectionHeader(
                    title = "Detected Items",
                    trailing = "${issues.size} ITEM${if (issues.size == 1) "" else "S"}",
                )
            }

            items(issues, key = { it.id }) { finding ->
                MinimalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonospaceBadge(text = finding.category.label.uppercase())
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
                        text = "Recommended fix: ${finding.recommendedFix}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (finding.requiresAdvancedPermission && !finding.advancedPermissionNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Permissions: ${finding.advancedPermissionNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.warning,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (finding.repairActionId != null && !finding.repairButtonLabel.isNullOrBlank()) {
                        Button(
                            onClick = { onPrepareRepair(finding) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("prepare_repair_${finding.id}"),
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Build,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = finding.repairButtonLabel,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    } else {
                        Text(
                            text = "Android prevents automated changes for this item without elevated OEM or ROM privileges.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Repair History & Rollback
        if (uiState.completedRepairs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Repair Log & Rollback",
                    trailing = "${uiState.completedRepairs.size}",
                )
            }
            items(uiState.completedRepairs) { step ->
                MinimalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = step.finding.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        MonospaceBadge(
                            text = when {
                                step.rolledBack -> "ROLLED BACK"
                                step.verificationPassed == true -> "VERIFIED"
                                else -> "GUIDED"
                            },
                            accentColor = when {
                                step.rolledBack -> semantic.warning
                                step.verificationPassed == true -> semantic.healthy
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (!step.verificationSummary.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = step.verificationSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (step.canRollback && !step.rolledBack) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onRollbackRepair(step) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("rollback_${step.finding.id}"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rollback from Backup", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    // 7-Step Safe Repair Confirmation Bottom Sheet
    val session = uiState.activeRepairSession
    if (session != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissSession,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            RepairProtocolSheetContent(
                session = session,
                onConfirm = onConfirmAndExecute,
                onRollback = { onRollbackRepair(session) },
                onClose = onDismissSession,
            )
        }
    }
}

@Composable
private fun RepairProtocolSheetContent(
    session: RepairSessionStep,
    onConfirm: () -> Unit,
    onRollback: () -> Unit,
    onClose: () -> Unit,
) {
    val semantic = LocalNexusColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "SAFE REPAIR PROTOCOL",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = session.finding.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        HorizontalDivider(color = semantic.hairline)

        ProtocolBlock(step = "1 · READ EXISTING STATE", body = session.existingConfigRead)
        ProtocolBlock(step = "2 · PROPOSED CHANGE", body = session.proposedChange)
        ProtocolBlock(
            step = "3 · LOCAL BACKUP SNAPSHOT",
            body = session.backupFilePath ?: "Snapshot not required for settings navigation.",
        )

        if (session.isCompleted || session.verificationSummary != null) {
            ProtocolBlock(
                step = if (session.rolledBack) "ROLLBACK COMPLETE" else "4 · VERIFICATION RESULT",
                body = session.verificationSummary ?: "Completed.",
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        if (!session.isCompleted) {
            Button(
                onClick = onConfirm,
                enabled = !session.isApplying,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("confirm_repair_button"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (session.isApplying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Applying & Verifying...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Text("Confirm & Execute Repair", style = MaterialTheme.typography.labelLarge)
                }
            }
        } else if (session.canRollback && !session.rolledBack) {
            OutlinedButton(
                onClick = onRollback,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sheet_rollback_button"),
                shape = MaterialTheme.shapes.small,
            ) {
                Text("Rollback from Backup", style = MaterialTheme.typography.labelLarge)
            }
        }

        OutlinedButton(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("close_repair_sheet_button"),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(if (session.isCompleted) "Done" else "Cancel", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ProtocolBlock(
    step: String,
    body: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = step,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, LocalNexusColors.current.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = body,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}
