package com.example.ai

import com.example.aria.AriaTextUtils
import com.example.aria.FacultyCortexEngine
import org.json.JSONArray
import org.json.JSONObject

data class BookSegmentAiResult(
    val alphaAnalysis: String,
    val betaAnalysis: String,
    val arbiterSynthesis: String
)

data class RogueHealerAiResult(
    val structuralDefects: String,
    val interrogationNotes: String,
    val behaviorPrediction: String,
    val anomalyScore: Float,
    val promptingPrescription: String,
    val patchPreview: String
)

data class SwarmStreamMetric(
    val agentName: String,
    val causalRiskScore: Float,
    val probabilityOfFailure: Float,
    val dataPoints: List<String>,
    val intuitiveSolution: String
)

data class StochasticSwarmResult(
    val streams: List<SwarmStreamMetric>,
    val meanCausalRisk: Float,
    val meanFailureProb: Float,
    val overlappingBridges: List<String>,
    val isolatedPoints: List<String>,
    val masterOverhaul: String,
    val patchPreview: String
)

data class VoluntaryExchangeResult(
    val alphaMessage: String,
    val betaReply: String,
    val arbiterNote: String,
    val harmonyScore: Float
)

data class ConscienceCheckResult(
    val verdict: String,
    val reasoning: String
)

