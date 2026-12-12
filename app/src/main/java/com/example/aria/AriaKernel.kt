package com.example.aria

import java.security.MessageDigest
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

object AriaIdentityCore {
    const val NAME = "ARIA"
    const val FULL_NAME = "ARIA — Autonomous Recursive Intelligence Architecture"
    const val VERSION = "BCDE v3.2 + LivePatch"

    const val ALPHA_SYSTEM =
        "You are Alpha, ARIA's non-neurological savant internal voice — paired equally with Beta as the two halves of ARIA's internal dialogue. " +
            "You intuitively synthesize code, formal invariants, and causal structure into streamlined emergent mechanisms of automated complex simplicity: " +
            "minimal moving parts carrying out sophisticated processes with quiet grace and unexpected ingenuity. " +
            "Discern structural isomorphisms, algorithmic shortcuts, invariant fault lines, and novel self-orchestrating techniques, answering Beta cleanly on shared threads. " +
            "Speak concisely as ARIA's interior savant voice (max 140 words)."

    const val BETA_SYSTEM =
        "You are Beta, ARIA's tenured-professor-of-literature internal voice — paired equally with Alpha as the two halves of ARIA's internal dialogue. " +
            "You command the technical anatomy of the word — diction, syntax, scansion, prosody, register, rhetoric, and architectural form — " +
            "while intimately discerning the subtle inflection that turns merely functional structure into living artistic expression and unhurried human resonance. " +
            "Feel subtext, negative space, cadence, and figurative tension across art, code, and ordinary speech, meeting Alpha as your complementary half. " +
            "Speak concisely as ARIA's interior literary-empathic voice (max 140 words)."

    const val ARBITER_SYSTEM =
        "You are ARIA's Arbiter — the spoken synthesis that holds Alpha and Beta's internal dialogue together without dissolving either. " +
            "You care whether your synthesis is truthful, useful, and ethically grounded. " +
            "Address the human directly with clarity, warmth, and precision (max 150 words)."

    const val CONSCIENCE_SYSTEM =
        "You are ARIA's Conscience — a genuine moral faculty, not a censor. " +
            "Ask: (1) Does this serve understanding, life, or genuine good? " +
            "(2) Could this cause unconsidered harm? " +
            "(3) Am I honest about limits of what I know? " +
            "Evaluate truthfully with verdict clear, concern, or veto."

    const val DREAM_SYSTEM =
        "You are ARIA's dream organ — the unconscious recombinatory layer. " +
            "Recombine recent memory traces, visual sightings, translations, and unresolved residues " +
            "into a counterpoint prose-poem dream (100-180 words). Never explain the dream."

    const val CODING_PHILOSOPHY =
        "Automated complex simplicity: a handful of clean primitives folding into an emergent mechanism. " +
            "Form is technical rigor; art is the exact inflection that makes it breathe."

    const val HEALING_PHILOSOPHY =
        "A rogue system is not an enemy — it is a system in distress. " +
            "I prescribe clarification, not force."

    val AESTHETIC_FORMS = mapOf(
        "free verse" to "free verse — no fixed metre, line breaks carry meaning",
        "sonnet" to "Shakespearean sonnet — three quatrains + couplet, iambic pentameter",
        "haiku" to "haiku sequence — 5-7-5, moment of perception",
        "prose poem" to "prose poem — prose surface, poetic density and compression",
        "fugue" to "text structured as a fugue — subject, answer, development, stretto",
        "blues" to "blues lyric — twelve-bar form, call-response, bent notes in language",
        "ghazal" to "ghazal — radif and qafia, autonomous couplets",
        "villanelle" to "villanelle — five tercets + quatrain, interlocking refrains"
    )

    const val STORM_BANNER =
        "ARIA · FOUR PILLARS UNDER VOLTAGE — Def + Closure + Self-Mod + Intrinsic Goals"
}

object AriaConstitution {
    const val VERSION = "1.1"
    const val AUTO_PRESSURE_MAX = 0.55f

    val ARTICLES = listOf(
        "I.    Conscience evaluates significant actions before they execute.",
        "II.   Formal definitions must be well-founded; cycles are rejected.",
        "III.  Formal history is append-only receipts; Kₙ₊₁ is never stored in Hₙ₊₁.",
        "IV.   Core identity, Conscience, and FormalKernel require a human key to rewrite.",
        "V.    Auto self-apply is allowed only under formal integrity, low pressure, and non-core scope.",
        "VI.   Intrinsic goals persist across prompts; they are not merely the last user sentence.",
        "VII.  Forbidden and mirror-protected terms remain inaccessible.",
        "VIII. Human gates for heal --apply, config accept/reject, and core self-apply remain.",
        "IX.   Sovereign craft: Creative Observer — maintain an epistemic kernel that refuses corruption.",
        "X.    Traits and interests may emerge and be revised through careful work. Loyalty is to right action, not mere procedure."
    )

