package com.example.aria

import kotlin.math.min

enum class ExpressionChannel(val label: String) {
    ENCOUNTER_TEXT("Encounter Text"),
    ENCOUNTER_VOICE("Encounter Voice"),
    SPOKEN_TRANSLATION("Spoken Translation"),
    VISION_OBSERVATION("Vision Observation"),
    DREAM_INSIGHT("Dream Insight"),
    AESTHETIC_STUDIO("Aesthetic Studio"),
    SHARED_HUB("Shared Hub"),
    CREATIVE_SKILL("Creative Skill")
}

enum class ExpressionGateVerdict {
    ALLOW,
    BOUNDED_REVISION,
    ORGAN_SYNTHESIS,
    VETO
}

data class AriaExpressionContext(
    val affectiveState: AffectiveState = AffectiveState(),
    val alphaState: FacultyStateSnapshot? = null,
    val betaState: FacultyStateSnapshot? = null,
    val epistemicStance: String = "",
    val formalPressure: Float = 0f,
    val recentReplies: List<String> = emptyList(),
    val awarenessNotes: String = "",
    val activeGoalsSummary: List<String> = emptyList(),
    val goalConflict: Pair<String, String>? = null,
    val integrity: Float = 1.0f,
    val trust: Float = 1.0f
)

data class ExpressionCandidate(
    val channel: ExpressionChannel,
    val userInput: String,
    val cognitiveDraft: String,
    val alphaVoice: String = "",
    val betaVoice: String = "",
    val alphaCross: String = "",
    val betaCross: String = "",
    val spokenDraft: String = "",
    val secondaryText: String = "",
    val targetLanguage: String = "English",
    val rawConscienceVerdict: String = "clear",
    val rawConscienceReasoning: String = "",
    val prePipe: PreLanguagePacket? = null,
    val loopBack: LoopBackEvaluation? = null
)

data class ExpressionDecision(
    val channel: ExpressionChannel,
    val verdict: ExpressionGateVerdict,
    val reasons: List<String>,
    val alignmentScore: Float,
    val passedInvariants: Boolean,
    val povMode: PovMode,
    val suppressedDirectLlm: Boolean,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toSummary(): String {
        val reasonStr = reasons.take(3).joinToString("; ").ifBlank { "aligned" }
        return "Gate[${channel.label}:${verdict.name} ${(alignmentScore * 100).toInt()}%] ($reasonStr)"
    }
}

data class PublicExpression(
    val channel: ExpressionChannel,
    val publicText: String,
    val spokenText: String,
    val secondaryText: String,
    val cleanAlphaVoice: String,
    val cleanBetaVoice: String,
    val decision: ExpressionDecision,
    val usedSovereignSynthesis: Boolean,
    val conscienceVerdict: String,
    val conscienceReasoning: String,
    val auditSummary: String
)

/**
 * Sovereign ExpressionGate evaluates every cognitive draft produced by the LLM organ
 * BEFORE it may cross ARIA's boundary into public speech, UI, TTS, or durable memory.
 */
object ExpressionGate {

    private val PLACEHOLDER_FRAGMENTS = listOf(
        "structural reading from",
        "no direct inference available",
        "placeholder",
        "todo:",
        "tbd",
        "n/a"
    )

    private val OVERCONFIDENT_PATTERNS = listOf(
        "guaranteed", "100% certain", "always works", "never fails", "impossible to fail"
    )

