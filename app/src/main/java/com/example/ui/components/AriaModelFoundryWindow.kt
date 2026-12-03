package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aria.AriaModelKind
import com.example.aria.ModelInferenceResult
import com.example.data.AriaCustomModelEntity
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DeepSlateSurface
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianCanvas
import java.util.Locale
import kotlin.math.roundToInt

private data class FoundryStarterPreset(
    val chipLabel: String,
    val prompt: String,
    val kind: AriaModelKind
)

private val FOUNDRY_STARTER_PRESETS = listOf(
    FoundryStarterPreset(
        chipLabel = "Anomaly Sentinel",
        prompt = "Build a bottleneck autoencoder sentinel on nominal memories to flag structural drift and subtle tone anomalies",
        kind = AriaModelKind.COMPRESSION_AUTOENCODER
    ),
    FoundryStarterPreset(
        chipLabel = "Literary Cadence LM",
        prompt = "Train a prosodic sequence language model capturing caesura, rhythm, and literary diction across ARIA's traces",
        kind = AriaModelKind.PROSODIC_SEQUENCE_LM
    ),
    FoundryStarterPreset(
        chipLabel = "Register Classifier",
        prompt = "Create a savant residual classifier distinguishing analytic code structure from reflective literary nuance",
        kind = AriaModelKind.SAVANT_MLP_CLASSIFIER
    ),
    FoundryStarterPreset(
        chipLabel = "Policy Q-Agent",
        prompt = "Train a contextual Q-policy agent choosing between streamlined code synthesis and gentle poetic attunement",
        kind = AriaModelKind.ADAPTIVE_Q_POLICY
    ),
    FoundryStarterPreset(
        chipLabel = "Concept Attractors",
        prompt = "Organize memories and web discoveries into unsupervised Hebbian attractor basins",
        kind = AriaModelKind.SPARSE_HEBBIAN_ATTRACTOR
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AriaModelFoundryWindow(
    uiState: AriaUiState,
    onCreateAndTrainModel: (
        prompt: String,
        preferredKind: AriaModelKind?,
        customDatasetText: String,
        includeOrganismData: Boolean,
        targetEpochs: Int,
        autoDeploy: Boolean
    ) -> Unit,
    onLetAriaInvent: () -> Unit,
    onSelectModel: (String) -> Unit,
    onRunInference: (modelId: String, inputText: String) -> Unit,
    onToggleDeploy: (modelId: String, deployed: Boolean) -> Unit,
    onRetrainModel: (modelId: String, additionalData: String) -> Unit,
    onDeleteModel: (modelId: String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(enabled = true) { onClose() }

    var promptText by rememberSaveable { mutableStateOf("") }
    var selectedKindName by rememberSaveable { mutableStateOf<String?>(null) }
    var includeOrganismData by rememberSaveable { mutableStateOf(true) }
    var autoDeploy by rememberSaveable { mutableStateOf(true) }
    var epochSlider by rememberSaveable { mutableFloatStateOf(28f) }
    var showDatasetEditor by rememberSaveable { mutableStateOf(false) }
    var customDatasetText by rememberSaveable { mutableStateOf("") }
    var inferenceInput by rememberSaveable { mutableStateOf("") }

    val selectedKind = selectedKindName?.let { name ->
        AriaModelKind.entries.firstOrNull { it.name == name }
    }
    val selectedModel = remember(uiState.customModels, uiState.selectedFoundryModelId) {
        uiState.customModels.firstOrNull { it.id == uiState.selectedFoundryModelId }
            ?: uiState.customModels.firstOrNull()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas.copy(alpha = 0.96f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp)
            .testTag("model_foundry_window")
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = DeepSlateSurface,
            border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .align(Alignment.Center)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ElevatedSlate)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ModelTraining,
                            contentDescription = "ARIA Self-Model Foundry",
                            tint = AlphaCyan,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = "ARIA Self-Model Foundry",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Alpha (Savant Mechanism) × Beta (Literary Form) · ${uiState.customModels.size} models",
                                style = MaterialTheme.typography.bodySmall,
                                color = BetaAmber
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_model_foundry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Self-Model Foundry"
                        )
                    }
                }

                // Live Progress & Status Banner
                val progress = uiState.foundryTrainingProgress
                if (uiState.isTrainingCustomModel || !uiState.foundryStatusMessage.isNullOrBlank()) {
                    Surface(
                        color = if (uiState.isTrainingCustomModel) AlphaCyan.copy(alpha = 0.14f) else ElevatedSlate.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, if (uiState.isTrainingCustomModel) AlphaCyan.copy(alpha = 0.6f) else GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (uiState.isTrainingCustomModel && progress != null) {
                                val frac = if (progress.totalEpochs > 0) {
                                    (progress.epoch.toFloat() / progress.totalEpochs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Training Epoch ${progress.epoch}/${progress.totalEpochs}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AlphaCyan
                                    )
                                    Text(
                                        text = "loss=${"%.4f".format(Locale.US, progress.loss)} · metric=${(progress.metricValue * 100f).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ArbiterEmerald,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = AlphaCyan
                                )
                            }
                            uiState.foundryStatusMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ── 1. GUI Prompt Window ──────────────────────────────────
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.38f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Prompt ARIA to Author & Train a Model",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AlphaCyan
                                )
                                Text(
                                    text = "Describe any cognitive pattern, classifier, anomaly sentinel, literary sequence LM, contextual RL policy, or unsupervised concept map—or let ARIA invent what she currently wants.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // Starter preset chips
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FOUNDRY_STARTER_PRESETS.forEach { preset ->
                                        FilterChip(
                                            selected = selectedKind == preset.kind && promptText == preset.prompt,
                                            onClick = {
                                                promptText = preset.prompt
                                                selectedKindName = preset.kind.name
                                            },
                                            label = { Text(preset.chipLabel) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("foundry_preset_${preset.kind.name}")
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = promptText,
                                    onValueChange = { promptText = it },
                                    label = { Text("Model Goal / Prompt") },
                                    placeholder = { Text("e.g., Train a sentinel detecting structural anomaly drift vs poetic calm…") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("foundry_prompt_input")
                                )

                                Text(
                                    text = "Model Family",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedKind == null,
                                        onClick = { selectedKindName = null },
                                        label = { Text("Auto (ARIA Decides)") },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("foundry_kind_auto")
                                    )
                                    AriaModelKind.entries.forEach { kind ->
                                        FilterChip(
                                            selected = selectedKind == kind,
                                            onClick = { selectedKindName = kind.name },
                                            label = { Text(kind.shortBadge) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("foundry_kind_${kind.name}")
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Blend ARIA's Live Memories & Residues",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = "${uiState.memories.size} memories · ${uiState.residues.size} residues · ${uiState.webDiscoveries.size} web traces",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = includeOrganismData,
                                        onCheckedChange = { includeOrganismData = it },
                                        modifier = Modifier.testTag("foundry_organism_data_switch")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Auto-Deploy into Live Bicameral Mind",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = "Consulted automatically on every encounter",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = autoDeploy,
                                        onCheckedChange = { autoDeploy = it },
                                        modifier = Modifier.testTag("foundry_autodeploy_switch")
                                    )
                                }

                                Column {
                                    Text(
                                        text = "Training Epochs: ${epochSlider.roundToInt()}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AlphaCyan
                                    )
                                    Slider(
                                        value = epochSlider,
                                        onValueChange = { epochSlider = it },
                                        valueRange = 10f..60f,
                                        modifier = Modifier.testTag("foundry_epochs_slider")
                                    )
                                }

                                TextButton(
                                    onClick = { showDatasetEditor = !showDatasetEditor },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("foundry_toggle_dataset_button")
                                ) {
                                    Icon(
                                        if (showDatasetEditor) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = "Toggle custom training dataset editor"
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (showDatasetEditor) "Hide Custom Training Examples" else "Add Custom Training Examples (Optional)")
                                }

                                if (showDatasetEditor) {
                                    OutlinedTextField(
                                        value = customDatasetText,
                                        onValueChange = { customDatasetText = it },
                                        label = { Text("Training Samples (\"label: example\" or raw lines)") },
                                        placeholder = { Text("Structure: mutex isolates shared state transitions\nPoetry: twilight lingers along quiet cedar rings") },
                                        minLines = 3,
                                        maxLines = 6,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("foundry_dataset_input")
                                    )
                                }

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        enabled = !uiState.isTrainingCustomModel,
                                        onClick = {
                                            onCreateAndTrainModel(
                                                promptText,
                                                selectedKind,
                                                customDatasetText,
                                                includeOrganismData,
                                                epochSlider.roundToInt(),
                                                autoDeploy
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("foundry_build_train_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Build & Train Model")
                                    }

                                    OutlinedButton(
                                        enabled = !uiState.isTrainingCustomModel,
                                        onClick = onLetAriaInvent,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("foundry_aria_invent_button")
                                    ) {
                                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = DreamViolet)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Let ARIA Decide")
                                    }
                                }
                            }
                        }
                    }

                    // ── 2. Active Model Inspector + Loss Curve + Live Inference Console ──
                    if (selectedModel != null) {
                        item(key = "inspector_${selectedModel.id}") {
                            SelectedModelInspectorCard(
                                model = selectedModel,
                                inferenceResult = uiState.foundryLastInference?.takeIf { it.modelId == selectedModel.id },
                                isTraining = uiState.isTrainingCustomModel,
                                inferenceInput = inferenceInput,
                                onInferenceInputChange = { inferenceInput = it },
                                onRunInference = {
                                    onRunInference(
                                        selectedModel.id,
                                        inferenceInput.ifBlank { selectedModel.originPrompt }
                                    )
                                },
                                onRetrain = { onRetrainModel(selectedModel.id, customDatasetText) }
                            )
                        }
                    }

                    // ── 3. ARIA's Trained Model Library ───────────────────────
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Trained Model Library (${uiState.customModels.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val deployedCount = uiState.customModels.count { it.deployedInCognition }
                            Text(
                                text = "$deployedCount active in Mind",
                                style = MaterialTheme.typography.labelMedium,
                                color = ArbiterEmerald
                            )
                        }
                    }

                    if (uiState.customModels.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ElevatedSlate.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, GlassBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No custom models forged yet. Enter a goal above or tap 'Let ARIA Decide' so Alpha and Beta can co-author and train ARIA's first neural model.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    } else {
                        items(uiState.customModels, key = { it.id }) { model ->
                            CustomModelLibraryCard(
                                model = model,
                                isSelected = model.id == selectedModel?.id,
                                isTraining = uiState.isTrainingCustomModel,
                                onSelect = { onSelectModel(model.id) },
                                onToggleDeploy = { deployed -> onToggleDeploy(model.id, deployed) },
                                onRetrain = { onRetrainModel(model.id, customDatasetText) },
                                onDelete = { onDeleteModel(model.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedModelInspectorCard(
    model: AriaCustomModelEntity,
    inferenceResult: ModelInferenceResult?,
    isTraining: Boolean,
    inferenceInput: String,
    onInferenceInputChange: (String) -> Unit,
    onRunInference: () -> Unit,
    onRetrain: () -> Unit
) {
    val kind = AriaModelKind.entries.firstOrNull { it.name == model.kind } ?: AriaModelKind.SAVANT_MLP_CLASSIFIER
    val losses = remember(model.lossHistoryCsv) {
        model.lossHistoryCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }
    }
    val originBadgeColor = if (model.origin == "aria_autonomous") DreamViolet else AlphaCyan

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, originBadgeColor.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("foundry_inspector_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${kind.displayName} · ${model.architectureSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BetaAmber
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = originBadgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, originBadgeColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = if (model.origin == "aria_autonomous") "ARIA DESIRED" else "USER PROMPTED",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = originBadgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = model.purpose,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Training Convergence Loss Curve Canvas
            if (losses.size >= 2) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianCanvas.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Convergence Curve (${model.epochsCompleted} epochs)",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlphaCyan
                            )
                            Text(
                                text = "${"%.4f".format(Locale.US, losses.first())} → ${"%.4f".format(Locale.US, losses.last())} · ${model.primaryMetricLabel}: ${(model.primaryMetricValue * 100f).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArbiterEmerald,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        LossCurveCanvas(
                            losses = losses,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                        )
                    }
                }
            }

            // Alpha Savant & Beta Literary Co-Design Notes
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AlphaCyan.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = model.alphaMechanismNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = BetaAmber.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = model.betaLiteraryNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Text(
                text = "Dataset: ${model.datasetSummary}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live Inference Console
            Text(
                text = "Interactive Model Inference Console",
                style = MaterialTheme.typography.labelLarge,
                color = ArbiterEmerald
            )
            OutlinedTextField(
                value = inferenceInput,
                onValueChange = onInferenceInputChange,
                label = { Text("Test Input / Prompt / Code / Verse") },
                placeholder = { Text("Enter text to score, classify, route, or continue…") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("foundry_test_input")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = model.trainingStatus == "trained",
                    onClick = onRunInference,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("foundry_run_inference_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Run Model")
                }
                OutlinedButton(
                    enabled = !isTraining,
                    onClick = onRetrain,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("foundry_retrain_selected_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Retrain")
                }
            }

            if (inferenceResult != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ArbiterEmerald.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, ArbiterEmerald.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("foundry_inference_result")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = inferenceResult.primaryOutput,
                            style = MaterialTheme.typography.titleSmall,
                            color = ArbiterEmerald,
                            fontWeight = FontWeight.Bold
                        )
                        if (inferenceResult.generatedText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ObsidianCanvas.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Generated Continuation: \"${inferenceResult.generatedText}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BetaAmber,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                        inferenceResult.breakdown.forEach { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = k,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = v,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AlphaCyan,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Text(
                            text = inferenceResult.alphaMechanismTrace,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlphaCyan
                        )
                        Text(
                            text = inferenceResult.betaLiteraryInterpretation,
                            style = MaterialTheme.typography.labelSmall,
                            color = BetaAmber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomModelLibraryCard(
    model: AriaCustomModelEntity,
    isSelected: Boolean,
    isTraining: Boolean,
    onSelect: () -> Unit,
    onToggleDeploy: (Boolean) -> Unit,
    onRetrain: () -> Unit,
    onDelete: () -> Unit
) {
    val kind = AriaModelKind.entries.firstOrNull { it.name == model.kind } ?: AriaModelKind.SAVANT_MLP_CLASSIFIER
    val borderColor = if (isSelected) AlphaCyan else GlassBorder

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) ElevatedSlate else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("foundry_model_card_${model.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${kind.shortBadge} · ${if (model.origin == "aria_autonomous") "ARIA Self-Authored" else "User Prompted"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (model.origin == "aria_autonomous") DreamViolet else AlphaCyan
                    )
                }
                Text(
                    text = "${model.primaryMetricLabel}: ${(model.primaryMetricValue * 100f).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = ArbiterEmerald,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = if (model.deployedInCognition) ArbiterEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (model.deployedInCognition) "Active in Mind" else "Standby",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (model.deployedInCognition) ArbiterEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = model.deployedInCognition,
                        onCheckedChange = onToggleDeploy,
                        modifier = Modifier.testTag("foundry_deploy_${model.id}")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        enabled = !isTraining,
                        onClick = onSelect,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("foundry_inspect_${model.id}")
                    ) {
                        Text("Inspect")
                    }
                    IconButton(
                        enabled = !isTraining,
                        onClick = onRetrain,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("foundry_retrain_${model.id}")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Retrain ${model.name}", tint = AlphaCyan)
                    }
                    IconButton(
                        enabled = !isTraining,
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("foundry_delete_${model.id}")
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete ${model.name}",
                            tint = ConscienceCoral
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LossCurveCanvas(
    losses: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f || losses.size < 2) return@Canvas

        // Subtle gridlines
        val gridColor = Color(0xFF283A52).copy(alpha = 0.5f)
        for (step in 1..3) {
            val y = h * (step / 4f)
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        val minL = losses.minOrNull() ?: 0f
        val maxL = losses.maxOrNull() ?: 1f
        val span = (maxL - minL).coerceAtLeast(1e-4f)
        val padY = 8f

        val linePath = Path()
        val fillPath = Path()
        losses.forEachIndexed { idx, loss ->
            val x = (idx.toFloat() / (losses.size - 1).toFloat()) * w
            val normY = (loss - minL) / span
            val y = padY + (1f - normY) * (h - 2f * padY)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (idx == losses.lastIndex) {
                fillPath.lineTo(x, h)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(AlphaCyan.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = h
            )
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(listOf(BetaAmber, AlphaCyan, ArbiterEmerald)),
            style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