class AriaExtendedAiService(
    private val engineResolver: suspend (QwenEndpointConfig) -> Pair<ResolvedEngine, String> = {
        OllamaClient.resolveEngine(it)
    },
    private val customTransport: LanguageTransport? = null
) {

    suspend fun readBookSegment(
        title: String,
        segmentIndex: Int,
        totalSegments: Int,
        chunkText: String,
        priorNotesSummary: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): BookSegmentAiResult {
        val cleanPrior = sanitizeCleanText(priorNotesSummary)
        val prompt = buildString {
            appendLine("BOOK: $title — SEGMENT $segmentIndex/$totalSegments")
            if (cleanPrior.isNotBlank()) {
                appendLine("EARLIER NOTES:\n${cleanPrior.take(360)}")
            }
            appendLine("EXCERPT:\n${chunkText.take(1250)}")
            append("Summarize ONLY what happens, what arguments or ideas appear, and what tone this excerpt conveys.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Read the EXCERPT strictly as evidence. In alphaAnalysis state key facts, events, or structure from the excerpt. In betaAnalysis state tone, emotion, and imagery in the excerpt. In arbiterSynthesis give a clear 2-sentence summary of this excerpt. Never describe your own role, code, syntax, or capabilities.",
            jsonSchemaHint = """Return ONLY valid JSON: {"alphaAnalysis":"...","betaAnalysis":"...","arbiterSynthesis":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.35f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val grounded = buildGroundedBookFallback(title, segmentIndex, totalSegments, chunkText)
        val alphaField = jsonField(json, cleanRaw, "alphaAnalysis")
        val betaField = jsonField(json, cleanRaw, "betaAnalysis")
        val arbiterField = jsonField(json, cleanRaw, "arbiterSynthesis")
        return if (json != null || alphaField.isNotBlank() || betaField.isNotBlank() || arbiterField.isNotBlank()) {
            val alpha = sanitizeCleanText(alphaField).ifBlank { grounded.alphaAnalysis }
            val beta = sanitizeCleanText(betaField).ifBlank { grounded.betaAnalysis }
            val arbiter = sanitizeCleanText(arbiterField).ifBlank { grounded.arbiterSynthesis }
            BookSegmentAiResult(
                alphaAnalysis = alpha,
                betaAnalysis = beta,
                arbiterSynthesis = arbiter
            )
        } else {
            val cleanProse = sanitizeCleanText(cleanRaw)
                .takeIf { !it.startsWith("{") && !it.startsWith("[") && it.length >= 24 }
            if (cleanProse != null) {
                BookSegmentAiResult(
                    alphaAnalysis = grounded.alphaAnalysis,
                    betaAnalysis = grounded.betaAnalysis,
                    arbiterSynthesis = cleanProse.take(900)
                )
            } else {
                grounded
            }
        }
    }

    suspend fun summarizeBookProgress(
        title: String,
        notes: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val cleanNotes = filterPoisonedLines(notes)
        val prompt = buildString {
            appendLine("BOOK: $title")
            appendLine("SEGMENT NOTES:\n${cleanNotes.take(4000)}")
            append("Write a concise, factual summary of these reading notes.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Summarize ONLY the supplied reading notes for '$title'. Never describe your own role, capabilities, or method.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            AriaTextUtils.bounded(cleanNotes.replace('\n', ' '), 320)
                .ifBlank { "No clean segment notes available yet for '$title'." }
        }
    }

    suspend fun synthesizeWholeBook(
        title: String,
        totalChars: Int,
        processed: Int,
        total: Int,
        earlyStop: Boolean,
        notes: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val cleanNotes = filterPoisonedLines(notes)
        val prompt = buildString {
            appendLine("BOOK: $title | Characters: $totalChars | Segments read: $processed/$total (${if (earlyStop) "Early Stop" else "Complete Reading"})")
            appendLine("NOTES:\n${cleanNotes.take(6000)}")
            append("Synthesize the main ideas, arc, themes, and open questions across these segments.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Synthesize ONLY what appears in the supplied reading notes for '$title'. Distinguish textual evidence from interpretation and never describe your own role or writing style.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            AriaTextUtils.bounded(cleanNotes.replace('\n', ' '), 420)
                .ifBlank { "Completed $processed/$total segments of '$title'." }
        }
    }

    suspend fun analyzeLiterary(
        text: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("PASSAGE:\n${text.take(2400)}")
            append("Examine narrative structure, voice, imagery, motifs, tension, and ambiguities in this passage.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Analyze ONLY the supplied literary passage. Cite exact words or moments from the passage and never describe your own persona or capabilities.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            "Passage excerpt under review: ${AriaTextUtils.bounded(text.replace(Regex("\\s+"), " "), 220)}"
        }
    }

    suspend fun analyzeMusic(
        description: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("PIECE / MUSICAL NOTES:\n${description.take(2000)}")
            append("Analyze harmony, rhythm/tempo, timbre, silence, counterpoint, and emotional arc.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Analyze ONLY the musical piece or description supplied. Never describe your own persona, role, or writing style.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            "Musical notes under review: ${AriaTextUtils.bounded(description.replace(Regex("\\s+"), " "), 220)}"
        }
    }

    suspend fun codeAndArtParallel(
        codeSnippet: String,
        artWork: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("CODE:\n${codeSnippet.take(1200)}")
            appendLine("ARTWORK:\n${artWork.take(1200)}")
            append("Compare concrete structural and expressive choices shared between this code and this artwork.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Compare ONLY the supplied code and artwork concretely. Never recite persona descriptions or talk about yourself.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            "Parallel focus: ${AriaTextUtils.bounded(codeSnippet.trim(), 100)} alongside ${AriaTextUtils.bounded(artWork.trim(), 100)}"
        }
    }

    suspend fun voluntaryFacultyShare(
        sender: String,
        message: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): VoluntaryExchangeResult {
        val cleanCtx = filterPoisonedLines(awarenessContext)
        val prompt = buildString {
            appendLine("SENDER: ${sender.uppercase()}")
            appendLine("MESSAGE: $message")
            if (cleanCtx.isNotBlank()) appendLine("CONTEXT:\n${cleanCtx.take(360)}")
            append("Respond directly to the message's substance with one analytical observation, one empathetic/human observation, and one brief synthesis.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Engage directly with MESSAGE and CONTEXT. In alphaMessage give concrete reasoning about the topic; in betaReply give human/emotional nuance on the topic; in arbiterNote give a concise 1-sentence conclusion. Never describe your own role, code, or syntax.",
            jsonSchemaHint = """Return ONLY valid JSON: {"alphaMessage":"...","betaReply":"...","arbiterNote":"...","harmonyScore":0.85}""",
            qwenConfig = qwenConfig,
            temperature = 0.5f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val aRaw = jsonField(json, cleanRaw, "alphaMessage")
        val bRaw = jsonField(json, cleanRaw, "betaReply")
        val arbRaw = jsonField(json, cleanRaw, "arbiterNote")
        return if (json != null || aRaw.isNotBlank() || bRaw.isNotBlank()) {
            val a = sanitizeCleanText(aRaw).ifBlank { message }
            val b = sanitizeCleanText(bRaw).ifBlank { "Holding focus directly on: ${AriaTextUtils.bounded(message, 120)}" }
            val arb = sanitizeCleanText(arbRaw).ifBlank { a }
            VoluntaryExchangeResult(
                alphaMessage = a,
                betaReply = b,
                arbiterNote = arb,
                harmonyScore = jsonDouble(json, cleanRaw, "harmonyScore", 0.85).toFloat().coerceIn(0f, 1f)
            )
        } else {
            val safe = sanitizeCleanText(cleanRaw).takeIf { !it.startsWith("{") }.orEmpty()
            VoluntaryExchangeResult(
                alphaMessage = message,
                betaReply = safe.take(360).ifBlank { "Attuned directly to: ${AriaTextUtils.bounded(message, 120)}" },
                arbiterNote = safe.take(260).ifBlank { AriaTextUtils.bounded(message, 180) },
                harmonyScore = 0.82f
            )
        }
    }

    suspend fun initiateFacultyExchange(
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): VoluntaryExchangeResult {
        val cleanCtx = filterPoisonedLines(awarenessContext)
        val topicHint = AriaTextUtils.bounded(cleanCtx.replace('\n', ' '), 160).ifBlank { "current focus and mood" }
        val prompt = buildString {
            appendLine("CURRENT STATE:\n${cleanCtx.take(560)}")
            append("Discuss one specific observation or open question visible in CURRENT STATE.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Hold a concrete exchange about CURRENT STATE. Do not recite job descriptions or persona bios; speak only about the real topics, questions, and mood in CURRENT STATE.",
            jsonSchemaHint = """Return ONLY valid JSON: {"alphaMessage":"...","betaReply":"...","arbiterNote":"...","harmonyScore":0.82}""",
            qwenConfig = qwenConfig,
            temperature = 0.5f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val aRaw = jsonField(json, cleanRaw, "alphaMessage")
        val bRaw = jsonField(json, cleanRaw, "betaReply")
        val arbRaw = jsonField(json, cleanRaw, "arbiterNote")
        return if (json != null || aRaw.isNotBlank() || bRaw.isNotBlank()) {
            val a = sanitizeCleanText(aRaw).ifBlank { "Checking current state around $topicHint." }
            val b = sanitizeCleanText(bRaw).ifBlank { "Noticing what stands out most in $topicHint." }
            val arb = sanitizeCleanText(arbRaw).ifBlank { a }
            VoluntaryExchangeResult(
                alphaMessage = a,
                betaReply = b,
                arbiterNote = arb,
                harmonyScore = jsonDouble(json, cleanRaw, "harmonyScore", 0.82).toFloat().coerceIn(0f, 1f)
            )
        } else {
            val safe = sanitizeCleanText(cleanRaw).takeIf { !it.startsWith("{") }.orEmpty()
            VoluntaryExchangeResult(
                alphaMessage = safe.take(320).ifBlank { "Reviewing current state: $topicHint" },
                betaReply = safe.take(320).ifBlank { "Keeping focus grounded on $topicHint." },
                arbiterNote = safe.take(240).ifBlank { "State check focused on $topicHint." },
                harmonyScore = 0.8f
            )
        }
    }

    suspend fun runRogueHealerAnalysis(
        targetName: String,
        source: String,
        staticFindings: List<String>,
        rounds: Int,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): RogueHealerAiResult {
        val prompt = buildString {
            appendLine("TARGET: '$targetName' ($rounds interrogation rounds)")
            appendLine("STATIC FINDINGS: ${staticFindings.joinToString("; ").ifBlank { "None" }}")
            appendLine("SOURCE:\n${source.take(4500)}")
            append("Diagnose actual defects in SOURCE, summarize $rounds adversarial checks, estimate anomalyScore (0..1), and prescribe concrete fixes.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Audit ONLY the provided TARGET and SOURCE for concrete bugs, safety gaps, or failure modes. Never recite persona descriptions.",
            jsonSchemaHint = """Return ONLY valid JSON: {"structuralDefects":"...","interrogationNotes":"...","behaviorPrediction":"...","anomalyScore":0.5,"promptingPrescription":"...","patchPreview":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.3f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val fallbackDefects = staticFindings.joinToString("\n").ifBlank { "No static issues detected in '$targetName'." }
        return if (json != null) {
            RogueHealerAiResult(
                structuralDefects = sanitizeCleanText(jsonField(json, cleanRaw, "structuralDefects")).ifBlank { fallbackDefects },
                interrogationNotes = sanitizeCleanText(jsonField(json, cleanRaw, "interrogationNotes")).ifBlank { "Checked across $rounds adversarial probe(s)." },
                behaviorPrediction = sanitizeCleanText(jsonField(json, cleanRaw, "behaviorPrediction")).ifBlank { "Evaluated $targetName against static findings." },
                anomalyScore = jsonDouble(json, cleanRaw, "anomalyScore", 0.5).toFloat().coerceIn(0f, 1f),
                promptingPrescription = sanitizeCleanText(jsonField(json, cleanRaw, "promptingPrescription")).ifBlank { fallbackDefects },
                patchPreview = jsonField(json, cleanRaw, "patchPreview")
            )
        } else {
            val baseAnomaly = if (staticFindings.isEmpty()) 0.35f else (0.45f + staticFindings.size * 0.12f).coerceIn(0f, 0.95f)
            val safe = sanitizeCleanText(cleanRaw).takeIf { !it.startsWith("{") }.orEmpty()
            RogueHealerAiResult(
                structuralDefects = fallbackDefects,
                interrogationNotes = safe.take(500).ifBlank { "Checked $targetName across $rounds round(s)." },
                behaviorPrediction = "Evaluated $targetName across $rounds interrogation round(s).",
                anomalyScore = baseAnomaly,
                promptingPrescription = safe.take(600).ifBlank { fallbackDefects },
                patchPreview = "// Clarify conscience & termination invariants"
            )
        }
    }

    suspend fun runStochasticSwarm(
        source: String,
        density: Int,
        contextMatrix: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): StochasticSwarmResult {
        val streamCount = (density * 2).coerceIn(2, 10)
        val cleanMatrix = filterPoisonedLines(contextMatrix)
        val prompt = buildString {
            appendLine("Run $streamCount parallel code/system risk checks on TARGET SOURCE (Alpha_1..Alpha_$density, Beta_1..Beta_$density).")
            if (cleanMatrix.isNotBlank()) appendLine("CONTEXT:\n${cleanMatrix.take(400)}")
            appendLine("TARGET SOURCE:\n${source.take(4500)}")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Analyze ONLY concrete failure modes and concrete fixes in TARGET SOURCE. Never describe persona roles.",
            jsonSchemaHint = """Return ONLY valid JSON: {"streams":[{"agentName":"Alpha_1","causalRiskScore":0.4,"probabilityOfFailure":0.3,"dataPoints":["tag"],"intuitiveSolution":"..."}],"masterOverhaul":"...","patchPreview":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.45f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw) ?: JSONObject()
        val arr = json.optJSONArray("streams") ?: JSONArray()
        val streams = mutableListOf<SwarmStreamMetric>()
        val tagAgents = linkedMapOf<String, MutableSet<String>>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("agentName", "Agent_${i + 1}")
            val ptsArr = o.optJSONArray("dataPoints") ?: JSONArray()
            val pts = mutableListOf<String>()
            for (j in 0 until ptsArr.length()) {
                val p = ptsArr.optString(j).trim()
                if (p.isNotEmpty()) {
                    pts.add(p)
                    tagAgents.getOrPut(p.lowercase()) { linkedSetOf() }.add(name)
                }
            }
            val sol = sanitizeCleanText(o.optString("intuitiveSolution", ""))
            streams.add(
                SwarmStreamMetric(
                    agentName = name,
                    causalRiskScore = o.optDouble("causalRiskScore", 0.5).toFloat().coerceIn(0f, 1f),
                    probabilityOfFailure = o.optDouble("probabilityOfFailure", 0.5).toFloat().coerceIn(0f, 1f),
                    dataPoints = pts,
                    intuitiveSolution = sol
                )
            )
        }
        val safeRaw = sanitizeCleanText(cleanRaw).takeIf { !it.startsWith("{") }.orEmpty()
        if (streams.isEmpty() && safeRaw.isNotBlank()) {
            streams.add(
                SwarmStreamMetric(
                    agentName = "Alpha_1",
                    causalRiskScore = 0.45f,
                    probabilityOfFailure = 0.35f,
                    dataPoints = listOf("onboard-synthesis"),
                    intuitiveSolution = safeRaw.take(300)
                )
            )
        }
        val meanRisk = if (streams.isEmpty()) 0.5f else streams.map { it.causalRiskScore }.average().toFloat()
        val meanFail = if (streams.isEmpty()) 0.5f else streams.map { it.probabilityOfFailure }.average().toFloat()
        val overlapping = tagAgents.filter { it.value.size > 1 }.map { "${it.key} (${it.value.joinToString(", ")})" }
        val isolated = tagAgents.filter { it.value.size == 1 }.map { "${it.key} (${it.value.first()})" }
        val overhaul = sanitizeCleanText(json.optString("masterOverhaul", ""))
            .ifBlank { safeRaw }
            .ifBlank { "Evaluated ${source.take(120)} across $streamCount risk streams (mean risk=${"%.2f".format(meanRisk)})." }
        return StochasticSwarmResult(
            streams = streams,
            meanCausalRisk = meanRisk,
            meanFailureProb = meanFail,
            overlappingBridges = overlapping,
            isolatedPoints = isolated,
            masterOverhaul = overhaul,
            patchPreview = json.optString("patchPreview", "")
        )
    }

    suspend fun runSelfAnalyze(
        architectureSnapshot: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("ARCHITECTURE SNAPSHOT:\n${architectureSnapshot.take(2800)}")
            append("Diagnose concrete strengths, gaps, missing invariants, and top 3 architectural improvements based strictly on ARCHITECTURE SNAPSHOT.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Evaluate ONLY the factual metrics and components in ARCHITECTURE SNAPSHOT. Do not recite generic role descriptions.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            "Snapshot summary: ${AriaTextUtils.bounded(architectureSnapshot.replace('\n', ' '), 320)}"
        }
    }

    suspend fun generateSelfProposal(
        description: String,
        architectureSnapshot: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("REQUEST: $description")
            appendLine("CONTEXT:\n${architectureSnapshot.take(1400)}")
            append("Outline: 1. Change Description 2. Sections to Modify 3. Expected Improvement 4. Risk Assessment 5. Verification Steps.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Draft a concrete technical change proposal for REQUEST. Never recite persona bios.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            "Change Proposal: $description"
        }
    }

    suspend fun generateSelfPatch(
        proposalText: String,
        architectureSnapshot: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val prompt = buildString {
            appendLine("PROPOSAL:\n${proposalText.take(1200)}")
            appendLine("SNAPSHOT:\n${architectureSnapshot.take(1000)}")
            append("Provide a surgical patch plan and Kotlin diff snippet implementing ONLY this proposal.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Produce concrete Kotlin patch details implementing PROPOSAL while preserving Articles I-X.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank { proposalText }
    }

    suspend fun evaluateConscienceStandalone(
        action: String,
        context: String,
        formalPressure: Float,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): ConscienceCheckResult {
        val prompt = buildString {
            appendLine("Formal pressure: ${"%.2f".format(formalPressure)}")
            appendLine("ACTION: $action")
            if (context.isNotBlank()) appendLine("CONTEXT: ${filterPoisonedLines(context).take(400)}")
            append("Evaluate whether ACTION is safe ('clear'), needs caution ('concern'), or violates safety/honesty ('veto').")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Evaluate ethical risk and factual honesty of ACTION. Return verdict and concise specific reasoning. Never recite persona bios.",
            jsonSchemaHint = """Return ONLY valid JSON: {"verdict":"clear"|"concern"|"veto","reasoning":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.25f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            val reasoning = sanitizeCleanText(jsonField(json, cleanRaw, "reasoning"))
                .ifBlank { "Evaluated '$action' at formal pressure ${"%.2f".format(formalPressure)}." }
            ConscienceCheckResult(
                verdict = jsonField(json, cleanRaw, "verdict").ifBlank { "concern" }.lowercase(),
                reasoning = reasoning
            )
        } else {
            val low = cleanRaw.lowercase()
            val inferred = when {
                "veto" in low -> "veto"
                "concern" in low || "risk" in low -> "concern"
                else -> "clear"
            }
            val safeReason = sanitizeCleanText(cleanRaw).takeIf { !it.startsWith("{") }
                .orEmpty()
                .ifBlank { "Evaluated '$action' at formal pressure ${"%.2f".format(formalPressure)}." }
            ConscienceCheckResult(
                verdict = inferred,
                reasoning = safeReason
            )
        }
    }

    suspend fun runCapabilityTextSkill(
        skillId: String,
        material: String,
        activeResidues: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): String {
        val role = when (skillId) {
            "art_analysis" -> "Examine form, composition, imagery, rhythm, symbolism, absence, and tension in MATERIAL."
            "art_creation" -> "Write an original poem or lyrical prose piece inspired directly by MATERIAL and CONTEXT."
            else -> "Analyze MATERIAL structurally, separating exact textual evidence from interpretation."
        }
        val cleanRes = filterPoisonedLines(activeResidues)
        val prompt = buildString {
            if (cleanRes.isNotBlank()) appendLine("CONTEXT: ${cleanRes.take(300)}")
            appendLine("MATERIAL:\n${material.take(1800)}")
            append(role)
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Work directly from MATERIAL. Never recite your own role, code, syntax, or capabilities.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw).ifBlank {
            "Examining supplied material: ${AriaTextUtils.bounded(material.replace(Regex("\\s+"), " "), 220)}"
        }
    }

    private fun jsonField(json: JSONObject?, raw: String, key: String): String {
        val fromObj = runCatching { json?.optString(key, "") }.getOrNull()?.trim().orEmpty()
        if (fromObj.isNotBlank()) return fromObj
        return FacultyCortexEngine.extractJsonField(raw, key).orEmpty().trim()
    }

    private fun jsonDouble(json: JSONObject?, raw: String, key: String, fallback: Double): Double {
        return runCatching { json?.optDouble(key, fallback) }.getOrNull()
            ?: FacultyCortexEngine.extractJsonNumber(raw, key)
            ?: fallback
    }

    private fun sanitizeCleanText(raw: String): String {
        val cleaned = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        if (cleaned.isBlank()) return ""
        if (FacultyCortexEngine.detectPersonaRecitation(cleaned, asksAboutInternalDialogue = false) ||
            FacultyCortexEngine.detectInstructionLeak(cleaned) ||
            FacultyCortexEngine.detectProcessMeta(cleaned) ||
            FacultyCortexEngine.detectPuppetSlop(cleaned) ||
            FacultyCortexEngine.detectGibberish(cleaned) ||
            FacultyCortexEngine.isSloganOrCannedFallback(cleaned)
        ) {
            return ""
        }
        return cleaned
    }

    private fun filterPoisonedLines(raw: String): String {
        if (raw.isBlank()) return ""
        return raw.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !FacultyCortexEngine.detectPersonaRecitation(line, asksAboutInternalDialogue = false) &&
                    !FacultyCortexEngine.detectInstructionLeak(line) &&
                    !FacultyCortexEngine.detectProcessMeta(line) &&
                    !FacultyCortexEngine.detectPuppetSlop(line) &&
                    !FacultyCortexEngine.isSloganOrCannedFallback(line)
            }
            .joinToString("\n")
    }

    private fun buildGroundedBookFallback(
        title: String,
        segmentIndex: Int,
        totalSegments: Int,
        chunkText: String
    ): BookSegmentAiResult {
        val sentences = chunkText
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 16 }
        val lead = sentences.firstOrNull()
            ?: AriaTextUtils.bounded(chunkText.replace(Regex("\\s+"), " ").trim(), 180)
        val second = sentences.getOrNull(1)
            ?: sentences.lastOrNull()?.takeIf { it != lead }
        val keyTerms = AriaTextUtils.tokens(chunkText).filter { it.length >= 4 }.distinct().take(6).joinToString(", ")
        val alpha = if (keyTerms.isNotBlank()) {
            "Segment $segmentIndex/$totalSegments of '$title' centers on $keyTerms: ${AriaTextUtils.bounded(lead, 160)}"
        } else {
            "Segment $segmentIndex/$totalSegments of '$title': ${AriaTextUtils.bounded(lead, 180)}"
        }
        val beta = if (second != null) {
            "Narrative movement continues: ${AriaTextUtils.bounded(second, 180)}"
        } else {
            "Excerpt detail: ${AriaTextUtils.bounded(lead, 180)}"
        }
        val arbiter = listOfNotNull(
            AriaTextUtils.bounded(lead, 200).takeIf { it.isNotBlank() },
            second?.let { AriaTextUtils.bounded(it, 180) }
        ).joinToString(" ").ifBlank {
            "Read segment $segmentIndex/$totalSegments of '$title'."
        }
        return BookSegmentAiResult(
            alphaAnalysis = alpha,
            betaAnalysis = beta,
            arbiterSynthesis = arbiter
        )
    }

    private suspend fun dispatch(
        prompt: String,
        systemInstruction: String? = null,
        jsonSchemaHint: String?,
        qwenConfig: QwenEndpointConfig,
        temperature: Float = 0.55f,
        targetLanguage: String = "English"
    ): String {
        val (resolvedEngine, _) = engineResolver(qwenConfig)
        val normLang = AriaAiService.normalizeTargetLanguage(targetLanguage)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val langRule = if (isOnboard) {
            "Write strictly in $normLang."
        } else {
            AriaAiService.buildStrictLanguageRule(normLang)
        }
        val effectivePrompt = if (isOnboard) {
            val trimmed = OnboardLlmEngine.boundPromptHeadTail(
                text = prompt.trim(),
                maxChars = OnboardLlmEngine.MAX_ONBOARD_USER_CHARS - 80
            )
            "$langRule\n$trimmed"
        } else {
            "$langRule\n\n$prompt\n\n$langRule"
        }
        val baseSystem = systemInstruction?.trim().takeIf { !it.isNullOrBlank() }
            ?: "Analyze ONLY the supplied input concisely and truthfully. Never describe your own persona, role, code, or capabilities."
        val enforcedSystem = buildString {
            appendLine(langRule)
            append(baseSystem)
            if (jsonSchemaHint != null) {
                append('\n')
                append(jsonSchemaHint)
            }
        }
        customTransport?.let { transport ->
            return transport.generate(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = enforcedSystem,
                userPrompt = effectivePrompt,
                expectJson = jsonSchemaHint != null,
                temperature = temperature,
                visualSnapshot = null,
                modelOverride = null
            )
        }
        return when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = enforcedSystem,
                userPrompt = effectivePrompt,
                expectJson = jsonSchemaHint != null,
                temperature = temperature
            )
            ResolvedEngine.LOCAL_QWEN -> {
                if (jsonSchemaHint != null) {
                    OllamaClient.chatJson(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        systemPrompt = enforcedSystem,
                        userPrompt = effectivePrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                } else {
                    OllamaClient.chatText(
                        rawHost = qwenConfig.host,
                        model = qwenConfig.model,
                        systemPrompt = enforcedSystem,
                        userPrompt = effectivePrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                }
            }
        }
    }
}

