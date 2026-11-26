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
        val pipeBrief = if (qwenConfig.facultySettings.pipeEnabled) {
            val packet = FacultyCortexEngine.preLanguagePipe(
                userInput = "${mode.label} ${percept.sceneBrief} ${percept.detectedText}",
                awarenessContext = awarenessContext,
                formalPressure = 0.25f,
                customEntries = qwenConfig.facultyEntries,
                modeLabel = "Vision"
            )
            "Lenses -> A:${packet.alphaEntryTitle} | B:${packet.betaEntryTitle} | Ar:${packet.arbiterEntryTitle}"
        } else {
            ""
        }
        val systemPrompt = """
            Write strictly in $lang. Interpret on-device visual detections and OCR.
            Return ONLY JSON:
            {"translatedText":"...","sourceLanguage":"...","sceneSummary":"...","ariaObservation":"...","spokenPhrase":"...","emotionalValence":0.1}
        """.trimIndent()
        val userPrompt = buildString {
            appendLine("Mode: ${mode.label} | Language: $lang")
            if (pipeBrief.isNotBlank()) appendLine(pipeBrief)
            appendLine(percept.toPromptContext())
            if (awarenessContext.isNotBlank()) {
                appendLine("Awareness: ${awarenessContext.take(140)}")
            }
            appendLine("Translate any OCR into $lang, summarize scene, and give brief observation + spokenPhrase.")
        }

        val llmRaw = runCatching {
            onboardEngine.generate(
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                expectJson = true,
                temperature = 0.35f
            )
        }.getOrNull()

        val cleanRaw = llmRaw?.let { OllamaClient.stripThinkingTags(it) }.orEmpty()
        val json = if (cleanRaw.isNotBlank()) OllamaClient.parseJsonSafe(cleanRaw) else null

        val sceneSummary = json?.optString("sceneSummary", "").orEmpty()
            .ifBlank { percept.sceneBrief }
        val translatedText = json?.optString("translatedText", "").orEmpty()
            .ifBlank { percept.detectedText }
        val ariaObservation = json?.optString("ariaObservation", "").orEmpty()
            .ifBlank {
                if (json == null && cleanRaw.isNotBlank()) AriaTextUtils.bounded(cleanRaw, 180)
                else percept.sceneBrief
            }
        val spokenPhrase = json?.optString("spokenPhrase", "").orEmpty()
            .ifBlank { AriaTextUtils.bounded(ariaObservation, 110) }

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
            """
                Write all fields strictly in $lang. Return ONLY JSON:
                {"alphaVoice":"...","betaVoice":"...","alphaCross":"...","betaCross":"...","arbiterReply":"...","harmonyScore":0.85,"conscienceVerdict":"clear","conscienceReasoning":"...","spokenSummary":"...","residueCandidate":"...","emotionalValence":0.1}
            """.trimIndent()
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
                buildString {
                    appendLine("ARIA Bicameral Mind (${if (deepMode) "5-stage" else "harmonic"}). Write strictly in $lang.")
                    if (packet != null) {
                        appendLine(packet.toCompactLanguageBrief())
                    } else {
                        appendLine("Voices: Alpha (technical/causal), Beta (literary/poetic), Arbiter (speaker clarity), Conscience (clear|concern|veto).")
                    }
                    if (contextSummary.isNotBlank()) {
                        appendLine("Memory:\n${contextSummary.take(360)}")
                    }
                    append("USER INPUT:\n$userText$perceptSuffix")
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
            val temp = if (deepMode) 0.65f else 0.55f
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

        var parsed = parseBicameralResult(raw, usedBackend)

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

        // Loop back through Language once if drift is detected and loop refinement is active
        if (packet != null && loopBack != null && facultySettings.loopBackRefineEnabled &&
            !loopBack.passedGate && (deepMode || loopBack.meanScore < 0.50f)
        ) {
            val refinePrompt = buildString {
                appendLine("LOOP-BACK REFINEMENT PASS. Write strictly in $lang.")
                appendLine(packet.toCompactLanguageBrief())
                appendLine("CRITIQUE FROM ALPHA/BETA/ARBITER GATE: ${loopBack.critiqueDelta}")
                appendLine("PREVIOUS DRAFT ARBITER: ${AriaTextUtils.bounded(parsed.arbiterReply, 240)}")
                append("USER INPUT: $userText\nRepair the critique concisely in JSON.")
            }
            val refinedRaw = runCatching {
                invokeLanguageCenter(
                    resolvedEngine = resolvedEngine,
                    qwenConfig = qwenConfig,
                    systemPrompt = schemaHint,
                    userPrompt = refinePrompt,
                    expectJson = true,
                    temperature = 0.4f,
                    visualSnapshot = null,
                    modelOverride = facultySettings.arbiterModelOverride.takeIf { it.isNotBlank() }
                )
            }.getOrNull()
            if (!refinedRaw.isNullOrBlank()) {
                val refinedParsed = parseBicameralResult(refinedRaw, "$usedBackend [Refined]")
                val reEvaluated = FacultyCortexEngine.postLanguageLoopBack(
                    packet = packet,
                    userInput = userText,
                    alphaVoice = refinedParsed.alphaVoice,
                    betaVoice = refinedParsed.betaVoice,
                    arbiterReply = refinedParsed.arbiterReply,
                    formalPressure = formalPressure
                ).copy(refinedPass = true)
                if (reEvaluated.meanScore >= loopBack.meanScore) {
                    parsed = refinedParsed
                    loopBack = reEvaluated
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

    private fun parseBicameralResult(raw: String, usedBackend: String): BicameralResult {
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            BicameralResult(
                alphaVoice = json.optString("alphaVoice", ""),
                betaVoice = json.optString("betaVoice", ""),
                alphaCross = json.optString("alphaCross", ""),
                betaCross = json.optString("betaCross", ""),
                arbiterReply = json.optString("arbiterReply", ""),
                harmonyScore = json.optDouble("harmonyScore", 0.8).toFloat().coerceIn(0f, 1f),
                conscienceVerdict = json.optString("conscienceVerdict", "clear"),
                conscienceReasoning = json.optString("conscienceReasoning", "Verified."),
                spokenSummary = json.optString("spokenSummary", ""),
                residueCandidate = json.optString("residueCandidate", ""),
                emotionalValence = json.optDouble("emotionalValence", 0.1).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val concise = AriaTextUtils.bounded(cleanRaw, 500)
            BicameralResult(
                alphaVoice = "Structural assessment synthesized via onboard cognition.",
                betaVoice = "Resonant impression carried in Arbiter reply.",
                alphaCross = "",
                betaCross = "",
                arbiterReply = concise,
                harmonyScore = 0.82f,
                conscienceVerdict = "clear",
                conscienceReasoning = "Verified through ARIA local kernel gates.",
                spokenSummary = AriaTextUtils.bounded(cleanRaw, 120),
                residueCandidate = "",
                emotionalValence = 0.1f,
                backendUsed = usedBackend
            )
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
            buildString {
                appendLine("ARIA Live Voice (${mode.label}). Output language: $lang.")
                if (voicePacket != null) {
                    appendLine("Lenses -> A:${voicePacket.alphaEntryTitle} | B:${voicePacket.betaEntryTitle} | Ar:${voicePacket.arbiterEntryTitle}")
                }
                appendLine("Translate transcript into $lang and reply concisely as ARIA Arbiter.")
                if (awarenessContext.isNotBlank()) {
                    appendLine("Context: ${awarenessContext.take(140)}")
                }
                appendLine("SPOKEN:\n$transcript")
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
            """
                Write strictly in $lang. Return ONLY JSON:
                {"detectedSourceLanguage":"...","translatedText":"...","alphaNote":"...","betaNote":"...","arbiterReply":"...","spokenResponse":"...","emotionalValence":0.1}
            """.trimIndent()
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
                temperature = 0.4f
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
        val cleanRaw = OllamaClient.stripThinkingTags(raw)
        val json = OllamaClient.parseJsonSafe(cleanRaw)
        return if (json != null) {
            SpokenAssistResult(
                detectedSourceLanguage = json.optString("detectedSourceLanguage", "Unknown"),
                translatedText = json.optString("translatedText", transcript),
                alphaNote = json.optString("alphaNote", ""),
                betaNote = json.optString("betaNote", ""),
                arbiterReply = json.optString("arbiterReply", ""),
                spokenResponse = json.optString("spokenResponse", ""),
                emotionalValence = json.optDouble("emotionalValence", 0.0).toFloat().coerceIn(-1f, 1f),
                backendUsed = usedBackend
            )
        } else {
            val reply = cleanRaw.ifBlank { transcript }
            SpokenAssistResult(
                detectedSourceLanguage = "Detected",
                translatedText = reply,
                alphaNote = "",
                betaNote = "",
                arbiterReply = reply,
                spokenResponse = AriaTextUtils.bounded(reply, 120),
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
