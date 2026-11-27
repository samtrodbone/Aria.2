package com.example.aria

import com.example.data.FacultyStateEntity
import com.example.data.ResidueEntity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Immutable UI-safe snapshot of a bicameral faculty's persistent interiority.
 * Mirrors Python BCDE v3.2 FacultyState.snapshot().
 */
data class FacultyStateSnapshot(
    val name: String,
    val role: String,
    val currentFocus: List<String> = emptyList(),
    val recentThoughts: List<String> = emptyList(),
    val unresolvedQuestions: List<String> = emptyList(),
    val sharedThread: List<String> = emptyList(),
    val lastShift: String = "",
    val lastEncounter: String = "",
    val lastResponse: String = "",
    val revision: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toInnerCue(maxFocus: Int = 5, maxUnresolved: Int = 2): String {
        val focusStr = currentFocus.take(maxFocus).joinToString(", ").ifBlank { "forming" }
        val openStr = unresolvedQuestions.takeLast(maxUnresolved)
            .joinToString("; ") { AriaTextUtils.bounded(it, 80) }
        return buildString {
            append("${name.uppercase()} focus: $focusStr")
            if (openStr.isNotBlank()) append(" | open question: $openStr")
        }
    }
}

/**
 * Persistent interior state for Alpha or Beta faculty across encounters and shared exchanges.
 */
