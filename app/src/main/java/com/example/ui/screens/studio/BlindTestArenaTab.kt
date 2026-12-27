package com.example.ui.screens.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.arena.ArenaChatEntry
import com.example.arena.ArenaPeerPreset
import com.example.arena.ArenaRole
import com.example.arena.ArenaSupervisorNote
import com.example.arena.ArenaUiState
import com.example.ui.AriaUiState
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.GlassBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BlindTestArenaTab(
    uiState: AriaUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOneTurn: () -> Unit,
    onSetSeed: (String) -> Unit,
    onReset: () -> Unit,
    onUpdateSeed: (String) -> Unit,
    onUpdatePeerPrompt: (String) -> Unit = {},
    onResetPeerPrompt: () -> Unit = {},
    onApplyPeerPreset: (ArenaPeerPreset) -> Unit = {},
    onUpdateDelay: (String) -> Unit,
    onUpdatePeerModel: (String) -> Unit,
    onInjectThirdParty: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val arena = uiState.arena
    var showSetup by rememberSaveable { mutableStateOf(false) }
    var compactPane by rememberSaveable { mutableIntStateOf(0) } // 0 = Conversation, 1 = Supervisor
    var injectDraft by rememberSaveable { mutableStateOf("") }

    val sendInjection = {
        val clean = injectDraft.trim()
        if (clean.isNotEmpty()) {
            onInjectThirdParty(clean)
            injectDraft = ""
        }
    }

    val activeEngineHint = when {
        uiState.onboardLlm.ready -> "Onboard · ${uiState.onboardLlm.loadedModelName.ifBlank { "LiteRT-LM" }}"
        else -> "${uiState.qwenProtocol.shortLabel} · ${arena.peerModelOverride.ifBlank { uiState.ollamaModel }}"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header status + zero-API-key badge + transport controls
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, GlassBorder)
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        StatusDot(arena = arena)
                        Column {
                            Text(
                                text = "Blind-Test Arena · ${arena.status}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Bicameral 5-Stage · Local · Zero API Keys · $activeEngineHint",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArbiterEmerald,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { showSetup = !showSetup },
                        modifier = Modifier.testTag("arena_toggle_setup_button")
                    ) {
                        Icon(
                            imageVector = if (showSetup) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showSetup) "Hide seed and model setup" else "Show seed and model setup"
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onStart,
                        enabled = !arena.running,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("arena_start_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ArbiterEmerald,
                            contentColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start")
                    }
                    FilledTonalButton(
                        onClick = onStop,
                        enabled = arena.running || arena.turnInProgress,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("arena_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                    OutlinedButton(
                        onClick = onOneTurn,
                        enabled = !arena.running && !arena.turnInProgress,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("arena_one_turn_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("1 Turn")
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("arena_reset_button")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Reset blind-test arena",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (showSetup) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = arena.seedText,
                            onValueChange = onUpdateSeed,
                            label = { Text("Seed message (sent to Peer)") },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("arena_seed_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ArenaPeerPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = arena.peerSystemPrompt.trim() == preset.systemPrompt.trim(),
                                    onClick = { onApplyPeerPreset(preset) },
                                    label = { Text(preset.label) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("arena_preset_${preset.name.lowercase()}")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = arena.peerSystemPrompt,
                            onValueChange = onUpdatePeerPrompt,
                            label = { Text("Peer identity prompt (constructive debate)") },
                            singleLine = false,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("arena_peer_prompt_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ARIA always runs full Bicameral 5-Stage in Arena",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArbiterEmerald
                            )
                            OutlinedButton(
                                onClick = onResetPeerPrompt,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("arena_reset_peer_prompt_button")
                            ) {
                                Text("Default")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = arena.peerModelOverride,
                                onValueChange = onUpdatePeerModel,
                                label = { Text("Peer model override (LAN optional)") },
                                placeholder = { Text(uiState.ollamaModel) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("arena_peer_model_input")
                            )
                            OutlinedTextField(
                                value = arena.turnDelaySeconds,
                                onValueChange = onUpdateDelay,
                                label = { Text("Delay(s)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .width(88.dp)
                                    .testTag("arena_delay_input")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Turns: ${arena.turnCount} · Peer depth: ${arena.peerHistoryDepth}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = { onSetSeed(arena.seedText) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("arena_set_seed_button")
                            ) {
                                Text("Set Seed")
                            }
                        }
                    }
                }
            }
        }

        // Main adaptive blind-test panes
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val isWide = maxWidth >= 700.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConversationPane(
                        entries = arena.entries,
                        modifier = Modifier
                            .weight(1.45f)
                            .fillMaxHeight()
                    )
                    SupervisorPane(
                        notes = arena.supervisorNotes,
                        peerDepth = arena.peerHistoryDepth,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val convSelected = compactPane == 0
                        val supSelected = compactPane == 1
                        Surface(
                            onClick = { compactPane = 0 },
                            shape = RoundedCornerShape(10.dp),
                            color = if (convSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (convSelected) AlphaCyan else GlassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("arena_view_conversation_button")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(
                                    text = "Peer ↔ ARIA (${arena.entries.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (convSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            onClick = { compactPane = 1 },
                            shape = RoundedCornerShape(10.dp),
                            color = if (supSelected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (supSelected) BetaAmber else GlassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("arena_view_supervisor_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = if (supSelected) BetaAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Supervisor (${arena.supervisorNotes.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (supSelected) BetaAmber
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (compactPane == 0) {
                        ConversationPane(
                            entries = arena.entries,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    } else {
                        SupervisorPane(
                            notes = arena.supervisorNotes,
                            peerDepth = arena.peerHistoryDepth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }

        // Bottom pinned anonymous third-party injection bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, GlassBorder)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Agents see only \"[THIRD PARTY]: …\" · No prior-watch disclosure",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = injectDraft,
                        onValueChange = { injectDraft = it },
                        placeholder = { Text("Inject anonymous message…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendInjection() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("arena_inject_input")
                    )
                    Button(
                        onClick = sendInjection,
                        enabled = injectDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("arena_inject_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Inject anonymous third-party message",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Inject")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusDot(arena: ArenaUiState) {
    val dotColor = when {
        arena.lastError != null -> MaterialTheme.colorScheme.error
        arena.turnInProgress -> AlphaCyan
        arena.running -> ArbiterEmerald
        else -> MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(dotColor)
    )
}

@Composable
private fun ConversationPane(
    entries: List<ArenaChatEntry>,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, GlassBorder)
    ) {
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tap Start or 1 Turn to begin a blind local exchange between Peer and ARIA.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries, key = { it.id }) { entry ->
                    ArenaMessageCard(entry)
                }
            }
        }
    }
}

@Composable
private fun ArenaMessageCard(entry: ArenaChatEntry) {
    val accent: Color = when (entry.role) {
        ArenaRole.PEER -> AlphaCyan
        ArenaRole.ARIA -> ArbiterEmerald
        ArenaRole.THIRD_PARTY -> MaterialTheme.colorScheme.tertiary
        ArenaRole.SYSTEM -> MaterialTheme.colorScheme.onSurfaceVariant
        ArenaRole.ERROR -> MaterialTheme.colorScheme.error
    }
    val container: Color = when (entry.role) {
        ArenaRole.SYSTEM -> MaterialTheme.colorScheme.surfaceContainerLow
        ArenaRole.ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.speakerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = buildString {
                        append(formatArenaTime(entry.timestampMs))
                        if (entry.backendLabel.isNotBlank()) {
                            append(" · ")
                            append(entry.backendLabel)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = entry.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SupervisorPane(
    notes: List<ArenaSupervisorNote>,
    peerDepth: Int,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(notes.size) {
        if (notes.isNotEmpty()) {
            listState.animateScrollToItem(notes.lastIndex)
        }
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = BetaAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "SUPERVISOR · LOCAL ONLY",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BetaAmber
                    )
                }
                Text(
                    text = "depth=$peerDepth",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Isolated audit log. Never sent to Peer or ARIA.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            if (notes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Observation events appear here silently.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        Text(
                            text = "[${formatArenaTime(note.timestampMs)}] ${note.text}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = BetaAmber.copy(alpha = 0.9f)
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}

private fun formatArenaTime(timestampMs: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMs))
}