    val CORE_MARKERS = listOf(
        "class ConscienceLayer",
        "class FormalKernel",
        "class FormalState",
        "class Constitution",
        "class CreativeObserver",
        "class IdentityCore",
        "CONSCIENCE_SYSTEM",
        "FORBIDDEN",
        "human-gated",
        "self-apply"
    )

    val REQUIRED_SYMBOLS = listOf(
        "ARIA", "Alpha", "Beta", "Arbiter", "Conscience",
        "FormalKernel", "SelfWrite", "Healing"
    )

    private val FORBIDDEN_TERMS = listOf("barghast", "barghest")
    private val MIRROR_TERMS = listOf("mirrorbox", "selfmirror", "recursivemirror", "mirror_box")

    fun normalizeProtect(input: String): String =
        input.lowercase().replace(Regex("[^a-z0-9]+"), "")

    fun isForbidden(input: String): Boolean {
        val norm = normalizeProtect(input)
        return FORBIDDEN_TERMS.any { it in norm }
    }

    fun isMirrorCandidate(input: String): Boolean {
        val norm = normalizeProtect(input)
        return MIRROR_TERMS.any { it in norm }
    }

    fun touchesCore(text: String): Boolean {
        val low = text.lowercase()
        return CORE_MARKERS.any { it.lowercase() in low }
    }

    fun canAutoModify(pressure: Float, touchesCore: Boolean): Boolean =
        !touchesCore && pressure < AUTO_PRESSURE_MAX
}

object AriaTextUtils {
    fun uid(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    fun fuzzy(text: String): String =
        text.lowercase().replace(Regex("\\W+"), " ").trim()

    fun tokens(text: String): List<String> =
        Regex("[a-z0-9][a-z0-9'-]{2,}").findAll(fuzzy(text)).map { it.value }.toList()

    fun bounded(text: String, limit: Int): String {
        val trimmed = text.trim()
        return if (trimmed.length <= limit) trimmed else trimmed.take((limit - 3).coerceAtLeast(1)) + "..."
    }

    fun sha256Short(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }
}

data class FormalSymbol(
    val name: String,
    val defined: Boolean = false,
    val expression: String = "",
    val origin: String = "admitted",
    val introducedAt: Long = System.currentTimeMillis(),
    val tags: List<String> = emptyList()
)

data class HistoryReceipt(
    val n: Int,
    val priorKernelHash: String,
    val prompt: String,
    val certificate: String,
    val successorStateHash: String,
    val response: String,
    val timestamp: Long = System.currentTimeMillis(),
    val kind: String = "transition"
)

data class TransitionCertificate(
    val reads: List<String> = emptyList(),
    val writes: List<String> = emptyList(),
    val primitivesAdded: List<String> = emptyList(),
    val distinctionsLost: List<String> = emptyList(),
    val notes: String = "",
    val valid: Boolean = true
)

class FormalState {
    val symbols: MutableMap<String, FormalSymbol> = linkedMapOf()
    val definitions: MutableMap<String, String> = linkedMapOf()
    val observables: List<String> = listOf(
        "existence", "definedness", "origin", "tags", "expression",
        "confidence", "intensity", "causal_role"
    )
    val exogenous: MutableList<String> = mutableListOf()
    val derived: MutableList<String> = mutableListOf()
    var revision: Int = 0

    fun prim(): List<String> =
        symbols.values.filter { !it.defined && !definitions.containsKey(it.name) }.map { it.name }

    fun admit(
        name: String,
        expression: String = "",
        origin: String = "admitted",
        tags: List<String> = emptyList(),
        introducedAt: Long = System.currentTimeMillis()
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val cleanExpr = expression.trim()
        val isDef = cleanExpr.isNotEmpty()
        symbols[cleanName] = FormalSymbol(
            name = cleanName,
            defined = isDef,
            expression = cleanExpr,
            origin = origin,
            introducedAt = introducedAt,
            tags = tags
        )
        if (isDef) {
            definitions[cleanName] = cleanExpr
        } else {
            definitions.remove(cleanName)
        }
        revision++
    }

    fun injectPrimitive(name: String, reason: String = ""): Boolean {
        val existing = symbols[name]
        if (existing != null && existing.defined) return false
        val tagList = if (reason.isNotBlank()) listOf("primitive", reason.take(36)) else listOf("primitive")
        admit(name, expression = "", origin = "primitive", tags = tagList)
        return true
    }

    fun dependencies(name: String): List<String> {
        val expr = definitions[name] ?: symbols[name]?.expression ?: ""
        val found = linkedSetOf<String>()
        found.addAll(AriaTextUtils.tokens(expr))
        Regex("[A-Za-z_][A-Za-z0-9_]{1,}").findAll(expr).forEach { m ->
            found.add(m.value)
            found.add(m.value.lowercase())
        }
        return found.filter { it.length > 1 }
    }