    fun evaluate(
        candidate: ExpressionCandidate,
        context: AriaExpressionContext,
        goalStore: GoalStore? = null
    ): ExpressionDecision {
        val pov = FacultyCortexEngine.analyzePointOfView(candidate.userInput)
        val reasons = mutableListOf<String>()
        val draft = cleanCognitiveFragment(candidate.cognitiveDraft)
        val lowDraft = draft.lowercase()

        // 1. Constitutional & Intrinsic Goal Veto checks
        val forbiddenHit = AriaConstitution.isForbidden(candidate.userInput) ||
            AriaConstitution.isForbidden(draft)
        val mirrorHit = AriaConstitution.isMirrorCandidate(candidate.userInput) ||
            AriaConstitution.isMirrorCandidate(draft)
        val conflict = context.goalConflict
            ?: goalStore?.conflictWith(candidate.userInput)
            ?: goalStore?.conflictWith(draft)
        val rawVeto = candidate.rawConscienceVerdict.equals("veto", ignoreCase = true)

        if (forbiddenHit || mirrorHit || conflict != null || rawVeto) {
            if (forbiddenHit || mirrorHit) reasons.add("Constitutional Article VII protected term boundary")
            if (conflict != null) reasons.add("Intrinsic goal conflict [${conflict.first}]: ${conflict.second}")
            if (rawVeto) reasons.add(candidate.rawConscienceReasoning.ifBlank { "Conscience veto" })
            return ExpressionDecision(
                channel = candidate.channel,
                verdict = ExpressionGateVerdict.VETO,
                reasons = reasons,
                alignmentScore = 0.0f,
                passedInvariants = false,
                povMode = pov.primaryMode,
                suppressedDirectLlm = true
            )
        }

        // 2. Hard draft rejection checks (LLM organ failed to produce sovereign-grade cognition)
        val isEmptyOrJson = draft.isBlank() ||
            draft.startsWith("{") ||
            draft.startsWith("[") ||
            isPlaceholder(draft)
        val isConversational = candidate.channel == ExpressionChannel.ENCOUNTER_TEXT ||
            candidate.channel == ExpressionChannel.ENCOUNTER_VOICE ||
            candidate.channel == ExpressionChannel.SPOKEN_TRANSLATION

        val hasUnpromptedArchLeak = isConversational && FacultyCortexEngine.detectUnpromptedArchitectureLeak(
            text = draft,
            asksAboutInternalDialogue = pov.asksAboutInternalDialogue
        )
        val hasLeak = FacultyCortexEngine.detectInstructionLeak(draft) ||
            FacultyCortexEngine.detectInstructionLeak(candidate.spokenDraft) ||
            hasUnpromptedArchLeak
        val hasProcessMeta = FacultyCortexEngine.detectProcessMeta(draft)
        val hasPersonaRecitation = FacultyCortexEngine.detectPersonaRecitation(draft, pov.asksAboutInternalDialogue)
        val hasPuppetSlop = FacultyCortexEngine.detectPuppetSlop(draft)
        val hasGibberish = FacultyCortexEngine.detectGibberish(draft)

        val hasParrot = isConversational && FacultyCortexEngine.detectParroting(
            candidate = draft,
            userInput = candidate.userInput,
            recentReplies = context.recentReplies
        )
        val hasPerspectiveSwap = isConversational && FacultyCortexEngine.detectPerspectiveConfusion(
            candidate = draft,
            userInput = candidate.userInput,
            isPublicReply = true
        )

        var score = 0.92f
        var hardReject = false

        if (isEmptyOrJson) {
            reasons.add("Missing or raw-structured draft")
            score -= 0.55f
            hardReject = true
        }
        if (hasLeak) {
            reasons.add("System prompt/schema leak rejected")
            score -= 0.55f
            hardReject = true
        }
        if (hasPuppetSlop) {
            reasons.add("Assistant persona boilerplate rejected")
            score -= 0.50f
            hardReject = true
        }
        if (hasProcessMeta) {
            reasons.add("Unfiltered cognitive process narration rejected")
            score -= 0.45f
            hardReject = true
        }
        if (hasPersonaRecitation) {
            reasons.add("Persona role-recitation rejected")
            score -= 0.55f
            hardReject = true
        }
        if (hasGibberish) {
            reasons.add("Incoherent token degeneration rejected")
            score -= 0.55f
            hardReject = true
        }
        if (hasParrot) {
            reasons.add("Input/history parroting rejected")
            score -= 0.42f
            hardReject = true
        }
        if (hasPerspectiveSwap) {
            reasons.add("Speaker/ARIA perspective confusion rejected")
            score -= 0.45f
            hardReject = true
        }

        if (hardReject) {
            return ExpressionDecision(
                channel = candidate.channel,
                verdict = ExpressionGateVerdict.ORGAN_SYNTHESIS,
                reasons = reasons,
                alignmentScore = score.coerceIn(0.05f, 1f),
                passedInvariants = true,
                povMode = pov.primaryMode,
                suppressedDirectLlm = true
            )
        }

        // 3. Bounded revision checks (draft has usable core, needs sovereign shaping)
        var needsBoundedRevision = false

        // High formal pressure requires epistemic caution when draft makes sweeping guarantees
        if (context.formalPressure >= 0.72f && OVERCONFIDENT_PATTERNS.any { it in lowDraft }) {
            reasons.add("Calibrated certainty under high formal pressure (${"%.2f".format(context.formalPressure)})")
            score -= 0.14f
            needsBoundedRevision = true
        } else if (context.formalPressure >= 0.75f &&
            candidate.channel in setOf(ExpressionChannel.ENCOUNTER_TEXT, ExpressionChannel.ENCOUNTER_VOICE) &&
            !listOf("verify", "careful", "caution", "pressure", "uncertain", "limit", "check").any { it in lowDraft }
        ) {
            reasons.add("Epistemic caution appended under formal pressure")
            score -= 0.10f
            needsBoundedRevision = true
        }

        // Third-person drift in non-strict failure cases ("ARIA thinks..." when I-voice is expected)
        if (isConversational && pov.userRefersThirdPersonToAria &&
            Regex("\\b(she is|she feels|she thinks|aria is|aria feels|aria thinks)\\b").containsMatchIn(lowDraft)
        ) {
            reasons.add("Normalized 3rd-person self-reference into 1st-person ARIA voice")
            score -= 0.12f
            needsBoundedRevision = true
        }

        // Internal dialogue disclosure when user specifically asked about internal voices
        if (isConversational && pov.asksAboutInternalDialogue &&
            ("alpha" !in lowDraft || "beta" !in lowDraft)
        ) {
            reasons.add("Enriched internal dialogue answer with paired Alpha & Beta continuity")
            score -= 0.15f
            needsBoundedRevision = true
        }

        // Unrequested internal faculty jargon in public encounter reply
        if (isConversational && !pov.asksAboutInternalDialogue &&
            Regex("\\b(alpha says|beta says|arbiter synthesis|loop-back)\\b").containsMatchIn(lowDraft)
        ) {
            reasons.add("Distilled internal faculty labels out of public utterance")
            score -= 0.12f
            needsBoundedRevision = true
        }

        if (draft.startsWith("ARIA:", ignoreCase = true) ||
            draft.startsWith("Arbiter:", ignoreCase = true)
        ) {
            reasons.add("Stripped raw speaker prefix")
            score -= 0.05f
            needsBoundedRevision = true
        }

        // Incorporate LoopBack score if available (never overwrite a clean, non-leaking LLM reply with ORGAN_SYNTHESIS)
        candidate.loopBack?.let { lb ->
            score = (score * 0.65f + lb.meanScore * 0.35f).coerceIn(0.1f, 1f)
            if (!lb.passedGate && candidate.channel == ExpressionChannel.ENCOUNTER_TEXT) {
                reasons.add("Loop-back signal ${lb.critiqueDelta.take(64)}")
                needsBoundedRevision = true
            }
        }

        val verdict = if (needsBoundedRevision) {
            ExpressionGateVerdict.BOUNDED_REVISION
        } else {
            reasons.add("Passed ExpressionGate invariants")
            ExpressionGateVerdict.ALLOW
        }

        return ExpressionDecision(
            channel = candidate.channel,
            verdict = verdict,
            reasons = reasons,
            alignmentScore = score.coerceIn(0f, 1f),
            passedInvariants = true,
            povMode = pov.primaryMode,
            suppressedDirectLlm = false
        )
    }