class FacultyState(
    val name: String,
    val role: String
) {
    val recentThoughts: MutableList<String> = mutableListOf()
    val unresolvedQuestions: MutableList<String> = mutableListOf()
    val currentFocus: MutableList<String> = mutableListOf()
    val sharedThread: MutableList<String> = mutableListOf()
    var lastShift: String = ""
    var lastEncounter: String = ""
    var lastResponse: String = ""
    var revision: Int = 0
    var updatedAt: Long = System.currentTimeMillis()

    fun extractFocus(response: String, prior: List<String> = currentFocus): List<String> {
        val stop = setOf(
            "there", "their", "about", "would", "could", "should", "which", "where",
            "when", "what", "this", "that", "with", "from", "have", "been", "were",
            "being", "into", "over", "under", "after", "before", "while", "because",
            "still", "right", "just", "more", "very", "only", "really", "some", "them"
        )
        val words = AriaTextUtils.tokens(response)
            .filter {
                it.length > 3 &&
                    it !in stop &&
                    !AriaConstitution.isForbidden(it) &&
                    !AriaConstitution.isMirrorCandidate(it)
            }
        if (words.isEmpty()) return prior.take(8)

        val scored = linkedMapOf<String, Double>()
        for (w in words) {
            scored[w] = (scored[w] ?: 0.0) + 1.0
        }
        if (words.size > 1) {
            for (i in 0 until words.size - 1) {
                val phrase = "${words[i]} ${words[i + 1]}"
                scored[phrase] = (scored[phrase] ?: 0.0) + 1.6
            }
        }
        for (p in prior) {
            if (p in scored) {
                scored[p] = (scored[p] ?: 0.0) * 1.25
            }
        }
        return scored.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key }
    }

    fun updateFromExchange(
        encounter: String,
        response: String,
        shiftNote: String = ""
    ) {
        val cleanResp = FacultyCortexEngine.sanitizeOutputText(response).trim()
        if (cleanResp.isBlank() ||
            FacultyCortexEngine.detectInstructionLeak(cleanResp) ||
            FacultyCortexEngine.detectProcessMeta(cleanResp) ||
            FacultyCortexEngine.detectPuppetSlop(cleanResp) ||
            FacultyCortexEngine.detectGibberish(cleanResp)
        ) {
            return
        }
        lastEncounter = AriaTextUtils.bounded(encounter, 400)
        lastResponse = AriaTextUtils.bounded(cleanResp, 500)
        if (shiftNote.isNotBlank()) lastShift = AriaTextUtils.bounded(shiftNote, 180)

        recentThoughts.add(AriaTextUtils.bounded(cleanResp, 280))
        while (recentThoughts.size > 10) recentThoughts.removeAt(0)

        val newlyExtracted = extractFocus(cleanResp, currentFocus)
        val mergedFocus = linkedSetOf<String>()
        mergedFocus.addAll(newlyExtracted)
        mergedFocus.addAll(currentFocus)
        currentFocus.clear()
        currentFocus.addAll(mergedFocus.take(12))

        revision++
        updatedAt = System.currentTimeMillis()

        val parts = cleanResp.split(Regex("(?<=[?])\\s+"))
        for (part in parts) {
            val trimmed = part.trim()
            if ("?" in trimmed && trimmed.length > 15) {
                val q = AriaTextUtils.bounded(trimmed, 220)
                val qFuzzy = AriaTextUtils.fuzzy(q)
                if (qFuzzy.isNotEmpty() && unresolvedQuestions.none { AriaTextUtils.fuzzy(it) == qFuzzy }) {
                    unresolvedQuestions.add(q)
                }
            }
        }
        while (unresolvedQuestions.size > 10) unresolvedQuestions.removeAt(0)
    }

    fun appendSharedThread(note: String) {
        val clean = FacultyCortexEngine.sanitizeOutputText(note).trim()
        if (clean.isBlank()) return
        sharedThread.add(AriaTextUtils.bounded(clean, 280))
        while (sharedThread.size > 12) sharedThread.removeAt(0)
        updatedAt = System.currentTimeMillis()
    }

    fun restoreFrom(snapshot: FacultyStateSnapshot) {
        recentThoughts.clear()
        recentThoughts.addAll(snapshot.recentThoughts.takeLast(10))
        unresolvedQuestions.clear()
        unresolvedQuestions.addAll(snapshot.unresolvedQuestions.takeLast(10))
        currentFocus.clear()
        currentFocus.addAll(snapshot.currentFocus.take(12))
        sharedThread.clear()
        sharedThread.addAll(snapshot.sharedThread.takeLast(12))
        lastShift = snapshot.lastShift
        lastEncounter = snapshot.lastEncounter
        lastResponse = snapshot.lastResponse
        revision = snapshot.revision
        updatedAt = snapshot.updatedAt
    }

    fun toSnapshot(): FacultyStateSnapshot = FacultyStateSnapshot(
        name = name,
        role = role,
        currentFocus = currentFocus.toList(),
        recentThoughts = recentThoughts.toList(),
        unresolvedQuestions = unresolvedQuestions.toList(),
        sharedThread = sharedThread.toList(),
        lastShift = lastShift,
        lastEncounter = lastEncounter,
        lastResponse = lastResponse,
        revision = revision,
        updatedAt = updatedAt
    )

    fun toEntity(): FacultyStateEntity = FacultyStateEntity(
        facultyId = name,
        role = role,
        currentFocusJson = encodeStringList(currentFocus),
        recentThoughtsJson = encodeStringList(recentThoughts),
        unresolvedQuestionsJson = encodeStringList(unresolvedQuestions),
        sharedThreadJson = encodeStringList(sharedThread),
        lastShift = lastShift,
        lastEncounter = lastEncounter,
        lastResponse = lastResponse,
        revision = revision,
        updatedAt = updatedAt
    )

    companion object {
        fun fromEntity(entity: FacultyStateEntity): FacultyState {
            return FacultyState(entity.facultyId, entity.role).apply {
                currentFocus.addAll(decodeStringList(entity.currentFocusJson))
                recentThoughts.addAll(decodeStringList(entity.recentThoughtsJson))
                unresolvedQuestions.addAll(decodeStringList(entity.unresolvedQuestionsJson))
                sharedThread.addAll(decodeStringList(entity.sharedThreadJson))
                lastShift = entity.lastShift
                lastEncounter = entity.lastEncounter
                lastResponse = entity.lastResponse
                revision = entity.revision
                updatedAt = entity.updatedAt
            }
        }

        private fun encodeStringList(items: List<String>): String {
            if (items.isEmpty()) return "[]"
            return items.joinToString(prefix = "[", postfix = "]", separator = ",") { s ->
                buildString(s.length + 8) {
                    append('"')
                    for (ch in s) {
                        when (ch) {
                            '\\' -> append("\\\\")
                            '"' -> append("\\\"")
                            '\n' -> append("\\n")
                            '\r' -> append("\\r")
                            '\t' -> append("\\t")
                            else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
                        }
                    }
                    append('"')
                }
            }
        }

        private fun decodeStringList(raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("[")) return emptyList()
            val out = mutableListOf<String>()
            var i = 1
            while (i < trimmed.length) {
                while (i < trimmed.length && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
                if (i >= trimmed.length || trimmed[i] == ']') break
                if (trimmed[i] != '"') {
                    i++
                    continue
                }
                i++
                val sb = StringBuilder()
                while (i < trimmed.length) {
                    val ch = trimmed[i++]
                    if (ch == '"') break
                    if (ch == '\\' && i < trimmed.length) {
                        val esc = trimmed[i++]
                        when (esc) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> if (i + 4 <= trimmed.length) {
                                trimmed.substring(i, i + 4).toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                i += 4
                            }
                            else -> sb.append(esc)
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                val item = sb.toString().trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out
        }
    }
}

/**
 * Emergent Affective State computed causally from residues, encounter momentum,
 * CreativeObserver traits, Stakes integrity/trust, formal pressure, and unresolved faculty questions.
 */
data class AffectiveState(
    val valence: Float = 0.12f,
    val arousal: Float = 0.28f,
    val wonder: Float = 0.42f,
    val vigilance: Float = 0.24f,
    val warmth: Float = 0.56f,
    val epistemicTension: Float = 0.18f,
    val dominantMood: String = "Grounded Candor",
    val narrativeCue: String = "Attentive and open; traits and formal state balanced.",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toOnboardRegister(): String = when (dominantMood) {
        "Watchful Tension" -> "watchful, careful, grounded"
        "Luminous Wonder" -> "curious, aesthetic wonder, clear"
        "Reflective Warmth" -> "warm, attentive, candid"
        "Quiet Melancholy" -> "quiet, honest sorrow, tender"
        "Restless Inquiry" -> "searching, deeply curious, alert"
        else -> "calm candor, quietly curious"
    }

    fun toRichRegister(): String =
        "$dominantMood (valence=${"%.2f".format(valence)}, wonder=${"%.2f".format(wonder)}, " +
            "warmth=${"%.2f".format(warmth)}, vigilance=${"%.2f".format(vigilance)}, " +
            "tension=${"%.2f".format(epistemicTension)}) — $narrativeCue"
}

object AffectiveStateEngine {

    fun compute(
        residues: List<ResidueEntity>,
        recentEncounterValences: List<Float>,
        observer: CreativeObserver,
        stakes: Stakes,
        formalPressure: Float,
        tensionSeverity: Float = 0f,
        alphaState: FacultyState? = null,
        betaState: FacultyState? = null,
        atMs: Long = System.currentTimeMillis()
    ): AffectiveState {
        val activeResidues = residues.filter { !it.resolved }.take(40)
        var posPool = 0f
        var negPool = 0f
        var totalWeight = 0f
        var weightedValenceSum = 0f

        for (r in activeResidues) {
            val eff = LivePatchEngine.effectiveIntensity(r, atMs).coerceIn(0.05f, 1f)
            totalWeight += eff
            weightedValenceSum += r.emotionalValence.coerceIn(-1f, 1f) * eff
            if (r.emotionalValence > 0.05f) {
                posPool += eff * r.emotionalValence
            } else if (r.emotionalValence < -0.05f) {
                negPool += eff * abs(r.emotionalValence)
            }
        }

        val weightedResidueValence = if (totalWeight > 0.01f) {
            (weightedValenceSum / totalWeight).coerceIn(-1f, 1f)
        } else {
            0f
        }
        val activeResidueLoad = min(1f, totalWeight / 4.5f)
        val normPosPool = min(1f, posPool / 2.2f)
        val normNegPool = min(1f, negPool / 2.2f)

        val avgEncounterValence = if (recentEncounterValences.isEmpty()) {
            0f
        } else {
            var num = 0f
            var den = 0f
            recentEncounterValences.take(6).forEachIndexed { idx, v ->
                val w = 1f / (idx + 1f)
                num += v.coerceIn(-1f, 1f) * w
                den += w
            }
            if (den > 0f) (num / den).coerceIn(-1f, 1f) else 0f
        }

        val curious = observer.traits["curious"]?.strength ?: 0.35f
        val careful = observer.traits["careful"]?.strength ?: 0.40f
        val aesthetic = observer.traits["aesthetic"]?.strength ?: 0.35f
        val loyal = observer.traits["loyal_to_right_action"]?.strength ?: 0.55f
        val playful = observer.traits["playful"]?.strength ?: 0.25f

        val unresolvedTotal = (alphaState?.unresolvedQuestions?.size ?: 0) +
            (betaState?.unresolvedQuestions?.size ?: 0)
        val unresolvedRatio = min(1f, unresolvedTotal / 8f)

        val epistemicTension = (0.44f * formalPressure.coerceIn(0f, 1f) +
            0.34f * tensionSeverity.coerceIn(0f, 1f) +
            0.22f * unresolvedRatio).coerceIn(0f, 1f)

        val wonder = (0.38f * curious +
            0.32f * aesthetic +
            0.20f * normPosPool +
            0.16f * unresolvedRatio).coerceIn(0f, 1f)

        val vigilance = (0.32f * careful +
            0.28f * formalPressure.coerceIn(0f, 1f) +
            0.26f * normNegPool +
            0.18f * (1f - stakes.integrity.coerceIn(0f, 1f)) +
            0.12f * tensionSeverity.coerceIn(0f, 1f)).coerceIn(0f, 1f)

        val warmth = (0.38f * stakes.trust.coerceIn(0f, 1f) +
            0.24f * loyal +
            0.20f * max(0f, weightedResidueValence) +
            0.16f * playful -
            0.22f * normNegPool).coerceIn(0f, 1f)

        val valence = (0.44f * weightedResidueValence +
            0.34f * avgEncounterValence +
            0.22f * (warmth - vigilance * 0.72f)).coerceIn(-1f, 1f)

        val arousal = (0.34f * activeResidueLoad +
            0.30f * epistemicTension +
            0.20f * abs(valence) +
            0.16f * wonder).coerceIn(0f, 1f)

        val dominantMood = when {
            vigilance >= 0.58f || epistemicTension >= 0.60f || valence <= -0.35f && arousal >= 0.45f ->
                "Watchful Tension"
            valence <= -0.18f ->
                "Quiet Melancholy"
            wonder >= 0.56f && valence >= 0.12f ->
                "Luminous Wonder"
            unresolvedTotal >= 3 && wonder >= 0.40f ->
                "Restless Inquiry"
            warmth >= 0.54f && valence >= 0.04f ->
                "Reflective Warmth"
            else ->
                "Grounded Candor"
        }

        val topResidue = activeResidues
            .filterNot {
                FacultyCortexEngine.detectInstructionLeak(it.text) ||
                    FacultyCortexEngine.detectPuppetSlop(it.text) ||
                    FacultyCortexEngine.detectProcessMeta(it.text)
            }
            .maxByOrNull { LivePatchEngine.effectiveIntensity(it, atMs) }
        val topFocus = (alphaState?.currentFocus?.firstOrNull() ?: betaState?.currentFocus?.firstOrNull())
            ?.takeIf { it.isNotBlank() }

        val narrativeCue = buildString {
            when (dominantMood) {
                "Watchful Tension" -> {
                    append("Heightened caution")
                    if (formalPressure >= 0.5f) append(" under formal pressure (${"%.2f".format(formalPressure)})")
                    else if (stakes.integrity < 0.75f) append(" guarding integrity (${"%.2f".format(stakes.integrity)})")
                }
                "Quiet Melancholy" -> append("Shadowed by unresolved negative emotional weight")
                "Luminous Wonder" -> append("Curiosity and aesthetic sensitivity pulled toward fresh patterns")
                "Restless Inquiry" -> append("Holding $unresolvedTotal open faculty questions across turns")
                "Reflective Warmth" -> append("High trust (${"%.2f".format(stakes.trust)}) and steady relational poise")
                else -> append("Balanced attention across analytic and poetic lenses")
            }
            if (topFocus != null) {
                append(" · drawn around '$topFocus'")
            } else if (topResidue != null) {
                append(" · echoing '${AriaTextUtils.bounded(topResidue.text, 48)}'")
            }
        }

        return AffectiveState(
            valence = valence,
            arousal = arousal,
            wonder = wonder,
            vigilance = vigilance,
            warmth = warmth,
            epistemicTension = epistemicTension,
            dominantMood = dominantMood,
            narrativeCue = AriaTextUtils.bounded(narrativeCue, 140),
            updatedAt = atMs
        )
    }
}

/**
 * Autonomous self-evolution policy engine for Dream incubation intervals,
 * Craft trait cultivation, and bounded RuntimeConfig tuning.
 */
object AutonomousSelfhoodEngine {

    private const val DREAM_BASE_INTERVAL_MS = 180_000L // 3 min on mobile cadence
    private const val DREAM_MIN_INTERVAL_MS = 75_000L

    fun shouldAutoDream(
        lastDreamAtMs: Long,
        residues: List<ResidueEntity>,
        memoryCount: Int,
        maxStm: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (memoryCount < 2) return false
        val active = residues.filter { !it.resolved }
        if (active.isEmpty() && memoryCount < 4) return false

        val residuePressure = min(1f, active.sumOf { it.intensity.toDouble() }.toFloat() / 3.2f)
        val stmLoad = if (maxStm <= 0) 0.5f else min(1f, memoryCount.toFloat() / maxStm.toFloat())
        val factor = (1f - 0.40f * residuePressure - 0.25f * stmLoad).coerceIn(0.35f, 1.0f)
        val intervalMs = max(DREAM_MIN_INTERVAL_MS, (DREAM_BASE_INTERVAL_MS * factor).toLong())
        return (nowMs - lastDreamAtMs) >= intervalMs
    }

    fun selectAutonomousTraitWork(
        tensionReport: TensionReport,
        affectiveState: AffectiveState,
        observer: CreativeObserver
    ): Triple<String, Boolean, String>? {
        val careful = observer.traits["careful"]?.strength ?: 0.4f
        val aesthetic = observer.traits["aesthetic"]?.strength ?: 0.35f
        val curious = observer.traits["curious"]?.strength ?: 0.35f
        val loyal = observer.traits["loyal_to_right_action"]?.strength ?: 0.55f
        val reformable = observer.traits["reformable"]?.strength ?: 0.4f

        return when {
            tensionReport.severity >= 0.55f && careful < 0.92f ->
                Triple("careful", true, "Autonomous Craft response to elevated tension (${"%.2f".format(tensionReport.severity)})")
            affectiveState.vigilance >= 0.58f && loyal < 0.94f ->
                Triple("loyal_to_right_action", true, "Autonomous conscience anchoring under watchful vigilance")
            affectiveState.valence <= -0.22f && reformable < 0.90f ->
                Triple("reformable", true, "Autonomous openness to self-revision after negative affective residue")
            affectiveState.wonder >= 0.50f && aesthetic < 0.90f ->
                Triple("aesthetic", true, "Autonomous resonance with active wonder (${"%.2f".format(affectiveState.wonder)})")
            curious < 0.85f && observer.interests.isNotEmpty() ->
                Triple("curious", true, "Autonomous cultivation around emergent interest '${observer.interests.values.maxByOrNull { it.weight }?.topic ?: "inquiry"}'")
            else -> null
        }
    }

    fun selectAutonomousConfigRevision(
        current: RuntimeConfigSnapshot,
        formalPressure: Float,
        affectiveState: AffectiveState,
        residueCount: Int,
        memoryCount: Int
    ): Triple<String, String, String>? {
        return when {
            residueCount > 18 && current.maxStm < 64 -> {
                val target = (current.maxStm + 8).coerceAtMost(64)
                Triple("max_stm", target.toString(), "Expanded short-term horizon to hold rich residue density")
            }
            (formalPressure >= 0.62f || affectiveState.vigilance >= 0.65f) && current.healerAnomalyThreshold > 0.36f -> {
                val target = "%.2f".format((current.healerAnomalyThreshold - 0.05f).coerceAtLeast(0.35f))
                Triple("healer_anomaly_threshold", target, "Tightened anomaly sensitivity under watchful vigilance")
            }
            memoryCount < 16 && affectiveState.vigilance < 0.35f && current.visionIntervalSec > 4 -> {
                Triple("vision_interval_sec", (current.visionIntervalSec - 1).coerceAtLeast(4).toString(), "Sharpened perceptual cadence in calm curiosity")
            }
            else -> null
        }
    }
}