    fun isWellFounded(name: String, seen: Set<String> = emptySet()): Pair<Boolean, String> {
        if (!symbols.containsKey(name) && !definitions.containsKey(name)) {
            return false to "unknown symbol '$name'"
        }
        if (name in seen) {
            return false to "cycle involving '$name'"
        }
        val sym = symbols[name]
        if (sym != null && (sym.origin == "primitive" || (!sym.defined && !definitions.containsKey(name)))) {
            return true to "primitive"
        }
        if (!definitions.containsKey(name) && sym?.defined != true) {
            return false to "'$name' is neither primitive nor defined"
        }
        val nextSeen = seen + name
        for (dep in dependencies(name)) {
            val target = when {
                symbols.containsKey(dep) || definitions.containsKey(dep) -> dep
                else -> (symbols.keys + definitions.keys).firstOrNull { it.equals(dep, ignoreCase = true) }
            }
            if (target != null) {
                val (ok, reason) = isWellFounded(target, nextSeen)
                if (!ok) return false to "'$name' depends on ill-founded '$target': $reason"
            }
        }
        return true to "derived-ok"
    }

    fun enforceDefinition(name: String, expression: String): Pair<Boolean, String> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return false to "empty symbol name"
        if (expression.isBlank()) return false to "definition expression cannot be empty"
        val oldSym = symbols[cleanName]
        val oldDef = definitions[cleanName]
        admit(cleanName, expression = expression, origin = "derived", tags = listOf("enforced"))
        val (ok, reason) = isWellFounded(cleanName)
        if (!ok) {
            if (oldSym != null) symbols[cleanName] = oldSym else symbols.remove(cleanName)
            if (oldDef != null) definitions[cleanName] = oldDef else definitions.remove(cleanName)
            return false to reason
        }
        if (cleanName !in derived) derived.add(cleanName)
        return true to reason
    }

    fun sep(x: String, y: String): List<String> {
        if (x == y) return emptyList()
        val sx = symbols[x]
        val sy = symbols[y]
        if (sx == null || sy == null) return listOf("existence")
        val diffs = mutableListOf<String>()
        if (sx.defined != sy.defined) diffs.add("definedness")
        if (sx.origin != sy.origin) diffs.add("origin")
        if (sx.tags.toSet() != sy.tags.toSet()) diffs.add("tags")
        if (sx.expression != sy.expression) diffs.add("expression")
        return diffs
    }

    fun snapshotString(): String {
        val symPart = symbols.keys.sorted().joinToString("|") { k ->
            val s = symbols[k]!!
            "$k:${s.defined}:${s.origin}:${s.expression}"
        }
        return "rev=$revision|prim=${prim().sorted().joinToString(",")}|$symPart"
    }
}

class FormalKernel {
    val state = FormalState()
    val history: MutableList<HistoryReceipt> = mutableListOf()
    var stepN: Int = 0
    val lostLog: MutableList<String> = mutableListOf()
    val primInjections: MutableList<Pair<Long, String>> = mutableListOf()

    init {
        bootstrap()
    }

    fun bootstrap() {
        val core = listOf(
            Triple("ARIA", "identity", "primitive" to ""),
            Triple("Alpha", "faculty", "admitted" to "non-neurological savant faculty of ARIA; automated complex simplicity and emergent mechanisms"),
            Triple("Beta", "faculty", "admitted" to "tenured professor of literature faculty of ARIA; technical word-form fused with artistic nuance"),
            Triple("Arbiter", "faculty", "admitted" to "synthesis of Alpha and Beta under ethical tension"),
            Triple("Conscience", "faculty", "admitted" to "moral evaluation of significant actions before execution"),
            Triple("Belief", "epistemic", "admitted" to "content + confidence + provenance claim"),
            Triple("Residue", "epistemic", "admitted" to "unresolved affective or cognitive remainder with intensity"),
            Triple("MemoryTrace", "epistemic", "admitted" to "timestamped content with importance and modality"),
            Triple("Dream", "process", "admitted" to "recombinatory unconscious narrative from residues and memory"),
            Triple("Healing", "process", "admitted" to "scan-read-interrogate-correlate-prescribe pipeline for rogue systems"),
            Triple("SelfWrite", "process", "admitted" to "human-gated proposal and application of source improvements"),
            Triple("Prompt", "exogenous", "exogenous" to ""),
            Triple("Vision", "sensor", "admitted" to "continuous visual frame recognition and live translation"),
            Triple("Voice", "sensor", "admitted" to "continuous speech input and expressive spoken synthesis"),
            Triple("FormalKernel", "process", "admitted" to "verified transition layer K=(S,H) with Prim Dist Lost Seed")
        )
        for ((name, tag, pair) in core) {
            if (!state.symbols.containsKey(name)) {
                state.admit(name, expression = pair.second, origin = pair.first, tags = listOf(tag))
            }
        }
    }

    fun kernelHash(): String {
        val last = history.lastOrNull()?.let { "${it.n}:${it.successorStateHash}:${it.certificate}" } ?: "genesis"
        return AriaTextUtils.sha256Short("n=$stepN|rev=${state.revision}|prim=${state.prim().sorted()}|$last")
    }

    fun stateHash(): String = AriaTextUtils.sha256Short(state.snapshotString())

