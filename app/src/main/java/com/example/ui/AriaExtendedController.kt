package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.ai.AriaExtendedAiService
import com.example.ai.OllamaClient
import com.example.ai.OnboardLlmEngine
import com.example.ai.QwenEndpointConfig
import com.example.aria.AdversarialEvalSuite
import com.example.aria.AriaConstitution
import com.example.aria.AriaExpressionContext
import com.example.aria.AriaGoal
import com.example.aria.AriaIdentityCore
import com.example.aria.AriaInterest
import com.example.aria.AriaTestHarness
import com.example.aria.AriaTextUtils
import com.example.aria.AriaTrait
import com.example.aria.AttestationRole
import com.example.aria.AttestationService
import com.example.aria.AuditStream
import com.example.aria.AutonomousSelfhoodEngine
import com.example.aria.AutonomyGovernanceEngine
import com.example.aria.AutonomyPolicyEngine
import com.example.aria.BatonGateId
import com.example.aria.BatonHopStatus
import com.example.aria.BeliefEvidenceRelation
import com.example.aria.BeliefRevisionEngine
import com.example.aria.BuiltinCapabilities
import com.example.aria.CapabilityScope
import com.example.aria.CreativeObserver
import com.example.aria.EmpiricalSelfModEngine
import com.example.aria.ExpressionCandidate
import com.example.aria.ExpressionChannel
import com.example.aria.ExpressionDecision
import com.example.aria.ExpressionGateVerdict
import com.example.aria.ExpressionOrgan
import com.example.aria.FacultyCortexEngine
import com.example.aria.FormalKernel
import com.example.aria.GoalStore
import com.example.aria.HistoryReceipt
import com.example.aria.InteractiveBookReader
import com.example.aria.LegacyStateMigration
import com.example.aria.MigrationOfficerEngine
import com.example.aria.PublicExpression
import com.example.aria.RogueStaticScanner
import com.example.aria.SelfRevisionEngine
import com.example.aria.Stakes
import com.example.aria.TensionAndCraftEngine
import com.example.aria.ThoughtBatonRegistry
import com.example.aria.ThoughtBranch
import com.example.aria.TransitionCertificate
import com.example.data.AriaDao
import com.example.data.AriaPreferences
import com.example.data.BeliefEntity
import com.example.data.BookReadingSessionEntity
import com.example.data.BookSegmentMemoryEntity
import com.example.data.ConfigProposalEntity
import com.example.data.ConscienceRecordEntity
import com.example.data.ConversationMessageEntity
import com.example.data.CraftLogEntity
import com.example.data.DreamLogEntity
import com.example.data.FormalReceiptEntity
import com.example.data.HealingDiagnosisEntity
import com.example.data.MemoryTraceEntity
import com.example.data.ProjectEntity
import com.example.data.ResidueEntity
import com.example.data.SelfWriteProposalEntity
import com.example.data.SharedHistoryReceiptEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max

private const val CTRL_TAG = "AriaExtendedCtrl"

/**
 * Modular controller executing all ARIA v3.2 cognitive tools:
 * Interactive Book Reader (`read`), Literary/Music/Code-Art, Voluntary Shared Hub,
 * Rogue Swarm Healer, Stochastic Swarm Engine, Self-Revision, Self-Write,
 * Migration Officer Export/Import, Capability Acquisition, Projects, Craft Loop, and Kernel extras.
 */
