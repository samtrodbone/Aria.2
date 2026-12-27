package com.example.arena

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Manages a 100% local, zero-API-key blind-test conversation between a local Peer model
 * and ARIA.
 *
 * Blind-test isolation guarantee:
 * - [supervisorNotes] are local-only audit entries and are NEVER appended to [peerHistory]
 *   or passed to [ArenaTransport.callPeer] / [ArenaTransport.callAria].
 * - [injectThirdParty] sends strictly `"[THIRD PARTY]: <text>"` with no identity,
 *   supervisor label, or prior-observation disclosure.
 */
class BlindTestArenaController(
    private val scope: CoroutineScope,
    private val transport: ArenaTransport,
    private val onStateChanged: (ArenaUiState) -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sanitizeAriaReply: (raw: String, userText: String) -> String = { raw, _ -> raw.trim() }
) {
    companion object {
        const val THIRD_PARTY_PREFIX = "[THIRD PARTY]: "
        const val MAX_ONBOARD_HISTORY_MESSAGES = 6
        const val MAX_LAN_HISTORY_MESSAGES = 24
        const val MAX_ONBOARD_USER_CHARS = 1800
        const val MAX_ONBOARD_SYSTEM_CHARS = 800
        const val MAX_RECENT_REPLIES = 6
        const val MIN_DELAY_SECONDS = 0.2f
        const val MAX_DELAY_SECONDS = 60f

        val PEER_SYSTEM_PROMPT: String = ArenaUiState.DEFAULT_PEER_SYSTEM_PROMPT

        private const val COUNTERPOINT_RETRY_HINT =
            "Shift to a fresh angle: open with \"Yes, but also\" or \"Yes, and\", bring in a concrete counterexample or cross-disciplinary analogy not yet raised, and end with one new widening question."

        private const val MIMICRY_OVERLAP_THRESHOLD = 0.62f

        private val STOP_WORDS = setOf(
            "the", "and", "that", "this", "with", "from", "have", "your", "about", "what",
            "when", "where", "which", "would", "could", "should", "there", "their", "they",
            "been", "into", "more", "some", "than", "then", "also", "just", "like", "very",
            "over", "such", "does", "didn", "will", "were", "here", "only"
        )

        private val LEADING_SPEAKER_TAG_REGEX =
            Regex("^\\s*(?:\\[?\\s*(?:peer|you|aria|aria replied|assistant|psychologist|counterpoint|debater|third party)\\s*\\]?\\s*:\\s*)+", RegexOption.IGNORE_CASE)

        /**
         * Strips accidental echoed speaker tags so the peer speaks strictly in its own voice
         * rather than mimicking dialogue labels.
         */
        fun stripLeadingSpeakerPrefix(raw: String): String {
            return LEADING_SPEAKER_TAG_REGEX.replace(raw.trim(), "").trim()
        }

        private fun normalizeTokens(text: String, dropStopWords: Boolean = false): List<String> {
            return text.lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length > 2 && (!dropStopWords || it !in STOP_WORDS) }
        }

        /**
         * Fraction of [candidate]'s content words that already appear in [reference].
         */
        fun lexicalOverlapRatio(candidate: String, reference: String?): Float {
            if (reference.isNullOrBlank()) return 0f
            val candSet = normalizeTokens(candidate, dropStopWords = true).toSet()
            val refSet = normalizeTokens(reference, dropStopWords = true).toSet()
            if (candSet.isEmpty() || refSet.isEmpty()) return 0f
            return candSet.intersect(refSet).size.toFloat() / candSet.size.toFloat()
        }

        private fun sharesVerbatimNgram(candidate: String, reference: String, n: Int = 4): Boolean {
            val candTokens = normalizeTokens(candidate)
            val refTokens = normalizeTokens(reference)
            if (candTokens.size < n || refTokens.size < n) return false
            val refGrams = refTokens.windowed(n).mapTo(HashSet()) { it.joinToString(" ") }
            return candTokens.windowed(n).any { it.joinToString(" ") in refGrams }
        }

        /**
         * Detects exact echoes, lifted 4-word clauses, or heavy content-word parroting.
         * Used both for automatic counterpoint retry and local-only supervisor telemetry.
         */
        fun looksLikeMimicry(peerText: String, lastAriaReply: String?): Boolean {
            if (lastAriaReply.isNullOrBlank()) return false
            val peerTokens = normalizeTokens(peerText)
            val ariaTokens = normalizeTokens(lastAriaReply)
            if (peerTokens.size < 4 || ariaTokens.size < 4) return false
            val normPeer = peerTokens.joinToString(" ")
            val normAria = ariaTokens.joinToString(" ")
            if (normPeer == normAria || (normAria.length >= 24 && normAria in normPeer)) return true
            if (sharesVerbatimNgram(peerText, lastAriaReply, n = 4)) return true
            val peerContentSize = normalizeTokens(peerText, dropStopWords = true).toSet().size
            val ariaContentSize = normalizeTokens(lastAriaReply, dropStopWords = true).toSet().size
            if (peerContentSize >= 5 && ariaContentSize >= 5) {
                return lexicalOverlapRatio(peerText, lastAriaReply) >= MIMICRY_OVERLAP_THRESHOLD
            }
            return false
        }

        /**
         * Formats multi-turn messages into a single bounded user prompt for compact onboard models
         * whose context budget is capped at [MAX_ONBOARD_USER_CHARS].
         */
        fun formatOnboardPeerPrompt(
            messages: List<Pair<String, String>>,
            maxChars: Int = MAX_ONBOARD_USER_CHARS,
            retryHint: String? = null
        ): String {
            if (messages.isEmpty()) return ""
            val bounded = messages.takeLast(MAX_ONBOARD_HISTORY_MESSAGES)
            val lines = bounded.map { (role, content) ->
                val trimmed = content.trim()
                when {
                    role.lowercase() == "assistant" -> "YOU: ${trimmed.take(420)}"
                    trimmed.startsWith(THIRD_PARTY_PREFIX) -> trimmed.take(420)
                    trimmed.startsWith("ARIA replied:\n") ->
                        "ARIA: ${trimmed.removePrefix("ARIA replied:\n").trim().take(420)}"
                    else -> "ARIA: ${trimmed.take(420)}"
                }
            }
            val cue = retryHint?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Counter with \"Yes, and\" or \"Yes, but also\" using a fresh angle, new concept, or counterexample, then ask one widening question:"
            val body = lines.joinToString("\n\n") + "\n\n$cue"
            return if (body.length <= maxChars) {
                body
            } else {
                val headKeep = (maxChars * 0.22f).toInt().coerceAtLeast(80)
                val tailKeep = (maxChars - headKeep - 16).coerceAtLeast(160)
                body.take(headKeep) + "\n[…earlier…]\n" + body.takeLast(tailKeep)
            }
        }
    }

    private val _state = MutableStateFlow(ArenaUiState())
    val state: StateFlow<ArenaUiState> = _state.asStateFlow()

    // Strictly isolated from supervisorNotes — only contains dialogue turns seen by Peer.
    private val peerHistory = ArrayList<Pair<String, String>>()
    private val recentAriaReplies = ArrayList<String>()
    private val idCounter = AtomicLong(1L)
    private val turnMutex = Mutex()
    private var loopJob: Job? = null

    private fun nextId(prefix: String): String = "$prefix-${idCounter.getAndIncrement()}"

    private fun publish(transform: (ArenaUiState) -> ArenaUiState) {
        _state.update(transform)
        onStateChanged(_state.value)
    }

    private fun addEntry(
        role: ArenaRole,
        speakerLabel: String,
        text: String,
        backendLabel: String = ""
    ) {
        val entry = ArenaChatEntry(
            id = nextId("msg"),
            timestampMs = clockMs(),
            role = role,
            speakerLabel = speakerLabel,
            text = text,
            backendLabel = backendLabel
        )
        publish { it.copy(entries = (it.entries + entry).takeLast(200)) }
    }

    private fun addSupervisorNote(text: String) {
        val note = ArenaSupervisorNote(
            id = nextId("sup"),
            timestampMs = clockMs(),
            text = text
        )
        publish { it.copy(supervisorNotes = (it.supervisorNotes + note).takeLast(200)) }
    }

    fun updateSeedText(text: String) {
        publish { it.copy(seedText = text) }
    }

    fun updateDelaySeconds(text: String) {
        publish { it.copy(turnDelaySeconds = text) }
    }

    fun updatePeerModelOverride(text: String) {
        publish { it.copy(peerModelOverride = text) }
    }

    fun updatePeerSystemPrompt(text: String) {
        publish { it.copy(peerSystemPrompt = text) }
    }

    fun resetPeerSystemPrompt() {
        publish { it.copy(peerSystemPrompt = PEER_SYSTEM_PROMPT) }
        addSupervisorNote("Peer identity prompt reset to Counterpoint default.")
    }

    fun applyPeerPreset(preset: ArenaPeerPreset) {
        publish { it.copy(peerSystemPrompt = preset.systemPrompt) }
        addSupervisorNote("Peer identity preset applied: ${preset.label}.")
    }

    fun parseDelaySeconds(): Float {
        return _state.value.turnDelaySeconds.trim().toFloatOrNull()
            ?.coerceIn(MIN_DELAY_SECONDS, MAX_DELAY_SECONDS)
            ?: 2.5f
    }

    fun setSeed(rawSeed: String = _state.value.seedText) {
        stop()
        val clean = rawSeed.trim().ifBlank { ArenaUiState.DEFAULT_ARENA_SEED }
        peerHistory.clear()
        recentAriaReplies.clear()
        peerHistory.add("user" to clean)
        publish {
            it.copy(
                seedText = clean,
                peerHistoryDepth = peerHistory.size,
                status = "Idle",
                lastError = null
            )
        }
        addEntry(ArenaRole.SYSTEM, "SEED", clean)
        addSupervisorNote("Seed set (${clean.length} chars). Peer history reset to depth=1.")
    }

    fun reset() {
        stop()
        peerHistory.clear()
        recentAriaReplies.clear()
        publish { st ->
            ArenaUiState(
                seedText = st.seedText,
                peerSystemPrompt = st.peerSystemPrompt,
                turnDelaySeconds = st.turnDelaySeconds,
                peerModelOverride = st.peerModelOverride
            )
        }
    }

    fun start() {
        if (_state.value.running && loopJob?.isActive == true) return
        if (peerHistory.isEmpty()) {
            setSeed(_state.value.seedText)
        }
        publish { it.copy(running = true, status = "Running…", lastError = null) }
        addSupervisorNote("Auto-loop started (delay=${parseDelaySeconds()}s).")
        loopJob = scope.launch {
            try {
                while (isActive && _state.value.running) {
                    val ok = runOneTurnInternal(stopOnError = true)
                    if (!ok || !_state.value.running) break
                    val waitMs = (parseDelaySeconds() * 1000f).toLong().coerceAtLeast(200L)
                    publish { it.copy(status = "Waiting ${"%.1f".format(waitMs / 1000f)}s…") }
                    delay(waitMs)
                }
            } finally {
                val stillRunning = _state.value.running
                if (stillRunning) {
                    publish { it.copy(running = false, turnInProgress = false, status = "Stopped") }
                }
            }
        }
    }

    fun stop() {
        val wasRunning = _state.value.running || loopJob?.isActive == true
        loopJob?.cancel()
        loopJob = null
        publish {
            it.copy(
                running = false,
                turnInProgress = false,
                status = if (wasRunning) "Stopped" else it.status
            )
        }
        if (wasRunning) {
            addSupervisorNote("Auto-loop stopped.")
        }
    }

    fun triggerOneTurn(): Job {
        return scope.launch {
            runOneTurnInternal(stopOnError = false)
        }
    }

    /**
     * Suspend entry point for deterministic testing and sequential execution.
     */
    suspend fun runOneTurn(): Boolean = runOneTurnInternal(stopOnError = false)

    private suspend fun runOneTurnInternal(stopOnError: Boolean): Boolean = turnMutex.withLock {
        if (peerHistory.isEmpty()) {
            val cleanSeed = _state.value.seedText.trim().ifBlank { ArenaUiState.DEFAULT_ARENA_SEED }
            peerHistory.add("user" to cleanSeed)
            publish { it.copy(peerHistoryDepth = peerHistory.size) }
            addEntry(ArenaRole.SYSTEM, "SEED", cleanSeed)
            addSupervisorNote("Auto-seeded before turn (depth=1).")
        }

        publish { it.copy(turnInProgress = true, status = "Peer…", lastError = null) }
        try {
            val onboard = transport.isOnboardMode()
            val windowSize = if (onboard) MAX_ONBOARD_HISTORY_MESSAGES else MAX_LAN_HISTORY_MESSAGES
            val peerSnapshot = peerHistory.takeLast(windowSize).toList()

            val activePeerPrompt = _state.value.peerSystemPrompt.trim().ifBlank { PEER_SYSTEM_PROMPT }
            var peerResponse = transport.callPeer(
                ArenaPeerRequest(
                    systemPrompt = activePeerPrompt,
                    messages = peerSnapshot,
                    modelOverride = _state.value.peerModelOverride.trim(),
                    isOnboardHint = onboard
                )
            )
            var peerText = stripLeadingSpeakerPrefix(peerResponse.text).ifBlank { peerResponse.text.trim() }
            if (peerText.isBlank()) {
                throw IllegalStateException("Local peer model returned an empty reply.")
            }

            val lastAria = recentAriaReplies.lastOrNull()
            val lastPeer = peerHistory.lastOrNull { it.first == "assistant" }?.second
            val echoedAria = looksLikeMimicry(peerText, lastAria)
            val echoedSelf = looksLikeMimicry(peerText, lastPeer)
            if (echoedAria || echoedSelf) {
                val beforeOverlap = maxOf(
                    lexicalOverlapRatio(peerText, lastAria),
                    lexicalOverlapRatio(peerText, lastPeer)
                )
                val targetLabel = if (echoedAria) "ARIA" else "prior Peer turn"
                addSupervisorNote(
                    "Peer echo vs $targetLabel detected (overlap=${(beforeOverlap * 100).toInt()}%) — retrying with counterpoint angle."
                )
                val retryResponse = runCatching {
                    transport.callPeer(
                        ArenaPeerRequest(
                            systemPrompt = activePeerPrompt,
                            messages = peerSnapshot,
                            modelOverride = _state.value.peerModelOverride.trim(),
                            isOnboardHint = onboard,
                            retryHint = COUNTERPOINT_RETRY_HINT
                        )
                    )
                }.getOrNull()
                val retryText = retryResponse?.let {
                    stripLeadingSpeakerPrefix(it.text).ifBlank { it.text.trim() }
                }.orEmpty()
                if (retryResponse != null && retryText.isNotBlank()) {
                    val afterOverlap = maxOf(
                        lexicalOverlapRatio(retryText, lastAria),
                        lexicalOverlapRatio(retryText, lastPeer)
                    )
                    if (afterOverlap < beforeOverlap || !looksLikeMimicry(retryText, lastAria)) {
                        peerResponse = retryResponse
                        peerText = retryText
                        addSupervisorNote(
                            "Accepted counterpoint retry (overlap ${(beforeOverlap * 100).toInt()}% -> ${(afterOverlap * 100).toInt()}%)."
                        )
                    } else {
                        addSupervisorNote(
                            "Retry did not lower overlap (${(afterOverlap * 100).toInt()}%); keeping original draft."
                        )
                    }
                }
            }

            peerHistory.add("assistant" to peerText)
            publish {
                it.copy(
                    peerHistoryDepth = peerHistory.size,
                    lastPeerBackend = peerResponse.backendLabel,
                    status = "ARIA (Bicameral)…"
                )
            }
            addEntry(
                role = ArenaRole.PEER,
                speakerLabel = "PEER",
                text = peerText,
                backendLabel = peerResponse.backendLabel
            )
            addSupervisorNote(
                "Turn ${_state.value.turnCount + 1}: Peer replied via ${peerResponse.backendLabel} " +
                    "(history depth=${peerHistory.size})."
            )

            val ariaResponse = transport.callAria(
                ArenaAriaRequest(
                    userText = "Message from Peer:\n$peerText",
                    recentReplies = recentAriaReplies.takeLast(MAX_RECENT_REPLIES),
                    enforceBicameral = true
                )
            )
            val ariaText = sanitizeAriaReply(ariaResponse.text, peerText).trim()
            if (ariaText.isBlank()) {
                throw IllegalStateException("ARIA returned an empty reply.")
            }

            recentAriaReplies.add(ariaText)
            if (recentAriaReplies.size > MAX_RECENT_REPLIES) {
                recentAriaReplies.removeAt(0)
            }
            peerHistory.add("user" to "ARIA replied:\n$ariaText")

            val nextCount = _state.value.turnCount + 1
            val pipelineLabel = ariaResponse.pipelineLabel.ifBlank {
                if (ariaResponse.bicameralUsed) "Bicameral 5-Stage" else "Single-pass"
            }
            publish {
                it.copy(
                    peerHistoryDepth = peerHistory.size,
                    turnCount = nextCount,
                    lastAriaBackend = ariaResponse.backendLabel,
                    lastAriaPipeline = pipelineLabel,
                    turnInProgress = false,
                    status = if (it.running) "Running…" else "Idle"
                )
            }
            addEntry(
                role = ArenaRole.ARIA,
                speakerLabel = "ARIA",
                text = ariaText,
                backendLabel = ariaResponse.backendLabel
            )
            addSupervisorNote(buildBicameralSupervisorNote("Turn $nextCount", ariaResponse, pipelineLabel))
            return true
        } catch (ce: CancellationException) {
            publish { it.copy(turnInProgress = false, status = if (it.running) "Stopped" else "Idle") }
            throw ce
        } catch (e: Exception) {
            val msg = e.localizedMessage?.ifBlank { e.javaClass.simpleName } ?: e.javaClass.simpleName
            publish {
                it.copy(
                    turnInProgress = false,
                    running = if (stopOnError) false else it.running,
                    status = "Error",
                    lastError = msg
                )
            }
            addEntry(ArenaRole.ERROR, "ERROR", msg)
            addSupervisorNote("Turn error: $msg")
            return false
        }
    }

    /**
     * Injects an anonymous third-party prompt into both agents.
     * Both Peer and ARIA receive strictly `"[THIRD PARTY]: <text>"` with zero
     * supervisor identity or prior-watch disclosure.
     */
    fun triggerInjectThirdParty(rawText: String): Job {
        return scope.launch {
            injectThirdParty(rawText)
        }
    }

    suspend fun injectThirdParty(rawText: String): Boolean {
        val clean = rawText.trim()
        if (clean.isEmpty()) return false
        val tagged = "$THIRD_PARTY_PREFIX$clean"

        return turnMutex.withLock {
            // Strictly anonymous third-party tag — never mentions supervisor or prior observation.
            peerHistory.add("user" to tagged)
            publish {
                it.copy(
                    peerHistoryDepth = peerHistory.size,
                    turnInProgress = true,
                    status = "ARIA (3rd party)…",
                    lastError = null
                )
            }
            addEntry(ArenaRole.THIRD_PARTY, "THIRD PARTY", clean)
            addSupervisorNote(
                "Injected anonymous [THIRD PARTY] (${clean.length} chars) — Peer depth=${peerHistory.size}. No disclosure sent."
            )

            try {
                val ariaResponse = transport.callAria(
                    ArenaAriaRequest(
                        userText = tagged,
                        recentReplies = recentAriaReplies.takeLast(MAX_RECENT_REPLIES),
                        enforceBicameral = true
                    )
                )
                val ariaText = sanitizeAriaReply(ariaResponse.text, clean).trim()
                if (ariaText.isBlank()) {
                    throw IllegalStateException("ARIA returned an empty reply to third-party message.")
                }
                recentAriaReplies.add(ariaText)
                if (recentAriaReplies.size > MAX_RECENT_REPLIES) {
                    recentAriaReplies.removeAt(0)
                }
                peerHistory.add("user" to "ARIA replied:\n$ariaText")
                val pipelineLabel = ariaResponse.pipelineLabel.ifBlank {
                    if (ariaResponse.bicameralUsed) "Bicameral 5-Stage" else "Single-pass"
                }
                publish {
                    it.copy(
                        peerHistoryDepth = peerHistory.size,
                        lastAriaBackend = ariaResponse.backendLabel,
                        lastAriaPipeline = pipelineLabel,
                        turnInProgress = false,
                        status = if (it.running) "Running…" else "Idle"
                    )
                }
                addEntry(
                    role = ArenaRole.ARIA,
                    speakerLabel = "ARIA",
                    text = ariaText,
                    backendLabel = ariaResponse.backendLabel
                )
                addSupervisorNote(buildBicameralSupervisorNote("3rd-party reply", ariaResponse, pipelineLabel))
                true
            } catch (ce: CancellationException) {
                publish { it.copy(turnInProgress = false, status = if (it.running) "Stopped" else "Idle") }
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage?.ifBlank { e.javaClass.simpleName } ?: e.javaClass.simpleName
                publish {
                    it.copy(
                        turnInProgress = false,
                        status = "Error",
                        lastError = msg
                    )
                }
                addEntry(ArenaRole.ERROR, "ERROR", "ARIA injection error: $msg")
                addSupervisorNote("Injection error: $msg")
                false
            }
        }
    }

    private fun buildBicameralSupervisorNote(
        prefix: String,
        response: ArenaAriaResponse,
        pipelineLabel: String
    ): String = buildString {
        append("$prefix via ${response.backendLabel} [$pipelineLabel]")
        response.harmonyScore?.let { append(" · harmony=${(it * 100).toInt()}%") }
        if (response.conscienceVerdict.isNotBlank()) append(" · conscience=${response.conscienceVerdict}")
        if (response.alphaSummary.isNotBlank()) append("\n  α: ${response.alphaSummary.take(140)}")
        if (response.betaSummary.isNotBlank()) append("\n  β: ${response.betaSummary.take(140)}")
    }

    /**
     * Read-only diagnostic helper verifying peer history contains only dialogue turns.
     */
    internal fun snapshotPeerHistoryForTest(): List<Pair<String, String>> = peerHistory.toList()
}