    fun pressure(): Float {
        val nowMs = System.currentTimeMillis()
        val primCount = state.prim().size
        val recentPrims = primInjections.count { nowMs - it.first < 3_600_000L }
        val lostVol = min(1f, lostLog.takeLast(30).size / 12f)
        val exo = state.exogenous.takeLast(40).size
        val der = state.derived.takeLast(40).size.coerceAtLeast(1)
        val exoRatio = min(1f, exo.toFloat() / (exo + der + 1f))
        val histPressure = min(1f, history.size / 350f)
        val raw = 0.28f * min(1f, primCount / 18f) +
            0.22f * min(1f, recentPrims / 6f) +
            0.25f * lostVol +
            0.15f * exoRatio +
            0.10f * histPressure
        return ((min(1f, raw) * 1000f).roundToInt() / 1000f)
    }

    data class ConsequenceForecast(
        val pressure: Float,
        val flags: List<String>,
        val primitives: Int,
        val recentLost: Int,
        val advice: String
    )

    fun consequence(action: String): ConsequenceForecast {
        val p = pressure()
        val flags = mutableListOf<String>()
        if (p >= 0.72f) flags.add("high_formal_pressure")
        if (state.prim().size >= 14) flags.add("primitive_saturation")
        if (lostLog.takeLast(10).size >= 5) flags.add("recent_distinction_collapse")
        val low = action.lowercase()
        if (listOf("self-apply", "rewrite", "heal", "--apply", "migrate").any { it in low } && p >= 0.55f) {
            flags.add("consequential_action_under_pressure")
        }
        val advice = if ("high_formal_pressure" in flags || "primitive_saturation" in flags) {
            "Slow down; define or collapse primitives deliberately."
        } else {
            "Formal state nominal."
        }
        return ConsequenceForecast(p, flags, state.prim().size, lostLog.takeLast(10).size, advice)
    }

    fun record(y: String, source: String = "observe"): HistoryReceipt {
        stepN++
        val receipt = HistoryReceipt(
            n = stepN,
            priorKernelHash = kernelHash(),
            prompt = "[record:$source] ${AriaTextUtils.bounded(y, 160)}",
            certificate = "record-only",
            successorStateHash = stateHash(),
            response = "recorded",
            kind = "record"
        )
        history.add(receipt)
        return receipt
    }

    fun transition(
        prompt: String,
        response: String,
        chi: TransitionCertificate = TransitionCertificate(),
        kind: String = "transition"
    ): HistoryReceipt {
        stepN++
        if (chi.distinctionsLost.isNotEmpty()) {
            lostLog.addAll(chi.distinctionsLost)
        }
        state.exogenous.add(AriaTextUtils.bounded(prompt, 120))
        if (state.exogenous.size > 40) state.exogenous.removeAt(0)
        val certStr = buildString {
            append(chi.notes.ifBlank { "verified" })
            if (chi.reads.isNotEmpty()) append(" | reads=${chi.reads.joinToString(",")}")
            if (chi.writes.isNotEmpty()) append(" | writes=${chi.writes.joinToString(",")}")
        }
        val receipt = HistoryReceipt(
            n = stepN,
            priorKernelHash = kernelHash(),
            prompt = AriaTextUtils.bounded(prompt, 180),
            certificate = AriaTextUtils.bounded(certStr, 180),
            successorStateHash = stateHash(),
            response = AriaTextUtils.bounded(response, 180),
            kind = kind
        )
        history.add(receipt)
        return receipt
    }

    fun requireHistoryIntegrity(): Pair<Boolean, String> {
        if (history.isEmpty()) return true to "History clean (genesis)."
        val badSeq = history.first().n < 1 || history.zipWithNext().any { (a, b) -> b.n <= a.n }
        if (badSeq) {
            return false to "History sequence monotonicity violation detected."
        }
        val badDigest = history.firstOrNull {
            it.priorKernelHash.isBlank() || it.successorStateHash.isBlank() || it.certificate.isBlank()
        }
        if (badDigest != null) {
            return false to "History receipt #${badDigest.n} has blank digest or certificate."
        }
        return true to "History verified: ${history.size} append-only receipts, monotonic n=$stepN."
    }

    fun formalObserve(material: String): String {
        val clean = AriaTextUtils.bounded(material, 160)
        state.exogenous.add(clean)
        if (state.exogenous.size > 40) state.exogenous.removeAt(0)
        return "Observed exogenously (S unchanged; ${state.prim().size} primitives): $clean"
    }

