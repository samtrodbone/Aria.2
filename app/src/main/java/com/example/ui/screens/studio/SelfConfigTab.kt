package com.example.ui.screens.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.ai.AiBackendMode
import com.example.ai.OnboardModelPreset
import com.example.ai.QwenProtocol
import com.example.ai.QwenProviderPreset
import com.example.aria.CognitiveFaculty
import com.example.aria.FacultyCortexSettings
import com.example.aria.SelfRevisionEngine
import com.example.data.ConfigProposalEntity
import com.example.data.SelfWriteProposalEntity
import com.example.ui.AriaUiState
import com.example.ui.components.WebAutonomyStudioCard
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelfConfigTab(
    uiState: AriaUiState,
    onProposeConfig: (String, String, String) -> Unit,
    onDecideConfig: (ConfigProposalEntity, Boolean) -> Unit,
    onRunSelfAnalyze: () -> Unit,
    onProposeSelfWrite: (String) -> Unit,
    onApplySelfWrite: (SelfWriteProposalEntity, Boolean) -> Unit,
    onSaveOllamaConfig: (AiBackendMode, QwenProtocol, String, String) -> Unit,
    onTestOllama: () -> Unit,
    onAutoDetectLocal: () -> Unit,
    onDownloadOnboardModel: (OnboardModelPreset, Boolean) -> Unit,
    onImportOnboardModel: (Uri, Boolean) -> Unit,
    onLoadOnboardModel: (String, Boolean) -> Unit,
    onUnloadOnboardModel: () -> Unit,
    onDeleteOnboardModel: (String) -> Unit,
    onUpdateFacultySettings: (FacultyCortexSettings) -> Unit = {},
    onAddFacultyTrainingText: (CognitiveFaculty, String, String) -> Unit = { _, _, _ -> },
    onImportFacultyTrainingUri: (CognitiveFaculty, Uri) -> Unit = { _, _ -> },
    onDeleteFacultyTrainingEntry: (String) -> Unit = {},
    onSaveWebSettings: (Boolean, Int, Boolean, Boolean, Int, String) -> Unit = { _, _, _, _, _, _ -> },
    onExploreWebNow: (String?) -> Unit = {},
    onOpenSalon: () -> Unit = {},
    onOpenInstallDiagnostics: () -> Unit = {},
    onRollbackConfig: (ConfigProposalEntity) -> Unit = {},
    onRollbackSelfWrite: (SelfWriteProposalEntity) -> Unit = {},
    onRecoverOnboardCpuSafe: () -> Unit = {},
    onOpenModelFoundry: () -> Unit = {},
    onInspectArchitecture: () -> Unit = {}
) {
    val cfgMap = uiState.runtimeConfig.asMap()
    var selectedKey by remember { mutableStateOf("book_chunk") }
    var newValInput by remember { mutableStateOf(cfgMap["book_chunk"] ?: "2400") }
    var revDesc by remember { mutableStateOf("") }
    var selfWriteDesc by remember { mutableStateOf("") }
    var hostInput by remember(uiState.ollamaHost) { mutableStateOf(uiState.ollamaHost) }
    var modelInput by remember(uiState.ollamaModel) { mutableStateOf(uiState.ollamaModel) }
    var selectedMode by remember(uiState.aiBackendMode) { mutableStateOf(uiState.aiBackendMode) }
    var selectedProtocol by remember(uiState.qwenProtocol) { mutableStateOf(uiState.qwenProtocol) }
    var preferGpu by remember(uiState.onboardLlm.preferGpu) { mutableStateOf(uiState.onboardLlm.preferGpu) }

    val modelFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportOnboardModel(uri, preferGpu)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Install & Build Blocker Diagnostics Overlay Trigger ────────────
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = BetaAmber)
                        Text("Install & Build Diagnostics", style = MaterialTheme.typography.titleMedium, color = BetaAmber)
                    }
                    Text(
                        text = "Inspect APK signing certificate SHA-256, storage headroom, Work Profile remnants, ABI compatibility, and compare any downloaded .apk before installing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onOpenInstallDiagnostics,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("self_config_open_diagnostics_button")
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = BetaAmber)
                        Spacer(Modifier.width(6.dp))
                        Text("Open Install Blocker Overlay")
                    }
                }
            }
        }

        // ── ARIA Self-Model Foundry Trigger ──────────────────────────────────
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ModelTraining, contentDescription = null, tint = AlphaCyan)
                        Text("ARIA Self-Model Foundry", style = MaterialTheme.typography.titleMedium, color = AlphaCyan)
                    }
                    Text(
                        text = "Prompt ARIA (or let her autonomously decide) to synthesize, train, and deploy functional MLP classifiers, autoencoders, prosodic sequence LMs, Q-policy agents, and Hebbian attractors (${uiState.customModels.size} saved).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenModelFoundry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("self_config_open_foundry_button")
                    ) {
                        Icon(Icons.Rounded.ModelTraining, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Open Self-Model Prompt Window")
                    }
                }
            }
        }

        // ── Onboard On-Device LLM (LiteRT-LM · Zero API Keys) ─────────────
        item {
            val onboard = uiState.onboardLlm
            val onboardBorder = when {
                onboard.ready -> ArbiterEmerald.copy(alpha = 0.65f)
                onboard.loading || onboard.downloading -> BetaAmber.copy(alpha = 0.65f)
                else -> GlassBorder
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, onboardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = ArbiterEmerald)
                        Text("Onboard Cognition & Language Center (LiteRT-LM)", style = MaterialTheme.typography.titleMedium, color = ArbiterEmerald)
                    }
                    Text(
                        text = "Runs every ARIA feature offline with zero API keys: on-device ML Kit vision + OCR, speech, translation, encounters, books, dreams, healer, and swarm feed the native kernel while the local model serves strictly as cognition & language.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!onboard.ready && !(uiState.ollamaStatus.reachable && uiState.ollamaStatus.qwenAvailable)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BetaAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No local model is loaded yet. Tap 'Qwen 3 0.6B Compact (INT4)' below (or import any .litertlm file) to power all ARIA features completely on-device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BetaAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth().testTag("onboard_readiness_checklist")
                    ) {
                        FlowRow(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Storage: ${if (onboard.availableStorageMb > 0L) "${onboard.availableStorageMb} MB free" else "Checking…"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (onboard.availableStorageMb in 1L..599L) ConscienceCoral else AlphaCyan
                            )
                            Text(
                                text = "Model: ${if (onboard.installedModels.isNotEmpty()) "${onboard.installedModels.size} installed" else "Missing"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (onboard.installedModels.isNotEmpty()) ArbiterEmerald else BetaAmber
                            )
                            Text(
                                text = "Runtime: ${if (onboard.ready) onboard.activeBackend else if (onboard.loading) "Loading…" else "Standby"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (onboard.ready) ArbiterEmerald else MaterialTheme.colorScheme.onSurfaceVariant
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
                                text = if (preferGpu) "Accelerator: GPU (CPU fallback)" else "Accelerator: CPU",
                                style = MaterialTheme.typography.labelLarge,
                                color = AlphaCyan
                            )
                            Text(
                                text = "Active: ${onboard.activeBackend}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferGpu,
                            onCheckedChange = { preferGpu = it },
                            modifier = Modifier.testTag("onboard_gpu_switch")
                        )
                    }

                    Text(
                        text = "Download Keyless Onboard Qwen Model",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OnboardModelPreset.entries.forEach { preset ->
                            OutlinedButton(
                                onClick = { onDownloadOnboardModel(preset, preferGpu) },
                                enabled = !onboard.downloading && !onboard.loading,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("download_onboard_${preset.name.lowercase()}")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("${preset.title} (${preset.approxSizeLabel})")
                            }
                        }
                        OutlinedButton(
                            onClick = { modelFilePicker.launch(arrayOf("*/*")) },
                            enabled = !onboard.downloading && !onboard.loading,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("import_onboard_model_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import .litertlm")
                        }
                    }

                    if (onboard.downloading || onboard.loading) {
                        if (onboard.downloadProgress > 0f && onboard.downloading) {
                            LinearProgressIndicator(
                                progress = { onboard.downloadProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (onboard.downloadDetail.isNotBlank()) {
                            Text(
                                text = onboard.downloadDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = BetaAmber
                            )
                        }
                    }

                    if (onboard.installedModels.isNotEmpty()) {
                        Text(
                            text = "Installed Onboard Models",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        onboard.installedModels.forEach { model ->
                            val isLoaded = onboard.ready && onboard.loadedModelPath == model.path
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isLoaded) BorderStroke(1.dp, ArbiterEmerald) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(model.fileName, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = "${model.sizeMb} MB${if (isLoaded) " · LOADED [${onboard.activeBackend}]" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isLoaded) ArbiterEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isLoaded) {
                                        OutlinedButton(
                                            onClick = onUnloadOnboardModel,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("unload_onboard_model_button")
                                        ) {
                                            Text("Unload")
                                        }
                                    } else {
                                        Button(
                                            onClick = { onLoadOnboardModel(model.path, preferGpu) },
                                            enabled = !onboard.loading && !onboard.downloading,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("load_onboard_${model.fileName.lowercase()}")
                                        ) {
                                            Text("Load")
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteOnboardModel(model.path) },
                                        enabled = !onboard.loading && !onboard.downloading,
                                        modifier = Modifier.testTag("delete_onboard_${model.fileName.lowercase()}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete onboard model ${model.fileName}",
                                            tint = ConscienceCoral
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = onboard.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (onboard.ready) ArbiterEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            onboard.errorMessage?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ConscienceCoral
                                )
                            }
                            if (onboard.errorMessage != null || onboard.canRecoverCpuSafe || (!onboard.ready && onboard.installedModels.isNotEmpty())) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onRecoverOnboardCpuSafe,
                                        enabled = !onboard.loading && !onboard.downloading,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("recover_onboard_cpu_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Recover onboard CPU-safe runtime")
                                        Spacer(Modifier.width(6.dp))
                                        Text("Recover CPU Safe")
                                    }
                                    OutlinedButton(
                                        onClick = onAutoDetectLocal,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("recover_lan_detect_button")
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = "Auto-detect LAN runtime")
                                        Spacer(Modifier.width(6.dp))
                                        Text("Auto-Detect LAN")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Tri-Faculty Trained Cortices (Alpha · Beta · Arbiter) ────────────
        item {
            FacultyCortexCard(
                uiState = uiState,
                onUpdateSettings = onUpdateFacultySettings,
                onAddTrainingText = onAddFacultyTrainingText,
                onImportTrainingUri = onImportFacultyTrainingUri,
                onDeleteTrainingEntry = onDeleteFacultyTrainingEntry
            )
        }

        // ── Autonomous Web Curiosity & Idle Desk Salon ─────────────────────
        item {
            WebAutonomyStudioCard(
                uiState = uiState,
                onSaveWebSettings = onSaveWebSettings,
                onExploreNow = onExploreWebNow,
                onOpenSalon = onOpenSalon
            )
        }

        // ── Keyless Local / LAN Qwen 2.5 Connection ─────────────────────────
        item {
            val statusColor = when {
                uiState.ollamaStatus.reachable && uiState.ollamaStatus.qwenAvailable -> ArbiterEmerald
                uiState.ollamaStatus.reachable -> BetaAmber
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Dns, contentDescription = null, tint = AlphaCyan)
                        Text("LAN / Ollama Qwen & Cognitive Routing", style = MaterialTheme.typography.titleMedium, color = AlphaCyan)
                    }
                    Text(
                        text = "Leave Routing on Auto or Onboard to run everything on-device via LiteRT-LM above. Only use LAN Qwen if running Ollama or LM Studio on a computer on your Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiBackendMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("backend_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QwenProtocol.entries.forEach { proto ->
                            FilterChip(
                                selected = selectedProtocol == proto,
                                onClick = { selectedProtocol = proto },
                                label = { Text(proto.shortLabel) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("qwen_protocol_${proto.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = "Local Server Presets",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QwenProviderPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = hostInput.equals(preset.host, ignoreCase = true) && selectedProtocol == preset.protocol,
                                onClick = {
                                    hostInput = preset.host
                                    modelInput = preset.defaultModel
                                    selectedProtocol = preset.protocol
                                },
                                label = { Text(preset.label) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("qwen_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text(if (selectedProtocol == QwenProtocol.OLLAMA) "Local / LAN Ollama URL" else "Local /v1 Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ollama_host_input")
                    )
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        label = { Text("Qwen 2.5 Model Tag") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ollama_model_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { onSaveOllamaConfig(selectedMode, selectedProtocol, hostInput, modelInput) },
                            enabled = !uiState.isCheckingOllama,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("save_ollama_button")
                        ) {
                            Text(if (uiState.isCheckingOllama) "Connecting…" else "Save & Connect")
                        }
                        OutlinedButton(
                            onClick = onTestOllama,
                            enabled = !uiState.isCheckingOllama,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("test_ollama_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh local Qwen connection status")
                            Spacer(Modifier.width(4.dp))
                            Text("Ping")
                        }
                        OutlinedButton(
                            onClick = onAutoDetectLocal,
                            enabled = !uiState.isCheckingOllama,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto_detect_qwen_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Scan localhost and emulator bridge for Qwen")
                            Spacer(Modifier.width(4.dp))
                            Text("Auto-Detect")
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = uiState.ollamaStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColor
                            )
                            Text(
                                text = "Last response engine: ${uiState.lastInferenceBackend}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // ── Self-Revision Channel ──────────────────────────────────────
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = AlphaCyan)
                        Text("Self-Revision Channel (Config)", style = MaterialTheme.typography.titleMedium, color = AlphaCyan)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SelfRevisionEngine.REVISABLE_KEYS.sorted().forEach { key ->
                            FilterChip(
                                selected = selectedKey == key,
                                onClick = {
                                    selectedKey = key
                                    newValInput = cfgMap[key] ?: ""
                                },
                                label = { Text("$key=${cfgMap[key]}") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newValInput,
                        onValueChange = { newValInput = it },
                        label = { Text("New value for '$selectedKey'") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("config_new_value_input")
                    )
                    OutlinedTextField(
                        value = revDesc,
                        onValueChange = { revDesc = it },
                        label = { Text("Reason for architectural revision") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("config_reason_input")
                    )
                    Button(
                        onClick = { onProposeConfig(selectedKey, newValInput, revDesc) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("propose_config_button")
                    ) {
                        Text("Propose Revision (Human-Gated)")
                    }
                    uiState.configStatusMessage?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                    }
                }
            }
        }

        items(uiState.configProposals, key = { it.id }) { prop ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("[${prop.id}] ${prop.status.uppercase()} — ${prop.description}", style = MaterialTheme.typography.titleSmall, color = AlphaCyan)
                    Text("${prop.diffText} (SHA ${prop.deltaSha256.take(10)})", style = MaterialTheme.typography.bodySmall)
                    if (prop.decisionNote.isNotBlank()) {
                        Text(prop.decisionNote, style = MaterialTheme.typography.labelSmall, color = BetaAmber)
                    }
                    if (prop.status == "pending") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onDecideConfig(prop, true) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("accept_config_${prop.id}")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Accept")
                            }
                            OutlinedButton(
                                onClick = { onDecideConfig(prop, false) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("reject_config_${prop.id}")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Reject")
                            }
                        }
                    } else if (prop.status == "accepted" || prop.status == "auto_applied") {
                        OutlinedButton(
                            onClick = { onRollbackConfig(prop) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("rollback_config_${prop.id}")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rollback config revision ${prop.id}")
                            Spacer(Modifier.width(4.dp))
                            Text("Rollback (${prop.previousValue})")
                        }
                    }
                }
            }
        }

        // ── Self-Write Engine ──────────────────────────────────────────
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = DreamViolet)
                        Text("Self-Write Engine (self-analyze / propose / apply)", style = MaterialTheme.typography.titleMedium, color = DreamViolet)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onInspectArchitecture,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inspect_architecture_button")
                        ) {
                            Text("Inspect Architecture & Changes")
                        }
                        OutlinedButton(
                            onClick = onRunSelfAnalyze,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("self_analyze_button")
                        ) {
                            Text("Run Deep Self-Analyze (Alpha · Beta · Arbiter)")
                        }
                    }
                    uiState.selfAnalyzeReport?.let { rep ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(rep, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                    OutlinedTextField(
                        value = selfWriteDesc,
                        onValueChange = { selfWriteDesc = it },
                        label = { Text("Describe architectural self-improvement…") },
                        modifier = Modifier.fillMaxWidth().testTag("self_write_desc_input")
                    )
                    Button(
                        onClick = {
                            if (selfWriteDesc.isNotBlank()) {
                                onProposeSelfWrite(selfWriteDesc)
                                selfWriteDesc = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("self_propose_button")
                    ) {
                        Text("Draft Self-Improvement Proposal")
                    }
                    uiState.selfWriteStatusMessage?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                    }
                }
            }
        }

        items(uiState.selfWriteProposals, key = { it.id }) { sw ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (sw.touchesCore) ConscienceCoral.copy(alpha = 0.5f) else GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "[${sw.id}] ${sw.status.uppercase()} ${if (sw.touchesCore) "• TOUCHES CORE (HUMAN KEY REQ)" else ""}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (sw.touchesCore) ConscienceCoral else ArbiterEmerald
                    )
                    Text(sw.description, style = MaterialTheme.typography.titleSmall)
                    Text(sw.proposalText, style = MaterialTheme.typography.bodySmall, maxLines = 6)
                    if (sw.status == "pending") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApplySelfWrite(sw, false) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("human_self_apply_${sw.id}")
                            ) { Text("Human Self-Apply") }
                            OutlinedButton(
                                onClick = { onApplySelfWrite(sw, true) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("auto_self_apply_${sw.id}")
                            ) { Text("Auto-Apply (Guarded)") }
                        }
                    } else {
                        if (sw.status == "applied") {
                            OutlinedButton(
                                onClick = { onRollbackSelfWrite(sw) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("rollback_self_write_${sw.id}")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Rollback self-write ${sw.id}")
                                Spacer(Modifier.width(4.dp))
                                Text("Rollback")
                            }
                        }
                        if (sw.patchSummary.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Text(sw.patchSummary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
