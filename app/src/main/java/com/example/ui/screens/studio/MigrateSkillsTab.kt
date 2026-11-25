package com.example.ui.screens.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.AriaUiState
import com.example.ui.components.MetricBarRow
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MigrateSkillsTab(
    uiState: AriaUiState,
    onEvaluateMigration: () -> Unit,
    onExportMigrationUri: (Uri) -> Unit,
    onImportMigrationUris: (List<Uri>) -> Unit,
    onImportMigrationRawJson: (String, String) -> Unit,
    onToggleSkill: (String, Boolean) -> Unit,
    onScoutSourceUri: (Uri) -> Unit,
    onRunCapability: (String, String) -> Unit
) {
    var capabilityMaterial by remember { mutableStateOf("") }
    var showPasteStateBox by remember { mutableStateOf(false) }
    var pasteVersionLabel by remember { mutableStateOf("") }
    var pasteJsonText by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportMigrationUri(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) onImportMigrationUris(uris) }

    val scoutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onScoutSourceUri(uri) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Migration Officer ──────────────────────────────────────────
        item {
            val mig = uiState.migrationReadiness
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ArbiterEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Migration Officer (Prior Bicameral state.json Lineage)",
                        style = MaterialTheme.typography.titleMedium,
                        color = ArbiterEmerald
                    )
                    Text(
                        "Import one or multiple prior state.json / Lazarus / v3.2 signed packages at once, or paste JSON directly. Memories, beliefs, residues, traits, interests, goals, dreams, shared hub, and formal kernel history merge with deduplication.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MetricBarRow(
                        title = if (mig.shouldMigrate) "Migration Recommended" else "Migration Readiness",
                        value = mig.score,
                        color = if (mig.shouldMigrate) BetaAmber else ArbiterEmerald,
                        subtitle = "Factors: ${mig.reason}"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEvaluateMigration,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("evaluate_migration_button")
                        ) { Text("Re-evaluate") }
                        Button(
                            onClick = { exportLauncher.launch("aria_v32_migration.json") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("export_migration_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Export Full State")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("import_migration_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import state.json (1+)")
                        }
                        OutlinedButton(
                            onClick = { showPasteStateBox = !showPasteStateBox },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_paste_state_button")
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (showPasteStateBox) "Hide Paste" else "Paste JSON")
                        }
                    }

                    AnimatedVisibility(visible = showPasteStateBox) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = pasteVersionLabel,
                                    onValueChange = { pasteVersionLabel = it },
                                    label = { Text("Version Label (optional, e.g. BCDE-v2.1)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("paste_state_version_input")
                                )
                                OutlinedTextField(
                                    value = pasteJsonText,
                                    onValueChange = { pasteJsonText = it },
                                    label = { Text("Paste prior state.json or combined array [{...}, {...}]") },
                                    minLines = 4,
                                    maxLines = 10,
                                    modifier = Modifier.fillMaxWidth().testTag("paste_state_json_input")
                                )
                                Button(
                                    onClick = {
                                        onImportMigrationRawJson(pasteJsonText, pasteVersionLabel)
                                    },
                                    enabled = pasteJsonText.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("merge_pasted_state_button")
                                ) {
                                    Text("Merge Pasted state.json")
                                }
                            }
                        }
                    }

                    uiState.migrationStatusMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AlphaCyan.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = AlphaCyan,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // ── Capability Acquisition ─────────────────────────────────────
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = DreamViolet)
                        Text("Capability Acquisition (`skills` / `scout` / `acquire`)", style = MaterialTheme.typography.titleMedium, color = DreamViolet)
                    }
                    OutlinedTextField(
                        value = capabilityMaterial,
                        onValueChange = { capabilityMaterial = it },
                        label = { Text("Seed or Artwork Description for `analyze-art` / `create-art`") },
                        modifier = Modifier.fillMaxWidth().testTag("capability_material_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onRunCapability("art_analysis", capabilityMaterial) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("analyze_art_button")
                        ) { Text("Analyze Art") }
                        Button(
                            onClick = { onRunCapability("art_creation", capabilityMaterial) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("create_art_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Create Art")
                        }
                        OutlinedButton(
                            onClick = { scoutLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("scout_acquire_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Scout / Acquire File")
                        }
                    }
                    uiState.scoutReport?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = AlphaCyan)
                    }
                    uiState.capabilityOutput?.let { out ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(out, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }
        }

        items(uiState.capabilitySkills, key = { it.id }) { skill ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(skill.name, style = MaterialTheme.typography.titleSmall, color = AlphaCyan)
                        Text(skill.description, style = MaterialTheme.typography.bodySmall)
                        Text("Status: ${skill.activationStatus} · Uses: ${skill.usageCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (skill.callable != "inspect") {
                        Switch(
                            checked = skill.enabled,
                            onCheckedChange = { onToggleSkill(skill.id, it) }
                        )
                    }
                }
            }
        }
    }
}