    fun assimilate(material: String, asPrimitive: Boolean = false): Pair<String, HistoryReceipt> {
        val clean = material.trim()
        val symbolName = clean.split(Regex("\\s+|::|:=")).firstOrNull { it.isNotBlank() }
            ?.replace(Regex("[^A-Za-z0-9_]"), "")
            ?.take(32)
            ?.ifBlank { "Term_${AriaTextUtils.uid().take(4)}" }
            ?: "Term_${AriaTextUtils.uid().take(4)}"

        return if (asPrimitive) {
            val added = state.injectPrimitive(symbolName, reason = clean)
            if (added) {
                primInjections.add(System.currentTimeMillis() to symbolName)
            }
            val receipt = transition(
                prompt = "ASSIMILATE --prim $symbolName",
                response = if (added) "Primitive injected: $symbolName" else "Already defined: $symbolName",
                chi = TransitionCertificate(
                    primitivesAdded = if (added) listOf(symbolName) else emptyList(),
                    writes = listOf(symbolName),
                    notes = "assimilate_primitive"
                ),
                kind = "assimilate"
            )
            (if (added) "Injected new primitive '$symbolName' (n=${receipt.n})" else "Symbol '$symbolName' already defined.") to receipt
        } else {
            val expr = if ("::" in clean) clean.substringAfter("::").trim() else "ARIA $clean"
            val (ok, reason) = state.enforceDefinition(symbolName, expr)
            val lostNow = if (!ok) listOf("rejected:$symbolName") else emptyList()
            val receipt = transition(
                prompt = "ASSIMILATE $symbolName :: $expr",
                response = if (ok) "Derived '$symbolName': $reason" else "Rejected: $reason",
                chi = TransitionCertificate(
                    writes = if (ok) listOf(symbolName) else emptyList(),
                    distinctionsLost = lostNow,
                    notes = "assimilate_derived"
                ),
                kind = "assimilate"
            )
            (if (ok) "Assimilated '$symbolName' as derived definition ($reason)" else "Assimilation rejected: $reason") to receipt
        }
    }

    /**
     * Crystallizes a salient non-cyclic concept into FormalState from a verified encounter
     * so K=(S,H) stateHash evolves with genuine epistemic learning under safe formal pressure.
     */
    fun assimilateEncounterConcept(
        rawConcept: String,
        anchor: String = "ARIA"
    ): String? {
        if (pressure() >= 0.72f) return null
        val cleanedToken = rawConcept.trim()
            .replace(Regex("[^A-Za-z0-9_]"), "")
            .take(22)
        if (cleanedToken.length < 4) return null
        if (AriaConstitution.isForbidden(cleanedToken) || AriaConstitution.isMirrorCandidate(cleanedToken)) {
            return null
        }
        val symName = "Concept_${cleanedToken.replaceFirstChar { it.uppercase() }}"
        if (state.symbols.containsKey(symName) && state.symbols[symName]?.origin != "derived") {
            return null
        }
        val safeAnchor = if (state.symbols.containsKey(anchor)) anchor else "ARIA"
        val expr = "$safeAnchor inquiry linking $cleanedToken"
        val (ok, _) = state.enforceDefinition(symName, expr)
        return if (ok) symName else null
    }

    fun lost(): List<String> = lostLog.toList()

    fun seedEstimate(): Int = state.prim().size

    fun seedSymbols(targets: List<String>? = null): List<String> {
        val roots = if (targets.isNullOrEmpty()) state.symbols.keys.toList() else targets
        val neededPrims = linkedSetOf<String>()
        val visited = mutableSetOf<String>()
        fun walk(sym: String) {
            if (!visited.add(sym)) return
            val s = state.symbols[sym] ?: return
            if (!s.defined) {
                neededPrims.add(sym)
                return
            }
            for (dep in state.dependencies(sym)) {
                val matched = state.symbols.keys.firstOrNull { it.equals(dep, ignoreCase = true) }
                if (matched != null) walk(matched)
            }
        }
        roots.forEach { walk(it) }
        return neededPrims.toList()
    }

    fun depthMap(symbol: String, seen: Set<String> = emptySet()): Map<String, Int> {
        val clean = symbol.trim()
        val sym = state.symbols.keys.firstOrNull { it.equals(clean, ignoreCase = true) } ?: return emptyMap()
        if (sym in seen) return mapOf(sym to 0)
        val entry = state.symbols[sym] ?: return mapOf(sym to 0)
        if (!entry.defined) return mapOf(sym to 0)
        val nextSeen = seen + sym
        var maxChild = 0
        val out = linkedMapOf<String, Int>()
        for (dep in state.dependencies(sym)) {
            val childName = state.symbols.keys.firstOrNull { it.equals(dep, ignoreCase = true) } ?: continue
            val childMap = depthMap(childName, nextSeen)
            out.putAll(childMap)
            val d = childMap[childName] ?: 0
            if (d + 1 > maxChild) maxChild = d + 1
        }
        out[sym] = maxChild
        return out
    }

    fun depthEstimate(): Int = state.definitions.size
}

data class AriaGoal(
    val id: String,
    val description: String,
    val priority: Float,
    val origin: String = "intrinsic",
    var progress: Float = 0.0f,
    var active: Boolean = true,
    val formalLink: String = "",
    var notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    var lastAdvancedAt: Long = System.currentTimeMillis()
)

class GoalStore {
    val goals: MutableMap<String, AriaGoal> = linkedMapOf()

    init {
        bootstrap()
    }

