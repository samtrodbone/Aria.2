package com.example.ai

import com.example.aria.AriaTextUtils
import com.example.aria.FacultyCortexEngine
import org.json.JSONArray
import org.json.JSONObject

data class BookSegmentAiResult(
    val alphaAnalysis: String,
    val betaAnalysis: String,
    val arbiterSynthesis: String,
    val charactersMentioned: String = "",
    val storyBeat: String = "",
    val literaryCraftNote: String = ""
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
        val cleanPrior = filterPoisonedLines(priorNotesSummary)
        val prompt = buildString {
            appendLine("BOOK: $title — SEGMENT $segmentIndex/$totalSegments")
            if (cleanPrior.isNotBlank()) {
                appendLine("PERSISTENT BOOK MEMORY SO FAR:\n${cleanPrior.take(700)}")
            }
            appendLine("EXCERPT:\n${chunkText.take(1250)}")
            append(
                "Analyze EXCERPT specifically: name the characters and what they do/want, trace plot events and continuity with prior segments, and examine POV, imagery, dialogue tension, and tone. Never write generic clichés."
            )
        }
        // Keep system prompt compact (< 560 chars) so OnboardLlmEngine never truncates instructions mid-sentence
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Analyze EXCERPT as literature. " +
                "alphaAnalysis: named characters, actions, POV, plot & continuity (2 sentences). " +
                "betaAnalysis: imagery, diction, dialogue tension, motif & tone (2 sentences). " +
                "arbiterSynthesis: cohesive 2-3 sentence literary synopsis uniting plot and meaning. " +
                "characters: comma-separated character names. storyBeat: 1 plot sentence. " +
                "Never use generic clichés or describe your role/code.",
            jsonSchemaHint = """JSON only: {"alphaAnalysis":"...","betaAnalysis":"...","arbiterSynthesis":"...","characters":"...","storyBeat":"..."}""",
            qwenConfig = qwenConfig,
            temperature = 0.32f,
            targetLanguage = targetLanguage
        )
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        val grounded = buildGroundedBookFallback(title, segmentIndex, totalSegments, chunkText, cleanPrior)
        val alphaField = jsonField(json, cleanRaw, "alphaAnalysis")
        val betaField = jsonField(json, cleanRaw, "betaAnalysis")
        val arbiterField = jsonField(json, cleanRaw, "arbiterSynthesis")
        val charsField = jsonField(json, cleanRaw, "characters")
            .ifBlank { jsonField(json, cleanRaw, "charactersMentioned") }
        val beatField = jsonField(json, cleanRaw, "storyBeat")

        fun cleanBookNote(rawField: String): String =
            sanitizeCleanText(rawField).takeUnless { FacultyCortexEngine.detectBlanketBookMeta(it, chunkText) }.orEmpty()

        return if (json != null || alphaField.isNotBlank() || betaField.isNotBlank() || arbiterField.isNotBlank()) {
            val cleanedAlpha = cleanBookNote(alphaField)
            val cleanedBeta = cleanBookNote(betaField)
            val cleanedArbiter = cleanBookNote(arbiterField)
            val alpha = cleanedAlpha.ifBlank { grounded.alphaAnalysis }
            val beta = cleanedBeta.ifBlank { grounded.betaAnalysis }
            val chars = cleanBookNote(charsField)
                .takeIf { it.length in 2..120 && !it.contains("none", ignoreCase = true) }
                ?: grounded.charactersMentioned
            val beat = cleanBookNote(beatField).ifBlank { grounded.storyBeat }

            val hasLiveNotes = cleanedAlpha.isNotBlank() || cleanedBeta.isNotBlank()
            val stage1ArbiterCoherent = cleanedArbiter.isNotBlank() && isCoherentLiterarySynopsis(
                candidate = cleanedArbiter,
                alphaNote = alpha,
                betaNote = beta,
                characters = chars,
                sourceExcerpt = chunkText
            )
            val arbiter = when {
                stage1ArbiterCoherent -> cleanedArbiter
                hasLiveNotes -> {
                    val refined = synthesizeArbiterSynopsis(
                        title = title,
                        segmentIndex = segmentIndex,
                        totalSegments = totalSegments,
                        alphaNote = alpha,
                        betaNote = beta,
                        characters = chars,
                        storyBeat = beat,
                        priorSummary = cleanPrior,
                        chunkText = chunkText,
                        qwenConfig = qwenConfig,
                        targetLanguage = targetLanguage
                    )
                    if (refined.isNotBlank() && isCoherentLiterarySynopsis(refined, alpha, beta, chars, chunkText)) {
                        refined
                    } else {
                        composeCohesiveArbiterSynopsis(
                            title = title,
                            segmentIndex = segmentIndex,
                            totalSegments = totalSegments,
                            alphaNote = alpha,
                            betaNote = beta,
                            characters = chars,
                            storyBeat = beat,
                            sourceExcerpt = chunkText
                        )
                    }
                }
                else -> grounded.arbiterSynthesis
            }
            BookSegmentAiResult(
                alphaAnalysis = alpha,
                betaAnalysis = beta,
                arbiterSynthesis = arbiter,
                charactersMentioned = chars,
                storyBeat = beat,
                literaryCraftNote = beta
            )
        } else {
            val cleanProse = cleanBookNote(cleanRaw)
                .takeIf { !it.startsWith("{") && !it.startsWith("[") && it.length >= 24 }
            if (cleanProse != null && isCoherentLiterarySynopsis(cleanProse, grounded.alphaAnalysis, grounded.betaAnalysis, grounded.charactersMentioned, chunkText)) {
                BookSegmentAiResult(
                    alphaAnalysis = grounded.alphaAnalysis,
                    betaAnalysis = grounded.betaAnalysis,
                    arbiterSynthesis = cleanProse.take(900),
                    charactersMentioned = grounded.charactersMentioned,
                    storyBeat = grounded.storyBeat,
                    literaryCraftNote = grounded.literaryCraftNote
                )
            } else {
                grounded
            }
        }
    }

    private suspend fun synthesizeArbiterSynopsis(
        title: String,
        segmentIndex: Int,
        totalSegments: Int,
        alphaNote: String,
        betaNote: String,
        characters: String,
        storyBeat: String,
        priorSummary: String,
        chunkText: String,
        qwenConfig: QwenEndpointConfig,
        targetLanguage: String
    ): String {
        val prompt = buildString {
            appendLine("BOOK: $title — SEGMENT $segmentIndex/$totalSegments")
            if (characters.isNotBlank()) appendLine("CHARACTERS: $characters")
            if (priorSummary.isNotBlank()) appendLine("EARLIER: ${AriaTextUtils.bounded(priorSummary, 240)}")
            appendLine("PLOT & CHARACTER FACTS:\n${AriaTextUtils.bounded(alphaNote, 420)}")
            appendLine("LITERARY CRAFT:\n${AriaTextUtils.bounded(betaNote, 380)}")
            if (storyBeat.isNotBlank()) appendLine("KEY BEAT: ${AriaTextUtils.bounded(storyBeat, 160)}")
            append("Write ONE unified, fluid 2-4 sentence literary synopsis combining those plot facts and craft insights into clear, natural prose.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Act as a senior literary editor. Combine the supplied plot facts and craft notes for EXCERPT into a single crisp, coherent 2-4 sentence synopsis. Preserve exact character names, cause-and-effect, and clean grammar. Output plain prose only—no JSON, labels, bullets, clichés, or meta commentary.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            temperature = 0.28f,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw)
            .takeUnless {
                it.startsWith("{") ||
                    it.startsWith("[") ||
                    FacultyCortexEngine.detectBlanketBookMeta(it, chunkText)
            }
            .orEmpty()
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
            appendLine("READING MEMORY LEDGER:\n${cleanNotes.take(3600)}")
            append("Write a single coherent 3-4 sentence narrative synopsis covering the named characters, chronological events so far, central conflict, and recurring motifs.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Summarize ONLY the supplied reading memory for '$title' as fluid literary prose. Keep named characters, cause-and-effect, and key motifs. No labels, bullets, clichés, or role commentary.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            temperature = 0.28f,
            targetLanguage = targetLanguage
        )
        val cleaned = sanitizeCleanText(raw)
            .takeUnless { it.startsWith("{") || FacultyCortexEngine.detectBlanketBookMeta(it, cleanNotes) }
            .orEmpty()
        return if (cleaned.length >= 40 && !isTruncatedProse(cleaned)) {
            cleaned
        } else {
            buildLedgerSynopsisFallback(title, cleanNotes, maxChars = 420)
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
            appendLine("BOOK: $title ($processed/$total segments, ${if (earlyStop) "Early Stop" else "Complete"})")
            appendLine("READING MEMORY:\n${cleanNotes.take(5200)}")
            append("Write a cohesive 4-5 sentence whole-book literary synopsis integrating character arcs, central conflict, turning points, motifs, and overall meaning.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Synthesize ONLY the supplied reading memory for '$title' as crisp, coherent literary prose. Name characters, turning points, motifs, and thematic stakes. No labels, bullets, clichés, or role commentary.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            temperature = 0.28f,
            targetLanguage = targetLanguage
        )
        val cleaned = sanitizeCleanText(raw)
            .takeUnless { it.startsWith("{") || FacultyCortexEngine.detectBlanketBookMeta(it, cleanNotes) }
            .orEmpty()
        return if (cleaned.length >= 60 && !isTruncatedProse(cleaned)) {
            cleaned
        } else {
            buildLedgerSynopsisFallback(title, cleanNotes, maxChars = 560)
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
            append("Break down characters/speakers, concrete actions, narrative voice/POV, quoted imagery and diction, tension, and thematic ambiguities in this passage.")
        }
        val raw = dispatch(
            prompt = prompt,
            systemInstruction = "Analyze ONLY the supplied literary passage. Cite exact names, words, or moments from the passage; avoid generic meta-statements and never describe your own persona or capabilities.",
            jsonSchemaHint = null,
            qwenConfig = qwenConfig,
            targetLanguage = targetLanguage
        )
        return sanitizeCleanText(raw)
            .takeUnless { FacultyCortexEngine.detectBlanketBookMeta(it, text) }
            .orEmpty()
            .ifBlank {
                val fallback = buildGroundedBookFallback("Passage", 1, 1, text, "")
                "${fallback.alphaAnalysis} ${fallback.betaAnalysis}"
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
            FacultyCortexEngine.detectUnpromptedArchitectureLeak(cleaned, asksAboutInternalDialogue = false) ||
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
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(line, asksAboutInternalDialogue = false) &&
                    !FacultyCortexEngine.detectBlanketBookMeta(line) &&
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
        chunkText: String,
        priorNotesSummary: String = ""
    ): BookSegmentAiResult {
        val normalized = chunkText.replace(Regex("\\s+"), " ").trim()
        val sentences = normalized
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 12 }
        val lead = sentences.firstOrNull()
            ?: AriaTextUtils.bounded(normalized, 190)
        val second = sentences.getOrNull(1)
            ?: sentences.lastOrNull()?.takeIf { it != lead }

        val extractedChars = extractCharacterCandidates(normalized)
        val charDisplay = extractedChars.joinToString(", ")

        val low = normalized.lowercase()
        val povNote = when {
            Regex("\\b(i|my|me|mine|myself)\\b").containsMatchIn(low) &&
                !Regex("\"[^\"]*\\b(i|my|me)\\b[^\"]*\"").containsMatchIn(low) ->
                "1st-person narration"
            Regex("\\b(he|she|they|his|her|their)\\b").containsMatchIn(low) || extractedChars.isNotEmpty() ->
                "3rd-person narrative focus"
            else -> "direct descriptive perspective"
        }

        val quotedLine = Regex("[\"“]([^\"”]{8,90})[\"”]").find(normalized)?.groupValues?.getOrNull(1)?.trim()
        val tensionWords = listOf(
            "before", "until", "cut", "dark", "wait", "waited", "called", "warned", "fear", "afraid",
            "lost", "alone", "silent", "silence", "broken", "cold", "storm", "tide", "shadow", "urgent",
            "secret", "refused", "argued", "hurried", "watched", "watching", "turned", "crossed", "left"
        ).filter { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(low) }.distinct().take(4)

        val sensoryWords = listOf(
            "light", "lights", "dark", "harbor", "pier", "water", "rain", "wind", "fire", "glass",
            "lantern", "night", "dawn", "door", "window", "street", "room", "voice", "eyes", "hands",
            "sea", "train", "snow", "stone", "shadow", "sky", "ferry", "tide"
        ).filter { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(low) }.distinct().take(4)

        val continuityTag = priorNotesSummary.lines()
            .firstOrNull { it.startsWith("CHARACTERS SO FAR:", ignoreCase = true) || it.startsWith("STORY SO FAR:", ignoreCase = true) }
            ?.let { AriaTextUtils.bounded(it.substringAfter(":").trim(), 90) }
            ?.takeIf { it.isNotBlank() }

        val alpha = buildString {
            append("Segment $segmentIndex/$totalSegments of '$title' ($povNote)")
            if (charDisplay.isNotBlank()) {
                append(" centers on $charDisplay")
            }
            append(": ${AriaTextUtils.bounded(lead, 190)}")
            if (second != null) {
                append(" Then: ${AriaTextUtils.bounded(second, 150)}")
            }
            if (continuityTag != null) {
                append(" Continuity: links to $continuityTag.")
            }
        }.trim()

        val beta = buildString {
            when {
                quotedLine != null ->
                    append("Dialogue voice breaks in (\"${AriaTextUtils.bounded(quotedLine, 70)}\"), sharpening character intent.")
                sensoryWords.isNotEmpty() ->
                    append("Sensory grounding in ${sensoryWords.joinToString(", ")} establishes atmosphere and physical stakes.")
                else ->
                    append("Concrete phrasing keeps focus anchored on immediate movement and consequence.")
            }
            if (tensionWords.isNotEmpty()) {
                append(" Narrative tension turns on ${tensionWords.joinToString(", ")}—creating pressure beneath the scene's surface.")
            } else if (second != null) {
                append(" Pacing shifts from the opening image toward ${AriaTextUtils.bounded(second, 110)}.")
            }
        }.trim()

        val arbiter = buildString {
            if (charDisplay.isNotBlank()) {
                append("In Segment $segmentIndex/$totalSegments of '$title' ($povNote), $charDisplay drive the scene: ${ensureTerminalPeriod(AriaTextUtils.bounded(lead, 190))}")
            } else {
                append("Segment $segmentIndex/$totalSegments of '$title' opens directly: ${ensureTerminalPeriod(AriaTextUtils.bounded(lead, 190))}")
            }
            if (second != null) {
                append(" ${ensureTerminalPeriod(AriaTextUtils.bounded(second, 165))}")
            }
            if (quotedLine != null) {
                append(" Spoken dialogue (\"${AriaTextUtils.bounded(quotedLine, 68)}\") brings the moment's underlying tension into the open.")
            } else if (sensoryWords.isNotEmpty() && tensionWords.isNotEmpty()) {
                append(" Details like ${sensoryWords.take(2).joinToString(" and ")} anchor the atmosphere while ${tensionWords.take(2).joinToString(" and ")} signal what is at stake.")
            } else if (sensoryWords.isNotEmpty()) {
                append(" Grounded imagery (${sensoryWords.take(3).joinToString(", ")}) carries the emotional mood of the passage.")
            }
        }.trim()

        val beat = buildString {
            if (charDisplay.isNotBlank()) append("[$charDisplay] ")
            append(AriaTextUtils.bounded(lead, 140))
        }.trim()

        return BookSegmentAiResult(
            alphaAnalysis = alpha,
            betaAnalysis = beta,
            arbiterSynthesis = arbiter,
            charactersMentioned = charDisplay,
            storyBeat = beat,
            literaryCraftNote = beta
        )
    }

    private fun ensureTerminalPeriod(text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        return if (clean.last() in ".!?\"”'") clean else "$clean."
    }

    private fun isTruncatedProse(text: String): Boolean {
        val clean = text.trim()
        if (clean.length < 24) return true
        val lastChar = clean.last()
        return lastChar !in ".!?\"”')" && clean.length >= 60
    }

    internal fun isCoherentLiterarySynopsis(
        candidate: String,
        alphaNote: String,
        betaNote: String,
        characters: String,
        sourceExcerpt: String
    ): Boolean {
        val clean = candidate.trim()
        if (clean.length < 45) return false
        if (clean.startsWith("{") || clean.startsWith("[")) return false
        if (Regex("\\b(alphaAnalysis|betaAnalysis|arbiterSynthesis|storyBeat)\\b").containsMatchIn(clean)) return false
        if (FacultyCortexEngine.detectBlanketBookMeta(clean, sourceExcerpt)) return false
        if (FacultyCortexEngine.detectPersonaRecitation(clean, false)) return false
        if (FacultyCortexEngine.detectUnpromptedArchitectureLeak(clean, false)) return false
        if (FacultyCortexEngine.detectProcessMeta(clean)) return false
        if (FacultyCortexEngine.detectGibberish(clean)) return false
        if (isTruncatedProse(clean)) return false

        // Reject duplicate sentences inside the synopsis itself
        val sentences = clean.split(Regex("(?<=[.!?])\\s+"))
            .map { AriaTextUtils.fuzzy(it) }
            .filter { it.length >= 16 }
        if (sentences.size >= 2 && sentences.distinct().size < sentences.size) return false

        // Reject severely stunted synopses when Alpha & Beta carry rich substance
        val minSubstantiveVoice = minOf(alphaNote.trim().length, betaNote.trim().length)
        if (minSubstantiveVoice >= 120 && clean.length < (minSubstantiveVoice * 0.48f).toInt().coerceAtLeast(75)) {
            return false
        }

        // Preserve character grounding: if named characters exist, Arbiter should name at least one
        val charNames = characters.split(",", ";")
            .map { it.trim() }
            .filter { it.length >= 3 && !it.equals("none", ignoreCase = true) }
        if (charNames.isNotEmpty()) {
            val low = clean.lowercase()
            val mentionsAnyChar = charNames.any { full ->
                full.lowercase().split(" ").filter { it.length >= 3 }.any { part -> part in low }
            }
            if (!mentionsAnyChar) return false
        }

        // Ensure Arbiter actually synthesizes from Alpha/Beta/excerpt rather than drifting
        val refTokens = AriaTextUtils.tokens("$alphaNote $betaNote $sourceExcerpt")
            .filter { it.length >= 4 }
            .toSet()
        val synTokens = AriaTextUtils.tokens(clean).filter { it.length >= 4 }.toSet()
        if (refTokens.size >= 6 && synTokens.intersect(refTokens).size < 2) return false

        return true
    }

    internal fun composeCohesiveArbiterSynopsis(
        title: String,
        segmentIndex: Int,
        totalSegments: Int,
        alphaNote: String,
        betaNote: String,
        characters: String,
        storyBeat: String,
        sourceExcerpt: String
    ): String {
        val alphaSentences = alphaNote.trim()
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim().replace(Regex("^(?:ALPHA|Plot|Continuity)\\s*:\\s*", RegexOption.IGNORE_CASE), "") }
            .filter { it.length >= 16 && !FacultyCortexEngine.detectBlanketBookMeta(it, sourceExcerpt) }
        val betaSentences = betaNote.trim()
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim().replace(Regex("^(?:BETA|Craft)\\s*:\\s*", RegexOption.IGNORE_CASE), "") }
            .filter { it.length >= 16 && !FacultyCortexEngine.detectBlanketBookMeta(it, sourceExcerpt) }

        val picked = mutableListOf<String>()
        val seenFuzzy = mutableSetOf<String>()
        fun addUnique(raw: String) {
            val norm = AriaTextUtils.fuzzy(raw)
            if (norm.length >= 14 && seenFuzzy.add(norm)) {
                picked.add(ensureTerminalPeriod(raw))
            }
        }

        alphaSentences.firstOrNull()?.let { addUnique(it) }
        betaSentences.firstOrNull()?.let { addUnique(it) }
        if (picked.size < 2 && storyBeat.isNotBlank()) addUnique(storyBeat)
        if (picked.size < 3 && alphaSentences.size >= 2) addUnique(alphaSentences[1])
        if (picked.size < 3 && betaSentences.size >= 2) addUnique(betaSentences[1])

        return if (picked.isNotEmpty()) {
            picked.joinToString(" ")
        } else {
            buildGroundedBookFallback(title, segmentIndex, totalSegments, sourceExcerpt, "").arbiterSynthesis
        }
    }

    private fun buildLedgerSynopsisFallback(title: String, cleanNotes: String, maxChars: Int): String {
        val lines = cleanNotes.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val charsLine = lines.firstOrNull { it.startsWith("CHARACTERS:", ignoreCase = true) }
            ?.substringAfter(":")?.trim().orEmpty()
        val segBeats = lines.filter { it.startsWith("SEGMENT ", ignoreCase = true) || it.startsWith("Seg ", ignoreCase = true) }
            .map { line ->
                line.replace(Regex("^SEGMENT\\s+\\d+/\\d+[^:]*:\\s*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("^Seg\\s+\\d+(?:/\\d+)?\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                    .substringBefore(" | Craft:")
                    .trim()
            }
            .filter { it.length >= 12 }
            .distinct()
        return buildString {
            if (charsLine.isNotBlank()) {
                append("Across '$title', the key figures are $charsLine. ")
            }
            if (segBeats.isNotEmpty()) {
                append(segBeats.takeLast(4).joinToString(" ") { ensureTerminalPeriod(it) })
            } else {
                append(AriaTextUtils.bounded(cleanNotes.replace('\n', ' '), maxChars))
            }
        }.trim().let { AriaTextUtils.bounded(it, maxChars) }
    }

    companion object {
        private val NON_CHARACTER_PROPER_WORDS = setOf(
            "the", "and", "but", "for", "nor", "yet", "so", "in", "on", "at", "by", "with", "from",
            "to", "of", "as", "into", "before", "after", "while", "when", "where", "then", "there",
            "here", "this", "that", "these", "those", "he", "she", "they", "his", "her", "their",
            "him", "them", "it", "its", "we", "you", "your", "our", "chapter", "segment", "book",
            "part", "section", "untitled", "passage", "monday", "tuesday", "wednesday", "thursday",
            "friday", "saturday", "sunday", "january", "february", "march", "april", "may", "june",
            "july", "august", "september", "october", "november", "december", "english", "spanish"
        )

        fun extractCharacterCandidates(text: String): List<String> {
            val clean = text.trim()
            if (clean.isEmpty()) return emptyList()
            val counts = linkedMapOf<String, Int>()
            val afterAction = Regex("\\b([A-Z][a-z]{2,18}(?:\\s+[A-Z][a-z]{2,18})?)\\s+(?:said|asked|replied|stood|walked|looked|watched|called|turned|felt|thought|knew|told|whispered|ran|sat|entered|opened|held|carried|wrote|swung|pulled|checked|gripped|grabbed|found|saw|heard|left|unlocked|closed)\\b")
            for (m in afterAction.findAll(clean)) {
                val cand = m.groupValues[1].trim()
                if (cand.lowercase() !in NON_CHARACTER_PROPER_WORDS) {
                    counts[cand] = (counts[cand] ?: 0) + 3
                }
            }
            val twoWord = Regex("\\b([A-Z][a-z]{2,18}\\s+[A-Z][a-z]{2,18})\\b")
            for (m in twoWord.findAll(clean)) {
                val cand = m.groupValues[1].trim()
                val firstWord = cand.substringBefore(' ').lowercase()
                if (firstWord !in NON_CHARACTER_PROPER_WORDS) {
                    counts[cand] = (counts[cand] ?: 0) + 2
                }
            }
            val capitalized = Regex("\\b([A-Z][a-z]{2,18})\\b")
            for (m in capitalized.findAll(clean)) {
                val cand = m.groupValues[1].trim()
                val low = cand.lowercase()
                if (low !in NON_CHARACTER_PROPER_WORDS && counts.keys.none { it.contains(cand) && it != cand }) {
                    // Boost mid-sentence capitalized names; still allow sentence-initial repeated names or opening character subjects
                    val idx = m.range.first
                    val isSentenceStart = idx == 0 || clean.substring((idx - 2).coerceAtLeast(0), idx).any { it in ".!?\n" }
                    counts[cand] = (counts[cand] ?: 0) + if (isSentenceStart) 1 else 2
                }
            }
            return counts.entries
                .filter { it.value >= 2 || (counts.size <= 3 && it.value >= 1) }
                .sortedByDescending { it.value }
                .map { it.key }
                .take(6)
        }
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

