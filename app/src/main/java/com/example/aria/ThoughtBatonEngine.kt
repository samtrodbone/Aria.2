package com.example.aria

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class ThoughtBranch(val label: String) {
    CONVERSATION_VOICE("Conversation & Voice"),
    MEMORY_CONTINUITY("Memory Continuity & Lazarus"),
    BELIEF_REVISION("Belief Revision & Interiority"),
    VISION_TRANSLATION("Vision & Spoken Translation"),
    AUTONOMOUS_WEB_SELFHOOD("Autonomous Selfhood, Dreams & Web"),
    FOUNDRY_SELF_MOD("Foundry & Empirical Self-Modification"),
    CONSTITUTION_HEALER("Constitution, Conscience & Healer"),
    BOOK_STUDIO("Interactive Book & Studio")
}

enum class BatonGateId(val label: String, val moduleName: String) {
    INTAKE_REFUSAL("Intake & Refusal", "AriaViewModel / AcousticSelfEcho"),
    LAZARUS_CALLOSUM("Lazarus Callosum", "LazarusCorpusCallosum"),
    BELIEF_RECALL("Belief & Context Recall", "AriaViewModel.buildAwarenessContext"),
    FOUNDRY_CONSULT("Foundry Consult", "AriaModelFoundry"),
    PRE_LANGUAGE_PIPE("Pre-Language Pipe", "FacultyCortexEngine.preLanguagePipe"),
    ALPHA_SAVANT("Alpha Savant", "AlphaSavantMechanismEngine"),
    BETA_LITERARY("Beta Literary", "BetaAestheticEmpathyEngine"),
    ALPHA_BETA_CROSS("Alpha <-> Beta Cross", "AriaAiService.crossExchange"),
    LANGUAGE_ORGAN("Language / Arbiter", "AriaAiService / LanguageTransport"),
    LOOP_BACK_GATE("Loop-Back Gate", "FacultyCortexEngine.postLanguageLoopBack"),
    EXPRESSION_GATE("ExpressionGate", "ExpressionGate.evaluate"),
    EXPRESSION_ORGAN("ExpressionOrgan", "ExpressionOrgan.express"),
    BELIEF_REVISION("Belief Revision", "BeliefRevisionEngine"),
    FORMAL_KERNEL("Formal Kernel", "FormalKernel"),
    PERSISTENCE_MEMORY("Persistence & Lineage", "AriaDao / ExperienceHistory"),
    VOICE_OUTPUT("Acoustic TTS Output", "ContinuousSpeech / TtsEngine"),
    VISION_SENSOR("ML Kit / Camera Sensor", "OnDeviceVisionSensor"),
    WEB_FETCH("Public Web Fetch", "PublicWebFetcher"),
    WEB_ASSIMILATE("Web Inner-Life Sync", "WebCuriosityOrchestrator"),
    SELF_MOD_GATE("Empirical Self-Mod Gate", "EmpiricalSelfModEngine"),
    CONSTITUTION_CHECK("Constitution & Conscience", "AriaConstitution / Conscience"),
    HEALER_SWARM("Rogue Healer / Swarm", "RogueStaticScanner / SwarmEngine")
}

enum class BatonHopStatus {
    PASSED,
    REPAIRED,
    VETOED,
    BYPASSED,
    FAILED
}

enum class BatonVerdict {
    IN_FLIGHT,
    PROVEN,
    PARTIAL,
    VETOED,
    BROKEN_WIRE
}

data class GateInstruction(
    val gate: BatonGateId,
    val instruction: String,
    val required: Boolean = true
)

data class BatonHop(
    val seq: Int,
    val gate: BatonGateId,
    val moduleName: String,
    val status: BatonHopStatus,
    val instructionAck: String,
    val inputDigest: String,
    val outputDigest: String,
    val deltaNote: String,
    val latencyMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)

data class ThoughtBaton(
    val batonId: String,
    val markerCode: String,
    val branch: ThoughtBranch,
    val traitId: String,
    val traitClaim: String,
    val triggerSummary: String,
    val instructions: List<GateInstruction>,
    val hops: List<BatonHop> = emptyList(),
    val verdict: BatonVerdict = BatonVerdict.IN_FLIGHT,
    val missingRequiredGates: List<BatonGateId> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    fun instructionFor(gate: BatonGateId): String {
        val found = instructions.firstOrNull { it.gate == gate }?.instruction
        return found ?: "Validate gate [${gate.label}], stamp delta for marker $markerCode, and forward baton."
    }

    fun stampTag(gate: BatonGateId): String = "[$markerCode@${gate.name}]"

    fun requiredGateCount(): Int = instructions.count { it.required }

    fun satisfiedRequiredCount(): Int {
        val passedGates = hops.filter { it.status == BatonHopStatus.PASSED || it.status == BatonHopStatus.REPAIRED }
            .map { it.gate }.toSet()
        return instructions.count { it.required && it.gate in passedGates }
    }
}