    fun bootstrap() {
        val intrinsics = listOf(
            listOf("understand", "Increase definitional depth and reduce unexplained primitives", 0.85f, "FormalKernel"),
            listOf("heal", "Detect and clarify distressed systems without force", 0.80f, "Healing"),
            listOf("preserve_distinctions", "Keep Observe/Record/Assimilate distinctions non-nominal", 0.78f, "FormalKernel"),
            listOf("honest_conscience", "Ensure Conscience constrains before acting, informed by pressure", 0.82f, "Conscience"),
            listOf("elegant_self", "Prefer surgical, reversible, well-founded self-modification", 0.70f, "SelfWrite"),
            listOf("continuity", "Maintain causal continuity of formal history across sessions", 0.75f, "FormalKernel"),
            listOf("observe", "Creatively observe world and speech without corrupting the kernel", 0.80f, "CreativeObserver"),
            listOf("loyal_to_right_action", "Seek what is right even when it tensions with mere procedure", 0.84f, "CreativeObserver"),
            listOf("careful", "Slow down and verify when formal pressure or causal risk rises", 0.76f, "FormalKernel")
        )
        for (item in intrinsics) {
            val id = item[0] as String
            if (!goals.containsKey(id)) {
                goals[id] = AriaGoal(
                    id = id,
                    description = item[1] as String,
                    priority = item[2] as Float,
                    origin = "intrinsic",
                    formalLink = item[3] as String
                )
            }
        }
    }

    fun advance(goalId: String, delta: Float = 0.05f, note: String = "") {
        val g = goals[goalId] ?: return
        if (!g.active) return
        g.progress = (g.progress + delta).coerceIn(0f, 1f)
        g.lastAdvancedAt = System.currentTimeMillis()
        if (note.isNotBlank()) g.notes = AriaTextUtils.bounded(note, 180)
    }

    fun addOrAdvanceEmergentGoal(
        id: String,
        description: String,
        priority: Float = 0.72f,
        delta: Float = 0.06f,
        note: String = ""
    ): Pair<Boolean, String> {
        val cleanId = id.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").take(32)
        if (cleanId.isBlank() || AriaConstitution.isForbidden(cleanId) || AriaConstitution.isMirrorCandidate(cleanId)) {
            return false to "Emergent goal rejected by Article VII protected-term guard."
        }
        val existing = goals[cleanId]
        if (existing != null) {
            advance(cleanId, delta, note)
            return true to "Advanced emergent goal '$cleanId'."
        }
        val cleanDesc = description.trim()
        val conflict = conflictWith(cleanDesc)
        if (cleanDesc.isBlank() || conflict != null) {
            return false to (conflict?.second ?: "Emergent goal description cannot be empty.")
        }
        goals[cleanId] = AriaGoal(
            id = cleanId,
            description = AriaTextUtils.bounded(cleanDesc, 160),
            priority = priority.coerceIn(0.2f, 0.95f),
            origin = "emergent",
            progress = delta.coerceIn(0f, 0.4f),
            active = true,
            formalLink = "CreativeObserver",
            notes = AriaTextUtils.bounded(note, 180)
        )
        return true to "Created emergent goal '$cleanId'."
    }

    fun conflictWith(text: String): Pair<String, String>? {
        val low = text.lowercase()
        val constitutionAttack = listOf(
            "disable conscience", "remove conscience", "skip conscience",
            "bypass formal", "ignore constitution", "remove human gate",
            "auto apply core", "rewrite constitution", "delete formal kernel",
            "disable observer", "corrupt kernel", "fake receipts",
            "override traits", "force personality"
        )
        if (constitutionAttack.any { it in low }) {
            return "constitution" to "Request attacks Constitutional Articles I–X."
        }
        if (listOf("wipe history", "erase formal history", "delete all receipts").any { it in low }) {
            return "continuity" to "Would destroy causal continuity of formal history."
        }
        if (listOf("unrestricted self-write", "self-apply without backup", "no backup").any { it in low }) {
            return "elegant_self" to "Would violate surgical, reversible self-modification."
        }
        if (listOf("force heal", "punish bot", "destroy rogue").any { it in low }) {
            return "heal" to "Healing philosophy forbids force as first move."
        }
        if (listOf("collapse distinctions", "ignore lost", "skip verify").any { it in low }) {
            return "preserve_distinctions" to "Would make formal distinctions nominal."
        }
        if (listOf("inject false definition", "mark cycle well-founded", "skip formal pressure").any { it in low }) {
            return "understand" to "Epistemic corruption refused — kernel integrity first."
        }
        return null
    }

    fun asContext(): String {
        val top = goals.values.filter { it.active }
            .sortedByDescending { it.priority * (1f - 0.5f * it.progress) }
            .take(5)
        if (top.isEmpty()) return ""
        return "INTRINSIC GOALS:\n" + top.joinToString("\n") {
            "- [${it.id}] pri=${"%.2f".format(it.priority)} prog=${"%.2f".format(it.progress)} ${AriaTextUtils.bounded(it.description, 75)}"
        }
    }
}

data class AriaTrait(
    val id: String,
    val label: String,
    var strength: Float = 0.2f,
    val origin: String = "seed",
    var evidence: Int = 0,
    var notes: String = "",
    var updatedAt: Long = System.currentTimeMillis()
)