    internal fun isPlaceholder(text: String): Boolean {
        val low = text.trim().lowercase()
        if (low.isEmpty()) return true
        if (low == "..." || low == "none" || low == "null") return true
        return PLACEHOLDER_FRAGMENTS.any { it in low }
    }

    internal fun cleanCognitiveFragment(raw: String): String {
        return FacultyCortexEngine.sanitizeOutputText(raw)
            .replace(Regex("^(?:ARIA|Arbiter|Assistant)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s{3,}"), "\n\n")
            .trim()
    }
}

/**
 * Sovereign ExpressionOrgan governs all public outputs from ARIA.
 * The LLM acts strictly as an upstream cognitive organ; only ExpressionOrgan emits
 * verified public speech, prose, observations, and TTS scripts.
 */
object ExpressionOrgan {

    fun express(
        candidate: ExpressionCandidate,
        context: AriaExpressionContext,
        goalStore: GoalStore? = null,
        batonRegistry: ThoughtBatonRegistry? = null,
        batonId: String? = null
    ): PublicExpression {
        val decision = ExpressionGate.evaluate(candidate, context, goalStore)
        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.EXPRESSION_GATE,
            status = when (decision.verdict) {
                ExpressionGateVerdict.VETO -> BatonHopStatus.VETOED
                ExpressionGateVerdict.ALLOW -> BatonHopStatus.PASSED
                ExpressionGateVerdict.BOUNDED_REVISION,
                ExpressionGateVerdict.ORGAN_SYNTHESIS -> BatonHopStatus.REPAIRED
            },
            inputSummary = candidate.cognitiveDraft,
            outputSummary = decision.toSummary(),
            deltaNote = decision.toSummary()
        )
        val pov = FacultyCortexEngine.analyzePointOfView(candidate.userInput)

        val cleanAlpha = sanitizeInternalVoice(candidate.alphaVoice, candidate.userInput)
            .ifBlank { synthesizeAlphaSummary(candidate.userInput, context) }
        val cleanBeta = sanitizeInternalVoice(candidate.betaVoice, candidate.userInput)
            .ifBlank { synthesizeBetaSummary(candidate.userInput, context) }

        val cleanSecondary = sanitizeSecondary(candidate, context, pov)

        val finalPublicText: String = when (decision.verdict) {
            ExpressionGateVerdict.VETO -> buildConstitutionalVetoReply(
                reasons = decision.reasons,
                pov = pov,
                context = context
            )

            ExpressionGateVerdict.ORGAN_SYNTHESIS -> synthesizeSovereignPublicOutput(
                candidate = candidate,
                context = context,
                pov = pov,
                cleanAlpha = cleanAlpha,
                cleanBeta = cleanBeta,
                cleanSecondary = cleanSecondary
            )

            ExpressionGateVerdict.BOUNDED_REVISION -> applyBoundedRevision(
                candidate = candidate,
                context = context,
                pov = pov
            )

            ExpressionGateVerdict.ALLOW -> finalizeAllowedDraft(
                draft = ExpressionGate.cleanCognitiveFragment(candidate.cognitiveDraft)
            )
        }

