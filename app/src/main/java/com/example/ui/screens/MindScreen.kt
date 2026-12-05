package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aria.AriaIdentityCore
import com.example.data.ConversationMessageEntity
import com.example.data.WebDiscoveryEntity
import com.example.ui.AriaUiState
import com.example.ui.components.InferenceStatusBanner
import com.example.ui.components.LanguageSelectorPill
import com.example.ui.components.WebDiscoveriesAndRemindersTab
import com.example.ui.components.WhileYouWereAwayBriefingCard
import com.example.ui.theme.AlphaCyan
import com.example.ui.theme.ArbiterEmerald
import com.example.ui.theme.BetaAmber
import com.example.ui.theme.ConscienceCoral
import com.example.ui.theme.DreamViolet
import com.example.ui.theme.GlassBorder
import com.example.web.WebCuriosityOrchestrator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MindScreen(
    uiState: AriaUiState,
    onToggleDeepMode: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSendEncounter: (String) -> Unit,
    onVoicePrompt: () -> Unit,
    onLaunchSystemVoicePrompt: () -> Unit,
    onDreamNow: () -> Unit,
    onComposeAesthetic: (String, String) -> Unit,
    onAnalyzeLiterary: (String) -> Unit,
    onAnalyzeMusic: (String) -> Unit,
    onAnalyzeCodeArt: (String, String) -> Unit,
    onVoluntaryShare: (String, String) -> Unit,
    onEmergencyEscalate: (String) -> Unit,
    onOpenAiSetup: () -> Unit = {},
    onDismissError: () -> Unit,
    requestedTab: Int? = null,
    onConsumeRequestedTab: () -> Unit = {},
    onExploreWebNow: (String?) -> Unit = {},
    onRevisitReminderNow: (String) -> Unit = {},
    onDismissWebReminder: (String) -> Unit = {},
    onJoinThoughtFromDiscovery: (WebDiscoveryEntity) -> Unit = {},
    onDismissWebBriefing: () -> Unit = {},
    onOpenSalon: () -> Unit = {},
    onRecoverAiBackend: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab.coerceIn(0, 3)
            onConsumeRequestedTab()
        }
    }
    var promptInput by remember { mutableStateOf("") }
    var aestheticMode by remember { mutableIntStateOf(0) } // 0=Compose, 1=Lit, 2=Music, 3=Code+Art
    var aestheticSeed by remember { mutableStateOf("") }
    var secondArtInput by remember { mutableStateOf("") }
    var selectedForm by remember { mutableStateOf("free verse") }
    var hubMessageInput by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bicameral Mind",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Alpha & Beta (ARIA's Internal Dialogue) · Arbiter (Spoken Synthesis)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (uiState.deepBicameralMode) "Deep 5-Stage" else "Fast 5-Stage",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.deepBicameralMode) BetaAmber else AlphaCyan
                    )
                    Switch(
                        checked = uiState.deepBicameralMode,
                        onCheckedChange = onToggleDeepMode,
                        modifier = Modifier.testTag("deep_bicameral_switch")
                    )
                }
            }

            val onboardReady = uiState.onboardLlm.ready
            val qwenReady = uiState.ollamaStatus.reachable && uiState.ollamaStatus.qwenAvailable
            val bannerActive = onboardReady || qwenReady
            val needsOfflineAi = !bannerActive
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (needsOfflineAi) BetaAmber.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(
                    1.dp,
                    when {
                        bannerActive -> ArbiterEmerald.copy(alpha = 0.45f)
                        needsOfflineAi -> BetaAmber.copy(alpha = 0.65f)
                        else -> GlassBorder
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            onboardReady ->
                                "Onboard Ready: ${uiState.onboardLlm.loadedModelName} [${uiState.onboardLlm.activeBackend}]"
                            qwenReady ->
                                "Local Qwen 2.5 Connected (${uiState.ollamaModel})"
                            needsOfflineAi ->
                                "No model loaded · Tap Setup AI for Onboard Qwen"
                            else ->
                                "Routing: ${uiState.aiBackendMode.shortLabel} · Last: ${uiState.lastInferenceBackend}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            bannerActive -> ArbiterEmerald
                            needsOfflineAi -> BetaAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (needsOfflineAi) {
                        OutlinedButton(
                            onClick = onOpenAiSetup,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mind_setup_ai_button")
                        ) {
                            Text("Setup AI")
                        }
                    }
                    LanguageSelectorPill(
                        selectedLanguage = uiState.targetLanguage,
                        onSelectLanguage = onSelectLanguage
                    )
                }
            }

            if (!uiState.targetLanguage.equals("English", ignoreCase = true)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BetaAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, BetaAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Output language is set to ${uiState.targetLanguage}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BetaAmber,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onSelectLanguage("English") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mind_reset_english_button")
                        ) {
                            Text("Switch to English")
                        }
                    }
                }
            }

            InferenceStatusBanner(
                inferenceState = uiState.inferenceState,
                onDismissError = onDismissError,
                errorActionLabel = "Open AI Config",
                onErrorAction = onOpenAiSetup,
                secondaryActionLabel = "Recover Runtime",
                onSecondaryAction = onRecoverAiBackend
            )

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 4.dp) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Encounter") },
                    icon = { Icon(Icons.Rounded.Psychology, contentDescription = null) },
                    modifier = Modifier.testTag("mind_tab_encounter")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Shared Hub (${uiState.sharedReceipts.size})") },
                    icon = { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null) },
                    modifier = Modifier.testTag("mind_tab_shared")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Dream & Art") },
                    icon = { Icon(Icons.Rounded.NightsStay, contentDescription = null) },
                    modifier = Modifier.testTag("mind_tab_dream")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Web (${uiState.webDiscoveries.size})") },
                    icon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                    modifier = Modifier.testTag("mind_tab_web")
                )
            }

            when (selectedTab) {
                0 -> {
                    val pendingRemCount = uiState.webRevisitReminders.count {
                        it.status == WebCuriosityOrchestrator.REMINDER_PENDING
                    }
                    WhileYouWereAwayBriefingCard(
                        discoveries = uiState.unbriefedDiscoveries,
                        pendingRemindersCount = pendingRemCount,
                        onOpenDiscoveries = { selectedTab = 3 },
                        onJoinThought = onJoinThoughtFromDiscovery,
                        onDismissAll = onDismissWebBriefing
                    )
                    uiState.harmonicRelayWarning?.let { warn ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ConscienceCoral.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ConscienceCoral),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = ConscienceCoral)
                                Text(warn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { onEmergencyEscalate("Harmonic convergence alert") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mind_emergency_button")
                                ) { Text("Triage") }
                            }
                        }
                    }

                    uiState.emergencyTriageReport?.let { packet ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, BetaAmber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(packet, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }

                    uiState.lastFacultyPipelineReport?.let { pipeRep ->
                        var showPipeDetails by remember { mutableStateOf(false) }
                        val loop = pipeRep.loopBack
                        val scorePct = (loop.meanScore * 100).toInt()
                        val pipeAccent = if (loop.passedGate) ArbiterEmerald else BetaAmber
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, pipeAccent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPipeDetails = !showPipeDetails }
                                .testTag("faculty_pipeline_banner")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pipe -> Language -> Loop-Back $scorePct%${if (loop.refinedPass) " (Refined)" else ""} -> Cognition",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = pipeAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (showPipeDetails) "Hide" else "Trace",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AlphaCyan
                                    )
                                }
                                AnimatedVisibility(visible = showPipeDetails) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "Pre-Pipe: A[${pipeRep.packet.alphaEntryTitle}] · B[${pipeRep.packet.betaEntryTitle}] · Ar[${pipeRep.packet.arbiterEntryTitle}]",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Loop-Back: A=${(loop.alphaFidelity * 100).toInt()}% · B=${(loop.betaResonance * 100).toInt()}% · Ar=${(loop.arbiterOratory * 100).toInt()}% (${loop.critiqueDelta})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    EpistemicPulseCard(uiState = uiState)

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        if (uiState.conversation.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, GlassBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = AriaIdentityCore.FULL_NAME,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = AlphaCyan
                                        )
                                        Text(
                                            text = AriaIdentityCore.CODING_PHILOSOPHY,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        items(uiState.conversation, key = { it.id }) { msg ->
                            BicameralMessageCard(msg)
                        }
                    }

                    if (uiState.speechStatus.partialTranscript.isNotBlank() || !uiState.speechStatus.lastError.isNullOrBlank()) {
                        Text(
                            text = uiState.speechStatus.partialTranscript.takeIf { it.isNotBlank() }?.let {
                                "Hearing: \"$it\""
                            } ?: uiState.speechStatus.lastError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.speechStatus.partialTranscript.isNotBlank()) AlphaCyan else MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (uiState.speechStatus.lastError != null || !uiState.speechStatus.isAvailable) {
                                    onLaunchSystemVoicePrompt()
                                } else {
                                    onVoicePrompt()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.heightIn(min = 52.dp).testTag("mind_voice_prompt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Speak prompt",
                                tint = if (uiState.speechStatus.isListening) ArbiterEmerald else AlphaCyan
                            )
                        }
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            placeholder = { Text("Speak to Alpha, Beta & Arbiter… (or type 'emergency')") },
                            modifier = Modifier.weight(1f).testTag("mind_prompt_input"),
                            shape = RoundedCornerShape(20.dp),
                            maxLines = 3
                        )
                        Button(
                            onClick = {
                                val trimmed = promptInput.trim()
                                if (trimmed.isNotBlank()) {
                                    if (trimmed.lowercase().startsWith("emergency")) {
                                        onEmergencyEscalate(trimmed.removePrefix("emergency").trim())
                                    } else {
                                        onSendEncounter(trimmed)
                                    }
                                    promptInput = ""
                                }
                            },
                            modifier = Modifier.heightIn(min = 52.dp).testTag("mind_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send encounter")
                        }
                    }
                }

                1 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Voluntary Shared Hub Exchange (`share-alpha` / `share-beta` / `share now`)", style = MaterialTheme.typography.labelLarge, color = AlphaCyan)
                            OutlinedTextField(
                                value = hubMessageInput,
                                onValueChange = { hubMessageInput = it },
                                label = { Text("Prompt for Alpha or Beta voluntary share…") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("shared_hub_input")
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onVoluntaryShare("alpha", hubMessageInput)
                                        hubMessageInput = ""
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("share_alpha_button")
                                ) { Text("Share Alpha") }
                                OutlinedButton(
                                    onClick = {
                                        onVoluntaryShare("beta", hubMessageInput)
                                        hubMessageInput = ""
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("share_beta_button")
                                ) { Text("Share Beta") }
                                Button(
                                    onClick = { onVoluntaryShare("autonomous", "") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("share_now_button")
                                ) { Text("Share Now") }
                                OutlinedButton(
                                    onClick = { onEmergencyEscalate("Manual Shared Hub triage check") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("emergency_escalate_button")
                                ) { Text("Emergency Check") }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(uiState.sharedReceipts, key = { it.id }) { receipt ->
                            val senderColor = when (receipt.sender.lowercase()) {
                                "alpha" -> AlphaCyan
                                "beta" -> BetaAmber
                                else -> ArbiterEmerald
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, senderColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${receipt.sender.uppercase()} -> ${receipt.recipient}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = senderColor
                                        )
                                        Text(
                                            text = "${receipt.kind} · ${receipt.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = receipt.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Exchange ${receipt.exchangeId} · Harmony ${(receipt.harmonyScore * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Dream Engine", style = MaterialTheme.typography.titleMedium, color = DreamViolet)
                                        Button(
                                            onClick = onDreamNow,
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("dream_now_button")
                                        ) {
                                            Icon(Icons.Rounded.NightsStay, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Dream Now")
                                        }
                                    }
                                    Text(
                                        text = "Recombines charged memories and active residues into counterpoint prose-poems, feeding insights into LivePatch.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        items(uiState.dreamLogs, key = { it.id }) { dream ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, GlassBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = dream.dreamText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (!dream.insight.isNullOrBlank()) {
                                        Text(
                                            text = "Epistemic Insight: ${dream.insight}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ArbiterEmerald
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, BetaAmber.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.HistoryEdu, contentDescription = null, tint = BetaAmber)
                                        Text("Aesthetic Studio", style = MaterialTheme.typography.titleMedium, color = BetaAmber)
                                    }
                                    val modes = listOf("Compose", "Literary", "Music", "Code ↔ Art")
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        modes.forEachIndexed { idx, label ->
                                            FilterChip(
                                                selected = aestheticMode == idx,
                                                onClick = { aestheticMode = idx },
                                                label = { Text(label) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            )
                                        }
                                    }
                                    if (aestheticMode == 0) {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            AriaIdentityCore.AESTHETIC_FORMS.keys.forEach { form ->
                                                FilterChip(
                                                    selected = selectedForm == form,
                                                    onClick = { selectedForm = form },
                                                    label = { Text(form) },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                )
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = aestheticSeed,
                                        onValueChange = { aestheticSeed = it },
                                        placeholder = {
                                            Text(
                                                when (aestheticMode) {
                                                    0 -> "Theme or image seed for composition…"
                                                    1 -> "Paste prose or poem for literary analysis…"
                                                    2 -> "Describe piece, instrumentation, or score…"
                                                    else -> "Paste code snippet or architecture…"
                                                }
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("aesthetic_seed_input"),
                                        minLines = if (aestheticMode == 0) 1 else 2,
                                        maxLines = 5
                                    )
                                    if (aestheticMode == 3) {
                                        OutlinedTextField(
                                            value = secondArtInput,
                                            onValueChange = { secondArtInput = it },
                                            placeholder = { Text("Paste artwork, poem, or musical movement…") },
                                            modifier = Modifier.fillMaxWidth().testTag("aesthetic_second_input"),
                                            minLines = 2,
                                            maxLines = 4
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            when (aestheticMode) {
                                                0 -> onComposeAesthetic(aestheticSeed, selectedForm)
                                                1 -> onAnalyzeLiterary(aestheticSeed)
                                                2 -> onAnalyzeMusic(aestheticSeed)
                                                else -> onAnalyzeCodeArt(aestheticSeed, secondArtInput)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compose_poetry_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            when (aestheticMode) {
                                                0 -> "Compose $selectedForm"
                                                1 -> "Analyze Literary (`analyze-lit`)"
                                                2 -> "Analyze Music (`analyze-music`)"
                                                else -> "Bridge Code & Art"
                                            }
                                        )
                                    }
                                    if (uiState.aestheticOutput.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (uiState.aestheticResultLabel.isNotBlank()) {
                                                    Text(uiState.aestheticResultLabel, style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                                                }
                                                Text(
                                                    text = uiState.aestheticOutput,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    WebDiscoveriesAndRemindersTab(
                        uiState = uiState,
                        onExploreNow = onExploreWebNow,
                        onRevisitReminderNow = onRevisitReminderNow,
                        onDismissReminder = onDismissWebReminder,
                        onJoinThought = onJoinThoughtFromDiscovery,
                        onOpenSalon = onOpenSalon
                    )
                }
            }
        }
    }
}

@Composable
private fun BicameralMessageCard(msg: ConversationMessageEntity) {
    var expanded by remember { mutableStateOf(false) }
    val verdictColor = when (msg.conscienceVerdict.lowercase()) {
        "veto" -> ConscienceCoral
        "concern" -> BetaAmber
        else -> ArbiterEmerald
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = msg.userPrompt,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ArbiterEmerald.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Harmony ${(msg.harmonyScore * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArbiterEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = verdictColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Conscience: ${msg.conscienceVerdict.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = verdictColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = msg.arbiterReply,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (expanded) "Hide Internal Dialogue (Alpha ↔ Beta)" else "Inspect Internal Dialogue (Alpha ↔ Beta)",
                    style = MaterialTheme.typography.labelLarge,
                    color = AlphaCyan
                )
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle internal dialogue details",
                        tint = AlphaCyan
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AlphaCyan.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("ALPHA · Internal Analytic Voice", style = MaterialTheme.typography.labelMedium, color = AlphaCyan)
                            Text(msg.alphaVoice, style = MaterialTheme.typography.bodySmall)
                            if (msg.alphaCross.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Cross-reply to Beta: ${msg.alphaCross}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = BetaAmber.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("BETA · Internal Empathic-Aesthetic Voice", style = MaterialTheme.typography.labelMedium, color = BetaAmber)
                            Text(msg.betaVoice, style = MaterialTheme.typography.bodySmall)
                            if (msg.betaCross.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Cross-reply to Alpha: ${msg.betaCross}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        text = "Conscience Reasoning: ${msg.conscienceReasoning}",
                        style = MaterialTheme.typography.bodySmall,
                        color = verdictColor
                    )
                }
            }
        }
    }
}

@Composable
private fun EpistemicPulseCard(uiState: AriaUiState) {
    var expanded by remember { mutableStateOf(false) }
    val aff = uiState.affectiveState
    val alpha = uiState.alphaFacultyState
    val beta = uiState.betaFacultyState
    val lens = uiState.betaEmpathyLens

    val moodColor = when (aff.dominantMood) {
        "Watchful Tension" -> ConscienceCoral
        "Quiet Melancholy" -> DreamViolet
        "Luminous Wonder" -> AlphaCyan
        "Restless Inquiry" -> BetaAmber
        "Reflective Warmth" -> ArbiterEmerald
        else -> ArbiterEmerald
    }
    val topFoci = (alpha.currentFocus.take(2) + beta.currentFocus.take(2)).distinct().take(3)
    val openQCount = alpha.unresolvedQuestions.size + beta.unresolvedQuestions.size

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, moodColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("epistemic_pulse_strip")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = moodColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, moodColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = aff.dominantMood.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = moodColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = buildString {
                        append(lens.humanUndertone)
                        if (topFoci.isNotEmpty()) append(" · ${topFoci.joinToString(", ")}")
                        if (openQCount > 0) append(" · ?$openQCount")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("epistemic_pulse_toggle")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse epistemic interiority" else "Expand epistemic interiority",
                        tint = moodColor
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = aff.narrativeCue,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, AlphaCyan.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "INTERNAL DIALOGUE · ALPHA ↔ BETA",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlphaCyan
                            )
                            Text(
                                text = "Alpha (Analytic): ${alpha.lastShift.ifBlank { alpha.currentFocus.take(2).joinToString(", ").ifBlank { "Structural truth & causal clarity" } }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Beta (Empathic): ${lens.humanUndertone} (${(lens.warmthRatio * 100).toInt()}% warmth) — ${lens.elegancePrinciple}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BetaAmber,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AffectiveMiniMeter("Wonder", aff.wonder, AlphaCyan, Modifier.weight(1f))
                        AffectiveMiniMeter("Warmth", aff.warmth, ArbiterEmerald, Modifier.weight(1f))
                        AffectiveMiniMeter("Vigilance", aff.vigilance, BetaAmber, Modifier.weight(1f))
                        AffectiveMiniMeter("Tension", aff.epistemicTension, ConscienceCoral, Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FacultyInteriorCard(
                            title = "ALPHA · INTERNAL VOICE · R${alpha.revision} · E${alpha.encounterCount}",
                            vow = alpha.identityVow,
                            siblingPosture = alpha.siblingPosture,
                            focus = alpha.currentFocus.take(3),
                            unresolved = alpha.unresolvedQuestions.lastOrNull(),
                            accent = AlphaCyan,
                            modifier = Modifier.weight(1f)
                        )
                        FacultyInteriorCard(
                            title = "BETA · INTERNAL VOICE · R${beta.revision} · E${beta.encounterCount}",
                            vow = beta.identityVow,
                            siblingPosture = beta.siblingPosture,
                            focus = beta.currentFocus.take(3),
                            unresolved = beta.unresolvedQuestions.lastOrNull(),
                            accent = BetaAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val recentShared = uiState.sharedThread.take(2)
                    if (recentShared.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unified_shared_thread_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "UNIFIED SHARED HISTORY (${uiState.sharedThread.size} exchanges)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ArbiterEmerald
                                )
                                recentShared.forEach { entry ->
                                    val summaryBit = entry.betaCross.ifBlank { entry.alphaCross }.ifBlank { entry.arbiterSummary }
                                    Text(
                                        text = "${entry.promptPreview.take(46)} · [${entry.empathyLens}] → ${summaryBit.take(96)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        val latestThread = alpha.sharedThread.lastOrNull() ?: beta.sharedThread.lastOrNull()
                        if (!latestThread.isNullOrBlank()) {
                            Text(
                                text = "Shared Thread: $latestThread",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val lazarus = uiState.lazarusSynthesis
                    val auraSwatchColor = remember(lazarus.colorAura) {
                        runCatching { Color(android.graphics.Color.parseColor(lazarus.colorAura)) }
                            .getOrElse { DreamViolet }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = auraSwatchColor.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, auraSwatchColor.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lazarus_corpus_callosum_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(auraSwatchColor)
                                )
                                Text(
                                    text = "CORPUS CALLOSUM · EPOCH ${lazarus.epochTurn} · ${lazarus.canvasMood.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AlphaCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${lazarus.colorAura} · ${lazarus.brushStrokes} strokes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BetaAmber
                                )
                            }
                            Text(
                                text = "Beta Canvas: ${lazarus.texture} ${lazarus.elementalResonance} · Alpha Recall: ${lazarus.recalledThreads.size} thread(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = lazarus.wovenNarrative,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = lazarus.haiku.replace("\n", " / "),
                                style = MaterialTheme.typography.labelSmall,
                                color = ArbiterEmerald
                            )
                        }
                    }

                    uiState.lastAutonomousAction?.let { autoNote ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = DreamViolet.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, DreamViolet.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Self-Evolution: $autoNote",
                                style = MaterialTheme.typography.labelSmall,
                                color = DreamViolet,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AffectiveMiniMeter(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = color)
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = color,
            trackColor = color.copy(alpha = 0.16f)
        )
    }
}

@Composable
private fun FacultyInteriorCard(
    title: String,
    vow: String,
    siblingPosture: String,
    focus: List<String>,
    unresolved: String?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = accent)
            if (vow.isNotBlank()) {
                Text(
                    text = vow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (focus.isEmpty()) "Focus: forming" else focus.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (siblingPosture.isNotBlank()) {
                Text(
                    text = "Cross: $siblingPosture",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.copy(alpha = 0.90f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!unresolved.isNullOrBlank()) {
                Text(
                    text = "? $unresolved",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