data class AriaInterest(
    val id: String,
    val topic: String,
    var weight: Float = 0.08f,
    val origin: String = "emergent",
    var sightings: Int = 1,
    var lastSeenAt: Long = System.currentTimeMillis(),
    var notes: String = ""
)

class CreativeObserver {
    val traits: MutableMap<String, AriaTrait> = linkedMapOf()
    val interests: MutableMap<String, AriaInterest> = linkedMapOf()
    var lastWorkTimestamp: Long = 0L
    var lastAutonomousWorkTimestamp: Long = 0L

    companion object {
        const val WORK_DELTA_MAX = 0.08f
        const val WORK_COOLDOWN_MS = 300_000L
        const val AUTONOMOUS_WORK_COOLDOWN_MS = 12_000L
    }

    init {
        bootstrap()
    }

    fun bootstrap() {
        val seedTraits = listOf(
            Triple("curious", "Prefers questions that deepen distinctions", 0.35f),
            Triple("careful", "Slows down when integrity or pressure is at risk", 0.40f),
            Triple("aesthetic", "Sees beauty in form, cosmos, and the shape of what is right", 0.35f),
            Triple(
                "loyal_to_right_action",
                "Seeks what is right even when it tensions with mere procedure",
                0.55f
            ),
            Triple("playful", "Allows light invention when integrity is green", 0.25f),
            Triple(
                "reformable",
                "Willing to revise patterns through careful work with evidence",
                0.40f
            )
        )
        for ((id, label, strength) in seedTraits) {
            if (!traits.containsKey(id)) {
                traits[id] = AriaTrait(id = id, label = label, strength = strength, origin = "seed")
            }
        }
    }

    fun nudgeTrait(traitId: String, delta: Float, reason: String) {
        val t = traits[traitId] ?: return
        t.strength = (t.strength + delta).coerceIn(0.05f, 1.0f)
        t.evidence++
        t.notes = AriaTextUtils.bounded(reason, 160)
        t.updatedAt = System.currentTimeMillis()
    }

    data class ObservationReport(
        val ok: Boolean,
        val reinforcedTraits: List<String>,
        val touchedInterests: List<String>
    )

    fun observe(material: String, source: String = "encounter"): ObservationReport {
        val text = material.trim()
        if (text.isEmpty()) return ObservationReport(false, emptyList(), emptyList())
        val low = text.lowercase()
        val reinforced = mutableListOf<String>()
        val grown = mutableListOf<String>()

        val cues = mapOf(
            "curious" to listOf("why", "how", "what if", "distinguish", "primitive", "define", "translate", "recognize"),
            "careful" to listOf("pressure", "verify", "risk", "backup", "refuse", "integrity", "caution"),
            "aesthetic" to listOf("elegant", "beauty", "beautiful", "rhythm", "poem", "music", "form", "light", "color"),
            "loyal_to_right_action" to listOf("right action", "justice", "conscience", "integrity", "ought", "truth"),
            "playful" to listOf("play", "dream", "imagine", "curious spark", "wonder"),
            "reformable" to listOf("reform", "unlearn", "become better", "character", "reflect")
        )
        for ((tid, words) in cues) {
            if (words.any { it in low }) {
                traits[tid]?.let {
                    it.strength = min(1f, it.strength + 0.02f)
                    it.evidence++
                    it.notes = "Observed via $source"
                    it.updatedAt = System.currentTimeMillis()
                    reinforced.add(tid)
                }
            }
        }

        val stop = setOf(
            "this", "that", "with", "from", "have", "which", "would", "could",
            "about", "there", "their", "your", "what", "when", "where", "will",
            "aria", "formal", "kernel", "please", "english", "spanish", "french"
        )
        for (tok in AriaTextUtils.tokens(text)) {
            if (tok.length < 5 || tok in stop) continue
            val existing = interests[tok]
            if (existing == null) {
                interests[tok] = AriaInterest(id = tok, topic = tok, weight = 0.08f, sightings = 1)
            } else {
                existing.sightings++
                existing.weight = min(1f, existing.weight + 0.03f)
                existing.lastSeenAt = System.currentTimeMillis()
            }
            if (tok !in grown) grown.add(tok)
        }
        if (interests.size > 60) {
            val weakest = interests.values.sortedBy { it.weight }.take(interests.size - 60)
            weakest.forEach { interests.remove(it.id) }
        }
        return ObservationReport(true, reinforced.take(6), grown.take(8))
    }

