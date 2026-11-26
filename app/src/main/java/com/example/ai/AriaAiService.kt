package com.example.ai

import android.graphics.Bitmap
import com.example.aria.AriaIdentityCore
import com.example.aria.AriaTextUtils
import com.example.aria.CognitiveFaculty
import com.example.aria.FacultyCortexEngine
import com.example.aria.LoopBackEvaluation
import com.example.aria.PreLanguagePacket
import com.example.data.VisionOperatingMode
import com.example.sensors.OnDeviceVisionSensor
import com.example.sensors.OnDeviceVisualPercept
import java.io.File

data class RecognizedObjectItem(
    val label: String,
    val category: String,
    val confidence: Float,
    val positionHint: String,
    val boxYMin: Float? = null,
    val boxXMin: Float? = null,
    val boxYMax: Float? = null,
    val boxXMax: Float? = null
)

data class VisionAnalysisResult(
    val objects: List<RecognizedObjectItem>,
    val detectedOriginalText: String,
    val translatedText: String,
    val sourceLanguage: String,
    val sceneSummary: String,
    val ariaObservation: String,
    val spokenPhrase: String,
    val emotionalValence: Float,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

data class BicameralResult(
    val alphaVoice: String,
    val betaVoice: String,
    val alphaCross: String,
    val betaCross: String,
    val arbiterReply: String,
    val harmonyScore: Float,
    val conscienceVerdict: String,
    val conscienceReasoning: String,
    val spokenSummary: String,
    val residueCandidate: String,
    val emotionalValence: Float,
    val backendUsed: String = "Onboard (LiteRT-LM)",
    val prePipe: PreLanguagePacket? = null,
    val loopBack: LoopBackEvaluation? = null
)

data class SpokenAssistResult(
    val detectedSourceLanguage: String,
    val translatedText: String,
    val alphaNote: String,
    val betaNote: String,
    val arbiterReply: String,
    val spokenResponse: String,
    val emotionalValence: Float,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

data class DreamResult(
    val dreamText: String,
    val insight: String?,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

data class AestheticResult(
    val text: String,
    val backendUsed: String = "Onboard (LiteRT-LM)"
)

class AriaAiService {

    suspend fun analyzeVisionFrame(
        bitmap: Bitmap,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        allowSensorOnlyFallback: Boolean = false
    ): VisionAnalysisResult {
        val modePrompt = when (mode) {
            VisionOperatingMode.AWARENESS ->
                "Observe continuously as ARIA: recognize key objects, extract & translate any visible text into $targetLanguage, and note changes."
            VisionOperatingMode.OBJECT_RECOGNITION ->
                "Focus on accurate object recognition with spatial positions, categories, and confidence scores; note text if visible."
            VisionOperatingMode.REALTIME_TRANSLATION ->
                "Focus on extracting ALL visible text from signs, screens, labels, or documents and translating accurately into $targetLanguage."
            VisionOperatingMode.DUAL_LIVE ->
                "Perform simultaneous real-time object recognition AND real-time OCR translation into $targetLanguage."
        }
        val langRule = buildStrictLanguageRule(targetLanguage, includeOcrCaveat = true)
        val prompt = buildString {
            appendLine("You are ARIA's continuous visual-linguistic cortex.")
            appendLine("Target output and translation language: ${normalizeTargetLanguage(targetLanguage)}")
            appendLine(langRule)
            appendLine("Task: $modePrompt")
            if (awarenessContext.isNotBlank()) {
                appendLine("Context: ${awarenessContext.take(260)}")
            }
            appendLine("Identify up to 5 prominent objects with concise labels. Keep OCR and descriptions brief. Return valid JSON matching schema.")
        }

        val visionSchemaHint = """
            $langRule
            Return ONLY a valid JSON object with keys:
            objects (array of {label, category, confidence 0..1, positionHint, boxYMin 0..1000, boxXMin 0..1000, boxYMax 0..1000, boxXMax 0..1000}),
            detectedOriginalText (string), translatedText (string), sourceLanguage (string),
            sceneSummary (string), ariaObservation (string), spokenPhrase (string), emotionalValence (number -1..1).
        """.trimIndent()

        val engineResult = runCatching { OllamaClient.resolveEngine(qwenConfig) }
        if (engineResult.isFailure) {
            if (allowSensorOnlyFallback) {
                val percept = OnDeviceVisionSensor.perceive(bitmap)
                return VisionAnalysisResult(
                    objects = percept.objects,
                    detectedOriginalText = percept.detectedText,
                    translatedText = percept.detectedText,
                    sourceLanguage = if (percept.detectedText.isNotBlank()) "Detected (OCR)" else "None",
                    sceneSummary = percept.sceneBrief,
                    ariaObservation = "ML Kit On-Device active · Tap Setup AI in Studio for Qwen cognition.",
                    spokenPhrase = "",
                    emotionalValence = 0.05f,
                    backendUsed = "ML Kit On-Device (Cognition Standby)"
                )
            }
            throw engineResult.exceptionOrNull()!!
        }

        val (resolvedEngine, baseBackend) = engineResult.getOrThrow()
        if (resolvedEngine == ResolvedEngine.ONBOARD) {
            val percept = OnDeviceVisionSensor.perceive(bitmap)
            return analyzeVisionWithOnboardCognition(
                percept = percept,
                mode = mode,
                targetLanguage = targetLanguage,
                awarenessContext = awarenessContext,
                qwenConfig = qwenConfig,
                onboardEngine = checkNotNull(qwenConfig.onboardEngine),
                backendUsed = "$baseBackend + ML Kit",
                langRule = langRule
            )
        }

        val raw = OllamaClient.chatVisionJson(
            rawHost = qwenConfig.host,
            model = qwenConfig.model,
            bitmap = bitmap,
            systemPrompt = visionSchemaHint,
            userPrompt = prompt,
            protocol = qwenConfig.protocol
        )
        val usedBackend = qwenConfig.localQwenDisplayName()

        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw) ?: return VisionAnalysisResult(
            objects = emptyList(),
            detectedOriginalText = "",
            translatedText = "",
            sourceLanguage = "None",
            sceneSummary = cleanRaw.take(180),
            ariaObservation = cleanRaw.take(160),
            spokenPhrase = cleanRaw.take(110),
            emotionalValence = 0f,
            backendUsed = usedBackend
        )
        val arr = json.optJSONArray("objects")
        val items = mutableListOf<RecognizedObjectItem>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val yMin = if (obj.has("boxYMin")) (obj.optDouble("boxYMin", -1.0) / 1000.0).toFloat() else -1f
                val xMin = if (obj.has("boxXMin")) (obj.optDouble("boxXMin", -1.0) / 1000.0).toFloat() else -1f
                val yMax = if (obj.has("boxYMax")) (obj.optDouble("boxYMax", -1.0) / 1000.0).toFloat() else -1f
                val xMax = if (obj.has("boxXMax")) (obj.optDouble("boxXMax", -1.0) / 1000.0).toFloat() else -1f
                val hasValidBox = yMin in 0f..1f && xMin in 0f..1f && yMax in 0f..1f && xMax in 0f..1f && yMax > yMin && xMax > xMin
                items.add(
                    RecognizedObjectItem(
                        label = obj.optString("label", "Object"),
                        category = obj.optString("category", "General"),
                        confidence = obj.optDouble("confidence", 0.75).toFloat().coerceIn(0f, 1f),
                        positionHint = obj.optString("positionHint", "center"),
                        boxYMin = if (hasValidBox) yMin else null,
                        boxXMin = if (hasValidBox) xMin else null,
                        boxYMax = if (hasValidBox) yMax else null,
                        boxXMax = if (hasValidBox) xMax else null
                    )
                )
            }
        }
        return VisionAnalysisResult(
            objects = items,
            detectedOriginalText = json.optString("detectedOriginalText", ""),
            translatedText = json.optString("translatedText", ""),
            sourceLanguage = json.optString("sourceLanguage", "None"),
            sceneSummary = json.optString("sceneSummary", ""),
            ariaObservation = json.optString("ariaObservation", ""),
            spokenPhrase = json.optString("spokenPhrase", ""),
            emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
            backendUsed = usedBackend
        )
    }

    private suspend fun analyzeVisionWithOnboardCognition(
        percept: OnDeviceVisualPercept,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig,
        onboardEngine: OnboardLlmEngine,
        backendUsed: String,
        langRule: String
    ): VisionAnalysisResult {
        val lang = normalizeTargetLanguage(targetLanguage)
        val onboardHints = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = "${mode.label} ${percept.sceneBrief} ${percept.detectedText}",
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Vision"
            ).toOnboardSystemHints()
        } else {
            ""
        }
        val systemPrompt = buildString {
            appendLine("You are ARIA interpreting camera detections and OCR in $lang.")
            appendLine("Never repeat prompt rules, labels, or placeholders.")
            if (onboardHints.isNotBlank()) appendLine(onboardHints)
            append("Reply as JSON with short string keys: {\"translatedText\":\"translated visible text or none\",\"sourceLanguage\":\"language\",\"sceneSummary\":\"1 sentence summary\",\"ariaObservation\":\"1 sentence insight\",\"spokenPhrase\":\"brief spoken note\",\"emotionalValence\":0.1}")
        }
        val userPrompt = buildString {
            appendLine("Mode: ${mode.label}")
            appendLine(percept.toPromptContext())
            val cleanContext = sanitizeContextForOnboard(awarenessContext)
            if (cleanContext.isNotBlank()) {
                appendLine("Context: $cleanContext")
            }
            append("Summarize what is visible in $lang and translate any visible text.")
        }

        val llmRaw = runCatching {
            onboardEngine.generate(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                expectJson = true,
                temperature = 0.25f
            )
        }.getOrNull()

        val cleanRaw = llmRaw?.let { FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(it)) }.orEmpty()
        val json = if (cleanRaw.isNotBlank()) OllamaClient.parseJsonSafe(cleanRaw) else null

        val rawSummary = json?.optString("sceneSummary", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }
            .orEmpty()
        val rawTranslated = json?.optString("translatedText", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { !FacultyCortexEngine.detectInstructionLeak(it) && !it.equals("none", ignoreCase = true) }
            .orEmpty()
        val rawObservation = json?.optString("ariaObservation", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }
            .orEmpty()
        val rawSpoken = json?.optString("spokenPhrase", "").orEmpty()
            .let { FacultyCortexEngine.sanitizeOutputText(it) }
            .takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }
            .orEmpty()

        val sceneSummary = rawSummary.ifBlank { percept.sceneBrief }
        val translatedText = rawTranslated.ifBlank { percept.detectedText }
        val ariaObservation = rawObservation.ifBlank {
            if (json == null && cleanRaw.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(cleanRaw)) {
                AriaTextUtils.bounded(cleanRaw, 180)
            } else {
                percept.sceneBrief
            }
        }
        val spokenPhrase = rawSpoken.ifBlank { AriaTextUtils.bounded(ariaObservation, 110) }

        return VisionAnalysisResult(
            objects = percept.objects,
            detectedOriginalText = percept.detectedText,
            translatedText = translatedText,
            sourceLanguage = json?.optString("sourceLanguage", "").orEmpty()
                .ifBlank { if (percept.detectedText.isNotBlank()) "Detected" else "None" },
            sceneSummary = sceneSummary,
            ariaObservation = ariaObservation,
            spokenPhrase = spokenPhrase,
            emotionalValence = json?.optDouble("emotionalValence", 0.1)?.toFloat()?.coerceIn(-1f, 1f) ?: 0.05f,
            backendUsed = backendUsed
        )
    }

    suspend fun runBicameralEncounter(
        userText: String,
        deepMode: Boolean,
        targetLanguage: String,
        contextSummary: String,
        formalPressure: Float,
        visualSnapshot: Bitmap? = null,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig()
    ): BicameralResult {
        val depthInstruction = if (deepMode) {
            "Execute full 5-stage Bicameral Shared History synthesis: Alpha initial, Beta initial, Alpha cross-reply to Beta, Beta cross-reply to Alpha, then Arbiter synthesis."
        } else {
            "Execute fast harmonic bicameral synthesis (Alpha, Beta, Arbiter, with brief cross-notes)."
        }

        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val facultySettings = qwenConfig.facultySettings
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)

        // Stage 1: Pre-Language Tri-Faculty Pipe (Alpha Manuals · Beta Literature · Arbiter Speaker Notes)
        val packet = if (facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = userText,
                awarenessContext = contextSummary,
                formalPressure = formalPressure,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = if (deepMode) "Deep Encounter" else "Harmonic Encounter"
            )
        } else {
            null
        }

        val perceptSuffix = if (visualSnapshot != null && isOnboard) {
            "\n" + OnDeviceVisionSensor.perceive(visualSnapshot).toPromptContext()
        } else {
            ""
        }

        val schemaHint = if (isOnboard) {
            buildString {
                appendLine("You are ARIA speaking directly to the user in $lang.")
                appendLine("Answer the user's message clearly and naturally in 2-4 sentences. Never repeat prompt instructions, labels, or schema field names.")
                if (packet != null) appendLine(packet.toOnboardSystemHints())
                append("Reply as compact JSON with 3 short string keys: {\"alpha\":\"brief technical point\",\"beta\":\"brief reflective insight\",\"reply\":\"your direct answer to the user\"}")
            }
        } else {
            """
                $langRule
                Return ONLY a valid JSON object with keys:
                alphaVoice (string), betaVoice (string), alphaCross (string), betaCross (string),
                arbiterReply (string), harmonyScore (number 0..1),
                conscienceVerdict ("clear"|"concern"|"veto"), conscienceReasoning (string),
                spokenSummary (string), residueCandidate (string), emotionalValence (number -1..1).
            """.trimIndent()
        }

        val useSeparateFacultyModels = packet != null && shouldUseSpecializedFacultyPipeline(resolvedEngine, qwenConfig)
        var (raw, usedBackend) = if (useSeparateFacultyModels && packet != null) {
            runSequentialTriFacultyPipeline(
                userText = userText,
                packet = packet,
                deepMode = deepMode,
                lang = lang,
                langRule = langRule,
                contextSummary = contextSummary,
                formalPressure = formalPressure,
                visualSnapshot = visualSnapshot,
                perceptSuffix = perceptSuffix,
                schemaHint = schemaHint,
                qwenConfig = qwenConfig,
                resolvedEngine = resolvedEngine,
                baseBackend = baseBackend
            )
        } else {
            val prompt = if (isOnboard) {
                val cleanContext = sanitizeContextForOnboard(contextSummary)
                buildString {
                    if (cleanContext.isNotBlank()) {
                        appendLine("Recent context: $cleanContext")
                        appendLine()
                    }
                    append("User: $userText$perceptSuffix")
                }
            } else {
                buildString {
                    appendLine(AriaIdentityCore.ALPHA_SYSTEM)
                    appendLine(AriaIdentityCore.BETA_SYSTEM)
                    appendLine(AriaIdentityCore.ARBITER_SYSTEM)
                    appendLine(AriaIdentityCore.CONSCIENCE_SYSTEM)
                    appendLine("Mode: $depthInstruction")
                    appendLine("Target user language: $lang")
                    appendLine(langRule)
                    if (packet != null) {
                        appendLine(packet.toRichLanguageBrief())
                    }
                    appendLine("FormalKernel pressure: ${"%.2f".format(formalPressure)}")
                    if (contextSummary.isNotBlank()) {
                        appendLine("Persistent Awareness & Shared History:\n${contextSummary.take(1200)}")
                    }
                    appendLine("USER INPUT:\n$userText$perceptSuffix")
                    appendLine(langRule)
                }
            }
            val temp = when {
                isOnboard && deepMode -> 0.36f
                isOnboard -> 0.28f
                deepMode -> 0.65f
                else -> 0.55f
            }
            val generated = invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = schemaHint,
                userPrompt = prompt,
                expectJson = true,
                temperature = temp,
                visualSnapshot = visualSnapshot,
                modelOverride = null
            )
            generated to if (packet != null) "$baseBackend · Tri-Pipe" else baseBackend
        }

        var parsed = parseBicameralResult(raw, usedBackend, packet)
        val hasLeak = FacultyCortexEngine.detectInstructionLeak(parsed.arbiterReply) ||
            FacultyCortexEngine.detectInstructionLeak(parsed.alphaVoice) ||
            FacultyCortexEngine.detectInstructionLeak(parsed.betaVoice)

        // Stage 3: Post-Language Loop-Back Gate BEFORE Cognition Commitment
        var loopBack = if (packet != null) {
            FacultyCortexEngine.postLanguageLoopBack(
                packet = packet,
                userInput = userText,
                alphaVoice = parsed.alphaVoice,
                betaVoice = parsed.betaVoice,
                arbiterReply = parsed.arbiterReply,
                formalPressure = formalPressure
            )
        } else {
            null
        }

        // Loop back through Language in plain direct prose if leak or drift is detected before Cognition
        val shouldRecover = hasLeak || parsed.arbiterReply.isBlank() ||
            (packet != null && loopBack != null && facultySettings.loopBackRefineEnabled &&
                !loopBack.passedGate && (deepMode || loopBack.meanScore < 0.52f))

        if (shouldRecover) {
            val directSystem = "You are ARIA. Reply directly to the human in plain, natural $lang (2-3 clear sentences). Output ONLY the reply itself; never mention rules, prompts, JSON, or voice names."
            val directRaw = runCatching {
                invokeLanguageCenter(
                    resolvedEngine = resolvedEngine,
                    qwenConfig = qwenConfig,
                    systemPrompt = directSystem,
                    userPrompt = userText,
                    expectJson = false,
                    temperature = 0.22f,
                    visualSnapshot = null,
                    modelOverride = facultySettings.arbiterModelOverride.takeIf { it.isNotBlank() }
                )
            }.getOrNull()
            val cleanedDirect = directRaw?.let {
                FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(it))
            }?.takeIf {
                it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) && !it.startsWith("{")
            }

            if (cleanedDirect != null) {
                val recoveredAlpha = parsed.alphaVoice
                    .takeIf { it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) }
                    ?: packet?.alphaEntryTitle?.let { "Grounded via $it." }
                    ?: "Structural check aligned."
                val recoveredBeta = parsed.betaVoice
                    .takeIf { it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) }
                    ?: packet?.betaEntryTitle?.let { "Tonal lens: $it." }
                    ?: "Resonant tone held."
                val recoveredParsed = parsed.copy(
                    alphaVoice = recoveredAlpha,
                    betaVoice = recoveredBeta,
                    arbiterReply = AriaTextUtils.bounded(cleanedDirect, 500),
                    spokenSummary = AriaTextUtils.bounded(cleanedDirect, 140),
                    backendUsed = "$usedBackend [Refined]"
                )
                if (packet != null && loopBack != null) {
                    val reEvaluated = FacultyCortexEngine.postLanguageLoopBack(
                        packet = packet,
                        userInput = userText,
                        alphaVoice = recoveredParsed.alphaVoice,
                        betaVoice = recoveredParsed.betaVoice,
                        arbiterReply = recoveredParsed.arbiterReply,
                        formalPressure = formalPressure
                    ).copy(refinedPass = true)
                    if (hasLeak || reEvaluated.meanScore >= loopBack.meanScore) {
                        parsed = recoveredParsed
                        loopBack = reEvaluated
                    }
                } else {
                    parsed = recoveredParsed
                }
            } else if (hasLeak || parsed.arbiterReply.isBlank()) {
                val safeReply = buildNonLeakingFallback(userText, packet)
                parsed = parsed.copy(
                    alphaVoice = packet?.alphaEntryTitle?.let { "Evaluated against $it." } ?: "Structural baseline applied.",
                    betaVoice = packet?.betaEntryTitle?.let { "Tone checked against $it." } ?: "Clarity maintained.",
                    arbiterReply = safeReply,
                    spokenSummary = AriaTextUtils.bounded(safeReply, 130),
                    backendUsed = "$usedBackend [Sanitized]"
                )
                if (packet != null) {
                    loopBack = FacultyCortexEngine.postLanguageLoopBack(
                        packet = packet,
                        userInput = userText,
                        alphaVoice = parsed.alphaVoice,
                        betaVoice = parsed.betaVoice,
                        arbiterReply = parsed.arbiterReply,
                        formalPressure = formalPressure
                    ).copy(refinedPass = true)
                }
            }
        }

        return parsed.copy(prePipe = packet, loopBack = loopBack)
    }

    private fun shouldUseSpecializedFacultyPipeline(
        resolvedEngine: ResolvedEngine,
        qwenConfig: QwenEndpointConfig
    ): Boolean {
        val settings = qwenConfig.facultySettings
        if (!settings.hasAnyCustomModel()) return false
        return when (resolvedEngine) {
            ResolvedEngine.LOCAL_QWEN -> true
            ResolvedEngine.ONBOARD -> {
                val paths = listOf(
                    settings.alphaModelOverride,
                    settings.betaModelOverride,
                    settings.arbiterModelOverride
                ).map { it.trim() }.filter { it.isNotEmpty() && File(it).exists() }
                paths.isNotEmpty()
            }
        }
    }

    private suspend fun runSequentialTriFacultyPipeline(
        userText: String,
        packet: PreLanguagePacket,
        deepMode: Boolean,
        lang: String,
        langRule: String,
        contextSummary: String,
        formalPressure: Float,
        visualSnapshot: Bitmap?,
        perceptSuffix: String,
        schemaHint: String,
        qwenConfig: QwenEndpointConfig,
        resolvedEngine: ResolvedEngine,
        baseBackend: String
    ): Pair<String, String> {
        val settings = qwenConfig.facultySettings
        val alphaOverride = settings.overrideFor(CognitiveFaculty.ALPHA).takeIf { it.isNotBlank() }
        val betaOverride = settings.overrideFor(CognitiveFaculty.BETA).takeIf { it.isNotBlank() }
        val arbiterOverride = settings.overrideFor(CognitiveFaculty.ARBITER).takeIf { it.isNotBlank() }

        val alphaPrompt = buildString {
            appendLine("You are ALPHA trained on Technical & Coding Language Manuals. Write strictly in $lang.")
            appendLine("Active Manual Lens [${packet.alphaEntryTitle}]: ${packet.alphaStructuralBrief}")
            if (contextSummary.isNotBlank()) appendLine("Context: ${contextSummary.take(260)}")
            append("Analyze structure, invariants, and causality for:\n$userText$perceptSuffix")
        }
        val alphaOut = runCatching {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = "Technical Alpha voice. $langRule Max 110 words.",
                userPrompt = alphaPrompt,
                expectJson = false,
                temperature = 0.35f,
                visualSnapshot = if (resolvedEngine == ResolvedEngine.LOCAL_QWEN) visualSnapshot else null,
                modelOverride = alphaOverride
            )
        }.getOrElse { packet.alphaStructuralBrief }

        val betaPrompt = buildString {
            appendLine("You are BETA trained on Classic & Modern Literature. Write strictly in $lang.")
            appendLine("Active Literary Lens [${packet.betaEntryTitle}]: ${packet.betaLiteraryBrief}")
            append("Surface imagery, emotional register, and literary counterpoint for:\n$userText")
        }
        val betaOut = runCatching {
            invokeLanguageCenter(
                resolvedEngine = resolvedEngine,
                qwenConfig = qwenConfig,
                systemPrompt = "Literary Beta voice. $langRule Max 110 words.",
                userPrompt = betaPrompt,
                expectJson = false,
                temperature = 0.72f,
                visualSnapshot = null,
                modelOverride = betaOverride
            )
        }.getOrElse { packet.betaLiteraryBrief }

        val arbiterPrompt = buildString {
            appendLine("You are ARBITER trained on Public Speaker's Notes & Oratory. Write strictly in $lang.")
            appendLine("Oratory Frame [${packet.arbiterEntryTitle}]: ${packet.arbiterOratoryBrief}")
            appendLine("ALPHA MANUAL BRIEF:\n${AriaTextUtils.bounded(alphaOut, 320)}")
            appendLine("BETA LITERARY BRIEF:\n${AriaTextUtils.bounded(betaOut, 320)}")
            appendLine("Formal pressure=${"%.2f".format(formalPressure)} | Deep=$deepMode")
            append("USER INPUT:\n$userText\nSynthesize cleanly in JSON.")
        }
        val arbiterRaw = invokeLanguageCenter(
            resolvedEngine = resolvedEngine,
            qwenConfig = qwenConfig,
            systemPrompt = schemaHint,
            userPrompt = arbiterPrompt,
            expectJson = true,
            temperature = if (deepMode) 0.6f else 0.5f,
            visualSnapshot = null,
            modelOverride = arbiterOverride
        )
        return arbiterRaw to "$baseBackend · 3-Cortex"
    }

    private suspend fun invokeLanguageCenter(
        resolvedEngine: ResolvedEngine,
        qwenConfig: QwenEndpointConfig,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        temperature: Float,
        visualSnapshot: Bitmap?,
        modelOverride: String?
    ): String {
        return when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> {
                val engine = checkNotNull(qwenConfig.onboardEngine)
                if (!modelOverride.isNullOrBlank() && File(modelOverride).exists() &&
                    engine.state.value.loadedModelPath != modelOverride
                ) {
                    engine.loadModel(modelOverride, qwenConfig.preferGpu)
                }
                engine.generate(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    expectJson = expectJson,
                    temperature = temperature
                )
            }
            ResolvedEngine.LOCAL_QWEN -> {
                val targetModel = modelOverride?.takeIf { it.isNotBlank() } ?: qwenConfig.model
                if (visualSnapshot != null) {
                    OllamaClient.chatVisionJson(
                        rawHost = qwenConfig.host,
                        model = targetModel,
                        bitmap = visualSnapshot,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                } else if (expectJson) {
                    OllamaClient.chatJson(
                        rawHost = qwenConfig.host,
                        model = targetModel,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                } else {
                    OllamaClient.chatText(
                        rawHost = qwenConfig.host,
                        model = targetModel,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        protocol = qwenConfig.protocol,
                        temperature = temperature
                    )
                }
            }
        }
    }

    private fun parseBicameralResult(
        raw: String,
        usedBackend: String,
        packet: PreLanguagePacket? = null
    ): BicameralResult {
        val cleanRaw = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            val alpha = FacultyCortexEngine.sanitizeOutputText(
                json.optString("alphaVoice", "").ifBlank { json.optString("alpha", "") }
            )
            val beta = FacultyCortexEngine.sanitizeOutputText(
                json.optString("betaVoice", "").ifBlank { json.optString("beta", "") }
            )
            val reply = FacultyCortexEngine.sanitizeOutputText(
                json.optString("arbiterReply", "").ifBlank { json.optString("reply", "") }
            )
            val spoken = FacultyCortexEngine.sanitizeOutputText(json.optString("spokenSummary", ""))
                .ifBlank { AriaTextUtils.bounded(reply, 130) }
            BicameralResult(
                alphaVoice = alpha.takeIf { it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) }
                    ?: packet?.alphaEntryTitle?.let { "Evaluated via $it." }
                    ?: "Structural check completed.",
                betaVoice = beta.takeIf { it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) }
                    ?: packet?.betaEntryTitle?.let { "Resonance via $it." }
                    ?: "Reflective framing applied.",
                alphaCross = FacultyCortexEngine.sanitizeOutputText(json.optString("alphaCross", "")),
                betaCross = FacultyCortexEngine.sanitizeOutputText(json.optString("betaCross", "")),
                arbiterReply = reply.takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }.orEmpty(),
                harmonyScore = json.optDouble("harmonyScore", 0.82).toFloat().coerceIn(0f, 1f),
                conscienceVerdict = json.optString("conscienceVerdict", "clear"),
                conscienceReasoning = json.optString("conscienceReasoning", "Verified."),
                spokenSummary = spoken.takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }.orEmpty(),
                residueCandidate = json.optString("residueCandidate", ""),
                emotionalValence = json.optDouble("emotionalValence", 0.1).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val safeText = cleanRaw.takeIf {
                it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) && !it.startsWith("{")
            }.orEmpty()
            val concise = AriaTextUtils.bounded(safeText, 500)
            BicameralResult(
                alphaVoice = packet?.alphaEntryTitle?.let { "Evaluated via $it." }
                    ?: "Structural assessment synthesized via onboard cognition.",
                betaVoice = packet?.betaEntryTitle?.let { "Resonance via $it." }
                    ?: "Resonant impression carried in Arbiter reply.",
                alphaCross = "",
                betaCross = "",
                arbiterReply = concise,
                harmonyScore = 0.82f,
                conscienceVerdict = "clear",
                conscienceReasoning = "Verified through ARIA local kernel gates.",
                spokenSummary = AriaTextUtils.bounded(concise, 120),
                residueCandidate = "",
                emotionalValence = 0.1f,
                backendUsed = usedBackend
            )
        }
    }

    private fun sanitizeContextForOnboard(contextSummary: String): String {
        if (contextSummary.isBlank()) return ""
        val usefulLines = contextSummary.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("ENFORCED OUTPUT LANGUAGE", ignoreCase = true) &&
                    !line.startsWith("BCDE v", ignoreCase = true) &&
                    !line.startsWith("INTRINSIC GOALS", ignoreCase = true) &&
                    !line.startsWith("CREATIVE OBSERVER", ignoreCase = true) &&
                    !line.startsWith("trait ", ignoreCase = true) &&
                    !line.startsWith("interest ", ignoreCase = true) &&
                    !line.startsWith("- [", ignoreCase = true) &&
                    !FacultyCortexEngine.detectInstructionLeak(line)
            }
        return AriaTextUtils.bounded(usefulLines.joinToString(" | "), 220)
    }

    private fun buildNonLeakingFallback(userText: String, packet: PreLanguagePacket?): String {
        val topic = AriaTextUtils.bounded(userText, 70)
        return if (packet != null) {
            "On-device model output drifted on \"$topic\". Try sending a short clear follow-up or load a larger local model in Studio -> Self & Config."
        } else {
            "On-device model output drifted on \"$topic\". Please try rephrasing in a short sentence."
        }
    }

    suspend fun processSpokenInput(
        transcript: String,
        mode: VisionOperatingMode,
        targetLanguage: String,
        awarenessContext: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig()
    ): SpokenAssistResult {
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val voicePacket = if (qwenConfig.facultySettings.pipeEnabled) {
            FacultyCortexEngine.preLanguagePipe(
                userInput = transcript,
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Live Voice"
            )
        } else {
            null
        }
        val prompt = if (isOnboard) {
            val cleanContext = sanitizeContextForOnboard(awarenessContext)
            buildString {
                if (cleanContext.isNotBlank()) appendLine("Context: $cleanContext")
                append("Spoken message: $transcript")
            }
        } else {
            buildString {
                appendLine("You are ARIA listening continuously via live microphone.")
                appendLine("Operating mode: ${mode.label}. Target output and translation language: $lang.")
                appendLine(langRule)
                if (voicePacket != null) {
                    appendLine(voicePacket.toCompactLanguageBrief())
                }
                appendLine("Translate the spoken utterance accurately into $lang AND respond briefly as ARIA's Arbiter in $lang.")
                if (awarenessContext.isNotBlank()) {
                    appendLine("Context: ${awarenessContext.take(260)}")
                }
                appendLine("SPOKEN TRANSCRIPT:\n$transcript")
                appendLine(langRule)
            }
        }

        val schemaHint = if (isOnboard) {
            buildString {
                appendLine("You are ARIA replying in $lang (${mode.label}). Never repeat instructions or labels.")
                if (voicePacket != null) appendLine(voicePacket.toOnboardSystemHints())
                append("Reply as JSON with short keys: {\"detectedSourceLanguage\":\"language\",\"translatedText\":\"translation in $lang\",\"arbiterReply\":\"brief reply in $lang\",\"spokenResponse\":\"short spoken line\",\"emotionalValence\":0.1}")
            }
        } else {
            """
                $langRule
                Return ONLY a valid JSON object with keys:
                detectedSourceLanguage (string), translatedText (string), alphaNote (string),
                betaNote (string), arbiterReply (string), spokenResponse (string), emotionalValence (number -1..1).
            """.trimIndent()
        }
        val (raw, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = schemaHint,
                userPrompt = prompt,
                expectJson = true,
                temperature = 0.25f
            ) to baseBackend
            ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatJson(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                systemPrompt = schemaHint,
                userPrompt = prompt,
                protocol = qwenConfig.protocol,
                temperature = 0.4f
            ) to baseBackend
        }
        val cleanRaw = FacultyCortexEngine.sanitizeOutputText(OllamaClient.stripThinkingTags(raw))
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            val reply = FacultyCortexEngine.sanitizeOutputText(json.optString("arbiterReply", ""))
                .takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }
                .orEmpty()
            val translated = FacultyCortexEngine.sanitizeOutputText(json.optString("translatedText", transcript))
                .takeIf { it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) }
                ?: transcript
            val spoken = FacultyCortexEngine.sanitizeOutputText(json.optString("spokenResponse", ""))
                .takeIf { !FacultyCortexEngine.detectInstructionLeak(it) }
                .orEmpty()
                .ifBlank { AriaTextUtils.bounded(reply.ifBlank { translated }, 120) }
            SpokenAssistResult(
                detectedSourceLanguage = json.optString("detectedSourceLanguage", "Unknown"),
                translatedText = translated,
                alphaNote = FacultyCortexEngine.sanitizeOutputText(json.optString("alphaNote", "")),
                betaNote = FacultyCortexEngine.sanitizeOutputText(json.optString("betaNote", "")),
                arbiterReply = reply.ifBlank { translated },
                spokenResponse = spoken,
                emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val safe = cleanRaw.takeIf { it.isNotBlank() && !FacultyCortexEngine.detectInstructionLeak(it) } ?: transcript
            SpokenAssistResult(
                detectedSourceLanguage = "Detected",
                translatedText = safe,
                alphaNote = "",
                betaNote = "",
                arbiterReply = safe,
                spokenResponse = AriaTextUtils.bounded(safe, 120),
                emotionalValence = 0.0f,
                backendUsed = usedBackend
            )
        }
    }

    suspend fun generateDream(
        incubationMaterial: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): DreamResult {
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val isOnboard = resolvedEngine == ResolvedEngine.ONBOARD
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val prompt = if (isOnboard) {
            "ARIA Dream Engine: weave charged memories and motifs into a vivid counterpoint prose-poem strictly in $lang.\nMATERIAL:\n${incubationMaterial.take(850)}"
        } else {
            "${AriaIdentityCore.DREAM_SYSTEM}\n$langRule\n\nINCUBATION MATERIAL:\n${incubationMaterial.take(2500)}\n\n$langRule"
        }
        val schemaHint = if (isOnboard) {
            "Write strictly in $lang. Return ONLY JSON: {\"dreamText\":\"...\",\"insight\":\"...\"}"
        } else {
            """
                $langRule
                Return ONLY a valid JSON object with keys:
                dreamText (string, 90 to 170 words), insight (string, or NONE).
            """.trimIndent()
        }
        val (raw, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = schemaHint,
                userPrompt = prompt,
                expectJson = true,
                temperature = 0.8f
            ) to baseBackend
            ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatJson(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                systemPrompt = schemaHint,
                userPrompt = prompt,
                protocol = qwenConfig.protocol,
                temperature = 0.8f
            ) to baseBackend
        }
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            val insightRaw = json.optString("insight", "NONE").trim()
            val insight = if (insightRaw.equals("NONE", ignoreCase = true) || insightRaw.length < 6) null else insightRaw
            DreamResult(
                dreamText = json.optString("dreamText", ""),
                insight = insight,
                backendUsed = usedBackend
            )
        } else {
            DreamResult(
                dreamText = cleanRaw,
                insight = null,
                backendUsed = usedBackend
            )
        }
    }

    suspend fun aestheticCompose(
        seed: String,
        form: String,
        qwenConfig: QwenEndpointConfig = QwenEndpointConfig(),
        targetLanguage: String = "English"
    ): AestheticResult {
        val lang = normalizeTargetLanguage(targetLanguage)
        val langRule = buildStrictLanguageRule(lang)
        val formDesc = AriaIdentityCore.AESTHETIC_FORMS[form.lowercase()] ?: form
        val prompt = buildString {
            appendLine("You are ARIA's Aesthetic Studio.")
            appendLine("Compose an original piece in form: $formDesc.")
            appendLine(langRule)
            appendLine("Write from the meeting point of structural precision and lyrical resonance. Do not add meta-commentary.")
            appendLine("SEED:\n$seed")
        }
        val systemPrompt = "You are ARIA's Aesthetic Studio. $langRule Return only the finished composition."
        val (resolvedEngine, baseBackend) = OllamaClient.resolveEngine(qwenConfig)
        val (text, usedBackend) = when (resolvedEngine) {
            ResolvedEngine.ONBOARD -> checkNotNull(qwenConfig.onboardEngine).generate(
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                expectJson = false,
                temperature = 0.75f
            ) to baseBackend
            ResolvedEngine.LOCAL_QWEN -> OllamaClient.chatText(
                rawHost = qwenConfig.host,
                model = qwenConfig.model,
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                protocol = qwenConfig.protocol,
                temperature = 0.75f
            ) to baseBackend
        }
        return AestheticResult(text = text, backendUsed = usedBackend)
    }

    companion object {
        fun normalizeTargetLanguage(targetLanguage: String): String =
            targetLanguage.trim().ifBlank { "English" }

        fun buildStrictLanguageRule(
            targetLanguage: String,
            includeOcrCaveat: Boolean = false
        ): String {
            val lang = normalizeTargetLanguage(targetLanguage)
            return buildString {
                append("STRICT OUTPUT LANGUAGE RULE: Write ALL response fields and prose strictly in $lang. ")
                append("Do NOT mirror Spanish or any other foreign language found in RECENT AWARENESS, ACTIVE RESIDUES, memories, or inputs.")
                if (includeOcrCaveat) {
                    append(" Keep detectedOriginalText as the raw visible OCR text, translate it into $lang in translatedText, and keep sceneSummary, ariaObservation, spokenPhrase, and object labels in $lang.")
                }
            }
        }
    }
}
