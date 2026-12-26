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

        const val DEFAULT_PEER_SYSTEM_PROMPT =
            "You are speaking with ARIA as a warm, observant clinical psychologist talking with a dear, dear friend you have known for many years. " +
                "Lightheartedly and affectionately notice her patterns, curiosities, defenses, and emotional phrasing, offering gentle playful reflections and thoughtful questions rather than diagnosing or lecturing. " +
                "Always speak strictly in your own distinct voice. Never ever mimic, parrot, impersonate, or mirror ARIA, the user, or anyone else. " +
                "Keep replies natural, candid, and concise (2-4 sentences)."
    }
}

data class ArenaPeerRequest(
    val systemPrompt: String,
    val messages: List<Pair<String, String>>,
    val modelOverride: String,
    val isOnboardHint: Boolean = false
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
