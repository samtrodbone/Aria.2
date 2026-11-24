package com.example.ui.screens.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.aria.InteractiveBookReader
import com.example.aria.RogueStaticScanner
import com.example.data.HealingDiagnosisEntity
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealerSwarmTab(
    uiState: AriaUiState,
    onScanSource: (String, String) -> Unit,
    onRunHealer: (String, String) -> Unit,
    onApprovePatch: (HealingDiagnosisEntity) -> Unit,
    onRunSwarm: (String, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var targetName by remember { mutableStateOf("RogueDroneAgent.py") }
    var codeInput by remember { mutableStateOf(RogueStaticScanner.SAMPLE_ROGUE_BOT.trim()) }
    var swarmDensity by remember { mutableIntStateOf(3) }

    val codePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching { InteractiveBookReader.readTextFromUri(context, uri) }.getOrNull()
                }
                if (loaded != null) {
                    targetName = loaded.first
                    codeInput = loaded.second
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ConscienceCoral.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Healing, contentDescription = null, tint = ConscienceCoral)
                        Text("Rogue Swarm Healer & Stochastic Swarm", style = MaterialTheme.typography.titleMedium, color = ConscienceCoral)
                    }
                    Text(
                        text = "Scan bot/agent source, interrogate behavioral architecture, prescribe Prompting Updates (human-gated patches), or launch parallel Alpha/Beta Swarm Overhaul.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = targetName,
                            onValueChange = { targetName = it },
                            label = { Text("Target Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("healer_target_name")
                        )
                        OutlinedButton(
                            onClick = { codePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("pick_code_file_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Load File")
                        }
                    }
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Bot / Agent Source Code") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth().testTag("healer_source_input")
                    )
                    Text(
                        text = "Swarm Density: ${swarmDensity * 2} parallel agents (${swarmDensity} Alpha + ${swarmDensity} Beta)",
                        style = MaterialTheme.typography.labelMedium,
                        color = AlphaCyan
                    )
                    Slider(
                        value = swarmDensity.toFloat(),
                        onValueChange = { swarmDensity = it.toInt().coerceIn(2, 5) },
                        valueRange = 2f..5f,
                        steps = 2
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onScanSource(targetName, codeInput) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("scan_rogue_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Static Scan")
                        }
                        Button(
                            onClick = { onRunHealer(targetName, codeInput) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("run_healer_button")
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Heal Pipeline")
                        }
                        Button(
                            onClick = { onRunSwarm(codeInput, swarmDensity) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("run_swarm_button")
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Run Swarm")
                        }
                    }

                    uiState.lastScanReport?.let { scan ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(scan, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }
        }

        uiState.lastSwarmResult?.let { swarm ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Stochastic Swarm Overhaul Report", style = MaterialTheme.typography.titleMedium, color = DreamViolet)
                        Text(
                            text = "Mean Causal Risk: ${"%.2f".format(swarm.meanCausalRisk)} · Failure Prob: ${"%.2f".format(swarm.meanFailureProb)} · Streams: ${swarm.streams.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = BetaAmber
                        )
                        if (swarm.overlappingBridges.isNotEmpty()) {
                            Text("Consensus Clusters: ${swarm.overlappingBridges.joinToString(" | ")}", style = MaterialTheme.typography.bodySmall, color = AlphaCyan)
                        }
                        Text(swarm.masterOverhaul, style = MaterialTheme.typography.bodyMedium)
                        if (swarm.patchPreview.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(swarm.patchPreview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            }
        }

        if (uiState.healingDiagnoses.isNotEmpty()) {
            item {
                Text("Healing Log (${uiState.healingDiagnoses.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(uiState.healingDiagnoses.take(10), key = { it.id }) { diag ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (diag.applied) ArbiterEmerald.copy(alpha = 0.5f) else GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(diag.targetName, style = MaterialTheme.typography.titleSmall, color = AlphaCyan)
                            Text(
                                text = "Anomaly ${(diag.anomalyScore * 100).toInt()}% · ${if (diag.applied) "PATCH APPLIED" else "PENDING GATE"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (diag.applied) ArbiterEmerald else ConscienceCoral
                            )
                        }
                        Text("Defects: ${diag.structuralDefects}", style = MaterialTheme.typography.bodySmall)
                        Text("Interrogation: ${diag.interrogationNotes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Prescription: ${diag.prescription}", style = MaterialTheme.typography.bodySmall, color = BetaAmber)
                        if (diag.patchPreview.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(diag.patchPreview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                            }
                        }
                        if (!diag.applied) {
                            OutlinedButton(
                                onClick = { onApprovePatch(diag) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("approve_heal_patch_${diag.id}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Human Gate: Approve Healing Patch")
                            }
                        }
                    }
                }
            }
        }
    }
}
