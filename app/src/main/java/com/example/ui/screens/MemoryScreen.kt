package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.TraitStateEntity
import com.example.ui.AriaUiState
import com.example.ui.components.MetricBarRow
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(
    uiState: AriaUiState,
    onRunLivePatch: () -> Unit,
    onSimulateSwarmRisk: (Float) -> Unit,
    onWorkOnTrait: (String, Boolean, String) -> Unit,
    onRunMaintain: () -> Unit,
    onRunCraftLoop: (String) -> Unit,
    onAddProject: (String, String, String) -> Unit,
    onTouchProject: (String, String) -> Unit,
    onAssertBelief: (String, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var traitTarget by remember { mutableStateOf<TraitStateEntity?>(null) }
    var workReason by remember { mutableStateOf("") }
    var craftMaterial by remember { mutableStateOf("") }
    var projectTitle by remember { mutableStateOf("") }
    var projectNext by remember { mutableStateOf("") }
    var projectStepInput by remember { mutableStateOf("") }
    var beliefInput by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Persistent Awareness & LivePatch",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Stakes Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Organism Stakes", style = MaterialTheme.typography.titleMedium, color = ArbiterEmerald)
                            OutlinedButton(
                                onClick = onRunMaintain,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("maintain_stakes_button")
                            ) {
                                Icon(Icons.Rounded.FavoriteBorder, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Maintain")
                            }
                        }
                        MetricBarRow(
                            title = "Integrity",
                            value = uiState.integrity,
                            color = if (uiState.integrity < 0.35f) ConscienceCoral else ArbiterEmerald
                        )
                        MetricBarRow(
                            title = "Epistemic Trust",
                            value = uiState.trust,
                            color = AlphaCyan
                        )
                        Text(
                            text = "Constitutional Refusals Logged: ${uiState.refusals}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // LivePatch Control Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("LivePatch Engine", style = MaterialTheme.typography.titleMedium, color = AlphaCyan)
                        Text(
                            text = uiState.lastLivePatchReport?.summary
                                ?: "Clusters residues by cosine similarity (>=0.75), integrates swarm causal risk, and links dream insights.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRunLivePatch,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("run_livepatch_button")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Run LivePatch Cycle")
                            }
                            OutlinedButton(
                                onClick = { onSimulateSwarmRisk(0.78f) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("test_swarm_risk_button")
                            ) {
                                Icon(Icons.Rounded.BugReport, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Log Swarm Risk 0.78")
                            }
                        }
                        uiState.lastLivePatchReport?.let { rep ->
                            if (rep.clusterNudges.isNotEmpty() || rep.swarmNudges.isNotEmpty()) {
                                val lines = (rep.clusterNudges + rep.swarmNudges).joinToString(" • ")
                                Text(
                                    text = "Nudges: $lines",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BetaAmber
                                )
                            }
                        }
                        Text(
                            text = "Snapshots saved: ${uiState.traitSnapshots.size} trait snapshots",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Craft Loop & Tension Judge Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.SelfImprovement, contentDescription = null, tint = BetaAmber)
                            Text("Daily Craft Loop (`craft` / `judge_tension`)", style = MaterialTheme.typography.titleMedium, color = BetaAmber)
                        }
                        OutlinedTextField(
                            value = craftMaterial,
                            onValueChange = { craftMaterial = it },
                            label = { Text("What held tension or beauty today?") },
                            modifier = Modifier.fillMaxWidth().testTag("craft_loop_input")
                        )
                        Button(
                            onClick = {
                                onRunCraftLoop(craftMaterial)
                                craftMaterial = ""
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_craft_loop_button")
                        ) {
                            Text("Run Craft Loop (Observe -> Tension -> Maintain -> Counsel)")
                        }
                        uiState.lastCraftReport?.let { rep ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(rep, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            }

            // Multi-Day Projects Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = DreamViolet)
                            Text("Multi-Day Projects (${uiState.projects.size})", style = MaterialTheme.typography.titleMedium, color = DreamViolet)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = projectTitle,
                                onValueChange = { projectTitle = it },
                                label = { Text("Project Title") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("project_title_input")
                            )
                            OutlinedTextField(
                                value = projectNext,
                                onValueChange = { projectNext = it },
                                label = { Text("Next Step") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("project_next_input")
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (projectTitle.isNotBlank()) {
                                    onAddProject(projectTitle, projectTitle, projectNext)
                                    projectTitle = ""
                                    projectNext = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_project_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open Persistent Project")
                        }
                    }
                }
            }

            items(uiState.projects.take(6), key = { it.id }) { proj ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricBarRow(
                            title = "[${proj.id}] ${proj.title} (${proj.status})",
                            value = proj.progress,
                            color = DreamViolet,
                            subtitle = "Next: ${proj.nextAction} · History: ${proj.stepsSummary}"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = projectStepInput,
                                onValueChange = { projectStepInput = it },
                                placeholder = { Text("Log step & next action…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    onTouchProject(proj.id, projectStepInput)
                                    projectStepInput = ""
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("touch_project_${proj.id}")
                            ) { Text("Touch +20%") }
                        }
                    }
                }
            }

            // CreativeObserver Traits
            item {
                Text("CreativeObserver Traits", style = MaterialTheme.typography.titleLarge)
                uiState.traitWorkStatusMessage?.let { msg ->
                    Spacer(Modifier.height(4.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = BetaAmber)
                }
            }

            items(uiState.traits, key = { it.id }) { trait ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            MetricBarRow(
                                title = "${trait.id} (${trait.evidence} evidence)",
                                value = trait.strength,
                                color = BetaAmber,
                                subtitle = trait.label
                            )
                        }
                        OutlinedButton(
                            onClick = { traitTarget = trait },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("work_trait_${trait.id}")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Work on ${trait.id}")
                            Spacer(Modifier.width(4.dp))
                            Text("Work")
                        }
                    }
                }
            }

            // Emergent Interests
            if (uiState.interests.isNotEmpty()) {
                item {
                    Text("Emergent Interests", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.interests.take(18).forEach { interest ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DreamViolet.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "${interest.topic} (${interest.sightings})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DreamViolet,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Epistemic Beliefs Section
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ArbiterEmerald.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null, tint = ArbiterEmerald)
                            Text("Epistemic Beliefs (${uiState.beliefs.size})", style = MaterialTheme.typography.titleMedium, color = ArbiterEmerald)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = beliefInput,
                                onValueChange = { beliefInput = it },
                                label = { Text("Assert belief into awareness…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("assert_belief_input")
                            )
                            Button(
                                onClick = {
                                    if (beliefInput.isNotBlank()) {
                                        onAssertBelief(beliefInput, 0.8f)
                                        beliefInput = ""
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("assert_belief_button")
                            ) { Text("Assert") }
                        }
                    }
                }
            }
            items(uiState.beliefs.take(10), key = { it.id }) { belief ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "${belief.provenance} · conf=${(belief.confidence * 100).toInt()}% · ${belief.status}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ArbiterEmerald
                        )
                        Text(belief.content, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Active Residues with LivePatch cluster badges
            item {
                Text("Active Residues (${uiState.residues.size})", style = MaterialTheme.typography.titleLarge)
            }
            items(uiState.residues.take(15), key = { it.id }) { res ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${res.source} · cluster #${res.clusterId}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AlphaCyan
                            )
                            Text(
                                text = "int=${"%.2f".format(res.intensity)} · val=${"%.2f".format(res.emotionalValence)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (res.emotionalValence >= 0f) ArbiterEmerald else ConscienceCoral
                            )
                        }
                        Text(res.text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Real-Time Vision & Speech Translation Log
            item {
                Text("Real-Time Recognition & Translation Log", style = MaterialTheme.typography.titleLarge)
            }
            items(uiState.visionTranslationLogs.take(15), key = { it.id }) { log ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${log.modality.uppercase()} · ${log.sourceLanguage} -> ${log.targetLanguage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = BetaAmber
                        )
                        if (log.objectsSummary.isNotBlank()) {
                            Text("Objects: ${log.objectsSummary}", style = MaterialTheme.typography.bodySmall, color = AlphaCyan)
                        }
                        if (log.translatedText.isNotBlank()) {
                            Text(log.translatedText, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (log.ariaObservation.isNotBlank()) {
                            Text(log.ariaObservation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    traitTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { traitTarget = null },
            title = { Text("Character Work: ${target.id}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Deliberate revision with evidence (5-minute cooldown; max delta 0.08).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = workReason,
                        onValueChange = { workReason = it },
                        label = { Text("Reason / evidence") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onWorkOnTrait(target.id, true, workReason)
                        workReason = ""
                        traitTarget = null
                    }
                ) { Text("Strengthen") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            onWorkOnTrait(target.id, false, workReason)
                            workReason = ""
                            traitTarget = null
                        }
                    ) { Text("Weaken") }
                    TextButton(onClick = { traitTarget = null }) { Text("Cancel") }
                }
            }
        )
    }
}