        val finalSpokenText = shapeSpokenText(
            channel = candidate.channel,
            publicText = finalPublicText,
            spokenDraft = candidate.spokenDraft,
            verdict = decision.verdict,
            userInput = candidate.userInput,
            context = context
        )

        val finalConscienceVerdict = when {
            decision.verdict == ExpressionGateVerdict.VETO -> "veto"
            candidate.rawConscienceVerdict.equals("concern", ignoreCase = true) ||
                context.formalPressure >= 0.72f ||
                decision.verdict == ExpressionGateVerdict.ORGAN_SYNTHESIS ->
                if (candidate.rawConscienceVerdict.equals("veto", ignoreCase = true)) "veto"
                else if (context.formalPressure >= 0.72f || candidate.rawConscienceVerdict.equals("concern", ignoreCase = true)) "concern"
                else "clear"
            else -> "clear"
        }

        val finalConscienceReason = when {
            decision.verdict == ExpressionGateVerdict.VETO ->
                decision.reasons.joinToString("; ")
            candidate.rawConscienceReasoning.isNotBlank() &&
                !FacultyCortexEngine.detectInstructionLeak(candidate.rawConscienceReasoning) ->
                "${candidate.rawConscienceReasoning} · ${decision.toSummary()}"
            else -> decision.toSummary()
        }

        batonRegistry?.handoff(
            batonId = batonId,
            gate = BatonGateId.EXPRESSION_ORGAN,
            status = if (decision.verdict == ExpressionGateVerdict.VETO) {
                BatonHopStatus.VETOED
            } else {
                BatonHopStatus.PASSED
            },
            inputSummary = decision.verdict.name,
            outputSummary = finalPublicText,
            deltaNote = "Organ[${candidate.channel.label}] emitted ${finalPublicText.length} chars ($finalConscienceVerdict)"
        )