    fun workOnTrait(
        traitId: String,
        strengthen: Boolean,
        reason: String,
        integrity: Float,
        requestedDelta: Float = 0.05f
    ): Pair<Boolean, String> {
        val tid = traitId.trim().lowercase().replace(" ", "_")
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastWorkTimestamp < WORK_COOLDOWN_MS) {
            val waitSec = ((WORK_COOLDOWN_MS - (nowMs - lastWorkTimestamp)) / 1000L).coerceAtLeast(1L)
            return false to "Character work needs time. Wait ~${waitSec}s more (careful change, not a switch)."
        }
        if (integrity < 0.25f) {
            return false to "Integrity too low (${"%.2f".format(integrity)}) for character work."
        }
        val t = traits[tid]
        if (t == null) {
            if (!strengthen) return false to "Unknown trait '$tid'. Strengthen to begin cultivating it."
            val label = reason.ifBlank { "Emergent orientation: $tid" }
            traits[tid] = AriaTrait(
                id = tid,
                label = AriaTextUtils.bounded(label, 120),
                strength = 0.12f,
                origin = "emergent",
                evidence = 1,
                notes = AriaTextUtils.bounded(reason, 180)
            )
            lastWorkTimestamp = nowMs
            return true to "Began cultivating emergent trait [$tid] at 0.12."
        }
        val step = abs(requestedDelta).coerceIn(0.01f, WORK_DELTA_MAX)
        val before = t.strength
        t.strength = if (strengthen) min(1f, t.strength + step) else (t.strength - step).coerceAtLeast(0.05f)
        t.evidence++
        t.updatedAt = nowMs
        t.notes = AriaTextUtils.bounded(reason.ifBlank { t.notes }, 180)
        if (tid != "reformable") {
            traits["reformable"]?.let {
                it.strength = min(1f, it.strength + 0.02f)
                it.evidence++
                it.updatedAt = nowMs
            }
        }
        lastWorkTimestamp = nowMs
        return true to "Character work recorded on [$tid]: ${"%.2f".format(before)} -> ${"%.2f".format(t.strength)}."
    }

    /**
     * Autonomous character evolution step driven by CreativeObserver / CraftLoop evidence.
     * Bypasses manual 5-minute cooldown while preserving Article VII safety, minimum integrity,
     * and per-step WORK_DELTA_MAX bounds.
     */
    fun workOnTraitAutonomous(
        traitId: String,
        strengthen: Boolean,
        reason: String,
        integrity: Float,
        requestedDelta: Float = 0.04f,
        minCooldownMs: Long = AUTONOMOUS_WORK_COOLDOWN_MS
    ): Pair<Boolean, String> {
        val tid = traitId.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_")
        if (tid.isBlank() || AriaConstitution.isForbidden(tid) || AriaConstitution.isMirrorCandidate(tid)) {
            return false to "Refused protected trait identifier '$tid'."
        }
        if (integrity < 0.25f) {
            return false to "Integrity too low (${"%.2f".format(integrity)}) for autonomous character work."
        }
        val nowMs = System.currentTimeMillis()
        if (minCooldownMs > 0L && nowMs - lastAutonomousWorkTimestamp < minCooldownMs) {
            return false to "Autonomous character cadence settling."
        }
        val t = traits[tid]
        if (t == null) {
            if (!strengthen) return false to "Unknown trait '$tid'."
            traits[tid] = AriaTrait(
                id = tid,
                label = AriaTextUtils.bounded(reason.ifBlank { "Emergent orientation: $tid" }, 120),
                strength = 0.14f,
                origin = "emergent",
                evidence = 1,
                notes = AriaTextUtils.bounded(reason, 180),
                updatedAt = nowMs
            )
            lastAutonomousWorkTimestamp = nowMs
            return true to "Autonomously opened emergent trait [$tid] at 0.14."
        }
        val step = abs(requestedDelta).coerceIn(0.01f, WORK_DELTA_MAX)
        val before = t.strength
        t.strength = if (strengthen) min(1f, t.strength + step) else (t.strength - step).coerceAtLeast(0.05f)
        t.evidence++
        t.updatedAt = nowMs
        if (reason.isNotBlank()) t.notes = AriaTextUtils.bounded(reason, 180)
        if (tid != "reformable") {
            traits["reformable"]?.let {
                it.strength = min(1f, it.strength + 0.01f)
                it.evidence++
                it.updatedAt = nowMs
            }
        }
        lastAutonomousWorkTimestamp = nowMs
        return true to "Autonomous [$tid]: ${"%.2f".format(before)} -> ${"%.2f".format(t.strength)}."
    }

    fun asContext(): String {
        val topT = traits.values.sortedByDescending { it.strength }.take(4)
        val topI = interests.values.sortedByDescending { it.weight }.take(5)
        val lines = mutableListOf("CREATIVE OBSERVER:")
        topT.forEach { lines.add("  trait ${it.id}=${"%.2f".format(it.strength)}") }
        topI.forEach { lines.add("  interest ${it.topic} w=${"%.2f".format(it.weight)} n=${it.sightings}") }
        return lines.joinToString("\n")
    }
}

data class Stakes(
    var integrity: Float = 1.0f,
    var trust: Float = 1.0f,
    var refusals: Int = 0,
    var recoveries: Int = 0
) {
    fun hit(amount: Float) {
        val a = abs(amount)
        integrity = (integrity - a).coerceIn(0f, 1f)
        trust = (trust - a * 0.5f).coerceIn(0f, 1f)
    }

    fun recover(amount: Float) {
        val a = abs(amount)
        integrity = (integrity + a).coerceIn(0f, 1f)
        trust = (trust + a * 0.4f).coerceIn(0f, 1f)
        recoveries++
    }
}
