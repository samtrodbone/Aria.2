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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.aria.FacultyCortexEngine
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.GlassBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookReaderTab(
    uiState: AriaUiState,
    onLoadBookUri: (Uri) -> Unit,
    onLoadBookText: (String, String) -> Unit,
    onReadNextSegment: () -> Unit,
    onRunningSummary: () -> Unit,
    onFinalizeBook: (Boolean) -> Unit,
    onResumeBookSession: (String) -> Unit = {}
) {
    var titleInput by remember { mutableStateOf("") }
    var textInput by remember { mutableStateOf("") }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onLoadBookUri(uri)
    }

    val active = uiState.activeBook
    val totalSegs = active.chunks.size
    val displayTotal = totalSegs.coerceAtLeast(
        active.segmentHistory.maxOfOrNull { it.totalSegments } ?: active.currentSegmentIndex.coerceAtLeast(1)
    )
    val processed = active.currentSegmentIndex
    val hasActiveReadableOrStored = active.title.isNotBlank() &&
        (totalSegs > 0 || active.segmentHistory.isNotEmpty() || active.lastArbiterNote.isNotBlank() || active.finalSynthesis.isNotBlank())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = AlphaCyan)
                        Text("Interactive Book & Document Reader (`read`)", style = MaterialTheme.typography.titleMedium, color = AlphaCyan)
                    }
                    Text(
                        text = "Opens .txt, .md, .html, .xml, .csv, .json, .docx, .epub, .rtf (chunk=${uiState.runtimeConfig.bookChunkChars}, overlap=${uiState.runtimeConfig.bookOverlapChars}) via system picker or pasted text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { docPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_book_file_button")
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Book or Document File")
                    }
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Book / Passage Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("book_title_input")
                    )
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("Or paste chapter / text directly…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("book_text_input")
                    )
                    OutlinedButton(
                        onClick = { onLoadBookText(titleInput, textInput) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("start_read_text_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Start Interactive Read")
                    }
                }
            }
        }

        if (hasActiveReadableOrStored) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "${active.title} — Segment $processed / $displayTotal (${active.totalChars} chars)",
                            style = MaterialTheme.typography.titleMedium,
                            color = BetaAmber
                        )
                        LinearProgressIndicator(
                            progress = { (processed.toFloat() / displayTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = ArbiterEmerald
                        )

                        if (active.charactersLedger.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BetaAmber.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Characters Remembered", style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                                    Text(active.charactersLedger, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        if (totalSegs == 0) {
                            Text(
                                text = "Resumed from saved reading memory. Pick or paste the book file again if you want to continue into unread segments.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (active.lastArbiterNote.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AlphaCyan.copy(alpha = 0.10f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("ALPHA (Plot & Character Evidence)", style = MaterialTheme.typography.labelMedium, color = AlphaCyan)
                                    Text(active.lastAlphaNote, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = BetaAmber.copy(alpha = 0.10f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("BETA (Voice, Imagery & Theme)", style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                                    Text(active.lastBetaNote, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ArbiterEmerald.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("ARBITER (Literary Reading)", style = MaterialTheme.typography.labelMedium, color = ArbiterEmerald)
                                    Text(active.lastArbiterNote, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (totalSegs > 0 && processed < totalSegs) {
                                Button(
                                    onClick = onReadNextSegment,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("read_next_segment_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Continue Segment ${processed + 1}/$totalSegs")
                                }
                            } else if (processed > 0) {
                                Button(
                                    onClick = { onFinalizeBook(false) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("finalize_book_button")
                                ) {
                                    Icon(Icons.Rounded.DoneAll, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Synthesize Whole Book")
                                }
                            }
                            if (processed > 0) {
                                OutlinedButton(
                                    onClick = onRunningSummary,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("book_running_summary_button")
                                ) {
                                    Icon(Icons.Rounded.Summarize, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Running Summary")
                                }
                                if (totalSegs > 0 && processed < totalSegs) {
                                    OutlinedButton(
                                        onClick = { onFinalizeBook(true) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("book_early_stop_synth_button")
                                    ) {
                                        Icon(Icons.Rounded.StopCircle, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Stop & Synthesize")
                                    }
                                }
                            }
                        }

                        if (active.runningSummary.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Running Story Memory", style = MaterialTheme.typography.labelLarge, color = AlphaCyan)
                                    Text(active.runningSummary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (active.finalSynthesis.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ArbiterEmerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ArbiterEmerald),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Whole-Book Synthesis (${active.status.uppercase()})", style = MaterialTheme.typography.labelLarge, color = ArbiterEmerald)
                                    Text(active.finalSynthesis, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        if (active.segmentHistory.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Persisted Segment Memory (${active.segmentHistory.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AlphaCyan
                                    )
                                    active.segmentHistory.takeLast(6).forEach { seg ->
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = buildString {
                                                    append("Segment ${seg.segmentIndex}/${seg.totalSegments}")
                                                    if (seg.charactersMentioned.isNotBlank()) append(" · ${seg.charactersMentioned}")
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = BetaAmber
                                            )
                                            if (seg.eventsSummary.isNotBlank()) {
                                                Text(seg.eventsSummary, style = MaterialTheme.typography.bodySmall)
                                            }
                                            if (seg.literaryCraftNote.isNotBlank() && seg.literaryCraftNote != seg.eventsSummary) {
                                                Text(
                                                    text = "Craft: ${seg.literaryCraftNote}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (uiState.bookSessions.isNotEmpty()) {
            item {
                Text("Saved Reading Sessions (${uiState.bookSessions.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(uiState.bookSessions.take(8), key = { it.id }) { session ->
                val isCurrentActive = session.id == active.sessionId
                Surface(
                    onClick = { onResumeBookSession(session.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (isCurrentActive) ArbiterEmerald else GlassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("resume_book_session_${session.id}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${session.title} · ${session.currentSegment}/${session.totalSegments} (${session.status})",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isCurrentActive) ArbiterEmerald else AlphaCyan,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isCurrentActive) "Active" else "Resume",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrentActive) ArbiterEmerald else BetaAmber
                            )
                        }
                        if (session.charactersLedger.isNotBlank()) {
                            Text(
                                text = "Characters: ${session.charactersLedger}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BetaAmber
                            )
                        }
                        val rawPreview = session.finalSynthesis.ifBlank { session.lastArbiterNote }
                        val preview = if (rawPreview.isBlank() ||
                            FacultyCortexEngine.detectPersonaRecitation(rawPreview, false) ||
                            FacultyCortexEngine.detectInstructionLeak(rawPreview) ||
                            FacultyCortexEngine.detectProcessMeta(rawPreview) ||
                            FacultyCortexEngine.detectBlanketBookMeta(rawPreview)
                        ) {
                            ""
                        } else {
                            rawPreview
                        }
                        if (preview.isNotBlank()) {
                            Text(preview, style = MaterialTheme.typography.bodySmall, maxLines = 4)
                        } else if (rawPreview.isNotBlank()) {
                            Text(
                                text = "Stored from an earlier session — tap to review or load the file again for a fresh reading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
