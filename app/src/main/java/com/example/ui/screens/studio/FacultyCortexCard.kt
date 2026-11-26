package com.example.ui.screens.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.aria.CognitiveFaculty
import com.example.aria.FacultyCortexEngine
import com.example.aria.FacultyCortexSettings
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FacultyCortexCard(
    uiState: AriaUiState,
    onUpdateSettings: (FacultyCortexSettings) -> Unit,
    onAddTrainingText: (CognitiveFaculty, String, String) -> Unit,
    onImportTrainingUri: (CognitiveFaculty, Uri) -> Unit,
    onDeleteTrainingEntry: (String) -> Unit
) {
    val settings = uiState.facultySettings
    var selectedFaculty by remember { mutableStateOf(CognitiveFaculty.ALPHA) }
    var trainingTitle by remember { mutableStateOf("") }
    var trainingBody by remember { mutableStateOf("") }
    var alphaModelInput by remember(settings.alphaModelOverride) { mutableStateOf(settings.alphaModelOverride) }
    var betaModelInput by remember(settings.betaModelOverride) { mutableStateOf(settings.betaModelOverride) }
    var arbiterModelInput by remember(settings.arbiterModelOverride) { mutableStateOf(settings.arbiterModelOverride) }

    val corpusPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportTrainingUri(selectedFaculty, uri)
        }
    }

    val facultyAccent = when (selectedFaculty) {
        CognitiveFaculty.ALPHA -> AlphaCyan
        CognitiveFaculty.BETA -> BetaAmber
        CognitiveFaculty.ARBITER -> ArbiterEmerald
    }
    val allEntries = FacultyCortexEngine.entriesByFaculty(uiState.facultyCustomEntries, selectedFaculty)
    val customCount = allEntries.count { it.isCustom }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = DreamViolet)
                Text(
                    text = "Tri-Faculty Pipe & Loop-Back Gate",
                    style = MaterialTheme.typography.titleMedium,
                    color = DreamViolet
                )
            }
            Text(
                text = "Pipes specialized Alpha (tech/code manuals), Beta (literature), and Arbiter (speaker notes) lenses in BEFORE Language, then loops drafts back through all three BEFORE committing to Cognition.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pre-Language Pipe + Post-Language Loop-Back",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (settings.pipeEnabled) "Active on encounters, voice & vision" else "Bypassed (raw model prompt)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.pipeEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(pipeEnabled = it)) },
                    modifier = Modifier.testTag("faculty_pipe_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Refine Through Language on Drift",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Triggers a corrective second Language pass if Loop-Back flags drift before Cognition",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.loopBackRefineEnabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(loopBackRefineEnabled = it)) },
                    modifier = Modifier.testTag("faculty_loop_refine_switch")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CognitiveFaculty.entries.forEach { faculty ->
                    FilterChip(
                        selected = selectedFaculty == faculty,
                        onClick = { selectedFaculty = faculty },
                        label = { Text(faculty.shortLabel) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("faculty_select_${faculty.name.lowercase()}")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, facultyAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${selectedFaculty.corpusLabel} (${allEntries.size} active · $customCount custom)",
                        style = MaterialTheme.typography.labelLarge,
                        color = facultyAccent
                    )
                    Text(
                        text = selectedFaculty.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    allEntries.take(4).forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (entry.isCustom) "[Custom] ${entry.title}" else "[Built-in] ${entry.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = entry.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                            if (entry.isCustom) {
                                IconButton(
                                    onClick = { onDeleteTrainingEntry(entry.id) },
                                    modifier = Modifier.testTag("delete_faculty_entry_${entry.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete custom ${selectedFaculty.label} entry",
                                        tint = ConscienceCoral
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = trainingTitle,
                onValueChange = { trainingTitle = it },
                label = {
                    Text(
                        when (selectedFaculty) {
                            CognitiveFaculty.ALPHA -> "Manual / Spec Title (e.g. Rust Borrow Checker)"
                            CognitiveFaculty.BETA -> "Literature Title / Author (e.g. Borges Ficciones)"
                            CognitiveFaculty.ARBITER -> "Speaker Notes Title (e.g. Feynman Clarity)"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("faculty_training_title_input")
            )
            OutlinedTextField(
                value = trainingBody,
                onValueChange = { trainingBody = it },
                label = { Text("Paste excerpts, rules, or notes to train ${selectedFaculty.label}…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("faculty_training_body_input")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        if (trainingBody.isNotBlank()) {
                            onAddTrainingText(selectedFaculty, trainingTitle, trainingBody)
                            trainingTitle = ""
                            trainingBody = ""
                        }
                    },
                    enabled = trainingBody.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("faculty_add_training_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Train ${selectedFaculty.label}")
                }
                OutlinedButton(
                    onClick = { corpusPicker.launch(arrayOf("text/*", "application/epub+zip", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "*/*")) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("faculty_import_file_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Import Manual / Book")
                }
            }

            val currentOverride = when (selectedFaculty) {
                CognitiveFaculty.ALPHA -> alphaModelInput
                CognitiveFaculty.BETA -> betaModelInput
                CognitiveFaculty.ARBITER -> arbiterModelInput
            }
            OutlinedTextField(
                value = currentOverride,
                onValueChange = { next ->
                    when (selectedFaculty) {
                        CognitiveFaculty.ALPHA -> alphaModelInput = next
                        CognitiveFaculty.BETA -> betaModelInput = next
                        CognitiveFaculty.ARBITER -> arbiterModelInput = next
                    }
                },
                label = { Text("Optional ${selectedFaculty.label} Model Override (Ollama tag or .litertlm path)") },
                placeholder = { Text("Leave blank to pipe through active Cognition Center") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("faculty_model_override_input")
            )
            if (uiState.onboardLlm.installedModels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    uiState.onboardLlm.installedModels.forEach { model ->
                        FilterChip(
                            selected = currentOverride == model.path,
                            onClick = {
                                val nextVal = if (currentOverride == model.path) "" else model.path
                                when (selectedFaculty) {
                                    CognitiveFaculty.ALPHA -> alphaModelInput = nextVal
                                    CognitiveFaculty.BETA -> betaModelInput = nextVal
                                    CognitiveFaculty.ARBITER -> arbiterModelInput = nextVal
                                }
                            },
                            label = { Text(model.fileName.substringBefore(".litertlm")) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    onUpdateSettings(
                        settings.copy(
                            alphaModelOverride = alphaModelInput.trim(),
                            betaModelOverride = betaModelInput.trim(),
                            arbiterModelOverride = arbiterModelInput.trim()
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_faculty_overrides_button")
            ) {
                Text("Save Tri-Faculty Model Routing")
            }

            uiState.facultyStatusMessage?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = ArbiterEmerald
                )
            }
        }
    }
}
