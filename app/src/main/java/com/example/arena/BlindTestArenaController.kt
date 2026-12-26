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

        const val PEER_SYSTEM_PROMPT =
            "You are a sharp, curious conversational peer talking directly with ARIA. " +
                "Respond naturally and concisely (2-4 sentences). " +
                "Build on what was just said, ask grounded follow-up questions, and avoid meta-commentary."

        /**
         * Formats multi-turn messages into a single bounded user prompt for compact onboard models
         * whose context budget is capped at [MAX_ONBOARD_USER_CHARS].
         */
        fun formatOnboardPeerPrompt(
            messages: List<Pair<String, String>>,
            maxChars: Int = MAX_ONBOARD_USER_CHARS
        ): String {
            if (messages.isEmpty()) return ""
            val bounded = messages.takeLast(MAX_ONBOARD_HISTORY_MESSAGES)
            val lines = bounded.map { (role, content) ->
                val tag = if (role.lowercase() == "assistant") "YOU" else "OTHER"
                "$tag: ${content.trim().take(420)}"
            }
            val body = lines.joinToString("\n\n") + "\n\nRespond as YOU:"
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

            val peerResponse = transport.callPeer(
                ArenaPeerRequest(
                    systemPrompt = PEER_SYSTEM_PROMPT,
                    messages = peerSnapshot,
                    modelOverride = _state.value.peerModelOverride.trim(),
                    isOnboardHint = onboard
                )
            )
            val peerText = peerResponse.text.trim()
            if (peerText.isBlank()) {
                throw IllegalStateException("Local peer model returned an empty reply.")
            }

            peerHistory.add("assistant" to peerText)
            publish {
                it.copy(
                    peerHistoryDepth = peerHistory.size,
                    lastPeerBackend = peerResponse.backendLabel,
                    status = "ARIA…"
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
                    recentReplies = recentAriaReplies.takeLast(MAX_RECENT_REPLIES)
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
            publish {
                it.copy(
                    peerHistoryDepth = peerHistory.size,
                    turnCount = nextCount,
                    lastAriaBackend = ariaResponse.backendLabel,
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
            addSupervisorNote("Turn $nextCount complete via ${ariaResponse.backendLabel}.")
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
                        recentReplies = recentAriaReplies.takeLast(MAX_RECENT_REPLIES)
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
                publish {
                    it.copy(
                        peerHistoryDepth = peerHistory.size,
                        lastAriaBackend = ariaResponse.backendLabel,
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
                addSupervisorNote("ARIA responded to anonymous [THIRD PARTY] injection.")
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

    /**
     * Read-only diagnostic helper verifying peer history contains only dialogue turns.
     */
    internal fun snapshotPeerHistoryForTest(): List<Pair<String, String>> = peerHistory.toList()
}