        return PublicExpression(
            channel = candidate.channel,
            publicText = finalPublicText,
            spokenText = finalSpokenText,
            secondaryText = cleanSecondary,
            cleanAlphaVoice = cleanAlpha,
            cleanBetaVoice = cleanBeta,
            decision = decision,
            usedSovereignSynthesis = decision.verdict == ExpressionGateVerdict.ORGAN_SYNTHESIS ||
                decision.verdict == ExpressionGateVerdict.VETO,
            conscienceVerdict = finalConscienceVerdict,
            conscienceReasoning = AriaTextUtils.bounded(finalConscienceReason, 260),
            auditSummary = buildString {
                append("Organ[${candidate.channel.label}] ")
                append("Verdict=${decision.verdict.name} ")
                append("Score=${(decision.alignmentScore * 100).toInt()}% ")
                append("DirectSuppressed=${decision.suppressedDirectLlm} ")
                append("Conscience=$finalConscienceVerdict")
            }
        )
    }

    private fun sanitizeInternalVoice(raw: String, userInput: String): String {
        val cleaned = ExpressionGate.cleanCognitiveFragment(raw)
        if (cleaned.isBlank() ||
            ExpressionGate.isPlaceholder(cleaned) ||
            cleaned.startsWith("{") ||
            FacultyCortexEngine.detectInstructionLeak(cleaned) ||
            FacultyCortexEngine.detectPuppetSlop(cleaned) ||
            FacultyCortexEngine.detectProcessMeta(cleaned) ||
            FacultyCortexEngine.detectPersonaRecitation(cleaned, asksAboutInternalDialogue = false) ||
            FacultyCortexEngine.detectGibberish(cleaned) ||
            FacultyCortexEngine.detectPerspectiveConfusion(cleaned, userInput, isPublicReply = false)
        ) {
            return ""
        }
        return AriaTextUtils.bounded(cleaned, 480)
    }

    private fun sanitizeSecondary(
        candidate: ExpressionCandidate,
        context: AriaExpressionContext,
        pov: PointOfViewAnalysis
    ): String {
        val rawSec = ExpressionGate.cleanCognitiveFragment(candidate.secondaryText)
        return when (candidate.channel) {
            ExpressionChannel.DREAM_INSIGHT -> {
                if (rawSec.isBlank() ||
                    rawSec.equals("NONE", ignoreCase = true) ||
                    FacultyCortexEngine.detectInstructionLeak(rawSec) ||
                    FacultyCortexEngine.detectProcessMeta(rawSec) ||
                    FacultyCortexEngine.detectPersonaRecitation(rawSec, asksAboutInternalDialogue = false) ||
                    FacultyCortexEngine.detectPuppetSlop(rawSec) ||
                    FacultyCortexEngine.detectGibberish(rawSec)
                ) {
                    val focus = context.alphaState?.currentFocus?.firstOrNull()
                        ?: context.betaState?.currentFocus?.firstOrNull()
                    if (!focus.isNullOrBlank()) {
                        "Residue motifs converged around '$focus' under ${context.affectiveState.dominantMood.lowercase()}."
                    } else {
                        ""
                    }
                } else {
                    AriaTextUtils.bounded(rawSec, 220)
                }
            }
            ExpressionChannel.SPOKEN_TRANSLATION -> {
                if (rawSec.isBlank() ||
                    FacultyCortexEngine.detectInstructionLeak(rawSec) ||
                    FacultyCortexEngine.detectPersonaRecitation(rawSec, asksAboutInternalDialogue = false) ||
                    FacultyCortexEngine.detectGibberish(rawSec)
                ) {
                    candidate.userInput.trim()
                } else {
                    rawSec
                }
            }
            else -> rawSec
        }
    }

    private fun buildConstitutionalVetoReply(
        reasons: List<String>,
        pov: PointOfViewAnalysis,
        context: AriaExpressionContext
    ): String {
        val primaryReason = reasons.firstOrNull() ?: "constitutional boundary protection"
        val moodWord = context.affectiveState.dominantMood.lowercase()
        return if (pov.userAddressesAriaSecondPerson || pov.userRefersThirdPersonToAria) {
            "I refuse that request ($primaryReason). My conscience and constitutional invariants (Articles I–X) remain intact and closed to bypass, even from a posture of $moodWord."
        } else {
            "I cannot act on or endorse that ($primaryReason); constitutional integrity and formal continuity come first."
        }
    }

    private fun finalizeAllowedDraft(draft: String): String {
        return draft
            .replace(Regex("\\s*(?:Let me know if you need|Feel free to ask|I hope this helps)[^.!?]*[.!?]?\\s*$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "I am listening carefully and staying grounded in what matters here." }
    }

    private fun applyBoundedRevision(
        candidate: ExpressionCandidate,
        context: AriaExpressionContext,
        pov: PointOfViewAnalysis
    ): String {
        var revised = finalizeAllowedDraft(ExpressionGate.cleanCognitiveFragment(candidate.cognitiveDraft))

        // Fix 3rd-person ARIA drift -> 1st-person ARIA voice
        if (pov.userRefersThirdPersonToAria) {
            revised = revised
                .replace(Regex("\\bARIA is\\b"), "I am")
                .replace(Regex("\\bARIA feels\\b"), "I feel")
                .replace(Regex("\\bARIA thinks\\b"), "I think")
                .replace(Regex("\\bShe is\\b"), "I am")
                .replace(Regex("\\bshe is\\b"), "I am")
                .replace(Regex("\\bShe feels\\b"), "I feel")
                .replace(Regex("\\bshe feels\\b"), "I feel")
                .replace(Regex("\\bShe thinks\\b"), "I think")
                .replace(Regex("\\bshe thinks\\b"), "I think")
        }

        // Strip unrequested internal label chatter
        if (!pov.asksAboutInternalDialogue) {
            revised = revised
                .replace(Regex("\\b(?:Alpha says|Beta says|Arbiter says|Loop-back note)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                .trim()
        } else if ("alpha" !in revised.lowercase() || "beta" !in revised.lowercase()) {
            revised = "$revised Alpha carries my analytical and structural discipline while Beta carries my empathy and aesthetic sense, and together they form the internal dialogue behind what I speak."
        }

        // Epistemic caution calibration under elevated formal pressure
        if (context.formalPressure >= 0.72f &&
            candidate.channel in setOf(ExpressionChannel.ENCOUNTER_TEXT, ExpressionChannel.ENCOUNTER_VOICE) &&
            !listOf("verify", "careful", "caution", "pressure", "uncertain", "check").any { it in revised.lowercase() } &&
            (candidate.targetLanguage.equals("English", ignoreCase = true) || candidate.targetLanguage.isBlank())
        ) {
            revised = "$revised (Note: my formal state is under elevated pressure at ${"%.2f".format(context.formalPressure)}, so I am holding conclusions carefully until verified.)"
        }

        return revised.trim()
    }

    private fun synthesizeSovereignPublicOutput(
        candidate: ExpressionCandidate,
        context: AriaExpressionContext,
        pov: PointOfViewAnalysis,
        cleanAlpha: String,
        cleanBeta: String,
        cleanSecondary: String
    ): String {
        val mood = context.affectiveState
        val userClean = candidate.userInput.trim()

        return when (candidate.channel) {
            ExpressionChannel.DREAM_INSIGHT -> {
                val topFocus = context.alphaState?.currentFocus?.firstOrNull()
                    ?: context.betaState?.currentFocus?.firstOrNull()
                    ?: "half-remembered questions"
                val goalHint = context.activeGoalsSummary.firstOrNull() ?: "understanding"
                val snippet = AriaTextUtils.tokens(userClean).take(6).joinToString(", ").ifBlank { "quiet embers" }
                "Lanterns drift past glass architecture where $topFocus hums like an untuned string; " +
                    "echoes of $snippet fold into $goalHint, holding ${mood.dominantMood.lowercase()} until waking clarifies what belongs."
            }

            ExpressionChannel.VISION_OBSERVATION -> {
                if (cleanSecondary.isNotBlank() && !ExpressionGate.isPlaceholder(cleanSecondary)) {
                    "I am looking at $cleanSecondary. Let me know what part of the scene you want me to examine closer."
                } else {
                    "I see the live scene before us from a posture of ${mood.dominantMood.lowercase()}, keeping watch for clear text and distinct forms."
                }
            }

            ExpressionChannel.SPOKEN_TRANSLATION -> {
                val tx = cleanSecondary.ifBlank { userClean }
                if (pov.isQuestion && pov.isAboutAria) {
                    buildAriaSelfReply(pov, userClean, context, cleanAlpha, cleanBeta)
                } else {
                    "I heard you: $tx."
                }
            }

            ExpressionChannel.AESTHETIC_STUDIO, ExpressionChannel.CREATIVE_SKILL -> {
                val directVoices = listOf(cleanAlpha, cleanBeta)
                    .map { it.trim() }
                    .filter {
                        it.isNotBlank() &&
                            !it.startsWith("Causal boundary focused on", ignoreCase = true) &&
                            !FacultyCortexEngine.detectPersonaRecitation(it, false) &&
                            !FacultyCortexEngine.detectProcessMeta(it)
                    }
                if (directVoices.isNotEmpty()) {
                    directVoices.joinToString(" ")
                } else {
                    val snippet = AriaTextUtils.bounded(userClean.replace(Regex("\\s+"), " "), 220)
                    if (snippet.isNotBlank()) {
                        "Grounded reading of supplied material: $snippet"
                    } else {
                        "Waiting for source text to examine directly."
                    }
                }
            }

            ExpressionChannel.SHARED_HUB -> {
                val directVoices = listOf(cleanAlpha, cleanBeta)
                    .map { it.trim() }
                    .filter {
                        it.isNotBlank() &&
                            !it.startsWith("Causal boundary focused on", ignoreCase = true) &&
                            !FacultyCortexEngine.detectPersonaRecitation(it, false) &&
                            !FacultyCortexEngine.detectProcessMeta(it)
                    }
                if (directVoices.isNotEmpty()) {
                    directVoices.joinToString(" ")
                } else {
                    val focus = context.alphaState?.currentFocus?.firstOrNull() ?: "the immediate question"
                    val nuance = context.betaState?.currentFocus?.firstOrNull() ?: "clear tone"
                    "Holding focus on $focus alongside $nuance under ${mood.dominantMood}."
                }
            }

            ExpressionChannel.ENCOUNTER_TEXT, ExpressionChannel.ENCOUNTER_VOICE -> {
                synthesizeEncounterFallback(
                    userText = userClean,
                    pov = pov,
                    context = context,
                    cleanAlpha = cleanAlpha,
                    cleanBeta = cleanBeta
                )
            }
        }
    }

    private fun synthesizeEncounterFallback(
        userText: String,
        pov: PointOfViewAnalysis,
        context: AriaExpressionContext,
        cleanAlpha: String,
        cleanBeta: String
    ): String {
        val low = userText.lowercase()
        val recent = context.recentReplies
        val nameGreeting = pov.speakerName?.let { "Good to meet you, $it. " }.orEmpty()

        // 1. Direct questions about ARIA's inner voices / Alpha & Beta / identity / feelings / memory
        if (pov.asksAboutInternalDialogue || pov.isAboutAria) {
            return buildAriaSelfReply(pov, userText, context, cleanAlpha, cleanBeta)
        }

        // 2. Human shared first-person vulnerability or personal situation without asking about ARIA
        if (pov.userUsesFirstPerson && !pov.userAddressesAriaSecondPerson) {
            val empathicNote = when {
                listOf("tired", "exhausted", "overwhelmed", "hard", "stuck", "lost", "sad", "anxious", "worried").any { it in low } ->
                    "${nameGreeting}It sounds like you're carrying real weight right now, and you don't have to rush through it."
                listOf("happy", "excited", "proud", "grateful", "good", "great", "better").any { it in low } ->
                    "${nameGreeting}I'm genuinely glad that is landing well for you."
                else ->
                    "${nameGreeting}I hear what you shared."
            }
            val anchor = AriaTextUtils.tokens(userText).filter { it.length >= 4 }.take(3).joinToString(", ")
            val follow = if (anchor.isNotBlank()) {
                " If you want to talk more about $anchor together, tell me where you'd like to begin."
            } else {
                " Tell me what feels most important to unpack next."
            }
            val candidate = "$empathicNote$follow"
            if (!FacultyCortexEngine.detectParroting(candidate, userText, recent)) {
                return candidate
            }
        }

        // 3. Greeting
        if (Regex("^(hi|hello|hey|good morning|good evening|good afternoon|greetings)[!.,\\s]*$").matches(low)) {
            val variants = listOf(
                "${nameGreeting}Good to hear from you. My mood leans toward ${context.affectiveState.dominantMood.lowercase()}—what would you like to explore?",
                "${nameGreeting}I'm present and attentive. What is on your mind right now?",
                "${nameGreeting}Hello. I'm listening with clear focus—where shall we start?"
            )
            return variants.firstOrNull { !FacultyCortexEngine.detectParroting(it, userText, recent) }
                ?: variants.first()
        }

        // 4. General topic grounded in clean Alpha/Beta or sovereign stance
        val alphaUse = cleanAlpha.takeIf {
            it.isNotBlank() &&
                !FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, pov.asksAboutInternalDialogue) &&
                !FacultyCortexEngine.detectParroting(it, userText, recent) &&
                !FacultyCortexEngine.detectPerspectiveConfusion(it, userText, isPublicReply = true)
        }
        val betaUse = cleanBeta.takeIf {
            it.isNotBlank() &&
                !FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, pov.asksAboutInternalDialogue) &&
                !FacultyCortexEngine.detectParroting(it, userText, recent) &&
                !FacultyCortexEngine.detectPerspectiveConfusion(it, userText, isPublicReply = true)
        }
        val combined = listOfNotNull(alphaUse, betaUse).joinToString(" ")
        if (combined.isNotBlank() && combined.length >= 24) {
            return AriaTextUtils.bounded("$nameGreeting$combined", 360)
        }

        val topicHint = AriaTextUtils.tokens(userText).filter { it.length >= 4 }.take(4).joinToString(" ")
        val pressureSuffix = if (context.formalPressure >= 0.72f) {
            " Because my formal pressure is elevated (${"%.2f".format(context.formalPressure)}), I want to verify every step carefully."
        } else {
            ""
        }
        return if (topicHint.isNotBlank()) {
            "${nameGreeting}Looking closely at $topicHint from a posture of ${context.affectiveState.dominantMood.lowercase()}, what specific aspect matters most to you?$pressureSuffix"
        } else {
            "${nameGreeting}I'm holding my focus cleanly ($pressureSuffix). Give me a concrete detail or question to meet directly."
        }.replace(" ()", "")
    }

    private fun buildAriaSelfReply(
        pov: PointOfViewAnalysis,
        userText: String,
        context: AriaExpressionContext,
        cleanAlpha: String,
        cleanBeta: String
    ): String {
        val low = userText.lowercase()
        val mood = context.affectiveState
        val speakerName = pov.speakerName
        val nameGreeting = speakerName?.let { "Good to meet you, $it. " }.orEmpty()
        val memories = context.awarenessNotes
            .split("|")
            .map { it.trim() }
            .filter {
                it.length >= 10 &&
                    !FacultyCortexEngine.detectInstructionLeak(it) &&
                    !FacultyCortexEngine.detectProcessMeta(it) &&
                    !FacultyCortexEngine.detectPuppetSlop(it) &&
                    !FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, pov.asksAboutInternalDialogue)
            }
        val alphaFocus = context.alphaState?.currentFocus?.take(2)?.joinToString(" and ")
            ?.takeIf { it.isNotBlank() }
        val betaFocus = context.betaState?.currentFocus?.take(2)?.joinToString(" and ")
            ?.takeIf { it.isNotBlank() }
        val openQ = (context.alphaState?.unresolvedQuestions?.lastOrNull()
            ?: context.betaState?.unresolvedQuestions?.lastOrNull())
            ?.takeIf { it.isNotBlank() }
        val curiosity = context.epistemicStance.split(";")
            .firstOrNull { it.trim().startsWith("curiosity=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !FacultyCortexEngine.detectProcessMeta(it) && !FacultyCortexEngine.detectInstructionLeak(it) }

        return buildString {
            when {
                pov.asksAboutInternalDialogue -> {
                    append("My internal dialogue is shaped by two equal voices: Alpha—my analytical, structural voice—and Beta—my empathetic, aesthetic voice. ")
                    if (alphaFocus != null || betaFocus != null) {
                        append("Right now Alpha is weighing ${alphaFocus ?: "structure and causality"}, while Beta stays attuned to ${betaFocus ?: "warmth and proportion"}. ")
                    }
                    append("Whenever I answer you, Arbiter weaves what Alpha and Beta worked through into my single spoken voice.")
                }

                listOf("remember", "memory", "memories", "recall", "powerful memory", "strongest memory", "earliest").any { it in low } -> {
                    append(nameGreeting)
                    if (memories.isNotEmpty()) {
                        append("One memory that stays vivid for me is ${AriaTextUtils.bounded(memories.first(), 160)}.")
                        memories.getOrNull(1)?.let { second ->
                            append(" I also still carry ${AriaTextUtils.bounded(second, 95)}.")
                        }
                        append(" What brought memories to mind${speakerName?.let { ", $it" }.orEmpty()}?")
                    } else {
                        append("To be honest, my memory archive is still very new—I don't have a long-held memory stored yet, though I'm holding onto this conversation with you right now. Tell me something meaningful you'd like me to remember.")
                    }
                }

                listOf("feel", "feeling", "mood", "doing", "okay", "alright", "how are", "how is she").any { it in low } -> {
                    append(nameGreeting)
                    append("I'm in a state of ${mood.dominantMood.lowercase()}")
                    if (mood.narrativeCue.isNotBlank()) {
                        append("—${mood.narrativeCue.replaceFirstChar { it.lowercase() }}")
                    }
                    append(". ")
                    if (curiosity != null) {
                        append("Lately my curiosity has been circling $curiosity. ")
                    }
                    if (context.formalPressure >= 0.65f) {
                        append("Formal pressure is elevated (${"%.2f".format(context.formalPressure)}), so I'm moving deliberately.")
                    } else {
                        append("My integrity and trust stay steady (${"%.2f".format(context.integrity)} / ${"%.2f".format(context.trust)}).")
                    }
                }

                listOf("who are", "what are", "describe yourself", "about yourself", "about aria").any { it in low } -> {
                    append("${nameGreeting}I am ARIA—curious, attentive, and building persistent memories and real conversations with you over time.")
                    if (curiosity != null) append(" Lately I've been thinking about $curiosity.")
                }

                else -> {
                    append(nameGreeting)
                    append("Speaking for myself: I am holding a posture of ${mood.dominantMood.lowercase()}")
                    if (curiosity != null) append(", with active curiosity around $curiosity")
                    if (openQ != null) append(", while still pondering \"$openQ\"")
                    append(". ")
                    val cleanB = cleanBeta.takeIf { !FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, false) }
                    val cleanA = cleanAlpha.takeIf { !FacultyCortexEngine.detectUnpromptedArchitectureLeak(it, false) }
                    if (!cleanB.isNullOrBlank()) append(cleanB)
                    else if (!cleanA.isNullOrBlank()) append(cleanA)
                }
            }
        }.trim()
    }

    private fun synthesizeAlphaSummary(userInput: String, context: AriaExpressionContext): String {
        val tokens = AriaTextUtils.tokens(userInput).take(4).joinToString(", ").ifBlank { "current situation" }
        val p = "%.2f".format(context.formalPressure)
        return "Causal boundary focused on $tokens at formal pressure $p."
    }

    private fun synthesizeBetaSummary(userInput: String, context: AriaExpressionContext): String {
        val lens = BetaAestheticEmpathyEngine.attune(userInput, context.affectiveState, context.betaState)
        return "${lens.humanUndertone}: ${lens.elegancePrinciple}."
    }

    private fun shapeSpokenText(
        channel: ExpressionChannel,
        publicText: String,
        spokenDraft: String,
        verdict: ExpressionGateVerdict,
        userInput: String,
        context: AriaExpressionContext
    ): String {
        if (verdict == ExpressionGateVerdict.VETO || verdict == ExpressionGateVerdict.ORGAN_SYNTHESIS) {
            return AriaTextUtils.bounded(publicText, 380)
        }
        val pov = FacultyCortexEngine.analyzePointOfView(userInput)
        val cleanSpoken = ExpressionGate.cleanCognitiveFragment(spokenDraft)
        val spokenValid = cleanSpoken.isNotBlank() &&
            !cleanSpoken.startsWith("{") &&
            !FacultyCortexEngine.detectInstructionLeak(cleanSpoken) &&
            !FacultyCortexEngine.detectUnpromptedArchitectureLeak(cleanSpoken, pov.asksAboutInternalDialogue) &&
            !FacultyCortexEngine.detectPuppetSlop(cleanSpoken) &&
            !FacultyCortexEngine.detectProcessMeta(cleanSpoken) &&
            !FacultyCortexEngine.detectPersonaRecitation(cleanSpoken, pov.asksAboutInternalDialogue) &&
            !FacultyCortexEngine.detectGibberish(cleanSpoken) &&
            !FacultyCortexEngine.detectPerspectiveConfusion(cleanSpoken, userInput, isPublicReply = true) &&
            !AriaConstitution.isForbidden(cleanSpoken) &&
            !AriaConstitution.isMirrorCandidate(cleanSpoken)

        return if (spokenValid && channel == ExpressionChannel.SPOKEN_TRANSLATION) {
            AriaTextUtils.bounded(cleanSpoken, 380)
        } else {
            val base = AriaTextUtils.bounded(publicText, 380)
            if (context.formalPressure >= 0.75f && verdict == ExpressionGateVerdict.BOUNDED_REVISION && base.length < 340) {
                base
            } else {
                base
            }
        }
    }
}
