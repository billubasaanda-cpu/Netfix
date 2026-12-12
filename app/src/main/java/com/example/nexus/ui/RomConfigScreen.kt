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
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.nexus.model.RomBackupSnapshot
import com.example.nexus.model.RomConfigFileInfo
import com.example.nexus.model.RomPropertyEntry
import com.example.nexus.viewmodel.NexusUiState
import com.example.ui.components.MinimalCard
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryRow
import com.example.ui.theme.LocalNexusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RomConfigScreen(
    uiState: NexusUiState,
    onRefreshConfig: () -> Unit,
    onCreateBackup: () -> Unit,
    onVerifyBackup: (RomBackupSnapshot) -> Unit,
    onDeleteBackup: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Properties", "Files & Syntax", "Backups")
    val t = uiState.telemetry
    val semantic = LocalNexusColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "crDroid & ROM Config",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Read-only build inspector, syntax audit, safe reference comparison, and local JSON backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefreshConfig,
                    enabled = !uiState.isLoadingRomConfig,
                    modifier = Modifier.testTag("refresh_rom_config_button"),
                ) {
                    if (uiState.isLoadingRomConfig) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 1.8.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh ROM configuration",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Detected ROM Profile Summary
        item {
            MinimalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = t.customRomName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    MonospaceBadge(
                        text = if (t.isCustomRom) "CUSTOM ROM" else "STOCK / AOSP",
                        accentColor = if (t.isCustomRom) semantic.healthy else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TelemetryRow(label = "Build ID", value = t.customRomBuild.ifBlank { "Unavailable" })
                TelemetryRow(label = "Variant / Tags", value = "${t.buildType} · ${t.buildTags}")
                TelemetryRow(
                    label = "Verified Boot",
                    value = t.verifiedBootState ?: "Not exposed",
                    showDivider = false,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Custom ROM differences from stock AOSP defaults are never marked broken without concrete evidence. Protected system partitions are never edited without explicit authorization.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        modifier = Modifier.testTag("rom_tab_$index"),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    SectionHeader(
                        title = "Inspected Build Properties",
                        trailing = "${uiState.romProperties.size} KEYS",
                    )
                }
                items(uiState.romProperties, key = { it.key }) { prop ->
                    RomPropertyMinimalCard(prop)
                }
            }

            1 -> {
                item {
                    SectionHeader(
                        title = "System Configuration Files",
                        trailing = "${uiState.romConfigFiles.count { it.accessible }}/${uiState.romConfigFiles.size} READABLE",
                    )
                }
                items(uiState.romConfigFiles, key = { it.path }) { fileInfo ->
                    RomConfigFileMinimalCard(fileInfo)
                }
            }

            2 -> {
                item {
                    MinimalCard {
                        Text(
                            text = "Local Configuration Backups",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Save a verified JSON snapshot of all inspected properties to app-private storage before making any system or ADB modifications, then compare live state against any snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onCreateBackup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_rom_backup_button"),
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Backup,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create Local JSON Backup", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                if (uiState.romBackups.isEmpty()) {
                    item {
                        MinimalCard {
                            Text(
                                text = "No backups stored yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(uiState.romBackups, key = { it.id }) { backup ->
                        val fmt = remember { SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US) }
                        val isVerified = uiState.verifiedBackupId == backup.id
                        MinimalCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = backup.romLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${fmt.format(Date(backup.createdAtMs))} · ${backup.propertyCount} properties",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteBackup(backup.id) },
                                    modifier = Modifier.testTag("delete_backup_${backup.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete backup",
                                        tint = semantic.critical,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = backup.filePath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onVerifyBackup(backup) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("verify_backup_${backup.id}"),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verify vs Live Device State", style = MaterialTheme.typography.labelLarge)
                            }

                            if (isVerified && uiState.backupDiffItems.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = semantic.hairline)
                                Spacer(modifier = Modifier.height(10.dp))
                                val driftCount = uiState.backupDiffItems.count { it.changed }
                                Text(
                                    text = if (driftCount == 0) {
                                        "VERIFIED MATCH · All ${uiState.backupDiffItems.size} properties match live state."
                                    } else {
                                        "$driftCount PROPERTY DIFFERENCE(S) DETECTED"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (driftCount == 0) semantic.healthy else semantic.warning,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                uiState.backupDiffItems.filter { it.changed }.forEach { diff ->
                                    Text(
                                        text = "${diff.key}: saved='${diff.backupValue}' → live='${diff.liveValue}'",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun RomPropertyMinimalCard(prop: RomPropertyEntry) {
    val semantic = LocalNexusColors.current
    MinimalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = prop.key,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(status = prop.status)
        }
        Spacer(modifier = Modifier.height(10.dp))
        TelemetryRow(label = "Current Value", value = prop.currentValue)
        TelemetryRow(
            label = "Safe Reference",
            value = prop.safeReferenceDefault,
            showDivider = false,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = prop.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = prop.note,
            style = MaterialTheme.typography.labelSmall,
            color = if (prop.differsFromAospDefault) semantic.warning else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RomConfigFileMinimalCard(info: RomConfigFileInfo) {
    var expanded by remember { mutableStateOf(false) }
    val semantic = LocalNexusColors.current

    MinimalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = info.path,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MonospaceBadge(
                text = when {
                    !info.accessible -> "PROTECTED"
                    info.writable -> "READ/WRITE"
                    else -> "READ-ONLY"
                },
                accentColor = if (info.accessible) semantic.healthy else semantic.neutral,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        if (!info.accessible) {
            Text(
                text = info.accessError ?: "Unable to read file under Android sandbox.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${info.lineCount} lines · ${info.sizeBytes} bytes · ${info.syntaxIssues.size} syntax issue(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (info.syntaxIssues.isNotEmpty()) semantic.warning else semantic.healthy,
                )
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("expand_file_${info.path.replace("/", "_")}"),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Hide file contents" else "Show file contents",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (info.syntaxIssues.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = semantic.warningContainer,
                    border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        info.syntaxIssues.take(5).forEach { issue ->
                            Text(
                                text = "Line ${issue.lineNumber} [${issue.issueType}]: ${issue.detail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.warning,
                            )
                        }
                    }
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, semantic.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = info.contentPreview.ifBlank { "(empty file)" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}