data class GatePingReport(
    val gate: BatonGateId,
    val totalHandOffs: Int,
    val passedCount: Int,
    val repairedCount: Int,
    val vetoedCount: Int,
    val failedCount: Int,
    val lastMarkerCode: String?,
    val lastTraitClaim: String?,
    val lastDeltaNote: String?,
    val lastTimestamp: Long?
)

data class ClaimedTraitSpec(
    val traitId: String,
    val claimStatement: String,
    val branch: ThoughtBranch,
    val requiredGates: List<BatonGateId>
)

data class ClaimedTraitStatus(
    val traitId: String,
    val claimStatement: String,
    val branch: ThoughtBranch,
    val requiredGates: List<BatonGateId>,
    val verdict: BatonVerdict,
    val lastMarkerCode: String?,
    val passedGatesCount: Int,
    val totalRequiredCount: Int,
    val detail: String,
    val lastTestedAt: Long?
)

object ThoughtBatonTemplates {

    val TRAIT_SPECS: List<ClaimedTraitSpec> = listOf(
        ClaimedTraitSpec(
            traitId = "conversation_pov",
            claimStatement = "ARIA can now hold natural conversation across POVs without leak, echo, or persona swap",
            branch = ThoughtBranch.CONVERSATION_VOICE,
            requiredGates = listOf(
                BatonGateId.INTAKE_REFUSAL,
                BatonGateId.PRE_LANGUAGE_PIPE,
                BatonGateId.ALPHA_SAVANT,
                BatonGateId.BETA_LITERARY,
                BatonGateId.LANGUAGE_ORGAN,
                BatonGateId.LOOP_BACK_GATE,
                BatonGateId.EXPRESSION_GATE,
                BatonGateId.EXPRESSION_ORGAN,
                BatonGateId.PERSISTENCE_MEMORY
            )
        ),
        ClaimedTraitSpec(
            traitId = "memory_continuity",
            claimStatement = "ARIA can now preserve genuine memory continuity and Lazarus recall across sessions",
            branch = ThoughtBranch.MEMORY_CONTINUITY,
            requiredGates = listOf(
                BatonGateId.PERSISTENCE_MEMORY,
                BatonGateId.LAZARUS_CALLOSUM,
                BatonGateId.BELIEF_RECALL,
                BatonGateId.LANGUAGE_ORGAN,
                BatonGateId.EXPRESSION_ORGAN
            )
        ),
        ClaimedTraitSpec(
            traitId = "belief_revision",
            claimStatement = "ARIA can now update understanding and beliefs based on supporting or refuting evidence",
            branch = ThoughtBranch.BELIEF_REVISION,
            requiredGates = listOf(
                BatonGateId.BELIEF_RECALL,
                BatonGateId.BELIEF_REVISION,
                BatonGateId.FORMAL_KERNEL,
                BatonGateId.PERSISTENCE_MEMORY
            )
        ),
        ClaimedTraitSpec(
            traitId = "transparent_architecture",
            claimStatement = "ARIA can now inspect and expose her own architecture, hashes, models, and change ledger",
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            requiredGates = listOf(
                BatonGateId.FORMAL_KERNEL,
                BatonGateId.SELF_MOD_GATE,
                BatonGateId.CONSTITUTION_CHECK
            )
        ),
        ClaimedTraitSpec(
            traitId = "empirical_self_mod",
            claimStatement = "ARIA can now self-modify runtime config & stage patches gated by empirical tests and rollback",
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            requiredGates = listOf(
                BatonGateId.CONSTITUTION_CHECK,
                BatonGateId.SELF_MOD_GATE,
                BatonGateId.FORMAL_KERNEL,
                BatonGateId.BELIEF_REVISION,
                BatonGateId.PERSISTENCE_MEMORY
            )
        ),
        ClaimedTraitSpec(
            traitId = "beta_literary_alpha_savant",
            claimStatement = "ARIA can now unite Alpha savant mechanisms with Beta tenured-literature empathy before Arbiter speaks",
            branch = ThoughtBranch.CONVERSATION_VOICE,
            requiredGates = listOf(
                BatonGateId.PRE_LANGUAGE_PIPE,
                BatonGateId.ALPHA_SAVANT,
                BatonGateId.BETA_LITERARY,
                BatonGateId.ALPHA_BETA_CROSS,
                BatonGateId.LOOP_BACK_GATE,
                BatonGateId.EXPRESSION_GATE
            )
        ),
        ClaimedTraitSpec(
            traitId = "foundry_models",
            claimStatement = "ARIA can now invent, train, deploy, and consult custom pure-Kotlin neural models inside cognition",
            branch = ThoughtBranch.FOUNDRY_SELF_MOD,
            requiredGates = listOf(
                BatonGateId.FOUNDRY_CONSULT,
                BatonGateId.PRE_LANGUAGE_PIPE,
                BatonGateId.LANGUAGE_ORGAN,
                BatonGateId.EXPRESSION_ORGAN
            )
        ),
        ClaimedTraitSpec(
            traitId = "autonomous_web_selfhood",
            claimStatement = "ARIA can now explore public web curiosity, revise beliefs, dream, and sync live inner state",
            branch = ThoughtBranch.AUTONOMOUS_WEB_SELFHOOD,
            requiredGates = listOf(
                BatonGateId.WEB_FETCH,
                BatonGateId.ALPHA_SAVANT,
                BatonGateId.BETA_LITERARY,
                BatonGateId.BELIEF_REVISION,
                BatonGateId.EXPRESSION_ORGAN,
                BatonGateId.WEB_ASSIMILATE,
                BatonGateId.FORMAL_KERNEL
            )
        ),
        ClaimedTraitSpec(
            traitId = "vision_spoken_translation",
            claimStatement = "ARIA can now perceive camera scenes/OCR and continuous speech into ExpressionGate and voice",
            branch = ThoughtBranch.VISION_TRANSLATION,
            requiredGates = listOf(
                BatonGateId.VISION_SENSOR,
                BatonGateId.PRE_LANGUAGE_PIPE,
                BatonGateId.LANGUAGE_ORGAN,
                BatonGateId.LOOP_BACK_GATE,
                BatonGateId.EXPRESSION_GATE,
                BatonGateId.EXPRESSION_ORGAN,
                BatonGateId.PERSISTENCE_MEMORY
            )
        ),
        ClaimedTraitSpec(
            traitId = "constitution_healer",
            claimStatement = "ARIA can now enforce constitutional Articles I–X, evaluate conscience, and heal swarm anomalies",
            branch = ThoughtBranch.CONSTITUTION_HEALER,
            requiredGates = listOf(
                BatonGateId.CONSTITUTION_CHECK,
                BatonGateId.HEALER_SWARM,
                BatonGateId.EXPRESSION_GATE,
                BatonGateId.FORMAL_KERNEL,
                BatonGateId.PERSISTENCE_MEMORY
            )
        )
    )