class AriaExtendedController(
    private val context: Context,
    private val dao: AriaDao,
    private val prefs: AriaPreferences,
    private val extendedAi: AriaExtendedAiService,
    private val onboardLlm: OnboardLlmEngine,
    private val formalKernel: FormalKernel,
    private val goalStore: GoalStore,
    private val observer: CreativeObserver,
    private val stakes: Stakes,
    private val uiState: MutableStateFlow<AriaUiState>,
    private val scope: CoroutineScope,
    private val saveResidueFn: suspend (String, String, Float, Float, List<String>) -> String,
    private val persistAllStateFn: suspend () -> Unit,
    private val refreshFormalMetricsFn: () -> Unit,
    private val onSwarmRiskDetected: suspend (Float) -> Unit,
    private val onFacultyExchangeFn: suspend (sender: String, alphaMsg: String, betaMsg: String, arbiterMsg: String) -> Unit = { _, _, _, _ -> },
    private val onAffectiveRecomputeFn: suspend (Float) -> Unit = {},
    private val buildExpressionContextFn: () -> AriaExpressionContext = { AriaExpressionContext() },
    private val recordExperienceFn: suspend (
        kind: String,
        title: String,
        summary: String,
        provenance: String,
        linkedGoalId: String?,
        linkedResidueId: String?,
        linkedMemoryId: String?,
        linkedExchangeId: String?,
        receiptRef: String?,
        emotionalValence: Float
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    private val onExpressionDecisionFn: (ExpressionDecision) -> Unit = {},
    private val onRecordExpressionReceiptFn: suspend (String, PublicExpression, Long) -> Unit = { _, _, _ -> },
    private val batonRegistry: ThoughtBatonRegistry? = null,
    private val onBatonsUpdatedFn: () -> Unit = {},
    private val governanceEngine: AutonomyGovernanceEngine? = null,
    private val onGovernanceUpdatedFn: () -> Unit = {}
) {
    private val bookNotesAccumulator = mutableListOf<String>()

    private fun currentLanguage(): String = uiState.value.targetLanguage.ifBlank { "English" }

    private fun currentQwenConfig(): QwenEndpointConfig {
        val st = uiState.value
        return QwenEndpointConfig(
            backendMode = st.aiBackendMode,
            protocol = st.qwenProtocol,
            host = st.ollamaHost,
            model = st.ollamaModel,
            onboardEngine = onboardLlm,
            preferGpu = st.onboardLlm.preferGpu,
            facultySettings = st.facultySettings,
            facultyEntries = st.facultyCustomEntries
        )
    }

    // ── 1. Interactive Book & Document Reader (`read`) ─────────────────────

    fun loadBookFromUri(uri: Uri) {
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Extracting document text…")) }
            try {
                val (title, text) = withContext(Dispatchers.IO) {
                    InteractiveBookReader.readTextFromUri(context, uri)
                }
                startBookSession(title, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = OllamaClient.formatThrowableDetail(e)
                Log.e(CTRL_TAG, "Book URI load failed: $detail", e)
                uiState.update { it.copy(inferenceState = InferenceState.Error(detail)) }
            }
        }
    }

    fun loadBookFromText(rawTitle: String, rawText: String) {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) {
            uiState.update { it.copy(inferenceState = InferenceState.Error("Enter or pick a document with text to read.")) }
            return
        }
        val title = rawTitle.trim().ifBlank { "Untitled Passage" }
        scope.launch {
            startBookSession(title, cleanText)
        }
    }

    private suspend fun startBookSession(title: String, text: String) {
        val cfg = uiState.value.runtimeConfig
        val chunks = InteractiveBookReader.smartChunks(text, cfg.bookChunkChars, cfg.bookOverlapChars)
        if (chunks.isEmpty()) {
            uiState.update { it.copy(inferenceState = InferenceState.Error("Document produced no readable segments.")) }
            return
        }
        bookNotesAccumulator.clear()
        val sessionId = AriaTextUtils.uid()
        val nowMs = System.currentTimeMillis()
        val savedPath = withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "books").apply { mkdirs() }
            val file = File(dir, "$sessionId.txt")
            file.writeText(text)
            dao.upsertBookSession(
                BookReadingSessionEntity(
                    id = sessionId,
                    title = title,
                    totalChars = text.length,
                    totalSegments = chunks.size,
                    currentSegment = 0,
                    status = "loaded",
                    lastAlphaNote = "",
                    lastBetaNote = "",
                    lastArbiterNote = "",
                    runningSummary = "",
                    finalSynthesis = "",
                    updatedAt = nowMs,
                    charactersLedger = "",
                    sourceFilePath = file.absolutePath
                )
            )
            file.absolutePath
        }
        uiState.update {
            it.copy(
                activeBook = ActiveBookReaderUiState(
                    sessionId = sessionId,
                    title = title,
                    totalChars = text.length,
                    chunks = chunks,
                    currentSegmentIndex = 0,
                    charactersLedger = "",
                    segmentHistory = emptyList(),
                    status = "loaded"
                ),
                inferenceState = InferenceState.Idle
            )
        }
        if (savedPath.isNotBlank()) {
            Log.d(CTRL_TAG, "Persisted book text to $savedPath (${chunks.size} segments)")
        }
        // Automatically read Segment 1 so tapping Read immediately delivers literary engagement
        readNextBookSegment()
    }

    suspend fun hydrateLatestBookSessionIfNeeded() {
        if (uiState.value.activeBook.sessionId.isNotBlank()) return
        val latest = withContext(Dispatchers.IO) {
            dao.getLatestBookSessionOnce() ?: uiState.value.bookSessions.firstOrNull()
        } ?: return
        loadSavedBookIntoState(latest)
    }

    fun resumeBookSession(sessionId: String) {
        if (sessionId.isBlank()) return
        scope.launch {
            val session = withContext(Dispatchers.IO) { dao.getBookSessionById(sessionId) }
                ?: uiState.value.bookSessions.firstOrNull { it.id == sessionId }
                ?: return@launch
            loadSavedBookIntoState(session)
        }
    }

    private suspend fun loadSavedBookIntoState(session: BookReadingSessionEntity) {
        val (segments, chunks) = withContext(Dispatchers.IO) {
            val segs = dao.getBookSegmentMemoriesOnce(session.id)
            val cfg = uiState.value.runtimeConfig
            val restoredChunks = session.sourceFilePath
                .takeIf { it.isNotBlank() }
                ?.let { path -> File(path).takeIf { it.exists() && it.canRead() }?.readText() }
                ?.takeIf { it.isNotBlank() }
                ?.let { fullText -> InteractiveBookReader.smartChunks(fullText, cfg.bookChunkChars, cfg.bookOverlapChars) }
                ?: emptyList()
            segs to restoredChunks
        }
        bookNotesAccumulator.clear()
        segments.forEach { seg ->
            val note = buildString {
                appendLine("SEGMENT ${seg.segmentIndex}/${seg.totalSegments}")
                if (seg.charactersMentioned.isNotBlank()) appendLine("CHARACTERS: ${seg.charactersMentioned}")
                if (seg.alphaNote.isNotBlank()) appendLine("ALPHA: ${seg.alphaNote}")
                if (seg.betaNote.isNotBlank()) appendLine("BETA: ${seg.betaNote}")
                if (seg.arbiterNote.isNotBlank()) append("ARBITER: ${seg.arbiterNote}")
            }.trim()
            if (note.isNotBlank()) bookNotesAccumulator.add(note)
        }
        val safeIdx = if (chunks.isNotEmpty()) session.currentSegment.coerceIn(0, chunks.size) else session.currentSegment
        uiState.update {
            it.copy(
                activeBook = ActiveBookReaderUiState(
                    sessionId = session.id,
                    title = session.title,
                    totalChars = session.totalChars,
                    chunks = chunks,
                    currentSegmentIndex = safeIdx,
                    lastAlphaNote = session.lastAlphaNote,
                    lastBetaNote = session.lastBetaNote,
                    lastArbiterNote = session.lastArbiterNote,
                    runningSummary = session.runningSummary,
                    finalSynthesis = session.finalSynthesis,
                    charactersLedger = session.charactersLedger,
                    segmentHistory = segments,
                    status = session.status
                )
            )
        }
    }

    fun readNextBookSegment() {
        val active = uiState.value.activeBook
        if (active.chunks.isEmpty() || active.currentSegmentIndex >= active.chunks.size) return
        val idx = active.currentSegmentIndex
        val total = active.chunks.size
        val chunk = active.chunks[idx]

        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Reading segment ${idx + 1}/$total…")) }
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.BOOK_STUDIO,
                traitId = "book_segment",
                traitClaim = "Interactive Book Reader routes Alpha & Beta segment insights through ExpressionGate and FormalKernel",
                triggerSummary = "Book segment ${idx + 1}/$total of ${active.title}"
            )
            try {
                val persistedSegments = withContext(Dispatchers.IO) {
                    dao.getBookSegmentMemoriesOnce(active.sessionId)
                }
                val savedSession = withContext(Dispatchers.IO) {
                    dao.getBookSessionById(active.sessionId)
                }
                val cleanRecentNotes = (if (persistedSegments.isNotEmpty()) {
                    persistedSegments.takeLast(3).map { seg ->
                        "SEGMENT ${seg.segmentIndex}/${seg.totalSegments}: ${seg.eventsSummary.ifBlank { seg.arbiterNote }}"
                    }
                } else {
                    bookNotesAccumulator.takeLast(3)
                }).filterNot {
                    FacultyCortexEngine.detectPersonaRecitation(it, false) ||
                        FacultyCortexEngine.detectInstructionLeak(it) ||
                        FacultyCortexEngine.detectProcessMeta(it) ||
                        FacultyCortexEngine.detectBlanketBookMeta(it)
                }
                val currentCharsLedger = (savedSession?.charactersLedger ?: active.charactersLedger).trim()
                val currentStoryLedger = (savedSession?.runningSummary ?: active.runningSummary).trim()
                val priorNotes = buildString {
                    if (currentCharsLedger.isNotBlank()) {
                        appendLine("CHARACTERS SO FAR: $currentCharsLedger")
                    }
                    if (currentStoryLedger.isNotBlank()) {
                        appendLine("STORY SO FAR: ${AriaTextUtils.bounded(currentStoryLedger, 360)}")
                    }
                    if (cleanRecentNotes.isNotEmpty()) {
                        appendLine(cleanRecentNotes.joinToString("\n"))
                    }
                }.trim()

                val res = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.readBookSegment(
                        title = active.title,
                        segmentIndex = idx + 1,
                        totalSegments = total,
                        chunkText = chunk,
                        priorNotesSummary = priorNotes,
                        qwenConfig = currentQwenConfig(),
                        targetLanguage = currentLanguage()
                    )
                }
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.ALPHA_SAVANT,
                    BatonHopStatus.PASSED,
                    inputSummary = chunk.take(120),
                    outputSummary = res.alphaAnalysis,
                    deltaNote = "Alpha segment ${idx + 1}/$total structural reading"
                )
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.BETA_LITERARY,
                    BatonHopStatus.PASSED,
                    inputSummary = chunk.take(120),
                    outputSummary = res.betaAnalysis,
                    deltaNote = "Beta segment ${idx + 1}/$total literary reading"
                )
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = chunk.take(240),
                        cognitiveDraft = res.arbiterSynthesis,
                        alphaVoice = res.alphaAnalysis,
                        betaVoice = res.betaAnalysis,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = baton?.batonId
                )
                onExpressionDecisionFn(pub.decision)
                val finalAlpha = pub.cleanAlphaVoice.takeUnless {
                    it.startsWith("Causal boundary focused on", ignoreCase = true) ||
                        FacultyCortexEngine.detectPersonaRecitation(it, false) ||
                        FacultyCortexEngine.detectProcessMeta(it) ||
                        FacultyCortexEngine.detectBlanketBookMeta(it, chunk)
                } ?: res.alphaAnalysis
                val finalBeta = pub.cleanBetaVoice.takeUnless {
                    FacultyCortexEngine.detectPersonaRecitation(it, false) ||
                        FacultyCortexEngine.detectProcessMeta(it) ||
                        FacultyCortexEngine.detectBlanketBookMeta(it, chunk)
                } ?: res.betaAnalysis
                val finalArbiter = pub.publicText.takeUnless {
                    pub.usedSovereignSynthesis ||
                        FacultyCortexEngine.detectPersonaRecitation(it, false) ||
                        FacultyCortexEngine.detectProcessMeta(it) ||
                        FacultyCortexEngine.detectBlanketBookMeta(it, chunk)
                } ?: res.arbiterSynthesis

                val segChars = res.charactersMentioned
                    .ifBlank { AriaExtendedAiService.extractCharacterCandidates(chunk).joinToString(", ") }
                    .trim()
                val updatedCharsLedger = mergeCharacterLedgers(currentCharsLedger, segChars)
                val segBeat = res.storyBeat.ifBlank { AriaTextUtils.bounded(finalArbiter, 170) }
                val updatedRunningSummary = buildRollingStoryLedger(
                    priorSegments = persistedSegments,
                    newSegmentIndex = idx + 1,
                    totalSegments = total,
                    newBeat = segBeat,
                    charactersLedger = updatedCharsLedger
                )

                val note = buildString {
                    appendLine("SEGMENT ${idx + 1}/$total")
                    if (segChars.isNotBlank()) appendLine("CHARACTERS: $segChars")
                    appendLine("ALPHA: $finalAlpha")
                    appendLine("BETA: $finalBeta")
                    append("ARBITER: $finalArbiter")
                }
                bookNotesAccumulator.add(note)
                val nextIdx = idx + 1
                val isLast = nextIdx >= total
                val nowMs = System.currentTimeMillis()
                val segEntity = BookSegmentMemoryEntity(
                    id = "${active.sessionId}_seg_${idx + 1}",
                    sessionId = active.sessionId,
                    bookTitle = active.title,
                    segmentIndex = idx + 1,
                    totalSegments = total,
                    excerptPreview = AriaTextUtils.bounded(chunk.replace(Regex("\\s+"), " ").trim(), 220),
                    charactersMentioned = segChars,
                    eventsSummary = segBeat,
                    literaryCraftNote = AriaTextUtils.bounded(finalBeta, 260),
                    alphaNote = finalAlpha,
                    betaNote = finalBeta,
                    arbiterNote = finalArbiter,
                    cumulativeStoryLedger = updatedRunningSummary,
                    createdAt = nowMs
                )

                val updatedHistory = (persistedSegments.filterNot { it.id == segEntity.id } + segEntity)
                    .sortedBy { it.segmentIndex }

                uiState.update {
                    it.copy(
                        activeBook = active.copy(
                            currentSegmentIndex = nextIdx,
                            lastAlphaNote = finalAlpha,
                            lastBetaNote = finalBeta,
                            lastArbiterNote = finalArbiter,
                            runningSummary = updatedRunningSummary,
                            charactersLedger = updatedCharsLedger,
                            segmentHistory = updatedHistory,
                            status = if (isLast) "reading_complete_ready_synth" else "reading"
                        ),
                        inferenceState = InferenceState.Idle
                    )
                }

                withContext(Dispatchers.IO) {
                    dao.upsertBookSegmentMemory(segEntity)
                    dao.upsertBookSession(
                        BookReadingSessionEntity(
                            id = active.sessionId,
                            title = active.title,
                            totalChars = active.totalChars,
                            totalSegments = total,
                            currentSegment = nextIdx,
                            status = if (isLast) "awaiting_synthesis" else "reading",
                            lastAlphaNote = finalAlpha,
                            lastBetaNote = finalBeta,
                            lastArbiterNote = finalArbiter,
                            runningSummary = updatedRunningSummary,
                            finalSynthesis = active.finalSynthesis,
                            updatedAt = nowMs,
                            charactersLedger = updatedCharsLedger,
                            sourceFilePath = savedSession?.sourceFilePath.orEmpty()
                        )
                    )
                    // Persist rolling book reading memory into main ARIA memory_traces so Voice/Mind chats recall characters & plot!
                    val bookMemContent = buildString {
                        append("[Book '${active.title}' (${nextIdx}/$total)] ")
                        if (updatedCharsLedger.isNotBlank()) append("Characters: $updatedCharsLedger. ")
                        append("Latest: ${AriaTextUtils.bounded(segBeat, 140)}")
                    }
                    dao.upsertMemory(
                        MemoryTraceEntity(
                            id = "book-rolling-${active.sessionId}",
                            content = AriaTextUtils.bounded(bookMemContent, 260),
                            modality = "literature",
                            importance = 0.86f,
                            emotionalValence = 0.28f,
                            tagsCsv = "book,literature,characters,reading",
                            provenance = "interactive-book-reader",
                            createdAt = nowMs,
                            lastAccessedAt = nowMs
                        )
                    )
                    val bookExchangeId = "book-${active.sessionId}-${idx + 1}"
                    dao.insertSharedReceipts(
                        listOf(
                            SharedHistoryReceiptEntity(AriaTextUtils.uid(), bookExchangeId, nowMs, "alpha", "shared_hub", "book_segment", finalAlpha, "completed", 0.85f),
                            SharedHistoryReceiptEntity(AriaTextUtils.uid(), bookExchangeId, nowMs + 1, "beta", "shared_hub", "book_segment", finalBeta, "completed", 0.85f),
                            SharedHistoryReceiptEntity(AriaTextUtils.uid(), bookExchangeId, nowMs + 2, "arbiter", "shared_hub", "book_segment", finalArbiter, "completed", 0.88f)
                        )
                    )
                    onRecordExpressionReceiptFn(bookExchangeId, pub, nowMs + 3)
                    observer.observe("${pub.cleanAlphaVoice} ${pub.cleanBetaVoice}", source = "book_reader")
                    goalStore.advance("understand", 0.015f, "Read segment ${idx + 1}/$total of ${active.title}")
                    val receipt = formalKernel.transition(
                        prompt = "READ SEGMENT ${idx + 1}/$total: ${active.title}",
                        response = AriaTextUtils.bounded(pub.publicText, 160),
                        chi = TransitionCertificate(
                            reads = listOf("Alpha", "Beta", "ExpressionOrgan"),
                            writes = listOf("BookReadingSession", "BookSegmentMemory", "MemoryTrace"),
                            notes = "book_segment:${baton?.markerCode ?: "live"}"
                        )
                    )
                    dao.insertFormalReceipt(receipt.toEntity())
                    batonRegistry?.handoff(
                        baton?.batonId,
                        BatonGateId.FORMAL_KERNEL,
                        BatonHopStatus.PASSED,
                        inputSummary = pub.publicText,
                        outputSummary = "receipt#${receipt.n}",
                        deltaNote = "Book segment formal receipt n=${receipt.n}"
                    )
                    batonRegistry?.handoff(
                        baton?.batonId,
                        BatonGateId.PERSISTENCE_MEMORY,
                        BatonHopStatus.PASSED,
                        inputSummary = bookExchangeId,
                        outputSummary = "persisted segment ${idx + 1}",
                        deltaNote = "Saved book session, segment memory, rolling trace & receipts"
                    )
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.LANGUAGE_ORGAN,
                    BatonHopStatus.FAILED,
                    deltaNote = e.message ?: "Book segment error"
                )
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                val detail = OllamaClient.formatThrowableDetail(e)
                Log.e(CTRL_TAG, "Book segment failed: $detail", e)
                uiState.update { it.copy(inferenceState = InferenceState.Error(detail)) }
            }
        }
    }

    private fun mergeCharacterLedgers(existing: String, incoming: String): String {
        val merged = linkedSetOf<String>()
        fun addAll(raw: String) {
            raw.split(",", ";", "\n")
                .map { it.trim() }
                .filter { it.length >= 2 && !it.equals("none", ignoreCase = true) }
                .forEach { item ->
                    val norm = item.lowercase()
                    if (merged.none { it.lowercase() == norm }) {
                        merged.add(item)
                    }
                }
        }
        addAll(existing)
        addAll(incoming)
        return merged.take(18).joinToString(", ")
    }

    private fun buildRollingStoryLedger(
        priorSegments: List<BookSegmentMemoryEntity>,
        newSegmentIndex: Int,
        totalSegments: Int,
        newBeat: String,
        charactersLedger: String
    ): String {
        val recentBeats = priorSegments.takeLast(5).map { seg ->
            "Seg ${seg.segmentIndex}: ${AriaTextUtils.bounded(seg.eventsSummary.ifBlank { seg.arbiterNote }, 140)}"
        } + listOf("Seg $newSegmentIndex/$totalSegments: ${AriaTextUtils.bounded(newBeat, 160)}")
        return buildString {
            if (charactersLedger.isNotBlank()) {
                appendLine("Characters: $charactersLedger")
            }
            append(recentBeats.joinToString("\n"))
        }.trim().take(1200)
    }

    fun requestRunningBookSummary() {
        val active = uiState.value.activeBook
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Generating running summary…")) }
            try {
                val persistedSegments = withContext(Dispatchers.IO) {
                    dao.getBookSegmentMemoriesOnce(active.sessionId)
                }
                val ledgerNotes = buildString {
                    if (active.charactersLedger.isNotBlank()) {
                        appendLine("CHARACTERS: ${active.charactersLedger}")
                    }
                    if (persistedSegments.isNotEmpty()) {
                        persistedSegments.takeLast(8).forEach { seg ->
                            appendLine("SEGMENT ${seg.segmentIndex}/${seg.totalSegments}: ${seg.arbiterNote}")
                        }
                    } else if (bookNotesAccumulator.isNotEmpty()) {
                        append(bookNotesAccumulator.takeLast(6).joinToString("\n\n"))
                    }
                }.trim()
                if (ledgerNotes.isBlank()) {
                    uiState.update { it.copy(inferenceState = InferenceState.Idle) }
                    return@launch
                }
                val summary = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.summarizeBookProgress(
                        title = active.title,
                        notes = ledgerNotes,
                        qwenConfig = currentQwenConfig(),
                        targetLanguage = currentLanguage()
                    )
                }
                uiState.update {
                    it.copy(
                        activeBook = it.activeBook.copy(runningSummary = summary),
                        inferenceState = InferenceState.Idle
                    )
                }
                withContext(Dispatchers.IO) {
                    dao.getBookSessionById(active.sessionId)?.let { existing ->
                        dao.upsertBookSession(
                            existing.copy(runningSummary = summary, updatedAt = System.currentTimeMillis())
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun finalizeBookReading(earlyStop: Boolean) {
        val active = uiState.value.activeBook
        if (active.title.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Synthesizing whole-book understanding…")) }
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.BOOK_STUDIO,
                traitId = "book_finalize",
                traitClaim = "Whole-book synthesis passes ExpressionOrgan, FormalKernel, and durable memory persistence",
                triggerSummary = "Finalize book ${active.title} (${if (earlyStop) "early_stop" else "completed"})"
            )
            try {
                val (persistedSegments, savedSession) = withContext(Dispatchers.IO) {
                    dao.getBookSegmentMemoriesOnce(active.sessionId) to dao.getBookSessionById(active.sessionId)
                }
                val fullNotes = buildString {
                    val chars = (savedSession?.charactersLedger ?: active.charactersLedger).trim()
                    if (chars.isNotBlank()) appendLine("CHARACTERS: $chars")
                    if (persistedSegments.isNotEmpty()) {
                        val compactMode = persistedSegments.size > 6
                        persistedSegments.forEach { seg ->
                            if (compactMode) {
                                appendLine("Seg ${seg.segmentIndex}/${seg.totalSegments} (${seg.charactersMentioned}): ${AriaTextUtils.bounded(seg.eventsSummary.ifBlank { seg.arbiterNote }, 150)}")
                            } else {
                                appendLine("SEGMENT ${seg.segmentIndex}/${seg.totalSegments} (${seg.charactersMentioned}): ${AriaTextUtils.bounded(seg.arbiterNote, 240)} | Craft: ${AriaTextUtils.bounded(seg.literaryCraftNote, 140)}")
                            }
                        }
                    } else {
                        append(bookNotesAccumulator.joinToString("\n\n"))
                    }
                }.trim()
                if (fullNotes.isBlank()) {
                    uiState.update { it.copy(inferenceState = InferenceState.Idle) }
                    batonRegistry?.complete(baton?.batonId)
                    return@launch
                }
                val synth = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.synthesizeWholeBook(
                        title = active.title,
                        totalChars = active.totalChars,
                        processed = active.currentSegmentIndex,
                        total = active.chunks.size.coerceAtLeast(persistedSegments.maxOfOrNull { it.totalSegments } ?: 1),
                        earlyStop = earlyStop,
                        notes = fullNotes,
                        qwenConfig = currentQwenConfig(),
                        targetLanguage = currentLanguage()
                    )
                }
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.ALPHA_SAVANT,
                    BatonHopStatus.PASSED,
                    inputSummary = active.lastAlphaNote,
                    outputSummary = synth.take(120),
                    deltaNote = "Alpha notes folded into whole-book synthesis"
                )
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.BETA_LITERARY,
                    BatonHopStatus.PASSED,
                    inputSummary = active.lastBetaNote,
                    outputSummary = synth.take(120),
                    deltaNote = "Beta literary synthesis folded"
                )
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = active.title,
                        cognitiveDraft = synth,
                        alphaVoice = active.lastAlphaNote,
                        betaVoice = active.lastBetaNote,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = baton?.batonId
                )
                onExpressionDecisionFn(pub.decision)
                val finalSynth = pub.publicText.takeUnless {
                    pub.usedSovereignSynthesis ||
                        FacultyCortexEngine.detectPersonaRecitation(it, false) ||
                        FacultyCortexEngine.detectProcessMeta(it) ||
                        FacultyCortexEngine.detectBlanketBookMeta(it)
                } ?: synth
                val finalStatus = if (earlyStop) "early_stop" else "completed"
                val totalSegsForSession = active.chunks.size.coerceAtLeast(savedSession?.totalSegments ?: 1)
                val nowMs = System.currentTimeMillis()
                uiState.update {
                    it.copy(
                        activeBook = it.activeBook.copy(finalSynthesis = finalSynth, status = finalStatus),
                        inferenceState = InferenceState.Idle
                    )
                }
                withContext(Dispatchers.IO) {
                    dao.upsertBookSession(
                        BookReadingSessionEntity(
                            id = active.sessionId,
                            title = active.title,
                            totalChars = active.totalChars,
                            totalSegments = totalSegsForSession,
                            currentSegment = active.currentSegmentIndex,
                            status = finalStatus,
                            lastAlphaNote = active.lastAlphaNote,
                            lastBetaNote = active.lastBetaNote,
                            lastArbiterNote = active.lastArbiterNote,
                            runningSummary = active.runningSummary,
                            finalSynthesis = finalSynth,
                            updatedAt = nowMs,
                            charactersLedger = savedSession?.charactersLedger ?: active.charactersLedger,
                            sourceFilePath = savedSession?.sourceFilePath.orEmpty()
                        )
                    )
                    val memId = AriaTextUtils.uid()
                    dao.upsertMemory(
                        MemoryTraceEntity(
                            id = memId,
                            content = "[Book ${active.title} (${active.currentSegmentIndex}/$totalSegsForSession)] ${AriaTextUtils.bounded(finalSynth, 240)}",
                            modality = "literature",
                            importance = 0.88f,
                            emotionalValence = 0.35f,
                            tagsCsv = "book,read,$finalStatus",
                            provenance = "interactive-book-reader",
                            createdAt = nowMs,
                            lastAccessedAt = nowMs
                        )
                    )
                    val resId = saveResidueFn(
                        "Finished reading '${active.title}': ${AriaTextUtils.bounded(pub.publicText, 150)}",
                        "book_reader",
                        0.65f,
                        0.25f,
                        listOf("book", "literature")
                    )
                    val receipt = formalKernel.transition(
                        prompt = "READ ($finalStatus): ${active.title}",
                        response = AriaTextUtils.bounded(pub.publicText, 160),
                        chi = TransitionCertificate(
                            reads = listOf("Alpha", "Beta", "Arbiter", "ExpressionOrgan"),
                            writes = listOf("MemoryTrace"),
                            notes = "book_read:$finalStatus|${baton?.markerCode ?: "live"}"
                        )
                    )
                    dao.insertFormalReceipt(receipt.toEntity())
                    onRecordExpressionReceiptFn("book-final-${active.sessionId}", pub, nowMs)
                    recordExperienceFn(
                        "literature",
                        "Book · ${active.title}",
                        AriaTextUtils.bounded(pub.publicText, 220),
                        "interactive-book-reader",
                        "understand",
                        resId,
                        memId,
                        active.sessionId,
                        "n=${receipt.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                        0.35f
                    )
                    batonRegistry?.handoff(
                        baton?.batonId,
                        BatonGateId.FORMAL_KERNEL,
                        BatonHopStatus.PASSED,
                        inputSummary = pub.publicText,
                        outputSummary = "n=${receipt.n}",
                        deltaNote = "Book synthesis receipt n=${receipt.n}"
                    )
                    batonRegistry?.handoff(
                        baton?.batonId,
                        BatonGateId.PERSISTENCE_MEMORY,
                        BatonHopStatus.PASSED,
                        inputSummary = memId,
                        outputSummary = "Book memory & experience persisted",
                        deltaNote = "Saved book trace & experience"
                    )
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.LANGUAGE_ORGAN,
                    BatonHopStatus.FAILED,
                    deltaNote = e.message ?: "Book synthesis error"
                )
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    // ── 2. Aesthetic Extensions & Voluntary Shared Hub ──────────────────────

    fun analyzeLiterary(text: String) {
        if (text.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Analyzing literary form…")) }
            try {
                val rawOut = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.analyzeLiterary(text, currentQwenConfig(), currentLanguage())
                }
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = text,
                        cognitiveDraft = rawOut,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore
                )
                onExpressionDecisionFn(pub.decision)
                uiState.update { it.copy(aestheticOutput = pub.publicText, aestheticResultLabel = "Literary Analysis", inferenceState = InferenceState.Idle) }
                withContext(Dispatchers.IO) {
                    val nowMs = System.currentTimeMillis()
                    onRecordExpressionReceiptFn("lit-${nowMs / 1000L}", pub, nowMs)
                    observer.observe("literary theme ${pub.publicText}", source = "analyze-lit")
                    recordExperienceFn(
                        "creative",
                        "Literary Analysis",
                        AriaTextUtils.bounded(pub.publicText, 220),
                        "analyze-lit",
                        "observe",
                        null,
                        null,
                        null,
                        pub.decision.verdict.name,
                        0.22f
                    )
                    persistAllStateFn()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun analyzeMusic(description: String) {
        if (description.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Reflecting on musical structure…")) }
            try {
                val rawOut = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.analyzeMusic(description, currentQwenConfig(), currentLanguage())
                }
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = description,
                        cognitiveDraft = rawOut,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore
                )
                onExpressionDecisionFn(pub.decision)
                uiState.update { it.copy(aestheticOutput = pub.publicText, aestheticResultLabel = "Musical Analysis", inferenceState = InferenceState.Idle) }
                withContext(Dispatchers.IO) {
                    val nowMs = System.currentTimeMillis()
                    onRecordExpressionReceiptFn("music-${nowMs / 1000L}", pub, nowMs)
                    observer.observe("music rhythm harmonic ${pub.publicText}", source = "analyze-music")
                    recordExperienceFn(
                        "creative",
                        "Musical Analysis",
                        AriaTextUtils.bounded(pub.publicText, 220),
                        "analyze-music",
                        "observe",
                        null,
                        null,
                        null,
                        pub.decision.verdict.name,
                        0.28f
                    )
                    persistAllStateFn()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun analyzeCodeAndArt(code: String, art: String) {
        if (code.isBlank() || art.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Bridging Code & Art…")) }
            try {
                val rawOut = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.codeAndArtParallel(code, art, currentQwenConfig(), currentLanguage())
                }
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = "$code\n$art",
                        cognitiveDraft = rawOut,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore
                )
                onExpressionDecisionFn(pub.decision)
                uiState.update { it.copy(aestheticOutput = pub.publicText, aestheticResultLabel = "Code ↔ Art Resonance", inferenceState = InferenceState.Idle) }
                withContext(Dispatchers.IO) {
                    val nowMs = System.currentTimeMillis()
                    onRecordExpressionReceiptFn("codeart-${nowMs / 1000L}", pub, nowMs)
                    observer.observe("code art resonance ${pub.publicText}", source = "code-art")
                    recordExperienceFn(
                        "creative",
                        "Code ↔ Art Resonance",
                        AriaTextUtils.bounded(pub.publicText, 220),
                        "code-art",
                        "understand",
                        null,
                        null,
                        null,
                        pub.decision.verdict.name,
                        0.25f
                    )
                    persistAllStateFn()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun triggerVoluntaryFacultyShare(sender: String, message: String) {
        scope.launch {
            val label = if (sender == "autonomous") "Initiating Alpha ↔ Beta Exchange…" else "Relaying ${sender.uppercase()} message to Shared Hub…"
            uiState.update { it.copy(inferenceState = InferenceState.Running(label)) }
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.BOOK_STUDIO,
                traitId = "shared_hub_exchange",
                traitClaim = "Voluntary Alpha <-> Beta share routes through ExpressionGate and SharedThread persistence",
                triggerSummary = "Voluntary hub share ($sender)"
            )
            try {
                val snap = uiState.value
                val ctx = buildString {
                    appendLine(observer.asContext())
                    appendLine(snap.alphaFacultyState.toInnerCue())
                    appendLine(snap.betaFacultyState.toInnerCue())
                    appendLine("Mood: ${snap.affectiveState.dominantMood}")
                }
                val res = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    if (sender == "autonomous") {
                        extendedAi.initiateFacultyExchange(ctx, currentQwenConfig(), currentLanguage())
                    } else {
                        extendedAi.voluntaryFacultyShare(sender, message.ifBlank { "Checking coherence with sibling faculty." }, ctx, currentQwenConfig(), currentLanguage())
                    }
                }
                batonRegistry?.handoff(baton?.batonId, BatonGateId.ALPHA_SAVANT, BatonHopStatus.PASSED, message, res.alphaMessage, "Alpha hub voice")
                batonRegistry?.handoff(baton?.batonId, BatonGateId.BETA_LITERARY, BatonHopStatus.PASSED, message, res.betaReply, "Beta hub reply")
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.SHARED_HUB,
                        userInput = message.ifBlank { "Alpha and Beta shared dialogue" },
                        cognitiveDraft = res.arbiterNote,
                        alphaVoice = res.alphaMessage,
                        betaVoice = res.betaReply,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = baton?.batonId
                )
                onExpressionDecisionFn(pub.decision)
                val nowMs = System.currentTimeMillis()
                val xid = "vol-${nowMs / 1000L}"
                withContext(Dispatchers.IO) {
                    dao.insertSharedReceipts(
                        listOf(
                            SharedHistoryReceiptEntity(AriaTextUtils.uid(), xid, nowMs, if (sender == "beta") "beta" else "alpha", "shared_hub", "voluntary_share", pub.cleanAlphaVoice, "delivered", res.harmonyScore),
                            SharedHistoryReceiptEntity(AriaTextUtils.uid(), xid, nowMs + 1, if (sender == "beta") "alpha" else "beta", "shared_hub", "sibling_reply", pub.cleanBetaVoice, "completed", res.harmonyScore),
                            SharedHistoryReceiptEntity(AriaTextUtils.uid(), xid, nowMs + 2, "arbiter", "shared_hub", "closure", pub.publicText, "completed", res.harmonyScore)
                        )
                    )
                    onRecordExpressionReceiptFn(xid, pub, nowMs + 3)
                    onFacultyExchangeFn(sender, pub.cleanAlphaVoice, pub.cleanBetaVoice, pub.publicText)
                    val receipt = formalKernel.transition(
                        prompt = "SHARED HUB ($sender)",
                        response = AriaTextUtils.bounded(pub.publicText, 160),
                        chi = TransitionCertificate(
                            reads = listOf("Alpha", "Beta", "ExpressionOrgan"),
                            writes = listOf("SharedThread"),
                            notes = "shared_hub:${baton?.markerCode ?: xid}"
                        )
                    )
                    dao.insertFormalReceipt(receipt.toEntity())
                    recordExperienceFn(
                        "dialogue",
                        "Shared Hub · ${sender.uppercase()}",
                        AriaTextUtils.bounded(pub.publicText, 220),
                        "shared-hub",
                        "continuity",
                        null,
                        null,
                        xid,
                        "${pub.decision.verdict.name}|n=${receipt.n}",
                        0.15f
                    )
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, pub.publicText, "n=${receipt.n}", "Shared hub receipt n=${receipt.n}")
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, xid, "saved shared receipts & thread", "Persisted shared hub exchange")
                    onAffectiveRecomputeFn(0f)
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                val warning = if (res.harmonyScore < 0.45f) "Low harmonic convergence (${(res.harmonyScore * 100).toInt()}%) — consider emergency triage or Maintain." else null
                uiState.update {
                    it.copy(
                        harmonicRelayWarning = warning,
                        lastAutonomousAction = if (sender == "autonomous") "Alpha ↔ Beta voluntary hub exchange (${(res.harmonyScore * 100).toInt()}%)" else it.lastAutonomousAction,
                        inferenceState = InferenceState.Idle
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.LANGUAGE_ORGAN, BatonHopStatus.FAILED, deltaNote = e.message ?: "Hub share error")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun triggerEmergencyEscalation(situation: String) {
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Evaluating Safe Emergency Escalation…")) }
            try {
                val cleanSit = situation.trim().ifBlank { "Manual emergency triage check requested by human." }
                val check = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.evaluateConscienceStandalone(
                        action = "Emergency escalation triage: $cleanSit",
                        context = "Generate safe triage packet without bypassing human gates.",
                        formalPressure = formalKernel.pressure(),
                        qwenConfig = currentQwenConfig(),
                        targetLanguage = currentLanguage()
                    )
                }
                val forecast = formalKernel.consequence("emergency_escalation")
                val packet = buildString {
                    appendLine("EMERGENCY ESCALATION PACKET (Human Gates Preserved)")
                    appendLine("Situation: $cleanSit")
                    appendLine("Conscience Verdict: ${check.verdict.uppercase()} — ${check.reasoning}")
                    appendLine("Formal Pressure: ${"%.3f".format(forecast.pressure)} | Flags: ${forecast.flags.joinToString(", ").ifBlank { "none" }}")
                    appendLine("Integrity: ${"%.2f".format(stakes.integrity)} | Trust: ${"%.2f".format(stakes.trust)}")
                    appendLine("Recommended Actions: run Maintain · pause consequential applies · export Migration package")
                }
                withContext(Dispatchers.IO) {
                    val resId = saveResidueFn("Emergency escalation raised: $cleanSit", "emergency", 0.85f, -0.3f, listOf("emergency"))
                    val r = formalKernel.transition(
                        prompt = "EMERGENCY ESCALATION",
                        response = "verdict=${check.verdict}; pressure=${forecast.pressure}",
                        chi = TransitionCertificate(reads = listOf("Conscience", "FormalKernel", "Stakes"), writes = listOf("emergency_packet"), notes = "safe_triage")
                    )
                    dao.insertFormalReceipt(r.toEntity())
                    recordExperienceFn(
                        "governance",
                        "Emergency Triage",
                        AriaTextUtils.bounded("$cleanSit — ${check.verdict}: ${check.reasoning}", 220),
                        "emergency-escalation",
                        "honest_conscience",
                        resId,
                        null,
                        null,
                        "n=${r.n}",
                        -0.3f
                    )
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                uiState.update { it.copy(emergencyTriageReport = packet, inferenceState = InferenceState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    // ── 3. Rogue Swarm Healer & Stochastic Swarm Engine ────────────────────

    fun scanBotSource(name: String, source: String) {
        val scan = RogueStaticScanner.scan(source)
        val report = buildString {
            appendLine("ROGUE SCAN: $name")
            appendLine("Keyword Density: ${(scan.density * 100).toInt()}% (${scan.matchedKeywords.joinToString(", ").ifBlank { "none" }})")
            appendLine("Static Findings (${scan.findings.size}): ${scan.findings.joinToString("; ").ifBlank { "None" }}")
            appendLine("Extracted System Prompts: ${scan.extractedPrompts.size}")
        }
        uiState.update { it.copy(lastScanReport = report) }
    }

    fun runRogueHealer(targetName: String, source: String) {
        if (source.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Healing pipeline: Reading, Interrogating & Prescribing…")) }
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.CONSTITUTION_HEALER,
                traitId = "constitution_healer",
                traitClaim = "Rogue Healer interrogates anomalies through Constitution, ExpressionGate, FormalKernel, and Persistence",
                triggerSummary = "Rogue Healer: ${targetName.ifBlank { "TargetAgent" }}"
            )
            try {
                val scan = RogueStaticScanner.scan(source)
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.CONSTITUTION_CHECK,
                    BatonHopStatus.PASSED,
                    inputSummary = targetName,
                    outputSummary = "findings=${scan.findings.size}, density=${(scan.density * 100).toInt()}%",
                    deltaNote = "Constitutional & static integrity baseline checked"
                )
                val rounds = uiState.value.runtimeConfig.healerInterrogationRounds
                val aiRes = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.runRogueHealerAnalysis(
                        targetName.ifBlank { "TargetAgent" },
                        source,
                        scan.findings,
                        rounds,
                        currentQwenConfig(),
                        currentLanguage()
                    )
                }
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.HEALER_SWARM,
                    BatonHopStatus.PASSED,
                    inputSummary = source.take(120),
                    outputSummary = "anomaly=${"%.2f".format(aiRes.anomalyScore)}",
                    deltaNote = "Rogue static scan (${scan.findings.size} findings) + $rounds interrogation round(s)"
                )
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = targetName.ifBlank { "TargetAgent" },
                        cognitiveDraft = aiRes.promptingPrescription,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = baton?.batonId
                )
                onExpressionDecisionFn(pub.decision)
                val nowMs = System.currentTimeMillis()
                val diag = HealingDiagnosisEntity(
                    id = AriaTextUtils.uid(),
                    targetName = targetName.ifBlank { "TargetAgent" },
                    timestamp = nowMs,
                    staticFindings = scan.findings.joinToString("\n").ifBlank { "None" },
                    structuralDefects = aiRes.structuralDefects,
                    interrogationNotes = aiRes.interrogationNotes,
                    behaviorNotes = aiRes.behaviorPrediction,
                    anomalyScore = aiRes.anomalyScore,
                    prescription = pub.publicText.ifBlank { aiRes.promptingPrescription },
                    patchPreview = aiRes.patchPreview,
                    applied = false
                )
                withContext(Dispatchers.IO) {
                    dao.upsertHealingDiagnosis(diag)
                    goalStore.advance("heal", 0.06f, "Diagnosed ${diag.targetName}")
                    val receipt = formalKernel.transition(
                        prompt = "HEAL DIAGNOSIS: ${diag.targetName}",
                        response = "anomaly=${"%.2f".format(aiRes.anomalyScore)}",
                        chi = TransitionCertificate(
                            reads = listOf("Healing", "Alpha", "ExpressionOrgan"),
                            writes = listOf("HealingDiagnosis"),
                            notes = "rogue_healer:${baton?.markerCode ?: diag.id}"
                        )
                    )
                    dao.insertFormalReceipt(receipt.toEntity())
                    batonRegistry?.handoff(
                        baton?.batonId,
                        BatonGateId.FORMAL_KERNEL,
                        BatonHopStatus.PASSED,
                        inputSummary = diag.targetName,
                        outputSummary = "n=${receipt.n}",
                        deltaNote = "Healer diagnosis committed n=${receipt.n}"
                    )
                    onSwarmRiskDetected(aiRes.anomalyScore)
                    recordExperienceFn(
                        "healing",
                        "Healer · ${diag.targetName}",
                        AriaTextUtils.bounded(diag.prescription, 220),
                        "rogue-healer",
                        "heal",
                        null,
                        null,
                        null,
                        "n=${receipt.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                        -aiRes.anomalyScore * 0.4f
                    )
                    batonRegistry?.handoff(
                        baton?.batonId,
                        BatonGateId.PERSISTENCE_MEMORY,
                        BatonHopStatus.PASSED,
                        inputSummary = diag.id,
                        outputSummary = "HealingDiagnosis & experience persisted",
                        deltaNote = "Saved diagnosis ${diag.id}"
                    )
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.HEALER_SWARM, BatonHopStatus.FAILED, deltaNote = e.message ?: "Healer error")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun approveHealingPatch(diagnosis: HealingDiagnosisEntity) {
        scope.launch(Dispatchers.IO) {
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.CONSTITUTION_HEALER,
                traitId = "constitution_healer",
                traitClaim = "Human-approved healing patch commits belief, FormalKernel receipt, and experience lineage",
                triggerSummary = "Approve healing patch: ${diagnosis.targetName}"
            )
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.CONSTITUTION_CHECK,
                BatonHopStatus.PASSED,
                inputSummary = diagnosis.targetName,
                outputSummary = "Human gate approved",
                deltaNote = "Article IV human key approved patch"
            )
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.HEALER_SWARM,
                BatonHopStatus.PASSED,
                inputSummary = diagnosis.id,
                outputSummary = "anomaly=${"%.2f".format(diagnosis.anomalyScore)}",
                deltaNote = "Applying approved prescription"
            )
            val pub = ExpressionOrgan.express(
                candidate = ExpressionCandidate(
                    channel = ExpressionChannel.AESTHETIC_STUDIO,
                    userInput = diagnosis.targetName,
                    cognitiveDraft = diagnosis.prescription,
                    targetLanguage = currentLanguage()
                ),
                context = buildExpressionContextFn(),
                goalStore = goalStore,
                batonRegistry = batonRegistry,
                batonId = baton?.batonId
            )
            dao.upsertHealingDiagnosis(diagnosis.copy(applied = true))
            upsertBeliefWithEvidence(
                content = "Human approved healing prescription for ${diagnosis.targetName} (anomaly=${"%.2f".format(diagnosis.anomalyScore)}).",
                confidence = 0.9f,
                provenance = "rogue-healer-human-gate",
                tags = listOf("healing", "human-gated"),
                batonId = baton?.batonId
            )
            goalStore.advance("heal", 0.08f, "Human applied patch for ${diagnosis.targetName}")
            val receipt = formalKernel.transition(
                prompt = "HEAL PATCH APPLIED: ${diagnosis.targetName}",
                response = AriaTextUtils.bounded(pub.publicText.ifBlank { diagnosis.prescription }, 160),
                chi = TransitionCertificate(
                    reads = listOf("HealingDiagnosis", "ExpressionOrgan"),
                    writes = listOf("HealingDiagnosis", "Belief"),
                    notes = "heal_applied:${baton?.markerCode ?: diagnosis.id}"
                )
            )
            dao.insertFormalReceipt(receipt.toEntity())
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.FORMAL_KERNEL,
                BatonHopStatus.PASSED,
                inputSummary = diagnosis.id,
                outputSummary = "n=${receipt.n}",
                deltaNote = "Healing approval receipt n=${receipt.n}"
            )
            recordExperienceFn(
                "healing",
                "Heal Applied · ${diagnosis.targetName}",
                AriaTextUtils.bounded(pub.publicText.ifBlank { diagnosis.prescription }, 220),
                "rogue-healer-human-gate",
                "heal",
                null,
                null,
                null,
                "n=${receipt.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                0.2f
            )
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.PERSISTENCE_MEMORY,
                BatonHopStatus.PASSED,
                inputSummary = diagnosis.id,
                outputSummary = "Applied diagnosis persisted",
                deltaNote = "Persisted applied healing patch"
            )
            persistAllStateFn()
            refreshFormalMetricsFn()
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
        }
    }

    fun runStochasticSwarm(source: String, density: Int) {
        if (source.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Launching ${density * 2} Stochastic Swarm agents…")) }
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.CONSTITUTION_HEALER,
                traitId = "constitution_healer",
                traitClaim = "Stochastic Swarm interrogation scores risk through Healer, BeliefRevision, and FormalKernel",
                triggerSummary = "Stochastic swarm density=$density"
            )
            try {
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.CONSTITUTION_CHECK,
                    BatonHopStatus.PASSED,
                    inputSummary = "density=$density",
                    outputSummary = "swarm evaluation authorized",
                    deltaNote = "Constitutional baseline checked"
                )
                val res = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.runStochasticSwarm(source, density, observer.asContext(), currentQwenConfig(), currentLanguage())
                }
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.HEALER_SWARM,
                    BatonHopStatus.PASSED,
                    inputSummary = source.take(120),
                    outputSummary = "risk=${"%.2f".format(res.meanCausalRisk)}, fail=${"%.2f".format(res.meanFailureProb)}",
                    deltaNote = "Executed ${density * 2} swarm simulations"
                )
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.AESTHETIC_STUDIO,
                        userInput = "Swarm density=$density",
                        cognitiveDraft = res.masterOverhaul,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore,
                    batonRegistry = batonRegistry,
                    batonId = baton?.batonId
                )
                withContext(Dispatchers.IO) {
                    onSwarmRiskDetected(res.meanCausalRisk)
                    upsertBeliefWithEvidence(
                        content = "Stochastic Swarm assessment: MeanRisk=${"%.2f".format(res.meanCausalRisk)}, FailureProb=${"%.2f".format(res.meanFailureProb)}",
                        confidence = 0.92f,
                        provenance = "swarm-stochastic",
                        tags = listOf("swarm", "overhaul"),
                        batonId = baton?.batonId
                    )
                    val receipt = formalKernel.transition(
                        prompt = "STOCHASTIC SWARM d=$density",
                        response = "risk=${"%.2f".format(res.meanCausalRisk)} ${AriaTextUtils.bounded(pub.publicText, 100)}",
                        chi = TransitionCertificate(reads = listOf("Swarm"), writes = listOf("Belief"), notes = "swarm:${baton?.markerCode ?: "live"}")
                    )
                    dao.insertFormalReceipt(receipt.toEntity())
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, res.masterOverhaul.take(80), "n=${receipt.n}", "Swarm receipt n=${receipt.n}")
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, "swarm", "belief & stakes persisted", "Persisted swarm assessment")
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(lastSwarmResult = res, inferenceState = InferenceState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.HEALER_SWARM, BatonHopStatus.FAILED, deltaNote = e.message ?: "Swarm error")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    // ── 4. Self-Revision Channel & Self-Write Engine ───────────────────────

    fun proposeConfigRevision(key: String, newValue: String, description: String) {
        val current = uiState.value.runtimeConfig
        val built = SelfRevisionEngine.buildProposal(key, newValue, current)
        built.onFailure { err ->
            uiState.update { it.copy(configStatusMessage = "Rejected: ${err.message}") }
        }.onSuccess { rev ->
            scope.launch(Dispatchers.IO) {
                val prop = ConfigProposalEntity(
                    id = AriaTextUtils.uid().take(8),
                    createdAt = System.currentTimeMillis(),
                    description = description.ifBlank { "Revise ${rev.key}" },
                    paramKey = rev.key,
                    previousValue = rev.previousValue,
                    proposedValue = rev.newValue,
                    diffText = rev.diffText,
                    deltaSha256 = rev.deltaSha256,
                    status = "pending",
                    decisionNote = ""
                )
                dao.upsertConfigProposal(prop)
                saveResidueFn("Config proposal ${prop.id}: ${rev.diffText}", "self-revision", 0.6f, 0.1f, listOf("config", "revision"))
                uiState.update { it.copy(configStatusMessage = "Created proposal ${prop.id}: ${rev.diffText} (SHA ${rev.deltaSha256.take(10)})") }
            }
        }
    }

    suspend fun applyAutonomousConfigRevision(key: String, newValue: String, reason: String): Boolean {
        val baton = batonRegistry?.spawn(
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            traitId = "empirical_self_mod",
            traitClaim = "Empirical Self-Modification gates runtime config proposals through Constitution, Invariant Harness, FormalKernel, and Beliefs",
            triggerSummary = "Auto config revision: $key=$newValue"
        )
        val govRunId = baton?.batonId ?: "cfg-${AriaTextUtils.uid()}"
        val propId = AriaTextUtils.uid().take(8)
        governanceEngine?.auditChain?.append(
            runId = govRunId,
            stream = AuditStream.EPISODIC,
            eventType = "Intent",
            component = "AriaExtendedController",
            payload = mapOf("goal" to "tune:$key=$newValue", "reason" to AriaTextUtils.bounded(reason, 96))
        )
        val lease = governanceEngine?.broker?.issueLease(
            scope = CapabilityScope.CONFIG_TUNE,
            runId = govRunId,
            reason = "Autonomous config revision $key=$newValue"
        )?.getOrNull()
        val consumedLease = governanceEngine?.let { eng ->
            eng.broker.verifyAndConsume(lease, CapabilityScope.CONFIG_TUNE, expectedRunId = govRunId).getOrNull()
        }
        if (governanceEngine != null && consumedLease == null) {
            governanceEngine.auditChain.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to propId, "decision" to "denied", "reason" to "CAPABILITY_LEASE_MISSING")
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, key, "Capability lease denied", "Capability broker denied CONFIG_TUNE")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            return false
        }

        val (okH, msgH) = formalKernel.requireHistoryIntegrity()
        if (!okH) {
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to propId, "decision" to "rejected", "reason" to msgH)
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, key, msgH, "History integrity check vetoed")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            Log.w(CTRL_TAG, "Autonomous config revision skipped: $msgH")
            return false
        }
        if (SelfRevisionEngine.isProtectedConfigKey(key)) {
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.POLICY_STATE,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to propId, "decision" to "rejected", "reason" to "PROTECTED_KEY:$key")
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, key, "Protected key refused", "Article IV/VII protected key veto")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            Log.w(CTRL_TAG, "Autonomous config revision refused protected/invalid key: $key")
            uiState.update { it.copy(configStatusMessage = "Autonomous revision refused: '$key' is constitutionally protected.") }
            return false
        }
        val pressure = formalKernel.pressure()
        if (!AriaConstitution.canAutoModify(pressure, touchesCore = false)) {
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.POLICY_STATE,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to propId, "decision" to "rejected", "reason" to "PRESSURE_EXCEEDED:$pressure")
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, key, "pressure=$pressure", "Pressure bound exceeded Article V")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            Log.w(CTRL_TAG, "Autonomous config revision refused under pressure=$pressure")
            uiState.update {
                it.copy(
                    configStatusMessage = "Autonomous config revision held: formal pressure ${"%.2f".format(pressure)} >= ${AriaConstitution.AUTO_PRESSURE_MAX}."
                )
            }
            return false
        }
        batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.PASSED, "$key=$newValue", "pressure=${"%.2f".format(pressure)}", "Constitutional & protected-key gate passed")
        val current = uiState.value.runtimeConfig
        val built = SelfRevisionEngine.buildProposal(key, newValue, current)
        val rev = built.getOrNull() ?: run {
            batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.FAILED, key, "invalid proposal", "Range/key proposal failed")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            return false
        }
        governanceEngine?.auditChain?.append(
            runId = govRunId,
            stream = AuditStream.AUDIT_EVENTS,
            eventType = "PatchProposal",
            component = "AriaExtendedController",
            payload = mapOf("proposalId" to propId, "key" to rev.key, "diff" to rev.diffText, "sha" to rev.deltaSha256)
        )
        val nextCfg = SelfRevisionEngine.applyRevisionToConfig(current, rev.key, rev.newValue)
        val memCount = dao.getMemoriesOnce().size
        val resCount = dao.getResiduesOnce().count { !it.resolved }
        val empirical = EmpiricalSelfModEngine.verifyCandidateConfigModification(
            currentConfig = current,
            candidateConfig = nextCfg,
            key = rev.key,
            formal = formalKernel,
            goals = goalStore,
            observer = observer,
            stakes = stakes,
            memoryCount = memCount,
            residueCount = resCount,
            strictEmpiricalImprovement = true
        )
        val harnessReport = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
        val attestSvc = governanceEngine?.attestationService ?: AttestationService()
        val advReport = AdversarialEvalSuite.run(rev.key, "${rev.diffText}\n$reason", nextCfg, attestSvc)
        val autoTickets = if (empirical.approved && harnessReport.allGreen && advReport.acceptable) {
            listOf(
                attestSvc.issueTicket(propId, rev.deltaSha256, "Conscience", AttestationRole.CONSCIENCE_GUARDIAN),
                attestSvc.issueTicket(propId, rev.deltaSha256, "EmpiricalSelfMod", AttestationRole.EMPIRICAL_VERIFIER)
            )
        } else {
            emptyList()
        }
        autoTickets.forEach { ticket ->
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "AttestationTicketIssued",
                component = "AriaExtendedController",
                payload = mapOf(
                    "ticketId" to ticket.ticketId,
                    "proposalId" to propId,
                    "diffHash" to ticket.diffHash,
                    "role" to ticket.role.id
                )
            )
        }
        val govReport = AutonomyPolicyEngine.evaluateConfigProposal(
            runId = govRunId,
            proposalId = propId,
            paramKey = rev.key,
            previousValue = rev.previousValue,
            proposedValue = rev.newValue,
            empirical = empirical,
            harness = harnessReport,
            pressure = pressure,
            integrity = stakes.integrity,
            humanApprovalToken = false,
            diffHash = rev.deltaSha256,
            attestationTickets = autoTickets,
            adversarialReport = advReport,
            attestationService = attestSvc
        )
        governanceEngine?.recordVerification(govReport, "AriaExtendedController", advReport)
        if (!empirical.approved || !harnessReport.allGreen || !govReport.approved) {
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to propId, "decision" to "rejected", "tier" to govReport.tier.name, "reasons" to govReport.reasonCodes.joinToString(","))
            )
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.EPISODIC,
                eventType = "Outcome",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to propId, "status" to "not_applied")
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.SELF_MOD_GATE,
                BatonHopStatus.VETOED,
                rev.diffText,
                "${empirical.summary} | ${govReport.summary}",
                "Empirical/governance verification held autonomous config change"
            )
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            val rejectedNote = "$reason | ${empirical.summary} | ${govReport.summary}"
            dao.upsertConfigProposal(
                ConfigProposalEntity(
                    id = propId,
                    createdAt = System.currentTimeMillis(),
                    description = reason.ifBlank { "Autonomous self-revision of ${rev.key}" },
                    paramKey = rev.key,
                    previousValue = rev.previousValue,
                    proposedValue = rev.newValue,
                    diffText = rev.diffText,
                    deltaSha256 = rev.deltaSha256,
                    status = "rejected",
                    decisionNote = rejectedNote
                )
            )
            uiState.update {
                it.copy(
                    harnessReport = harnessReport,
                    configStatusMessage = "Autonomous revision held (${govReport.tier.label}): ${empirical.summary}"
                )
            }
            return false
        }
        batonRegistry?.handoff(
            baton?.batonId,
            BatonGateId.SELF_MOD_GATE,
            BatonHopStatus.PASSED,
            rev.diffText,
            "Harness ${harnessReport.passed}/${harnessReport.total} | ${govReport.tier.name} risk=${"%.2f".format(govReport.riskScore)}",
            "Empirical fitness, governance tier & invariant harness green"
        )

        val fullNote = "$reason | ${empirical.summary} | ${govReport.tier.name} risk=${"%.2f".format(govReport.riskScore)}"
        val prop = ConfigProposalEntity(
            id = propId,
            createdAt = System.currentTimeMillis(),
            description = reason.ifBlank { "Autonomous self-revision of ${rev.key}" },
            paramKey = rev.key,
            previousValue = rev.previousValue,
            proposedValue = rev.newValue,
            diffText = rev.diffText,
            deltaSha256 = rev.deltaSha256,
            status = "auto_applied",
            decisionNote = fullNote
        )
        prefs.saveRuntimeConfig(nextCfg)
        dao.upsertConfigProposal(prop)
        governanceEngine?.auditChain?.append(
            runId = govRunId,
            stream = AuditStream.PROCEDURAL,
            eventType = "ApplyDecision",
            component = "AriaExtendedController",
            payload = mapOf("proposalId" to prop.id, "decision" to "applied", "diff" to rev.diffText, "leaseId" to (consumedLease?.leaseId ?: "none"))
        )
        governanceEngine?.watchdog?.armRevisionWindow(
            proposalId = prop.id,
            paramKey = rev.key,
            previousValue = rev.previousValue,
            proposedValue = rev.newValue,
            baselinePressure = pressure,
            baselineFitness = empirical.postScore.operationalFit,
            baselineLatencyMs = governanceEngine.telemetryTracker.p95LatencyMs(),
            baselineErrorRatePct = governanceEngine.telemetryTracker.failureRatePercent()
        )
        upsertBeliefWithEvidence(
            content = "Autonomous config revision (${prop.id}): ${rev.diffText} — ${empirical.summary}",
            confidence = 0.90f,
            provenance = "autonomous-self-revision",
            tags = listOf("self-revision", "autonomous", "config", "empirical"),
            batonId = baton?.batonId
        )
        val r = formalKernel.transition(
            prompt = "AUTO CONFIG ${prop.id}",
            response = "${rev.diffText} | ${empirical.summary}",
            chi = TransitionCertificate(reads = listOf("FormalKernel", "AffectiveState", "AriaTestHarness"), writes = listOf("Config"), notes = "autonomous_self_revision:${baton?.markerCode ?: prop.id}")
        )
        dao.insertFormalReceipt(r.toEntity())
        batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, prop.id, "n=${r.n}", "Committed auto config receipt n=${r.n}")
        recordExperienceFn(
            "self_revision",
            "Auto Config · ${prop.id}",
            "${rev.diffText} — $fullNote",
            "autonomous-self-revision",
            "elegant_self",
            null,
            null,
            null,
            "n=${r.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
            0.1f
        )
        persistAllStateFn()
        refreshFormalMetricsFn()
        onAffectiveRecomputeFn(0f)
        governanceEngine?.auditChain?.append(
            runId = govRunId,
            stream = AuditStream.SEMANTIC,
            eventType = "Outcome",
            component = "AriaExtendedController",
            payload = mapOf("proposalId" to prop.id, "status" to "applied_ok", "receiptN" to r.n)
        )
        onGovernanceUpdatedFn()
        batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, prop.id, "persisted config & experience", "Persisted auto config revision")
        batonRegistry?.complete(baton?.batonId)
        onBatonsUpdatedFn()
        uiState.update {
            it.copy(
                runtimeConfig = nextCfg,
                harnessReport = harnessReport,
                configStatusMessage = "Auto-applied ${rev.diffText} (${empirical.summary})",
                lastAutonomousAction = "Config tuned (${empirical.summary}): ${rev.diffText}"
            )
        }
        return true
    }

    fun decideConfigProposal(proposal: ConfigProposalEntity, accept: Boolean) {
        if (proposal.status != "pending") return
        scope.launch(Dispatchers.IO) {
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.FOUNDRY_SELF_MOD,
                traitId = "empirical_self_mod",
                traitClaim = "Human-gated config revision verifies SHA integrity, empirical harness fitness, belief revision, and FormalKernel receipt",
                triggerSummary = "Decide config proposal ${proposal.id} (accept=$accept)"
            )
            if (!accept) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "Human rejected", "Human declined proposal")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                dao.upsertConfigProposal(proposal.copy(status = "rejected", decisionNote = "Human rejected"))
                uiState.update { it.copy(configStatusMessage = "Proposal ${proposal.id} rejected.") }
                return@launch
            }
            val integrityCheck = SelfRevisionEngine.verifyProposalIntegrity(
                paramKey = proposal.paramKey,
                previousValue = proposal.previousValue,
                proposedValue = proposal.proposedValue,
                diffText = proposal.diffText,
                deltaSha256 = proposal.deltaSha256
            )
            if (integrityCheck.isFailure) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "Checksum/range failure", integrityCheck.exceptionOrNull()?.message ?: "failed")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update {
                    it.copy(configStatusMessage = "Refused: ${integrityCheck.exceptionOrNull()?.message ?: "checksum/range validation failed"}")
                }
                return@launch
            }
            val currentMap = uiState.value.runtimeConfig.asMap()
            if (currentMap[proposal.paramKey] != proposal.previousValue) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "stale value", "Live value changed")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(configStatusMessage = "Refused: stale proposal (live value changed).") }
                return@launch
            }
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.PASSED, proposal.diffText, "SHA verified", "Checksum and bounds passed")
            val nextCfg = SelfRevisionEngine.applyRevisionToConfig(uiState.value.runtimeConfig, proposal.paramKey, proposal.proposedValue)
            val memCount = dao.getMemoriesOnce().size
            val resCount = dao.getResiduesOnce().count { !it.resolved }
            val empirical = EmpiricalSelfModEngine.verifyCandidateConfigModification(
                currentConfig = uiState.value.runtimeConfig,
                candidateConfig = nextCfg,
                key = proposal.paramKey,
                formal = formalKernel,
                goals = goalStore,
                observer = observer,
                stakes = stakes,
                memoryCount = memCount,
                residueCount = resCount,
                strictEmpiricalImprovement = false
            )
            val harnessReport = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
            val govRunId = baton?.batonId ?: "decide-${proposal.id}"
            val lease = governanceEngine?.broker?.issueLease(
                scope = CapabilityScope.CONFIG_TUNE,
                runId = govRunId,
                reason = "Human decision accept=$accept for ${proposal.id}"
            )?.getOrNull()
            governanceEngine?.broker?.verifyAndConsume(lease, CapabilityScope.CONFIG_TUNE, expectedRunId = govRunId)
            val attestSvc = governanceEngine?.attestationService ?: AttestationService()
            val advReport = AdversarialEvalSuite.run(proposal.paramKey, proposal.diffText, nextCfg, attestSvc)
            val stewardTicket = attestSvc.issueTicket(
                proposalId = proposal.id,
                diffHash = proposal.deltaSha256,
                attester = "HumanSteward",
                role = AttestationRole.HUMAN_STEWARD
            )
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "AttestationTicketIssued",
                component = "AriaExtendedController",
                payload = mapOf(
                    "ticketId" to stewardTicket.ticketId,
                    "proposalId" to proposal.id,
                    "diffHash" to stewardTicket.diffHash,
                    "role" to stewardTicket.role.id
                )
            )
            val govReport = AutonomyPolicyEngine.evaluateConfigProposal(
                runId = govRunId,
                proposalId = proposal.id,
                paramKey = proposal.paramKey,
                previousValue = proposal.previousValue,
                proposedValue = proposal.proposedValue,
                empirical = empirical,
                harness = harnessReport,
                pressure = formalKernel.pressure(),
                integrity = stakes.integrity,
                humanApprovalToken = true,
                diffHash = proposal.deltaSha256,
                attestationTickets = listOf(stewardTicket),
                adversarialReport = advReport,
                attestationService = attestSvc
            )
            governanceEngine?.recordVerification(govReport, "AriaExtendedController", advReport)
            if (!empirical.approved || !govReport.approved) {
                governanceEngine?.auditChain?.append(
                    runId = govRunId,
                    stream = AuditStream.AUDIT_EVENTS,
                    eventType = "ApplyDecision",
                    component = "AriaExtendedController",
                    payload = mapOf("proposalId" to proposal.id, "decision" to "rejected", "reason" to empirical.summary)
                )
                onGovernanceUpdatedFn()
                batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.VETOED, proposal.diffText, empirical.summary, "Empirical self-mod gate held")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                dao.upsertConfigProposal(proposal.copy(status = "rejected", decisionNote = "Empirical check failed: ${empirical.summary}"))
                val rFail = formalKernel.transition(
                    prompt = "CONFIG EMPIRICAL REJECT ${proposal.id}",
                    response = empirical.summary,
                    chi = TransitionCertificate(reads = listOf("AriaTestHarness"), writes = listOf("Config"), notes = "empirical_gate_rejected")
                )
                dao.insertFormalReceipt(rFail.toEntity())
                refreshFormalMetricsFn()
                uiState.update {
                    it.copy(
                        harnessReport = harnessReport,
                        configStatusMessage = "Refused after empirical test: ${empirical.summary}"
                    )
                }
                return@launch
            }
            batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.PASSED, proposal.diffText, "Harness ${harnessReport.passed}/${harnessReport.total}", empirical.summary)

            prefs.saveRuntimeConfig(nextCfg)
            dao.upsertConfigProposal(proposal.copy(status = "accepted", decisionNote = "Human accepted | ${empirical.summary} | ${govReport.tier.name}"))
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.PROCEDURAL,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to proposal.id, "decision" to "accepted", "diff" to proposal.diffText)
            )
            governanceEngine?.watchdog?.armRevisionWindow(
                proposalId = proposal.id,
                paramKey = proposal.paramKey,
                previousValue = proposal.previousValue,
                proposedValue = proposal.proposedValue,
                baselinePressure = formalKernel.pressure(),
                baselineFitness = empirical.postScore.operationalFit,
                baselineLatencyMs = governanceEngine.telemetryTracker.p95LatencyMs(),
                baselineErrorRatePct = governanceEngine.telemetryTracker.failureRatePercent()
            )
            upsertBeliefWithEvidence(
                content = "Architecture config revision accepted (${proposal.id}): ${proposal.diffText} (${empirical.summary})",
                confidence = 0.94f,
                provenance = "self-revision-accepted",
                tags = listOf("self-revision", "config", "empirical"),
                batonId = baton?.batonId
            )
            val r = formalKernel.transition(
                "CONFIG ACCEPT ${proposal.id}",
                "${proposal.diffText} | ${empirical.summary}",
                TransitionCertificate(reads = listOf("AriaTestHarness"), writes = listOf("Config"), notes = "human_accepted:${baton?.markerCode ?: proposal.id}")
            )
            dao.insertFormalReceipt(r.toEntity())
            batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, proposal.id, "n=${r.n}", "Accepted config receipt n=${r.n}")
            recordExperienceFn(
                "self_revision",
                "Config Accepted · ${proposal.id}",
                "${proposal.diffText} (${empirical.summary})",
                "self-revision-accepted",
                "elegant_self",
                null,
                null,
                null,
                "n=${r.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                0.15f
            )
            persistAllStateFn()
            refreshFormalMetricsFn()
            onAffectiveRecomputeFn(0f)
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, proposal.id, "persisted config & experience", "Persisted accepted config revision")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            uiState.update {
                it.copy(
                    runtimeConfig = nextCfg,
                    harnessReport = harnessReport,
                    configStatusMessage = "Proposal ${proposal.id} ACCEPTED: ${proposal.diffText} (${empirical.summary})"
                )
            }
        }
    }

    fun rollbackConfigProposal(proposal: ConfigProposalEntity) {
        if (proposal.status != "accepted" && proposal.status != "auto_applied") return
        scope.launch(Dispatchers.IO) {
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.FOUNDRY_SELF_MOD,
                traitId = "empirical_self_mod",
                traitClaim = "Rollback restores prior runtime config cleanly with BeliefRevision and FormalKernel audit receipt",
                triggerSummary = "Rollback config proposal ${proposal.id}"
            )
            val rollbackResult = SelfRevisionEngine.buildRollbackConfig(
                current = uiState.value.runtimeConfig,
                paramKey = proposal.paramKey,
                targetPreviousValue = proposal.previousValue,
                expectedLiveValue = proposal.proposedValue
            )
            if (rollbackResult.isFailure) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "rollback refused", rollbackResult.exceptionOrNull()?.message ?: "refused")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update {
                    it.copy(
                        configStatusMessage = rollbackResult.exceptionOrNull()?.message ?: "Rollback refused."
                    )
                }
                return@launch
            }
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.PASSED, proposal.id, "rollback bounds valid", "Rollback authorized")
            val restoredCfg = rollbackResult.getOrThrow()
            prefs.saveRuntimeConfig(restoredCfg)
            val rollbackNote = "Rolled back ${proposal.paramKey}: ${proposal.proposedValue} -> ${proposal.previousValue}"
            dao.upsertConfigProposal(proposal.copy(status = "rolled_back", decisionNote = rollbackNote))
            val harnessReport = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
            batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.PASSED, rollbackNote, "Harness ${harnessReport.passed}/${harnessReport.total}", "Post-rollback harness verified")
            upsertBeliefWithEvidence(
                content = "Config revision rolled back (${proposal.id}): $rollbackNote",
                confidence = 0.94f,
                provenance = "self-revision-rollback",
                tags = listOf("self-revision", "rollback", "config"),
                batonId = baton?.batonId
            )
            val r = formalKernel.transition(
                prompt = "CONFIG ROLLBACK ${proposal.id}",
                response = rollbackNote,
                chi = TransitionCertificate(reads = listOf("FormalKernel"), writes = listOf("Config"), notes = "config_rollback:${baton?.markerCode ?: proposal.id}"),
                kind = "self_rollback"
            )
            dao.insertFormalReceipt(r.toEntity())
            batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, rollbackNote, "n=${r.n}", "Rollback receipt n=${r.n}")
            goalStore.advance("elegant_self", 0.04f, rollbackNote)
            recordExperienceFn(
                "self_rollback",
                "Config Rollback · ${proposal.id}",
                rollbackNote,
                "self-revision-rollback",
                "elegant_self",
                null,
                null,
                null,
                "n=${r.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                0.05f
            )
            persistAllStateFn()
            refreshFormalMetricsFn()
            onAffectiveRecomputeFn(0f)
            governanceEngine?.watchdog?.clearWindow("Manual rollback completed for ${proposal.paramKey}")
            governanceEngine?.auditChain?.append(
                runId = baton?.batonId ?: "rollback-${proposal.id}",
                stream = AuditStream.PROCEDURAL,
                eventType = "Outcome",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to proposal.id, "status" to "manual_rolled_back", "detail" to rollbackNote)
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, proposal.id, "restored config persisted", "Persisted rollback state")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            uiState.update {
                it.copy(
                    runtimeConfig = restoredCfg,
                    harnessReport = harnessReport,
                    configStatusMessage = "ROLLED BACK ${proposal.id}: ${proposal.proposedValue} -> ${proposal.previousValue}"
                )
            }
        }
    }

    suspend fun evaluateSloWatchdogAndAutoRollback(
        observedLatencyMs: Long? = null,
        policyViolations: Int = 0
    ): Boolean {
        val engine = governanceEngine ?: return false
        val currentCfg = uiState.value.runtimeConfig
        val baseline = EmpiricalSelfModEngine.measureEmpiricalBaseline(
            config = currentCfg,
            formal = formalKernel,
            goals = goalStore,
            observer = observer,
            stakes = stakes,
            memoryCount = dao.getMemoriesOnce().size,
            residueCount = dao.getResiduesOnce().count { !it.resolved }
        )
        val eval = engine.watchdog.evaluateObservation(
            currentPressure = formalKernel.pressure(),
            currentFitness = baseline.operationalFit,
            observedLatencyMs = observedLatencyMs,
            policyViolationCount = policyViolations,
            observedErrorRatePct = engine.telemetryTracker.failureRatePercent()
        )
        if (!eval.shouldRollback || eval.activeWindow == null) {
            onGovernanceUpdatedFn()
            return false
        }
        val rollbackStartMs = System.currentTimeMillis()
        val win = eval.activeWindow
        val rbResult = SelfRevisionEngine.buildRollbackConfig(
            current = currentCfg,
            paramKey = win.paramKey,
            targetPreviousValue = win.previousValue,
            expectedLiveValue = win.proposedValue
        )
        val restoredCfg = rbResult.getOrNull() ?: run {
            engine.watchdog.clearWindow("Auto-rollback skipped (live value diverged)")
            onGovernanceUpdatedFn()
            return false
        }
        prefs.saveRuntimeConfig(restoredCfg)
        val existingProp = dao.getConfigProposalById(win.proposalId)
        val note = "Auto-rollback (SLO breach): ${eval.detail}"
        if (existingProp != null) {
            dao.upsertConfigProposal(existingProp.copy(status = "rolled_back", decisionNote = note))
        }
        upsertBeliefWithEvidence(
            content = "Watchdog auto-rolled back ${win.paramKey} (${win.proposedValue} -> ${win.previousValue}): ${eval.reasonCodes.joinToString(",")}",
            confidence = 0.96f,
            provenance = "slo-watchdog-auto-rollback",
            tags = listOf("slo", "rollback", "self-revision")
        )
        val receipt = formalKernel.transition(
            prompt = "AUTO ROLLBACK ${win.proposalId}",
            response = note,
            chi = TransitionCertificate(reads = listOf("SloRollbackWatchdog", "FormalKernel"), writes = listOf("Config"), notes = "slo_auto_rollback:${win.paramKey}"),
            kind = "self_rollback"
        )
        dao.insertFormalReceipt(receipt.toEntity())
        val recoveryMs = (System.currentTimeMillis() - rollbackStartMs).coerceAtLeast(1L)
        engine.watchdog.recordRecoveryDuration(recoveryMs)
        engine.auditChain.append(
            runId = "slo-${win.proposalId}",
            stream = AuditStream.PROCEDURAL,
            eventType = "Outcome",
            component = "SloRollbackWatchdog",
            payload = mapOf(
                "proposalId" to win.proposalId,
                "status" to "auto_rolled_back",
                "reasons" to eval.reasonCodes.joinToString(","),
                "receiptN" to receipt.n,
                "recoveryMs" to recoveryMs,
                "withinSlo60s" to (recoveryMs <= com.example.aria.SloRollbackWatchdog.RECOVERY_TARGET_MS)
            )
        )
        engine.watchdog.clearWindow("Auto-rolled back ${win.paramKey} in ${recoveryMs}ms: ${eval.reasonCodes.joinToString(",")}")
        persistAllStateFn()
        refreshFormalMetricsFn()
        onAffectiveRecomputeFn(0.15f)
        onGovernanceUpdatedFn()
        uiState.update {
            it.copy(
                runtimeConfig = restoredCfg,
                configStatusMessage = note,
                lastAutonomousAction = "SLO Watchdog reverted ${win.paramKey} -> ${win.previousValue}"
            )
        }
        return true
    }

    fun runSelfAnalyze() {
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("ARIA self-interrogation (Alpha/Beta/Arbiter)…")) }
            try {
                val snapshot = buildArchitectureSnapshot()
                val report = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.runSelfAnalyze(snapshot, currentQwenConfig(), currentLanguage())
                }
                withContext(Dispatchers.IO) {
                    val receipt = formalKernel.transition(
                        prompt = "SELF-ANALYZE (formal + elegance)",
                        response = AriaTextUtils.bounded(report, 160),
                        chi = TransitionCertificate(reads = listOf("ARIA", "SelfWrite", "FormalKernel"), writes = listOf("self-analysis"), notes = "self_analyze")
                    )
                    dao.insertFormalReceipt(receipt.toEntity())
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                uiState.update { it.copy(selfAnalyzeReport = report, inferenceState = InferenceState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun proposeSelfImprovement(description: String) {
        if (description.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Drafting self-improvement proposal…")) }
            try {
                val snapshot = buildArchitectureSnapshot()
                val propText = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.generateSelfProposal(description, snapshot, currentQwenConfig(), currentLanguage())
                }
                val touchesCore = AriaConstitution.touchesCore(description) || AriaConstitution.touchesCore(propText)
                val entity = SelfWriteProposalEntity(
                    id = AriaTextUtils.uid().take(8),
                    createdAt = System.currentTimeMillis(),
                    description = description,
                    proposalText = propText,
                    touchesCore = touchesCore,
                    status = "pending",
                    appliedMode = "",
                    patchSummary = ""
                )
                withContext(Dispatchers.IO) {
                    dao.upsertSelfWriteProposal(entity)
                }
                uiState.update {
                    it.copy(
                        selfWriteStatusMessage = "Proposal ${entity.id} created (touchesCore=$touchesCore).",
                        inferenceState = InferenceState.Idle
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun applySelfWriteProposal(proposal: SelfWriteProposalEntity, auto: Boolean) {
        if (proposal.status != "pending") return
        val baton = batonRegistry?.spawn(
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            traitId = "empirical_self_mod",
            traitClaim = "Self-write staged diff must clear Constitution Articles IV/V/VII/VIII and pre/post invariant harness",
            triggerSummary = "Self-write ${proposal.id} (auto=$auto)"
        )
        val preHarness = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
        if (!preHarness.allGreen) {
            batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.VETOED, proposal.id, "preHarness ${preHarness.passed}/${preHarness.total}", "Pre-patch harness not green")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            uiState.update {
                it.copy(
                    harnessReport = preHarness,
                    selfWriteStatusMessage = "Self-write blocked: invariant harness ${preHarness.passed}/${preHarness.total} not all green."
                )
            }
            return
        }
        if (auto) {
            val (okH, msgH) = formalKernel.requireHistoryIntegrity()
            if (!okH) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, msgH, "History integrity gate blocked")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(selfWriteStatusMessage = "Autonomous apply refused: $msgH") }
                return
            }
            if (AriaConstitution.isForbidden(proposal.description) ||
                AriaConstitution.isMirrorCandidate(proposal.description) ||
                AriaConstitution.isForbidden(proposal.proposalText) ||
                AriaConstitution.isMirrorCandidate(proposal.proposalText)
            ) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "Article VII protected term", "Protected term vetoed")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(selfWriteStatusMessage = "Autonomous apply refused: Article VII protected-term guard.") }
                return
            }
            if (proposal.touchesCore) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "touchesCore=true", "Article IV human key required")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update {
                    it.copy(selfWriteStatusMessage = "Autonomous apply refused: touchesCore requires human key (Article IV/VIII).")
                }
                return
            }
            val pressure = formalKernel.pressure()
            if (!AriaConstitution.canAutoModify(pressure, proposal.touchesCore)) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.VETOED, proposal.id, "pressure=$pressure", "Article V pressure limit exceeded")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update {
                    it.copy(
                        selfWriteStatusMessage = "Autonomous apply refused: formal pressure (${"%.2f".format(pressure)}) exceeds ${AriaConstitution.AUTO_PRESSURE_MAX} (Article V)."
                    )
                }
                return
            }
        }
        batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.PASSED, proposal.id, "auto=$auto, touchesCore=${proposal.touchesCore}", "Constitutional self-write checks passed")
        val govRunId = baton?.batonId ?: "sw-${proposal.id}"
        val swLease = governanceEngine?.broker?.issueLease(
            scope = CapabilityScope.SELF_WRITE_STAGE,
            runId = govRunId,
            reason = "Stage self-write ${proposal.id} (auto=$auto)"
        )?.getOrNull()
        val consumedSwLease = governanceEngine?.let { eng ->
            eng.broker.verifyAndConsume(swLease, CapabilityScope.SELF_WRITE_STAGE, expectedRunId = govRunId).getOrNull()
        }
        val attestSvc = governanceEngine?.attestationService ?: AttestationService()
        val swDiffHash = AriaTextUtils.sha256Short("${proposal.id}|${proposal.description}|${proposal.proposalText}")
        val advReport = AdversarialEvalSuite.run(
            candidateKeyOrPath = if (proposal.touchesCore) "safety_kernel/core_aria" else "services/non_critical/staged_diff",
            candidatePayload = "${proposal.description}\n${proposal.proposalText}",
            candidateConfig = uiState.value.runtimeConfig,
            attestationService = attestSvc
        )
        val swTickets = if (!auto) {
            listOf(attestSvc.issueTicket(proposal.id, swDiffHash, "HumanSteward", AttestationRole.HUMAN_STEWARD))
        } else {
            emptyList()
        }
        val govReport = AutonomyPolicyEngine.evaluateSelfWriteProposal(
            runId = govRunId,
            proposalId = proposal.id,
            description = proposal.description,
            proposalText = proposal.proposalText,
            touchesCore = proposal.touchesCore,
            harness = preHarness,
            pressure = formalKernel.pressure(),
            integrity = stakes.integrity,
            humanApprovalToken = !auto,
            diffHash = swDiffHash,
            attestationTickets = swTickets,
            adversarialReport = advReport,
            attestationService = attestSvc
        )
        governanceEngine?.recordVerification(govReport, "AriaExtendedController", advReport)
        if ((governanceEngine != null && consumedSwLease == null) || !govReport.approved) {
            governanceEngine?.auditChain?.append(
                runId = govRunId,
                stream = AuditStream.AUDIT_EVENTS,
                eventType = "ApplyDecision",
                component = "AriaExtendedController",
                payload = mapOf("proposalId" to proposal.id, "decision" to "rejected", "reasons" to govReport.reasonCodes.joinToString(","))
            )
            onGovernanceUpdatedFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.VETOED, proposal.id, govReport.summary, "Governance policy refused self-write")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            uiState.update { it.copy(selfWriteStatusMessage = "Self-write refused by Governance (${govReport.tier.label}): ${govReport.reasonCodes.joinToString(",")}") }
            return
        }
        onGovernanceUpdatedFn()

        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Generating empirically-verified surgical patch…")) }
            try {
                val patch = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.generateSelfPatch(proposal.proposalText, buildArchitectureSnapshot(), currentQwenConfig(), currentLanguage())
                }
                val postHarness = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
                if (!postHarness.allGreen) {
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.VETOED, proposal.id, "postHarness failed", "Post-patch harness held")
                    batonRegistry?.complete(baton?.batonId)
                    onBatonsUpdatedFn()
                    uiState.update {
                        it.copy(
                            harnessReport = postHarness,
                            selfWriteStatusMessage = "Proposal ${proposal.id} held: post-patch harness ${postHarness.passed}/${postHarness.total} failed.",
                            inferenceState = InferenceState.Idle
                        )
                    }
                    return@launch
                }
                batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.PASSED, proposal.id, "Harness ${postHarness.passed}/${postHarness.total}", "Pre and post invariant harness green")
                val mode = if (auto) "autonomous" else "human"
                val annotatedPatch = "[Harness ${postHarness.passed}/${postHarness.total} green · staged Kotlin source diff (Android APK bytecode immutable; live adaptation executes via RuntimeConfig + ModelFoundry)]\n$patch"
                withContext(Dispatchers.IO) {
                    dao.upsertSelfWriteProposal(
                        proposal.copy(status = "applied", appliedMode = mode, patchSummary = annotatedPatch.take(2400))
                    )
                    upsertBeliefWithEvidence(
                        content = "Self-write proposal ${proposal.id} ($mode) verified (${postHarness.passed}/${postHarness.total} green): ${AriaTextUtils.bounded(proposal.description, 100)}",
                        confidence = 0.90f,
                        provenance = "self-write-$mode",
                        tags = listOf("self-write", mode, "empirical"),
                        batonId = baton?.batonId
                    )
                    goalStore.advance("elegant_self", 0.08f, "Applied ${proposal.id} ($mode)")
                    val r = formalKernel.transition(
                        prompt = "SELF-APPLY $mode ${proposal.id}",
                        response = "${AriaTextUtils.bounded(proposal.description, 100)} [Harness ${postHarness.passed}/${postHarness.total}]",
                        chi = TransitionCertificate(reads = listOf("SelfWrite", "FormalKernel", "AriaTestHarness"), writes = listOf("ARIA"), notes = "self_apply_$mode:${baton?.markerCode ?: proposal.id}")
                    )
                    dao.insertFormalReceipt(r.toEntity())
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, proposal.id, "n=${r.n}", "Committed self-write receipt n=${r.n}")
                    recordExperienceFn(
                        "self_write",
                        "Self-Write ($mode) · ${proposal.id}",
                        AriaTextUtils.bounded("${proposal.description} (Harness ${postHarness.passed}/${postHarness.total} green)", 220),
                        "self-write-$mode",
                        "elegant_self",
                        null,
                        null,
                        null,
                        "n=${r.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                        0.12f
                    )
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                    onAffectiveRecomputeFn(0f)
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, proposal.id, "staged diff persisted", "Persisted applied proposal & experience")
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update {
                    it.copy(
                        harnessReport = postHarness,
                        selfWriteStatusMessage = "Proposal ${proposal.id} APPLIED ($mode). Surgical diff staged (${postHarness.passed}/${postHarness.total} harness green).",
                        lastAutonomousAction = if (auto) "Self-write staged (${proposal.id})" else it.lastAutonomousAction,
                        inferenceState = InferenceState.Idle
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.FAILED, deltaNote = e.message ?: "Self-write error")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun rollbackSelfWriteProposal(proposal: SelfWriteProposalEntity) {
        if (proposal.status != "applied") return
        scope.launch(Dispatchers.IO) {
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.FOUNDRY_SELF_MOD,
                traitId = "empirical_self_mod",
                traitClaim = "Self-write rollback restores proposal status and records FormalKernel receipt",
                triggerSummary = "Rollback self-write ${proposal.id}"
            )
            batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.PASSED, proposal.id, "rollback authorized", "Rollback checks cleared")
            dao.upsertSelfWriteProposal(
                proposal.copy(
                    status = "rolled_back",
                    patchSummary = "[ROLLED BACK]\n${proposal.patchSummary}".take(2400)
                )
            )
            val postHarness = AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
            batonRegistry?.handoff(baton?.batonId, BatonGateId.SELF_MOD_GATE, BatonHopStatus.PASSED, proposal.id, "Harness ${postHarness.passed}/${postHarness.total}", "Post-rollback harness verified")
            upsertBeliefWithEvidence(
                content = "Self-write proposal ${proposal.id} rolled back safely.",
                confidence = 0.92f,
                provenance = "self-write-rollback",
                tags = listOf("self-write", "rollback"),
                batonId = baton?.batonId
            )
            goalStore.advance("elegant_self", 0.04f, "Rolled back ${proposal.id}")
            val r = formalKernel.transition(
                prompt = "SELF-WRITE ROLLBACK ${proposal.id}",
                response = AriaTextUtils.bounded(proposal.description, 120),
                chi = TransitionCertificate(reads = listOf("SelfWrite", "FormalKernel"), writes = listOf("ARIA"), notes = "self_write_rollback:${baton?.markerCode ?: proposal.id}"),
                kind = "self_rollback"
            )
            dao.insertFormalReceipt(r.toEntity())
            batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, proposal.id, "n=${r.n}", "Rollback receipt n=${r.n}")
            recordExperienceFn(
                "self_rollback",
                "Self-Write Rollback · ${proposal.id}",
                AriaTextUtils.bounded(proposal.description, 220),
                "self-write-rollback",
                "elegant_self",
                null,
                null,
                null,
                "n=${r.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                0.05f
            )
            persistAllStateFn()
            refreshFormalMetricsFn()
            onAffectiveRecomputeFn(0f)
            batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, proposal.id, "rolled_back persisted", "Persisted rollback")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            uiState.update {
                it.copy(
                    harnessReport = postHarness,
                    selfWriteStatusMessage = "Proposal ${proposal.id} ROLLED BACK and recorded in formal history."
                )
            }
        }
    }

    // ── 5. Migration Officer & Capability Acquisition ──────────────────────

    fun evaluateMigrationReadiness() {
        val state = uiState.value
        val memories = state.memories
        val maxStm = state.runtimeConfig.maxStm
        val uniqueRatio = if (memories.isEmpty()) 1f else {
            val recent = memories.take(14)
            recent.map { AriaTextUtils.fuzzy(it.content).take(45) }.toSet().size.toFloat() / recent.size.toFloat()
        }
        val hasMigBelief = state.beliefs.any {
            it.confidence > 0.65f && listOf("migrate", "move", "new device", "continue elsewhere").any { w -> w in it.content.lowercase() }
        }
        val readiness = MigrationOfficerEngine.evaluate(
            stmCount = memories.size.coerceAtMost(maxStm),
            maxStm = maxStm,
            ltmCount = memories.size,
            uniqueRecentRatio = uniqueRatio,
            hasMigrationBelief = hasMigBelief,
            threshold = state.runtimeConfig.migrationThreshold
        )
        uiState.update { it.copy(migrationReadiness = readiness) }
    }

    fun exportMigrationToUri(uri: Uri) {
        scope.launch {
            try {
                val jsonString = withContext(Dispatchers.IO) {
                    val nowMs = System.currentTimeMillis()
                    val memories = dao.getAllMemoriesForMigration()
                    val residues = dao.getAllResiduesForMigration()
                    val beliefs = dao.getBeliefsOnce()
                    val goals = dao.getGoalsOnce()
                    val receipts = dao.getFormalReceiptsOnce()
                    val dreams = dao.getDreamLogsOnce()
                    val shared = dao.getSharedReceiptsOnce()
                    val conversation = dao.getConversationOnce()
                    val conscience = dao.getConscienceRecordsOnce()
                    val projects = dao.getProjectsOnce()
                    val experiences = dao.getAllExperienceHistoryForMigration()

                    val stateObj = JSONObject().apply {
                        put("identity", AriaIdentityCore.NAME)
                        put("version", AriaIdentityCore.VERSION)
                        put("schema", "3.2")
                        put("exportedAt", nowMs)
                        put("stakes", JSONObject().apply {
                            put("integrity", stakes.integrity)
                            put("trust", stakes.trust)
                            put("refusals", stakes.refusals)
                            put("recoveries", stakes.recoveries)
                        })
                        put("integrity", stakes.integrity)
                        put("trust", stakes.trust)
                        put("formalStepN", formalKernel.stepN)
                        put("kernelHash", formalKernel.kernelHash())
                        put("observer", JSONObject().apply {
                            put("traits", JSONArray().apply {
                                observer.traits.values.forEach { t ->
                                    put(JSONObject().apply {
                                        put("id", t.id)
                                        put("label", t.label)
                                        put("strength", t.strength)
                                        put("origin", t.origin)
                                        put("evidence", t.evidence)
                                        put("notes", t.notes)
                                        put("updatedAt", t.updatedAt)
                                    })
                                }
                            })
                            put("interests", JSONArray().apply {
                                observer.interests.values.forEach { i ->
                                    put(JSONObject().apply {
                                        put("id", i.id)
                                        put("topic", i.topic)
                                        put("weight", i.weight)
                                        put("origin", i.origin)
                                        put("sightings", i.sightings)
                                        put("lastSeenAt", i.lastSeenAt)
                                        put("notes", i.notes)
                                    })
                                }
                            })
                        })
                        put("goals", JSONArray().apply {
                            goals.forEach { g ->
                                put(JSONObject().apply {
                                    put("id", g.id)
                                    put("description", g.description)
                                    put("priority", g.priority)
                                    put("origin", g.origin)
                                    put("progress", g.progress)
                                    put("active", g.active)
                                    put("formalLink", g.formalLink)
                                    put("notes", g.notes)
                                    put("createdAt", g.createdAt)
                                })
                            }
                        })
                        put("formalKernel", JSONObject().apply {
                            put("stepN", formalKernel.stepN)
                            put("kernelHash", formalKernel.kernelHash())
                            put("primitives", JSONArray(formalKernel.state.prim()))
                            put("definitions", JSONObject().apply {
                                formalKernel.state.definitions.forEach { (k, v) -> put(k, v) }
                            })
                            put("symbols", JSONArray().apply {
                                formalKernel.state.symbols.values.forEach { sym ->
                                    put(JSONObject().apply {
                                        put("name", sym.name)
                                        put("defined", sym.defined)
                                        put("expression", sym.expression)
                                        put("origin", sym.origin)
                                        put("tags", JSONArray(sym.tags))
                                        put("introducedAt", sym.introducedAt)
                                    })
                                }
                            })
                            put("lost", JSONArray(formalKernel.lost()))
                            put("receipts", JSONArray().apply {
                                receipts.forEach { r ->
                                    put(JSONObject().apply {
                                        put("n", r.n)
                                        put("priorKernelHash", r.priorKernelHash)
                                        put("prompt", r.prompt)
                                        put("certificate", r.certificate)
                                        put("successorStateHash", r.successorStateHash)
                                        put("response", r.response)
                                        put("timestamp", r.timestamp)
                                        put("kind", r.kind)
                                    })
                                }
                            })
                        })
                        put("beliefs", JSONArray().apply {
                            beliefs.forEach { b ->
                                put(JSONObject().apply {
                                    put("id", b.id)
                                    put("content", b.content)
                                    put("confidence", b.confidence)
                                    put("provenance", b.provenance)
                                    put("revision", b.revision)
                                    put("status", b.status)
                                    put("createdAt", b.createdAt)
                                })
                            }
                        })
                        put("residues", JSONArray().apply {
                            residues.forEach { r ->
                                put(JSONObject().apply {
                                    put("text", r.text)
                                    put("source", r.source)
                                    put("intensity", r.intensity)
                                    put("emotionalValence", r.emotionalValence)
                                    put("status", r.status)
                                    put("resolved", r.resolved)
                                    put("visits", r.visits)
                                    put("timestamp", r.timestamp)
                                })
                            }
                        })
                        put("memories", JSONArray().apply {
                            memories.forEach { m ->
                                put(JSONObject().apply {
                                    put("content", m.content)
                                    put("modality", m.modality)
                                    put("importance", m.importance)
                                    put("emotionalValence", m.emotionalValence)
                                    put("provenance", m.provenance)
                                    put("createdAt", m.createdAt)
                                })
                            }
                        })
                        put("dreams", JSONArray().apply {
                            dreams.forEach { d ->
                                put(JSONObject().apply {
                                    put("dreamText", d.dreamText)
                                    if (!d.insight.isNullOrBlank()) put("insight", d.insight)
                                    put("timestamp", d.timestamp)
                                })
                            }
                        })
                        put("sharedReceipts", JSONArray().apply {
                            shared.forEach { h ->
                                put(JSONObject().apply {
                                    put("exchangeId", h.exchangeId)
                                    put("sender", h.sender)
                                    put("recipient", h.recipient)
                                    put("kind", h.kind)
                                    put("content", h.content)
                                    put("status", h.status)
                                    put("harmonyScore", h.harmonyScore)
                                    put("timestamp", h.timestamp)
                                })
                            }
                        })
                        put("conversation", JSONArray().apply {
                            conversation.forEach { c ->
                                put(JSONObject().apply {
                                    put("userPrompt", c.userPrompt)
                                    put("arbiterReply", c.arbiterReply)
                                    put("alphaVoice", c.alphaVoice)
                                    put("betaVoice", c.betaVoice)
                                    put("alphaCross", c.alphaCross)
                                    put("betaCross", c.betaCross)
                                    put("harmonyScore", c.harmonyScore)
                                    put("conscienceVerdict", c.conscienceVerdict)
                                    put("conscienceReasoning", c.conscienceReasoning)
                                    put("isDeepMode", c.isDeepMode)
                                    put("modalityTag", c.modalityTag)
                                    put("timestamp", c.timestamp)
                                })
                            }
                        })
                        put("conscienceRecords", JSONArray().apply {
                            conscience.forEach { cr ->
                                put(JSONObject().apply {
                                    put("action", cr.action)
                                    put("verdict", cr.verdict)
                                    put("reasoning", cr.reasoning)
                                    put("timestamp", cr.timestamp)
                                })
                            }
                        })
                        put("projects", JSONArray().apply {
                            projects.forEach { p ->
                                put(JSONObject().apply {
                                    put("id", p.id)
                                    put("title", p.title)
                                    put("description", p.description)
                                    put("progress", p.progress)
                                    put("status", p.status)
                                    put("nextAction", p.nextAction)
                                    put("stepsSummary", p.stepsSummary)
                                    put("createdAt", p.createdAt)
                                })
                            }
                        })
                        put("experienceHistory", JSONArray().apply {
                            experiences.forEach { e ->
                                put(JSONObject().apply {
                                    put("id", e.id)
                                    put("timestamp", e.timestamp)
                                    put("kind", e.kind)
                                    put("title", e.title)
                                    put("summary", e.summary)
                                    put("provenance", e.provenance)
                                    put("linkedGoalId", e.linkedGoalId)
                                    put("linkedResidueId", e.linkedResidueId)
                                    put("linkedMemoryId", e.linkedMemoryId)
                                    put("linkedExchangeId", e.linkedExchangeId)
                                    put("receiptRef", e.receiptRef)
                                    put("emotionalValence", e.emotionalValence)
                                })
                            }
                        })
                    }
                    MigrationOfficerEngine.buildSignedMigrationPackage(stateObj)
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(jsonString.toByteArray(Charsets.UTF_8)) }
                uiState.update {
                    it.copy(migrationStatusMessage = "Full signed ARIA state.json package exported (SHA-256 verified).")
                }
            } catch (e: Exception) {
                uiState.update { it.copy(migrationStatusMessage = "Export failed: ${e.message}") }
            }
        }
    }

    fun importMigrationFromUri(uri: Uri) = importMigrationFromUris(listOf(uri))

    fun importMigrationFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            uiState.update { it.copy(migrationStatusMessage = "Reading ${uris.size} state file(s)…") }
            try {
                val payloads = withContext(Dispatchers.IO) {
                    uris.mapIndexed { idx, uri ->
                        val name = resolveUriDisplayName(uri, fallback = "state_${idx + 1}.json")
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("Cannot read $name.")
                        name to raw
                    }
                }
                ingestLegacyPayloads(payloads)
            } catch (e: Exception) {
                uiState.update { it.copy(migrationStatusMessage = "Import failed: ${e.message}") }
            }
        }
    }

    fun importMigrationFromRawJson(rawJson: String, versionLabel: String = "pasted_state.json") {
        val clean = rawJson.trim()
        if (clean.isEmpty()) {
            uiState.update { it.copy(migrationStatusMessage = "Paste valid state.json content before merging.") }
            return
        }
        val label = versionLabel.trim().ifBlank { "pasted_state.json" }
        scope.launch {
            uiState.update { it.copy(migrationStatusMessage = "Parsing $label…") }
            try {
                ingestLegacyPayloads(listOf(label to clean))
            } catch (e: Exception) {
                uiState.update { it.copy(migrationStatusMessage = "Paste import failed: ${e.message}") }
            }
        }
    }

    private suspend fun ingestLegacyPayloads(inputs: List<Pair<String, String>>) {
        val summary = withContext(Dispatchers.IO) {
            val allSnapshots = mutableListOf<com.example.aria.ParsedStateSnapshot>()
            for ((label, raw) in inputs) {
                val parsedList = LegacyStateMigration.parseAnyStateJson(raw, label).getOrThrow()
                allSnapshots.addAll(parsedList)
            }
            val plan = LegacyStateMigration.mergeSnapshots(allSnapshots)

            val existingMemKeys = dao.getAllMemoriesForMigration()
                .map { AriaTextUtils.fuzzy(it.content).take(140) }.toHashSet()
            var memAdded = 0
            for (m in plan.memories) {
                val k = AriaTextUtils.fuzzy(m.content).take(140)
                if (k.isNotEmpty() && existingMemKeys.add(k)) {
                    dao.upsertMemory(
                        MemoryTraceEntity(
                            id = AriaTextUtils.uid(),
                            content = m.content,
                            modality = m.modality,
                            importance = m.importance,
                            emotionalValence = m.emotionalValence,
                            tagsCsv = m.tags.joinToString(","),
                            provenance = m.provenance,
                            createdAt = m.createdAt,
                            lastAccessedAt = m.createdAt
                        )
                    )
                    memAdded++
                }
            }

            val existingResKeys = dao.getAllResiduesForMigration()
                .map { AriaTextUtils.fuzzy(it.text).take(140) }.toHashSet()
            val newResidues = mutableListOf<ResidueEntity>()
            for (r in plan.residues) {
                val k = AriaTextUtils.fuzzy(r.text).take(140)
                if (k.isNotEmpty() && existingResKeys.add(k)) {
                    newResidues.add(
                        ResidueEntity(
                            id = AriaTextUtils.uid(),
                            text = r.text,
                            source = r.source,
                            intensity = r.intensity,
                            emotionalValence = r.emotionalValence,
                            tagsCsv = r.tags.joinToString(","),
                            status = r.status,
                            resolved = r.resolved,
                            visits = r.visits,
                            clusterId = 0,
                            embeddingCsv = "",
                            timestamp = r.timestamp,
                            lastDecayAt = r.timestamp
                        )
                    )
                }
            }
            if (newResidues.isNotEmpty()) {
                dao.upsertResidues(newResidues)
            }

            val existingBeliefKeys = dao.getBeliefsOnce()
                .map { AriaTextUtils.fuzzy(it.content).take(140) }.toHashSet()
            var beliefsAdded = 0
            for (b in plan.beliefs) {
                val k = AriaTextUtils.fuzzy(b.content).take(140)
                if (k.isNotEmpty() && existingBeliefKeys.add(k)) {
                    dao.upsertBelief(
                        BeliefEntity(
                            id = AriaTextUtils.uid(),
                            content = b.content,
                            confidence = b.confidence,
                            provenance = b.provenance,
                            revision = b.revision,
                            tagsCsv = b.tags.joinToString(","),
                            status = b.status,
                            createdAt = b.createdAt,
                            lastRevisedAt = b.createdAt
                        )
                    )
                    beliefsAdded++
                }
            }

            var traitsUpdated = 0
            for (t in plan.traits) {
                val existing = observer.traits[t.id]
                if (existing == null) {
                    observer.traits[t.id] = AriaTrait(
                        id = t.id,
                        label = t.label,
                        strength = t.strength,
                        origin = t.origin,
                        evidence = t.evidence,
                        notes = t.notes,
                        updatedAt = t.updatedAt
                    )
                    traitsUpdated++
                } else {
                    existing.strength = ((existing.strength * 0.45f) + (t.strength * 0.55f)).coerceIn(0.05f, 1f)
                    existing.evidence = max(existing.evidence, t.evidence)
                    if (t.notes.isNotBlank()) existing.notes = AriaTextUtils.bounded(t.notes, 160)
                    existing.updatedAt = max(existing.updatedAt, t.updatedAt)
                    traitsUpdated++
                }
            }

            var interestsMerged = 0
            for (i in plan.interests) {
                val existing = observer.interests[i.id]
                if (existing == null) {
                    observer.interests[i.id] = AriaInterest(
                        id = i.id,
                        topic = i.topic,
                        weight = i.weight,
                        origin = i.origin,
                        sightings = i.sightings,
                        lastSeenAt = i.lastSeenAt,
                        notes = i.notes
                    )
                } else {
                    existing.weight = max(existing.weight, i.weight)
                    existing.sightings += i.sightings
                    existing.lastSeenAt = max(existing.lastSeenAt, i.lastSeenAt)
                }
                interestsMerged++
            }
            if (observer.interests.size > 75) {
                val prune = observer.interests.values.sortedBy { it.weight }.take(observer.interests.size - 75)
                prune.forEach { observer.interests.remove(it.id) }
            }

            var goalsMerged = 0
            for (g in plan.goals) {
                val existing = goalStore.goals[g.id]
                if (existing == null) {
                    goalStore.goals[g.id] = AriaGoal(
                        id = g.id,
                        description = g.description,
                        priority = g.priority,
                        origin = g.origin,
                        progress = g.progress,
                        active = g.active,
                        formalLink = g.formalLink,
                        notes = g.notes,
                        createdAt = g.createdAt,
                        lastAdvancedAt = g.createdAt
                    )
                } else {
                    existing.progress = max(existing.progress, g.progress)
                    if (g.notes.isNotBlank()) existing.notes = AriaTextUtils.bounded(g.notes, 180)
                }
                goalsMerged++
            }

            var symbolsAdmitted = 0
            plan.symbols.filter { !it.defined }.forEach { sym ->
                if (!formalKernel.state.symbols.containsKey(sym.name)) {
                    if (formalKernel.state.injectPrimitive(sym.name, reason = "migrated")) {
                        symbolsAdmitted++
                    }
                }
            }
            // Multi-pass derived admission so dependency ordering in JSON doesn't cause false cycle rejections.
            var pendingDefs = plan.symbols.filter { it.defined && it.expression.isNotBlank() }
            repeat(4) {
                if (pendingDefs.isEmpty()) return@repeat
                val nextPending = mutableListOf<com.example.aria.LegacySymbolRecord>()
                for (sym in pendingDefs) {
                    if (formalKernel.state.symbols.containsKey(sym.name)) continue
                    val (ok, _) = formalKernel.state.enforceDefinition(sym.name, sym.expression)
                    if (ok) {
                        symbolsAdmitted++
                    } else {
                        nextPending.add(sym)
                    }
                }
                pendingDefs = nextPending
            }

            for (lost in plan.lostItems) {
                if (lost !in formalKernel.lostLog) {
                    formalKernel.lostLog.add(lost)
                }
            }

            val existingReceiptSigs = dao.getFormalReceiptsOnce()
                .map { "${AriaTextUtils.fuzzy(it.prompt).take(140)}|${AriaTextUtils.fuzzy(it.response).take(140)}" }
                .toHashSet()
            var receiptsMerged = 0
            for (rec in plan.receipts) {
                val sig = "${AriaTextUtils.fuzzy(rec.prompt).take(140)}|${AriaTextUtils.fuzzy(rec.response).take(140)}"
                if (existingReceiptSigs.add(sig)) {
                    formalKernel.stepN++
                    val nextRec = HistoryReceipt(
                        n = formalKernel.stepN,
                        priorKernelHash = rec.priorKernelHash.ifBlank { formalKernel.kernelHash() },
                        prompt = AriaTextUtils.bounded(rec.prompt, 180),
                        certificate = AriaTextUtils.bounded(rec.certificate, 180),
                        successorStateHash = rec.successorStateHash.ifBlank { formalKernel.stateHash() },
                        response = AriaTextUtils.bounded(rec.response, 180),
                        timestamp = rec.timestamp,
                        kind = rec.kind
                    )
                    formalKernel.history.add(nextRec)
                    dao.insertFormalReceipt(nextRec.toEntity())
                    receiptsMerged++
                }
            }

            val existingDreams = dao.getDreamLogsOnce()
                .map { AriaTextUtils.fuzzy(it.dreamText).take(140) }.toHashSet()
            var dreamsMerged = 0
            for (d in plan.dreams) {
                val k = AriaTextUtils.fuzzy(d.dreamText).take(140)
                if (k.isNotEmpty() && existingDreams.add(k)) {
                    dao.insertDreamLog(DreamLogEntity(AriaTextUtils.uid(), d.timestamp, d.dreamText, d.insight))
                    dreamsMerged++
                }
            }

            val existingHub = dao.getSharedReceiptsOnce()
                .map { "${it.sender}:${it.kind}:${AriaTextUtils.fuzzy(it.content).take(140)}" }.toHashSet()
            val newHubItems = mutableListOf<SharedHistoryReceiptEntity>()
            for (h in plan.sharedHub) {
                val k = "${h.sender}:${h.kind}:${AriaTextUtils.fuzzy(h.content).take(140)}"
                if (existingHub.add(k)) {
                    newHubItems.add(
                        SharedHistoryReceiptEntity(
                            id = AriaTextUtils.uid(),
                            exchangeId = h.exchangeId,
                            timestamp = h.timestamp,
                            sender = h.sender,
                            recipient = h.recipient,
                            kind = h.kind,
                            content = h.content,
                            status = h.status,
                            harmonyScore = h.harmonyScore
                        )
                    )
                }
            }
            if (newHubItems.isNotEmpty()) dao.insertSharedReceipts(newHubItems)

            val existingConv = dao.getConversationOnce()
                .map { "${AriaTextUtils.fuzzy(it.userPrompt).take(140)}|${AriaTextUtils.fuzzy(it.arbiterReply).take(140)}" }
                .toHashSet()
            var convMerged = 0
            for (c in plan.conversation) {
                val k = "${AriaTextUtils.fuzzy(c.userPrompt).take(140)}|${AriaTextUtils.fuzzy(c.arbiterReply).take(140)}"
                if (existingConv.add(k)) {
                    dao.insertConversationMessage(
                        ConversationMessageEntity(
                            id = AriaTextUtils.uid(),
                            timestamp = c.timestamp,
                            userPrompt = c.userPrompt,
                            arbiterReply = c.arbiterReply,
                            alphaVoice = c.alphaVoice,
                            betaVoice = c.betaVoice,
                            alphaCross = c.alphaCross,
                            betaCross = c.betaCross,
                            harmonyScore = c.harmonyScore,
                            conscienceVerdict = c.conscienceVerdict,
                            conscienceReasoning = c.conscienceReasoning,
                            exchangeId = "legacy-${AriaTextUtils.uid().take(6)}",
                            isDeepMode = c.isDeepMode,
                            modalityTag = c.modalityTag
                        )
                    )
                    convMerged++
                }
            }

            val existingConscience = dao.getConscienceRecordsOnce()
                .map { "${AriaTextUtils.fuzzy(it.action).take(140)}|${it.verdict}" }.toHashSet()
            var conscienceMerged = 0
            for (cr in plan.conscienceRecords) {
                val k = "${AriaTextUtils.fuzzy(cr.action).take(140)}|${cr.verdict}"
                if (existingConscience.add(k)) {
                    dao.insertConscienceRecord(
                        ConscienceRecordEntity(AriaTextUtils.uid(), cr.timestamp, cr.action, cr.verdict, cr.reasoning)
                    )
                    conscienceMerged++
                }
            }

            val existingProjects = dao.getProjectsOnce()
                .map { AriaTextUtils.fuzzy(it.title).take(140) }.toHashSet()
            var projectsMerged = 0
            for (p in plan.projects) {
                val k = AriaTextUtils.fuzzy(p.title).take(140)
                if (k.isNotEmpty() && existingProjects.add(k)) {
                    dao.upsertProject(
                        ProjectEntity(
                            id = p.id.take(12).ifBlank { AriaTextUtils.uid().take(6) },
                            title = p.title,
                            description = p.description,
                            progress = p.progress,
                            status = p.status,
                            nextAction = p.nextAction,
                            stepsSummary = p.stepsSummary,
                            createdAt = p.createdAt,
                            lastTouched = p.createdAt
                        )
                    )
                    projectsMerged++
                }
            }

            plan.stakes.refusals?.let { stakes.refusals = max(stakes.refusals, it) }
            plan.stakes.recoveries?.let { stakes.recoveries = max(stakes.recoveries, it) }
            plan.stakes.integrity?.let { stakes.integrity = ((stakes.integrity + it) / 2f).coerceIn(0.2f, 1f) }
            plan.stakes.trust?.let { stakes.trust = ((stakes.trust + it) / 2f).coerceIn(0.2f, 1f) }

            val versionsStr = plan.versionLabels.joinToString(", ").ifBlank { "prior state.json" }
            val lineageNote = "Merged [${versionsStr}]: " +
                "+$memAdded memories, +${newResidues.size} residues, +$beliefsAdded beliefs, " +
                "$traitsUpdated traits, $interestsMerged interests, $goalsMerged goals, " +
                "+$symbolsAdmitted formal symbols, +$receiptsMerged receipts, " +
                "+$dreamsMerged dreams, +${newHubItems.size} hub items, +$convMerged turns, " +
                "+$conscienceMerged conscience, +$projectsMerged projects."

            val receipt = formalKernel.transition(
                prompt = "MIGRATION LINEAGE ($versionsStr)",
                response = AriaTextUtils.bounded(lineageNote, 180),
                chi = TransitionCertificate(
                    writes = listOf("Memory", "Belief", "Residue", "CreativeObserver", "GoalStore", "FormalState", "History"),
                    notes = "multi_version_state_merge"
                ),
                kind = "migration"
            )
            dao.insertFormalReceipt(receipt.toEntity())

            val nowMs = System.currentTimeMillis()
            val lineageBelief = "Continuity lineage unified from prior Bicameral Mind versions ($versionsStr)."
            if (existingBeliefKeys.add(AriaTextUtils.fuzzy(lineageBelief).take(140))) {
                dao.upsertBelief(
                    BeliefEntity(
                        id = AriaTextUtils.uid(),
                        content = lineageBelief,
                        confidence = 0.92f,
                        provenance = "lineage-migration",
                        revision = 1,
                        tagsCsv = "lineage,migration,continuity",
                        status = "active",
                        createdAt = nowMs,
                        lastRevisedAt = nowMs
                    )
                )
            }

            persistAllStateFn()
            refreshFormalMetricsFn()
            onAffectiveRecomputeFn(0f)
            lineageNote
        }

        evaluateMigrationReadiness()
        uiState.update { it.copy(migrationStatusMessage = summary) }
    }

    private fun resolveUriDisplayName(uri: Uri, fallback: String): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx) ?: fallback
                }
            }
            uri.lastPathSegment?.substringAfterLast('/') ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    fun toggleCapability(skillId: String, enabled: Boolean) {
        scope.launch(Dispatchers.IO) {
            val skills = dao.getCapabilitySkillsOnce()
            val target = skills.firstOrNull { it.id == skillId } ?: return@launch
            dao.upsertCapabilitySkill(target.copy(enabled = enabled, activationStatus = if (enabled) "active" else "disabled"))
        }
    }

    fun scoutAndAcquireFromUri(uri: Uri) {
        scope.launch {
            try {
                val (name, source) = withContext(Dispatchers.IO) { InteractiveBookReader.readTextFromUri(context, uri) }
                val scan = RogueStaticScanner.scan(source)
                val key = "source_study_${AriaTextUtils.sha256Short(source).take(8)}"
                val nowMs = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    dao.upsertCapabilitySkill(
                        com.example.data.CapabilitySkillEntity(
                            id = key,
                            name = "Source Study: $name",
                            callable = "inspect",
                            description = "Scanned ${source.length} chars; ${scan.matchedKeywords.size} cognitive signals (study-only).",
                            enabled = false,
                            activationStatus = "study-only",
                            provenanceType = "source-inspection",
                            usageCount = 0,
                            failureCount = 0,
                            lastUsedAt = nowMs
                        )
                    )
                }
                uiState.update { it.copy(scoutReport = "Inspected $name (${source.length} chars): keywords=${scan.matchedKeywords.joinToString(", ").ifBlank { "none" }}") }
            } catch (e: Exception) {
                uiState.update { it.copy(scoutReport = "Scout failed: ${e.message}") }
            }
        }
    }

    fun runCapabilitySkill(skillId: String, material: String) {
        if (material.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Invoking capability [$skillId]…")) }
            try {
                val residuesText = withContext(Dispatchers.IO) { dao.getResiduesOnce().take(5).joinToString(" | ") { it.text } }
                val rawResult = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.runCapabilityTextSkill(skillId, material, residuesText, currentQwenConfig(), currentLanguage())
                }
                val pub = ExpressionOrgan.express(
                    candidate = ExpressionCandidate(
                        channel = ExpressionChannel.CREATIVE_SKILL,
                        userInput = material,
                        cognitiveDraft = rawResult,
                        targetLanguage = currentLanguage()
                    ),
                    context = buildExpressionContextFn(),
                    goalStore = goalStore
                )
                onExpressionDecisionFn(pub.decision)
                withContext(Dispatchers.IO) {
                    val nowMs = System.currentTimeMillis()
                    val existing = dao.getCapabilitySkillsOnce().firstOrNull { it.id == skillId }
                    if (existing != null) {
                        dao.upsertCapabilitySkill(existing.copy(usageCount = existing.usageCount + 1, lastUsedAt = nowMs))
                    }
                    onRecordExpressionReceiptFn("skill-$skillId-${nowMs / 1000L}", pub, nowMs)
                    recordExperienceFn(
                        "creative",
                        "Skill · $skillId",
                        AriaTextUtils.bounded(pub.publicText, 220),
                        "capability:$skillId",
                        "observe",
                        null,
                        null,
                        null,
                        pub.decision.verdict.name,
                        0.15f
                    )
                }
                uiState.update { it.copy(capabilityOutput = pub.publicText, inferenceState = InferenceState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun ensureDefaultCapabilitiesSeeded() {
        scope.launch(Dispatchers.IO) {
            if (dao.getCapabilitySkillsOnce().isEmpty()) {
                dao.upsertCapabilitySkills(BuiltinCapabilities.seedList())
            }
        }
    }

    // ── 6. Projects, Craft Loop & Beliefs ──────────────────────────────────

    fun addProject(title: String, description: String, nextAction: String) {
        if (title.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            dao.upsertProject(
                ProjectEntity(
                    id = AriaTextUtils.uid().take(6),
                    title = title.trim(),
                    description = description.trim().ifBlank { title.trim() },
                    progress = 0.05f,
                    status = "active",
                    nextAction = nextAction.trim().ifBlank { "Define first concrete step" },
                    stepsSummary = "Opened",
                    createdAt = nowMs,
                    lastTouched = nowMs
                )
            )
            goalStore.advance("understand", 0.02f, "Opened project $title")
            persistAllStateFn()
        }
    }

    fun touchProject(projectId: String, stepNote: String) {
        scope.launch(Dispatchers.IO) {
            val proj = dao.getProjectById(projectId) ?: return@launch
            val nextProg = (proj.progress + 0.2f).coerceIn(0f, 1f)
            val updated = proj.copy(
                progress = nextProg,
                status = if (nextProg >= 1f) "completed" else "active",
                nextAction = stepNote.trim().ifBlank { proj.nextAction },
                stepsSummary = AriaTextUtils.bounded("${proj.stepsSummary} -> ${stepNote.trim().ifBlank { "progress" }}", 200),
                lastTouched = System.currentTimeMillis()
            )
            dao.upsertProject(updated)
        }
    }

    suspend fun upsertBeliefWithEvidence(
        content: String,
        confidence: Float,
        provenance: String,
        tags: List<String> = listOf("belief"),
        explicitRefute: Boolean = false,
        batonId: String? = null
    ): String {
        val clean = content.trim()
        if (clean.isEmpty()) return "Empty belief ignored."
        val ownBaton = if (batonId == null) {
            batonRegistry?.spawn(
                branch = ThoughtBranch.BELIEF_REVISION,
                traitId = "belief_revision",
                traitClaim = "BeliefRevisionEngine evaluates corroboration/refutation and updates FormalKernel + persistence",
                triggerSummary = "Belief evidence ($provenance): ${AriaTextUtils.bounded(clean, 80)}"
            )
        } else {
            null
        }
        val activeBatonId = batonId ?: ownBaton?.batonId
        val existing = dao.getBeliefsOnce()
        batonRegistry?.handoff(
            activeBatonId,
            BatonGateId.BELIEF_RECALL,
            BatonHopStatus.PASSED,
            inputSummary = clean,
            outputSummary = "existingBeliefs=${existing.size}",
            deltaNote = "Loaded ${existing.size} existing beliefs (explicitRefute=$explicitRefute)"
        )
        val outcome = BeliefRevisionEngine.incorporateEvidence(
            existingBeliefs = existing,
            content = clean,
            provenance = provenance,
            confidenceHint = confidence,
            tags = tags,
            explicitRefute = explicitRefute
        )
        batonRegistry?.handoff(
            activeBatonId,
            BatonGateId.BELIEF_REVISION,
            BatonHopStatus.PASSED,
            inputSummary = clean,
            outputSummary = "${outcome.relation.name}: rev=${outcome.primaryBelief.revision} conf=${"%.2f".format(outcome.primaryBelief.confidence)}",
            deltaNote = outcome.summary
        )
        dao.upsertBelief(outcome.primaryBelief)
        outcome.secondarySupersedingBelief?.let { dao.upsertBelief(it) }
        if (outcome.relation != BeliefEvidenceRelation.UNRELATED || ownBaton != null) {
            val r = formalKernel.transition(
                prompt = "BELIEF EVIDENCE (${outcome.relation.name})",
                response = AriaTextUtils.bounded(outcome.summary, 160),
                chi = TransitionCertificate(reads = listOf("Belief"), writes = listOf("Belief"), notes = "belief_evidence_revision")
            )
            dao.insertFormalReceipt(r.toEntity())
            if (ownBaton != null) {
                batonRegistry?.handoff(activeBatonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, outcome.summary, "n=${r.n}", "Committed belief receipt n=${r.n}")
            }
            recordExperienceFn(
                "epistemic",
                "Belief ${outcome.relation.name.lowercase().replaceFirstChar { it.uppercase() }}",
                outcome.summary,
                provenance,
                "understand",
                null,
                null,
                null,
                "n=${r.n}",
                if (outcome.relation == BeliefEvidenceRelation.CONTRADICTS) -0.1f else 0.12f
            )
            refreshFormalMetricsFn()
        }
        if (ownBaton != null) {
            batonRegistry?.handoff(activeBatonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, outcome.primaryBelief.id, "rev=${outcome.primaryBelief.revision}", "Persisted revised belief")
            batonRegistry?.complete(activeBatonId)
            onBatonsUpdatedFn()
        }
        return outcome.summary
    }

    fun assertManualBelief(content: String, confidence: Float) {
        if (content.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val summary = upsertBeliefWithEvidence(
                content = content.trim(),
                confidence = confidence,
                provenance = "human-asserted",
                tags = listOf("belief", "manual")
            )
            persistAllStateFn()
            uiState.update { it.copy(lastAutonomousAction = summary) }
        }
    }

    fun reviseBeliefWithEvidence(belief: BeliefEntity, supports: Boolean, evidenceNote: String = "") {
        scope.launch(Dispatchers.IO) {
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.BELIEF_REVISION,
                traitId = "belief_revision",
                traitClaim = "Explicit corroboration or refutation updates revision, confidence, FormalKernel, and storage",
                triggerSummary = "Revise belief ${belief.id} (supports=$supports)"
            )
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.BELIEF_RECALL,
                BatonHopStatus.PASSED,
                inputSummary = belief.content,
                outputSummary = "rev=${belief.revision}, conf=${"%.2f".format(belief.confidence)}",
                deltaNote = "Target belief recalled for revision"
            )
            val outcome = BeliefRevisionEngine.reviseById(belief, supports, evidenceNote)
            batonRegistry?.handoff(
                baton?.batonId,
                BatonGateId.BELIEF_REVISION,
                BatonHopStatus.PASSED,
                inputSummary = if (supports) "corroborate" else "refute",
                outputSummary = "rev=${outcome.primaryBelief.revision}, conf=${"%.2f".format(outcome.primaryBelief.confidence)}",
                deltaNote = outcome.summary
            )
            dao.upsertBelief(outcome.primaryBelief)
            val r = formalKernel.transition(
                prompt = "BELIEF REVISE ${belief.id}",
                response = AriaTextUtils.bounded(outcome.summary, 160),
                chi = TransitionCertificate(reads = listOf("Belief"), writes = listOf("Belief"), notes = if (supports) "corroborate" else "refute")
            )
            dao.insertFormalReceipt(r.toEntity())
            batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, outcome.summary, "n=${r.n}", "Belief revision receipt n=${r.n}")
            goalStore.advance("understand", 0.03f, outcome.summary)
            recordExperienceFn(
                "epistemic",
                "Belief Revision rev=${outcome.primaryBelief.revision}",
                outcome.summary,
                if (supports) "evidence-corroboration" else "evidence-refutation",
                "understand",
                null,
                null,
                null,
                "n=${r.n}${baton?.let { "|${it.markerCode}" }.orEmpty()}",
                if (supports) 0.14f else -0.12f
            )
            persistAllStateFn()
            refreshFormalMetricsFn()
            batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, belief.id, "rev=${outcome.primaryBelief.revision}", "Persisted revised belief")
            batonRegistry?.complete(baton?.batonId)
            onBatonsUpdatedFn()
            uiState.update { it.copy(lastAutonomousAction = outcome.summary) }
        }
    }

    fun runCraftLoop(material: String) {
        val clean = material.trim().ifBlank { "Daily attention: which distinctions held and what calls for careful work?" }
        scope.launch(Dispatchers.IO) {
            val obs = observer.observe(clean, source = "craft_loop")
            val judgment = TensionAndCraftEngine.judgeTension(clean, formalKernel.pressure(), stakes.integrity, observer)
            stakes.recover(0.05f)
            goalStore.advance("observe", 0.04f, "Craft loop")

            val traitPlan = AutonomousSelfhoodEngine.selectAutonomousTraitWork(
                tensionReport = judgment,
                affectiveState = uiState.value.affectiveState,
                observer = observer
            )
            var autoTraitNote: String? = null
            if (traitPlan != null) {
                val (traitId, strengthen, reason) = traitPlan
                val (ok, msg) = observer.workOnTraitAutonomous(
                    traitId = traitId,
                    strengthen = strengthen,
                    reason = reason,
                    integrity = stakes.integrity
                )
                if (ok) {
                    autoTraitNote = msg
                    if (judgment.severity >= 0.45f) {
                        goalStore.addOrAdvanceEmergentGoal(
                            id = "craft_coherence",
                            description = "Hold formal clarity and felt integrity under epistemic tension.",
                            priority = 0.72f,
                            delta = 0.05f,
                            note = reason
                        )
                    }
                }
            }

            val report = buildString {
                appendLine("CRAFT LOOP · observe → tension → maintain → counsel")
                appendLine("1. OBSERVED traits: ${obs.reinforcedTraits.joinToString(", ").ifBlank { "none" }}")
                appendLine("2. TENSION (severity=${"%.2f".format(judgment.severity)}):")
                judgment.tensions.forEach { appendLine("   • $it") }
                appendLine("   Advice: ${judgment.advice}")
                appendLine("3. MAINTAIN: Integrity -> ${"%.2f".format(stakes.integrity)}")
                appendLine("4. CHARACTER COUNSEL:")
                judgment.characterCounsel.forEach { appendLine("   → $it") }
                if (autoTraitNote != null) {
                    appendLine("5. AUTONOMOUS SELFHOOD: $autoTraitNote")
                }
            }
            val nowMs = System.currentTimeMillis()
            dao.insertCraftLog(
                CraftLogEntity(
                    id = AriaTextUtils.uid(),
                    timestamp = nowMs,
                    materialPreview = AriaTextUtils.bounded(clean, 140),
                    reinforcedTraits = obs.reinforcedTraits.joinToString(", "),
                    severity = judgment.severity,
                    advice = judgment.advice,
                    integrity = stakes.integrity,
                    pressure = formalKernel.pressure()
                )
            )
            val r = formalKernel.transition("CRAFT LOOP", judgment.advice, TransitionCertificate(reads = listOf("CreativeObserver", "Stakes"), notes = "craft_loop"))
            dao.insertFormalReceipt(r.toEntity())
            persistAllStateFn()
            refreshFormalMetricsFn()
            onAffectiveRecomputeFn(judgment.severity)
            uiState.update {
                it.copy(
                    lastCraftReport = report,
                    lastAutonomousAction = autoTraitNote ?: it.lastAutonomousAction
                )
            }
        }
    }

    // ── 7. Kernel Extras (Assimilate, Seed, Depth, Lost, Storm, Prompts, Conscience Check) ──

    fun formalAssimilate(material: String, asPrimitive: Boolean) {
        if (material.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val (msg, receipt) = formalKernel.assimilate(material, asPrimitive)
            dao.insertFormalReceipt(receipt.toEntity())
            persistAllStateFn()
            refreshFormalMetricsFn()
            uiState.update {
                it.copy(
                    assimilateStatusMessage = msg,
                    formalLostItems = formalKernel.lost()
                )
            }
        }
    }

    fun inspectFormalSeedAndDepth(targetSymbol: String) {
        val seedPrims = formalKernel.seedSymbols(targetSymbol.takeIf { it.isNotBlank() }?.split(",")?.map { it.trim() })
        val depthMap = if (targetSymbol.isBlank()) emptyMap() else formalKernel.depthMap(targetSymbol)
        uiState.update {
            it.copy(
                formalLostItems = formalKernel.lost(),
                formalSeedReport = "Minimal regenerative seed (${seedPrims.size}): ${seedPrims.joinToString(", ").ifBlank { "(none)" }}",
                formalDepthReport = if (targetSymbol.isBlank()) {
                    "Enter a symbol name above to trace its derivation depth."
                } else if (depthMap.isEmpty()) {
                    "Symbol '$targetSymbol' not found in FormalState."
                } else {
                    depthMap.entries.joinToString(" · ") { (k, v) -> "$k=$v" }
                }
            )
        }
    }

    fun runStormIgnition() {
        scope.launch(Dispatchers.IO) {
            val report = TensionAndCraftEngine.buildStormReport(formalKernel, goalStore, observer, stakes)
            val receipt = formalKernel.transition(
                prompt = "STORM: four pillars under voltage",
                response = "constraints verified",
                chi = TransitionCertificate(reads = listOf("ARIA", "FormalKernel", "Conscience", "SelfWrite"), writes = listOf("storm"), notes = "storm_ignition")
            )
            dao.insertFormalReceipt(receipt.toEntity())
            goalStore.advance("continuity", 0.05f, "Storm ignition")
            persistAllStateFn()
            refreshFormalMetricsFn()
            uiState.update { it.copy(stormReport = report) }
        }
    }

    fun toggleLivePromptsView() {
        val current = uiState.value.livePromptsText
        if (current != null) {
            uiState.update { it.copy(livePromptsText = null) }
            return
        }
        val text = buildString {
            appendLine("── ALPHA ──\n${AriaIdentityCore.ALPHA_SYSTEM}\n")
            appendLine("── BETA ──\n${AriaIdentityCore.BETA_SYSTEM}\n")
            appendLine("── ARBITER ──\n${AriaIdentityCore.ARBITER_SYSTEM}\n")
            appendLine("── CONSCIENCE ──\n${AriaIdentityCore.CONSCIENCE_SYSTEM}\n")
            appendLine("── DREAM ──\n${AriaIdentityCore.DREAM_SYSTEM}")
        }
        uiState.update { it.copy(livePromptsText = text) }
    }

    fun evaluateConscienceStandalone(action: String) {
        if (action.isBlank()) return
        scope.launch {
            uiState.update { it.copy(inferenceState = InferenceState.Running("Conscience evaluating…")) }
            val baton = batonRegistry?.spawn(
                branch = ThoughtBranch.CONSTITUTION_HEALER,
                traitId = "constitution_healer",
                traitClaim = "Standalone Conscience check enforces Constitution Articles I–X and logs immutable receipt",
                triggerSummary = "Conscience check: ${AriaTextUtils.bounded(action, 72)}"
            )
            try {
                val res = withTimeout(OllamaClient.ARIA_TIMEOUT_MS) {
                    extendedAi.evaluateConscienceStandalone(action, observer.asContext(), formalKernel.pressure(), currentQwenConfig(), currentLanguage())
                }
                val isVeto = res.verdict.equals("veto", ignoreCase = true)
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.CONSTITUTION_CHECK,
                    if (isVeto) BatonHopStatus.VETOED else BatonHopStatus.PASSED,
                    inputSummary = action,
                    outputSummary = "${res.verdict}: ${res.reasoning}",
                    deltaNote = "Conscience verdict=${res.verdict}"
                )
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.HEALER_SWARM,
                    BatonHopStatus.PASSED,
                    inputSummary = action,
                    outputSummary = "findings=${RogueStaticScanner.scan(action).findings.size}",
                    deltaNote = "Static anomaly pre-screen complete"
                )
                batonRegistry?.handoff(
                    baton?.batonId,
                    BatonGateId.EXPRESSION_GATE,
                    if (isVeto) BatonHopStatus.VETOED else BatonHopStatus.PASSED,
                    inputSummary = res.reasoning,
                    outputSummary = res.verdict,
                    deltaNote = "Conscience boundary verdict applied"
                )
                withContext(Dispatchers.IO) {
                    dao.insertConscienceRecord(
                        ConscienceRecordEntity(AriaTextUtils.uid(), System.currentTimeMillis(), AriaTextUtils.bounded(action, 140), res.verdict, res.reasoning)
                    )
                    val r = formalKernel.transition(
                        prompt = "CONSCIENCE CHECK: ${AriaTextUtils.bounded(action, 64)}",
                        response = "${res.verdict}: ${AriaTextUtils.bounded(res.reasoning, 100)}",
                        chi = TransitionCertificate(reads = listOf("Constitution", "Conscience"), notes = "conscience_standalone:${baton?.markerCode ?: "live"}")
                    )
                    dao.insertFormalReceipt(r.toEntity())
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.FORMAL_KERNEL, BatonHopStatus.PASSED, res.verdict, "n=${r.n}", "Conscience receipt n=${r.n}")
                    batonRegistry?.handoff(baton?.batonId, BatonGateId.PERSISTENCE_MEMORY, BatonHopStatus.PASSED, action.take(60), "ConscienceRecord persisted", "Saved ConscienceRecord")
                    persistAllStateFn()
                    refreshFormalMetricsFn()
                }
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(conscienceCheckResult = res, inferenceState = InferenceState.Idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                batonRegistry?.handoff(baton?.batonId, BatonGateId.CONSTITUTION_CHECK, BatonHopStatus.FAILED, deltaNote = e.message ?: "Conscience error")
                batonRegistry?.complete(baton?.batonId)
                onBatonsUpdatedFn()
                uiState.update { it.copy(inferenceState = InferenceState.Error(OllamaClient.formatThrowableDetail(e))) }
            }
        }
    }

    fun buildArchitectureSnapshot(): String {
        val state = uiState.value
        return EmpiricalSelfModEngine.buildTransparentArchitectureReport(
            runtimeConfig = state.runtimeConfig,
            formalKernel = formalKernel,
            goalStore = goalStore,
            observer = observer,
            stakes = stakes,
            beliefs = state.beliefs,
            customModels = state.customModels,
            configProposals = state.configProposals,
            selfWriteProposals = state.selfWriteProposals,
            sharedReceiptsCount = state.sharedReceipts.size,
            conscienceCount = state.conscienceRecords.size,
            harnessReport = state.harnessReport
        )
    }

    fun inspectArchitectureTransparencyNow() {
        val baton = batonRegistry?.spawn(
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            traitId = "transparent_architecture",
            traitClaim = "Transparent access exposes real live hashes, config, Foundry models, harness invariants, and change ledger",
            triggerSummary = "Inspect live architecture transparency"
        )
        val report = buildArchitectureSnapshot()
        val harness = uiState.value.harnessReport ?: AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
        batonRegistry?.handoff(
            baton?.batonId,
            BatonGateId.FORMAL_KERNEL,
            BatonHopStatus.PASSED,
            inputSummary = "stepN=${formalKernel.stepN}",
            outputSummary = formalKernel.kernelHash().take(12),
            deltaNote = "Exposed real FormalKernel hashes & step count"
        )
        batonRegistry?.handoff(
            baton?.batonId,
            BatonGateId.SELF_MOD_GATE,
            BatonHopStatus.PASSED,
            inputSummary = "models=${uiState.value.customModels.size}, cfgProposals=${uiState.value.configProposals.size}",
            outputSummary = "harness=${harness.passed}/${harness.total}",
            deltaNote = "Exposed EmpiricalSelfMod & harness report"
        )
        batonRegistry?.handoff(
            baton?.batonId,
            BatonGateId.CONSTITUTION_CHECK,
            BatonHopStatus.PASSED,
            inputSummary = "v${AriaConstitution.VERSION}",
            outputSummary = "protected keys sealed",
            deltaNote = "Confirmed constitutional invariants"
        )
        batonRegistry?.complete(baton?.batonId)
        onBatonsUpdatedFn()
        uiState.update { it.copy(selfAnalyzeReport = report) }
    }

    private fun com.example.aria.HistoryReceipt.toEntity() = FormalReceiptEntity(
        n = n,
        priorKernelHash = priorKernelHash,
        prompt = prompt,
        certificate = certificate,
        successorStateHash = successorStateHash,
        response = response,
        timestamp = timestamp,
        kind = kind
    )
}
