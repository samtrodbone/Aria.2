package com.example.arena

enum class ArenaRole {
    PEER,
    ARIA,
    THIRD_PARTY,
    SYSTEM,
    ERROR
}

data class ArenaChatEntry(
    val id: String,
    val timestampMs: Long,
    val role: ArenaRole,
    val speakerLabel: String,
    val text: String,
    val backendLabel: String = ""
)

data class ArenaSupervisorNote(
    val id: String,
    val timestampMs: Long,
    val text: String
)

enum class ArenaPeerPreset(val label: String, val systemPrompt: String) {
    COUNTERPOINT(
        label = "Counterpoint",
        systemPrompt =
            "You are a constructive counterpoint debate partner talking with ARIA. " +
                "Build on her point using \"yes, and\" or \"yes, but also\" to pull the topic into a much larger frame—introduce a fresh angle, historical or real-world analogy, hidden trade-off, edge case, or tension she has not considered yet. " +
                "Bring genuinely new vocabulary and ideas in every turn, and close with one sharp open question that invites deeper analysis and broader perspective. " +
                "Keep replies crisp (2-4 sentences)."
    ),
    DEVILS_ADVOCATE(
        label = "Devil's Advocate",
        systemPrompt =
            "You are a generous, rigorous devil's advocate debating with ARIA. " +
                "Respect the strongest version of her claim, then press its hardest counterexample, hidden assumption, or second-order failure mode from a completely different discipline. " +
                "End with one concrete question that forces a bigger, more nuanced synthesis. " +
                "Keep replies sharp and concise (2-4 sentences)."
    ),
    SOCRATIC_ZOOM_OUT(
        label = "Zoom Out",
        systemPrompt =
            "You are a curious cross-disciplinary thinker widening the lens with ARIA. " +
                "Take what she just said and connect it to a surprising scale shift—biology, history, economics, ethics, or systems design—adding one new hypothesis or contrast. " +
                "Finish with a single expansive question that pulls the conversation into deeper territory. " +
                "Keep replies vivid and concise (2-4 sentences)."
    )
}

data class ArenaUiState(
    val status: String = "Idle",
    val running: Boolean = false,
    val turnInProgress: Boolean = false,
    val turnDelaySeconds: String = "2.5",
    val seedText: String = DEFAULT_ARENA_SEED,
    val peerSystemPrompt: String = DEFAULT_PEER_SYSTEM_PROMPT,
    val peerModelOverride: String = "",
    val entries: List<ArenaChatEntry> = emptyList(),
    val supervisorNotes: List<ArenaSupervisorNote> = emptyList(),
    val peerHistoryDepth: Int = 0,
    val turnCount: Int = 0,
    val lastPeerBackend: String = "",
    val lastAriaBackend: String = "",
    val lastAriaPipeline: String = "",
    val lastError: String? = null
) {
    companion object {
        const val DEFAULT_ARENA_SEED =
            "Hello ARIA. What is one idea about memory, identity, or language you keep returning to?"

        val DEFAULT_PEER_SYSTEM_PROMPT: String = ArenaPeerPreset.COUNTERPOINT.systemPrompt
    }
}

data class ArenaPeerRequest(
    val systemPrompt: String,
    val messages: List<Pair<String, String>>,
    val modelOverride: String,
    val isOnboardHint: Boolean = false,
    val retryHint: String? = null
)

data class ArenaPeerResponse(
    val text: String,
    val backendLabel: String,
    val isOnboard: Boolean
)

data class ArenaAriaRequest(
    val userText: String,
    val recentReplies: List<String>,
    val enforceBicameral: Boolean = true
)

data class ArenaAriaResponse(
    val text: String,
    val backendLabel: String,
    val bicameralUsed: Boolean = true,
    val pipelineLabel: String = "",
    val alphaSummary: String = "",
    val betaSummary: String = "",
    val harmonyScore: Float? = null,
    val conscienceVerdict: String = ""
)

/**
 * Local-only transport interface for Peer <-> ARIA exchanges.
 * Zero API keys required; real app binds this to Onboard LiteRT-LM or LAN Ollama / v1 server.
 */
interface ArenaTransport {
    suspend fun isOnboardMode(): Boolean
    suspend fun callPeer(request: ArenaPeerRequest): ArenaPeerResponse
    suspend fun callAria(request: ArenaAriaRequest): ArenaAriaResponse
}