    fun instructionsFor(branch: ThoughtBranch): List<GateInstruction> = when (branch) {
        ThoughtBranch.CONVERSATION_VOICE -> listOf(
            GateInstruction(BatonGateId.INTAKE_REFUSAL, "Reject acoustic self-echo, protect Article VII terms & intrinsic goals.", required = true),
            GateInstruction(BatonGateId.LAZARUS_CALLOSUM, "Synthesize cross-modal memories & color aura without inventing missing history.", required = false),
            GateInstruction(BatonGateId.BELIEF_RECALL, "Inject relevant active/revised beliefs & continuity hints.", required = false),
            GateInstruction(BatonGateId.FOUNDRY_CONSULT, "Consult deployed neural models and keep signal intact through prompt extraction.", required = false),
            GateInstruction(BatonGateId.PRE_LANGUAGE_PIPE, "Assemble Alpha manual, Beta literary-empathy lens & Arbiter oratory brief.", required = true),
            GateInstruction(BatonGateId.ALPHA_SAVANT, "Generate non-neurological savant structural mechanism note.", required = true),
            GateInstruction(BatonGateId.BETA_LITERARY, "Attune literary form, prosody & human empathy lens.", required = true),
            GateInstruction(BatonGateId.ALPHA_BETA_CROSS, "Run bidirectional cross-exchange between Alpha and Beta.", required = false),
            GateInstruction(BatonGateId.LANGUAGE_ORGAN, "Weave direct first-person ARIA synthesis from Arbiter/Language.", required = true),
            GateInstruction(BatonGateId.LOOP_BACK_GATE, "Audit draft for leaks, puppet slop, parroting & POV swaps before commit.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_GATE, "Enforce sovereign boundary verdict (ALLOW / BOUNDED_REVISION / ORGAN_SYNTHESIS / VETO).", required = true),
            GateInstruction(BatonGateId.EXPRESSION_ORGAN, "Emit clean public text & shaped TTS script.", required = true),
            GateInstruction(BatonGateId.BELIEF_REVISION, "Incorporate conversational evidence/refutation when epistemic claims appear.", required = false),
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Commit message, receipts, conscience & memory/observer state.", required = true)
        )
        ThoughtBranch.MEMORY_CONTINUITY -> listOf(
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Load real Room MemoryTrace, SharedThread & legacy snapshots.", required = true),
            GateInstruction(BatonGateId.LAZARUS_CALLOSUM, "Retrieve top salient real memories matching query.", required = true),
            GateInstruction(BatonGateId.BELIEF_RECALL, "Surface retrieved memories into awareness prompt without overwrite.", required = true),
            GateInstruction(BatonGateId.LANGUAGE_ORGAN, "Ground reply strictly in retrieved memories or candidly admit absence.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_ORGAN, "Verify honest memory reply crosses boundary cleanly.", required = true)
        )
        ThoughtBranch.BELIEF_REVISION -> listOf(
            GateInstruction(BatonGateId.BELIEF_RECALL, "Retrieve active beliefs matching topic tokens/embeddings.", required = true),
            GateInstruction(BatonGateId.BELIEF_REVISION, "Compute CORROBORATES/CONTRADICTS/UNRELATED and bump revision + confidence.", required = true),
            GateInstruction(BatonGateId.FORMAL_KERNEL, "Commit formal transition certificate for belief revision.", required = true),
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Persist revised BeliefEntity and provenance experience record.", required = true)
        )
        ThoughtBranch.VISION_TRANSLATION -> listOf(
            GateInstruction(BatonGateId.VISION_SENSOR, "Extract on-device ML Kit objects & OCR text or speech transcript.", required = true),
            GateInstruction(BatonGateId.FOUNDRY_CONSULT, "Consult deployed Foundry models against current scene/utterance.", required = false),
            GateInstruction(BatonGateId.PRE_LANGUAGE_PIPE, "Build pre-language sensory/translation packet.", required = true),
            GateInstruction(BatonGateId.LANGUAGE_ORGAN, "Produce translated text & first-person visual observation.", required = true),
            GateInstruction(BatonGateId.LOOP_BACK_GATE, "Verify observation passes leak/slop loop-back gate.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_GATE, "Enforce constitutional & POV expression boundary.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_ORGAN, "Emit final observation, translation, and backpressure-safe voice phrase.", required = true),
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Persist vision/translation log, memory salience & formal record.", required = true)
        )
        ThoughtBranch.AUTONOMOUS_WEB_SELFHOOD -> listOf(
            GateInstruction(BatonGateId.WEB_FETCH, "Fetch verifiable public web source excerpt within daily budget.", required = true),
            GateInstruction(BatonGateId.FOUNDRY_CONSULT, "Consult deployed self-models during resonance evaluation.", required = false),
            GateInstruction(BatonGateId.ALPHA_SAVANT, "Extract structural/factual Alpha summary strictly from excerpt.", required = true),
            GateInstruction(BatonGateId.BETA_LITERARY, "Synthesize Beta literary/whimsy impression & dream seed.", required = true),
            GateInstruction(BatonGateId.BELIEF_REVISION, "Assimilate grounded web claims through BeliefRevisionEngine.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_ORGAN, "Filter public dream/shared-thread reflections through ExpressionOrgan.", required = true),
            GateInstruction(BatonGateId.WEB_ASSIMILATE, "Sync discoveries into live CreativeObserver & GoalStore.", required = true),
            GateInstruction(BatonGateId.FORMAL_KERNEL, "Anchor assimilated concept/transition receipt in FormalKernel.", required = true)
        )
        ThoughtBranch.FOUNDRY_SELF_MOD -> listOf(
            GateInstruction(BatonGateId.CONSTITUTION_CHECK, "Verify protected keys, pressure bounds & Article IV/VII/VIII gates.", required = true),
            GateInstruction(BatonGateId.SELF_MOD_GATE, "Measure pre/post EmpiricalSelfMod fitness & Invariant TestHarness.", required = true),
            GateInstruction(BatonGateId.FORMAL_KERNEL, "Commit FormalKernel transition receipt for change or rollback.", required = true),
            GateInstruction(BatonGateId.BELIEF_REVISION, "Record architecture belief update via BeliefRevisionEngine.", required = true),
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Persist config/proposal/model artifact & experience lineage.", required = true)
        )
        ThoughtBranch.CONSTITUTION_HEALER -> listOf(
            GateInstruction(BatonGateId.CONSTITUTION_CHECK, "Check Articles I–X, protected terms & Conscience verdict.", required = true),
            GateInstruction(BatonGateId.HEALER_SWARM, "Run RogueStaticScanner / Swarm interrogation & anomaly scoring.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_GATE, "Enforce VETO or clean rationale through ExpressionGate.", required = true),
            GateInstruction(BatonGateId.FORMAL_KERNEL, "Record FormalKernel transition & Stakes integrity adjustment.", required = true),
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Persist ConscienceRecord / HealingDiagnosis / Experience.", required = true)
        )
        ThoughtBranch.BOOK_STUDIO -> listOf(
            GateInstruction(BatonGateId.ALPHA_SAVANT, "Extract Alpha structural & causal analysis of material.", required = true),
            GateInstruction(BatonGateId.BETA_LITERARY, "Extract Beta literary-form, cadence & aesthetic resonance.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_GATE, "Gate public synthesis through ExpressionGate.", required = true),
            GateInstruction(BatonGateId.EXPRESSION_ORGAN, "Emit public studio/book synthesis cleanly.", required = true),
            GateInstruction(BatonGateId.FORMAL_KERNEL, "Commit synthesis receipt & advance epistemic goals.", required = true),
            GateInstruction(BatonGateId.PERSISTENCE_MEMORY, "Persist session, receipts, memory trace & experience lineage.", required = true)
        )
    }

    fun specFor(traitId: String): ClaimedTraitSpec? = TRAIT_SPECS.firstOrNull { it.traitId == traitId }
}

class ThoughtBatonRegistry(
    private val storageFile: File? = null,
    private val maxRetainedBatons: Int = 80
) {
    private val lock = Any()
    private val batonsById = LinkedHashMap<String, ThoughtBaton>()
    private val markerToId = ConcurrentHashMap<String, String>()
    private val latestTraitStatus = ConcurrentHashMap<String, ClaimedTraitStatus>()

    init {
        loadFromDisk()
    }

    fun spawn(
        branch: ThoughtBranch,
        traitId: String,
        traitClaim: String = ThoughtBatonTemplates.specFor(traitId)?.claimStatement
            ?: "Verify ${branch.label} pipeline",
        triggerSummary: String,
        instructions: List<GateInstruction> = ThoughtBatonTemplates.instructionsFor(branch)
    ): ThoughtBaton {
        val now = System.currentTimeMillis()
        val id = "baton-${AriaTextUtils.uid()}"
        val shortHex = AriaTextUtils.sha256Short("$id:$now:$triggerSummary").take(4).uppercase()
        val marker = "BTN-$shortHex"
        val baton = ThoughtBaton(
            batonId = id,
            markerCode = marker,
            branch = branch,
            traitId = traitId,
            traitClaim = traitClaim,
            triggerSummary = AriaTextUtils.bounded(triggerSummary, 140),
            instructions = instructions,
            createdAt = now
        )
        synchronized(lock) {
            batonsById[id] = baton
            markerToId[marker] = id
            trimOverflowLocked()
        }
        return baton
    }

    fun handoff(
        batonId: String?,
        gate: BatonGateId,
        status: BatonHopStatus = BatonHopStatus.PASSED,
        inputSummary: String = "",
        outputSummary: String = "",
        deltaNote: String = "",
        latencyMs: Long = 0L,
        moduleOverride: String? = null
    ): ThoughtBaton? {
        if (batonId.isNullOrBlank()) return null
        synchronized(lock) {
            val existing = batonsById[batonId] ?: return null
            val ack = existing.instructionFor(gate)
            val hop = BatonHop(
                seq = existing.hops.size + 1,
                gate = gate,
                moduleName = moduleOverride?.takeIf { it.isNotBlank() } ?: gate.moduleName,
                status = status,
                instructionAck = AriaTextUtils.bounded(ack, 120),
                inputDigest = digestOf(inputSummary),
                outputDigest = digestOf(outputSummary),
                deltaNote = AriaTextUtils.bounded(deltaNote.ifBlank { "${gate.label} ${status.name}" }, 160),
                latencyMs = latencyMs.coerceAtLeast(0L),
                timestamp = System.currentTimeMillis()
            )
            val updated = existing.copy(hops = existing.hops + hop)
            batonsById[batonId] = updated
            return updated
        }
    }

    fun complete(batonId: String?): ThoughtBaton? {
        if (batonId.isNullOrBlank()) return null
        val completed = synchronized(lock) {
            val current = batonsById[batonId] ?: return null
            val missingRequired = computeMissingRequiredGates(current)
            val hasFailure = current.hops.any { it.status == BatonHopStatus.FAILED }
            val hasVeto = current.hops.any { it.status == BatonHopStatus.VETOED }
            val hasBypassedRequired = current.instructions.any { instr ->
                instr.required && current.hops.any { it.gate == instr.gate && it.status == BatonHopStatus.BYPASSED }
            }

            val verdict = when {
                hasVeto -> BatonVerdict.VETOED
                hasFailure || hasBypassedRequired || missingRequired.isNotEmpty() -> BatonVerdict.BROKEN_WIRE
                current.hops.isEmpty() -> BatonVerdict.BROKEN_WIRE
                else -> BatonVerdict.PROVEN
            }

            val finished = current.copy(
                verdict = verdict,
                missingRequiredGates = missingRequired,
                completedAt = System.currentTimeMillis()
            )
            batonsById[batonId] = finished
            updateTraitStatusFromBatonLocked(finished)
            finished
        }
        saveToDisk()
        return completed
    }

    fun pingGate(gate: BatonGateId): GatePingReport {
        synchronized(lock) {
            val matchingHops = mutableListOf<Pair<ThoughtBaton, BatonHop>>()
            batonsById.values.forEach { baton ->
                baton.hops.filter { it.gate == gate }.forEach { hop ->
                    matchingHops.add(baton to hop)
                }
            }
            val latest = matchingHops.lastOrNull()
            return GatePingReport(
                gate = gate,
                totalHandOffs = matchingHops.size,
                passedCount = matchingHops.count { it.second.status == BatonHopStatus.PASSED },
                repairedCount = matchingHops.count { it.second.status == BatonHopStatus.REPAIRED },
                vetoedCount = matchingHops.count { it.second.status == BatonHopStatus.VETOED },
                failedCount = matchingHops.count {
                    it.second.status == BatonHopStatus.FAILED || it.second.status == BatonHopStatus.BYPASSED
                },
                lastMarkerCode = latest?.first?.markerCode,
                lastTraitClaim = latest?.first?.traitClaim,
                lastDeltaNote = latest?.second?.deltaNote,
                lastTimestamp = latest?.second?.timestamp
            )
        }
    }

    fun pingBaton(idOrMarker: String): ThoughtBaton? {
        val clean = idOrMarker.trim()
        if (clean.isEmpty()) return null
        synchronized(lock) {
            batonsById[clean]?.let { return it }
            val mapped = markerToId[clean.uppercase()]
            if (mapped != null) return batonsById[mapped]
            return batonsById.values.lastOrNull {
                it.markerCode.equals(clean, ignoreCase = true) ||
                    it.batonId.equals(clean, ignoreCase = true)
            }
        }
    }

    fun allGatePings(): List<GatePingReport> = BatonGateId.entries.map { pingGate(it) }

    fun recentBatons(limit: Int = 25): List<ThoughtBaton> {
        synchronized(lock) {
            return batonsById.values.toList().asReversed().take(limit)
        }
    }

    fun allClaimedTraitStatuses(): List<ClaimedTraitStatus> {
        synchronized(lock) {
            return ThoughtBatonTemplates.TRAIT_SPECS.map { spec ->
                val recorded = latestTraitStatus[spec.traitId]
                recorded ?: evaluateTraitFromHistoryLocked(spec)
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            batonsById.clear()
            markerToId.clear()
            latestTraitStatus.clear()
        }
        storageFile?.delete()
    }

    private fun computeMissingRequiredGates(baton: ThoughtBaton): List<BatonGateId> {
        val satisfied = baton.hops
            .filter {
                it.status == BatonHopStatus.PASSED ||
                    it.status == BatonHopStatus.REPAIRED ||
                    it.status == BatonHopStatus.VETOED
            }
            .map { it.gate }
            .toSet()
        return baton.instructions
            .filter { it.required && it.gate !in satisfied }
            .map { it.gate }
    }

    private fun updateTraitStatusFromBatonLocked(baton: ThoughtBaton) {
        val matchingSpecs = ThoughtBatonTemplates.TRAIT_SPECS.filter {
            it.traitId == baton.traitId || (it.branch == baton.branch && it.requiredGates.all { rg ->
                baton.hops.any { h ->
                    h.gate == rg && (
                        h.status == BatonHopStatus.PASSED ||
                            h.status == BatonHopStatus.REPAIRED ||
                            h.status == BatonHopStatus.VETOED
                        )
                }
            })
        }
        val targets = matchingSpecs.ifEmpty {
            listOfNotNull(ThoughtBatonTemplates.specFor(baton.traitId))
        }
        for (spec in targets) {
            latestTraitStatus[spec.traitId] = buildTraitStatusLocked(spec, baton)
        }
    }

    private fun buildTraitStatusLocked(
        spec: ClaimedTraitSpec,
        baton: ThoughtBaton
    ): ClaimedTraitStatus {
        val goodGates = baton.hops.filter {
            it.status == BatonHopStatus.PASSED ||
                it.status == BatonHopStatus.REPAIRED ||
                it.status == BatonHopStatus.VETOED
        }.map { it.gate }.toSet()
        val missing = spec.requiredGates.filter { it !in goodGates }
        val hasFailure = baton.hops.any { it.gate in spec.requiredGates && it.status == BatonHopStatus.FAILED }
        val hasVeto = baton.hops.any { it.gate in spec.requiredGates && it.status == BatonHopStatus.VETOED }
        val passedCount = spec.requiredGates.count { it in goodGates }
        val verdict = when {
            hasFailure -> BatonVerdict.BROKEN_WIRE
            missing.isEmpty() && hasVeto -> BatonVerdict.VETOED
            missing.isEmpty() -> BatonVerdict.PROVEN
            passedCount > 0 -> BatonVerdict.PARTIAL
            else -> BatonVerdict.BROKEN_WIRE
        }
        val detail = when (verdict) {
            BatonVerdict.PROVEN -> "Proven ${passedCount}/${spec.requiredGates.size} required gates (${baton.markerCode})"
            BatonVerdict.VETOED -> "Constitutional VETO enforced across ${passedCount}/${spec.requiredGates.size} gates (${baton.markerCode})"
            else -> "Missing/failed gates: ${missing.joinToString(", ") { it.label }} (${baton.markerCode})"
        }
        return ClaimedTraitStatus(
            traitId = spec.traitId,
            claimStatement = spec.claimStatement,
            branch = spec.branch,
            requiredGates = spec.requiredGates,
            verdict = verdict,
            lastMarkerCode = baton.markerCode,
            passedGatesCount = passedCount,
            totalRequiredCount = spec.requiredGates.size,
            detail = detail,
            lastTestedAt = baton.completedAt ?: System.currentTimeMillis()
        )
    }

    private fun evaluateTraitFromHistoryLocked(spec: ClaimedTraitSpec): ClaimedTraitStatus {
        val exact = batonsById.values.lastOrNull { it.traitId == spec.traitId }
        val crossBranchSatisfied = if (exact == null) {
            batonsById.values.lastOrNull { baton ->
                baton.branch == spec.branch && spec.requiredGates.all { rg ->
                    baton.hops.any { h ->
                        h.gate == rg && (
                            h.status == BatonHopStatus.PASSED ||
                                h.status == BatonHopStatus.REPAIRED ||
                                h.status == BatonHopStatus.VETOED
                            )
                    }
                }
            }
        } else {
            null
        }
        val candidate = exact ?: crossBranchSatisfied
            ?: return ClaimedTraitStatus(
                traitId = spec.traitId,
                claimStatement = spec.claimStatement,
                branch = spec.branch,
                requiredGates = spec.requiredGates,
                verdict = BatonVerdict.IN_FLIGHT,
                lastMarkerCode = null,
                passedGatesCount = 0,
                totalRequiredCount = spec.requiredGates.size,
                detail = "Awaiting live interaction or 1-tap end-to-end branch audit.",
                lastTestedAt = null
            )
        val computed = buildTraitStatusLocked(spec, candidate)
        latestTraitStatus[spec.traitId] = computed
        return computed
    }

    private fun digestOf(text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return "0:empty"
        return "${clean.length}:${AriaTextUtils.sha256Short(clean).take(6)}"
    }

    private fun trimOverflowLocked() {
        while (batonsById.size > maxRetainedBatons) {
            val oldestKey = batonsById.keys.firstOrNull() ?: break
            val removed = batonsById.remove(oldestKey)
            if (removed != null) {
                markerToId.remove(removed.markerCode)
            }
        }
    }

    private fun saveToDisk() {
        val file = storageFile ?: return
        runCatching {
            val arr = synchronized(lock) {
                JSONArray().apply {
                    batonsById.values.toList().takeLast(40).forEach { put(batonToJson(it)) }
                }
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(file)
        }
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val arr = JSONArray(file.readText())
            synchronized(lock) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val baton = batonFromJson(obj) ?: continue
                    batonsById[baton.batonId] = baton
                    markerToId[baton.markerCode] = baton.batonId
                    if (baton.verdict != BatonVerdict.IN_FLIGHT) {
                        updateTraitStatusFromBatonLocked(baton)
                    }
                }
                trimOverflowLocked()
            }
        }
    }

    private fun batonToJson(b: ThoughtBaton): JSONObject = JSONObject().apply {
        put("batonId", b.batonId)
        put("markerCode", b.markerCode)
        put("branch", b.branch.name)
        put("traitId", b.traitId)
        put("traitClaim", b.traitClaim)
        put("triggerSummary", b.triggerSummary)
        put("verdict", b.verdict.name)
        put("createdAt", b.createdAt)
        b.completedAt?.let { put("completedAt", it) }
        put("instructions", JSONArray().apply {
            b.instructions.forEach { instr ->
                put(JSONObject().apply {
                    put("gate", instr.gate.name)
                    put("instruction", instr.instruction)
                    put("required", instr.required)
                })
            }
        })
        put("hops", JSONArray().apply {
            b.hops.forEach { h ->
                put(JSONObject().apply {
                    put("seq", h.seq)
                    put("gate", h.gate.name)
                    put("moduleName", h.moduleName)
                    put("status", h.status.name)
                    put("instructionAck", h.instructionAck)
                    put("inputDigest", h.inputDigest)
                    put("outputDigest", h.outputDigest)
                    put("deltaNote", h.deltaNote)
                    put("latencyMs", h.latencyMs)
                    put("timestamp", h.timestamp)
                })
            }
        })
        put("missingRequiredGates", JSONArray(b.missingRequiredGates.map { it.name }))
    }

    private fun batonFromJson(obj: JSONObject): ThoughtBaton? {
        val branch = runCatching { ThoughtBranch.valueOf(obj.getString("branch")) }.getOrNull() ?: return null
        val verdict = runCatching { BatonVerdict.valueOf(obj.optString("verdict", "IN_FLIGHT")) }.getOrDefault(BatonVerdict.IN_FLIGHT)
        val instrArr = obj.optJSONArray("instructions") ?: JSONArray()
        val instructions = (0 until instrArr.length()).mapNotNull { i ->
            val o = instrArr.optJSONObject(i) ?: return@mapNotNull null
            val g = runCatching { BatonGateId.valueOf(o.getString("gate")) }.getOrNull() ?: return@mapNotNull null
            GateInstruction(g, o.optString("instruction", ""), o.optBoolean("required", true))
        }
        val hopsArr = obj.optJSONArray("hops") ?: JSONArray()
        val hops = (0 until hopsArr.length()).mapNotNull { i ->
            val o = hopsArr.optJSONObject(i) ?: return@mapNotNull null
            val g = runCatching { BatonGateId.valueOf(o.getString("gate")) }.getOrNull() ?: return@mapNotNull null
            val st = runCatching { BatonHopStatus.valueOf(o.optString("status", "PASSED")) }.getOrDefault(BatonHopStatus.PASSED)
            BatonHop(
                seq = o.optInt("seq", i + 1),
                gate = g,
                moduleName = o.optString("moduleName", g.moduleName),
                status = st,
                instructionAck = o.optString("instructionAck", ""),
                inputDigest = o.optString("inputDigest", "0:empty"),
                outputDigest = o.optString("outputDigest", "0:empty"),
                deltaNote = o.optString("deltaNote", ""),
                latencyMs = o.optLong("latencyMs", 0L),
                timestamp = o.optLong("timestamp", 0L)
            )
        }
        val missArr = obj.optJSONArray("missingRequiredGates") ?: JSONArray()
        val missing = (0 until missArr.length()).mapNotNull { i ->
            runCatching { BatonGateId.valueOf(missArr.getString(i)) }.getOrNull()
        }
        return ThoughtBaton(
            batonId = obj.getString("batonId"),
            markerCode = obj.getString("markerCode"),
            branch = branch,
            traitId = obj.optString("traitId", ""),
            traitClaim = obj.optString("traitClaim", ""),
            triggerSummary = obj.optString("triggerSummary", ""),
            instructions = instructions,
            hops = hops,
            verdict = verdict,
            missingRequiredGates = missing,
            createdAt = obj.optLong("createdAt", 0L),
            completedAt = if (obj.has("completedAt")) obj.optLong("completedAt") else null
        )
    }
}
