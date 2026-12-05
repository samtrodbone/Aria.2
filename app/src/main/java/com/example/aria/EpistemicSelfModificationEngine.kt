package com.example.aria

import com.example.data.AriaCustomModelEntity
import com.example.data.BeliefEntity
import com.example.data.ConfigProposalEntity
import com.example.data.SelfWriteProposalEntity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class BeliefEvidenceRelation {
    UNRELATED,
    CORROBORATES,
    CONTRADICTS
}

data class BeliefUpdateOutcome(
    val primaryBelief: BeliefEntity,
    val secondarySupersedingBelief: BeliefEntity? = null,
    val relation: BeliefEvidenceRelation,
    val summary: String
)

/**
 * Evidence-driven belief revision engine.
 * Compares incoming claims/observations against active beliefs via 128-dim semantic embeddings
 * + content-token overlap + negation polarity so understanding revises in place (`revision`,
 * `confidence`, `status`, `lastRevisedAt`) rather than only appending disconnected rows.
 */
object BeliefRevisionEngine {

    private val NEGATION_WORDS = setOf(
        "not", "never", "no", "false", "incorrect", "wrong", "refute", "refutes",
        "refuted", "disprove", "disproves", "disproved", "contrary", "fails", "failed",
        "impossible", "untrue", "invalid", "isnt", "isn't", "doesnt", "doesn't",
        "dont", "don't", "wont", "won't", "cant", "can't", "cannot", "neither"
    )

    private val STOP_WORDS = setOf(
        "this", "that", "with", "from", "have", "which", "would", "could", "should",
        "about", "there", "their", "your", "what", "when", "where", "will", "into",
        "been", "were", "being", "than", "then", "very", "just", "more", "most",
        "some", "such", "only", "also", "over", "under", "through", "between"
    )

    private fun contentTokens(text: String): Set<String> {
        return AriaTextUtils.tokens(text)
            .filter { it.length >= 3 && it !in STOP_WORDS && it !in NEGATION_WORDS }
            .toSet()
    }

    private fun hasNegationCue(text: String): Boolean {
        val rawTokens = text.lowercase()
            .replace(Regex("[^a-z0-9'\\s]+"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        return rawTokens.any { it in NEGATION_WORDS }
    }

    fun assessRelation(existing: String, incoming: String): BeliefEvidenceRelation {
        val existingNorm = AriaTextUtils.fuzzy(existing)
        val incomingNorm = AriaTextUtils.fuzzy(incoming)
        if (existingNorm.isBlank() || incomingNorm.isBlank()) return BeliefEvidenceRelation.UNRELATED
        if (existingNorm == incomingNorm) return BeliefEvidenceRelation.CORROBORATES

        val embSim = LivePatchEngine.cosineSimilarity(
            LivePatchEngine.embedText(existing),
            LivePatchEngine.embedText(incoming)
        )
        val tokA = contentTokens(existing)
        val tokB = contentTokens(incoming)
        val overlapCount = (tokA intersect tokB).size
        val minSize = max(1, min(tokA.size, tokB.size))
        val overlapRatio = overlapCount.toFloat() / minSize.toFloat()

        val topicallyAligned = embSim >= 0.50f || (overlapCount >= 2 && overlapRatio >= 0.45f)
        if (!topicallyAligned) return BeliefEvidenceRelation.UNRELATED

        val negA = hasNegationCue(existing)
        val negB = hasNegationCue(incoming)
        val explicitContradiction = negA != negB ||
            listOf("contrary to", "instead of", "disproves", "refutes", "false that").any {
                it in incoming.lowercase()
            }
        return if (explicitContradiction) {
            BeliefEvidenceRelation.CONTRADICTS
        } else {
            BeliefEvidenceRelation.CORROBORATES
        }
    }

    fun incorporateEvidence(
        existingBeliefs: List<BeliefEntity>,
        content: String,
        provenance: String,
        confidenceHint: Float,
        tags: List<String> = emptyList(),
        explicitRefute: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): BeliefUpdateOutcome {
        val cleanContent = content.trim()
        val boundedConf = confidenceHint.coerceIn(0.1f, 0.99f)
        val candidates = existingBeliefs.filter { it.status != "refuted" }

        var bestMatch: BeliefEntity? = null
        var bestRelation = BeliefEvidenceRelation.UNRELATED
        var bestScore = 0f

        for (b in candidates) {
            val rel = assessRelation(b.content, cleanContent)
            if (rel == BeliefEvidenceRelation.UNRELATED) continue
            val sim = LivePatchEngine.cosineSimilarity(
                LivePatchEngine.embedText(b.content),
                LivePatchEngine.embedText(cleanContent)
            )
            val tokA = contentTokens(b.content)
            val tokB = contentTokens(cleanContent)
            val jaccard = if (tokA.isEmpty() && tokB.isEmpty()) 0f
            else (tokA intersect tokB).size.toFloat() / max(1, (tokA union tokB).size).toFloat()
            val score = 0.65f * sim + 0.35f * jaccard
            if (score > bestScore) {
                bestScore = score
                bestMatch = b
                bestRelation = if (explicitRefute) BeliefEvidenceRelation.CONTRADICTS else rel
            }
        }

        if (bestMatch == null) {
            val created = BeliefEntity(
                id = AriaTextUtils.uid(),
                content = cleanContent,
                confidence = boundedConf,
                provenance = provenance,
                revision = 0,
                tagsCsv = tags.distinct().joinToString(","),
                status = "active",
                createdAt = nowMs,
                lastRevisedAt = nowMs
            )
            return BeliefUpdateOutcome(
                primaryBelief = created,
                relation = BeliefEvidenceRelation.UNRELATED,
                summary = "Admitted new belief (${(boundedConf * 100).toInt()}% conf)."
            )
        }

        val mergedTags = (bestMatch.tagsCsv.split(",") + tags)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(8)
            .joinToString(",")

        return when (bestRelation) {
            BeliefEvidenceRelation.CORROBORATES -> {
                val boost = (1f - bestMatch.confidence) * (0.28f * boundedConf + 0.08f)
                val nextConf = (bestMatch.confidence + boost).coerceIn(0.1f, 0.99f)
                val nextRev = bestMatch.revision + 1
                val updated = bestMatch.copy(
                    confidence = nextConf,
                    revision = nextRev,
                    status = "revised",
                    provenance = AriaTextUtils.bounded("$provenance + ${bestMatch.provenance}", 96),
                    tagsCsv = mergedTags,
                    lastRevisedAt = nowMs
                )
                BeliefUpdateOutcome(
                    primaryBelief = updated,
                    relation = BeliefEvidenceRelation.CORROBORATES,
                    summary = "Corroborated belief rev=$nextRev (${(bestMatch.confidence * 100).toInt()}% -> ${(nextConf * 100).toInt()}%)."
                )
            }
            BeliefEvidenceRelation.CONTRADICTS -> {
                val drop = (0.28f + 0.24f * boundedConf).coerceIn(0.20f, 0.55f)
                val nextConf = (bestMatch.confidence - drop).coerceIn(0.05f, 0.95f)
                val nextStatus = if (nextConf < 0.30f || explicitRefute) "refuted" else "revised"
                val nextRev = bestMatch.revision + 1
                val downgraded = bestMatch.copy(
                    confidence = nextConf,
                    revision = nextRev,
                    status = nextStatus,
                    provenance = AriaTextUtils.bounded("challenged:$provenance | ${bestMatch.provenance}", 96),
                    tagsCsv = (mergedTags.split(",") + "revised_by_evidence").filter { it.isNotBlank() }.distinct().joinToString(","),
                    lastRevisedAt = nowMs
                )
                val superseding = if (boundedConf >= 0.55f && !explicitRefute) {
                    BeliefEntity(
                        id = AriaTextUtils.uid(),
                        content = cleanContent,
                        confidence = boundedConf,
                        provenance = AriaTextUtils.bounded("$provenance (supersedes rev=$nextRev)", 96),
                        revision = 1,
                        tagsCsv = mergedTags,
                        status = "active",
                        createdAt = nowMs,
                        lastRevisedAt = nowMs
                    )
                } else {
                    null
                }
                BeliefUpdateOutcome(
                    primaryBelief = downgraded,
                    secondarySupersedingBelief = superseding,
                    relation = BeliefEvidenceRelation.CONTRADICTS,
                    summary = "Revised contradicted belief to $nextStatus rev=$nextRev (${(bestMatch.confidence * 100).toInt()}% -> ${(nextConf * 100).toInt()}%)."
                )
            }
            BeliefEvidenceRelation.UNRELATED -> {
                val created = BeliefEntity(
                    id = AriaTextUtils.uid(),
                    content = cleanContent,
                    confidence = boundedConf,
                    provenance = provenance,
                    revision = 0,
                    tagsCsv = mergedTags,
                    status = "active",
                    createdAt = nowMs,
                    lastRevisedAt = nowMs
                )
                BeliefUpdateOutcome(
                    primaryBelief = created,
                    relation = BeliefEvidenceRelation.UNRELATED,
                    summary = "Admitted new belief."
                )
            }
        }
    }

    fun reviseById(
        target: BeliefEntity,
        supports: Boolean,
        evidenceSummary: String,
        nowMs: Long = System.currentTimeMillis()
    ): BeliefUpdateOutcome {
        val cleanNote = AriaTextUtils.bounded(evidenceSummary.trim().ifBlank { if (supports) "empirical corroboration" else "empirical counter-evidence" }, 60)
        val nextRev = target.revision + 1
        val (nextConf, nextStatus, prefix) = if (supports) {
            val c = (target.confidence + (1f - target.confidence) * 0.35f).coerceIn(0.10f, 0.99f)
            Triple(c, "revised", "verified:$cleanNote")
        } else {
            val c = (target.confidence - 0.32f).coerceIn(0.05f, 0.95f)
            val st = if (c < 0.28f) "refuted" else "revised"
            Triple(c, st, "refuted:$cleanNote")
        }
        val updated = target.copy(
            confidence = nextConf,
            revision = nextRev,
            status = nextStatus,
            provenance = AriaTextUtils.bounded("$prefix | ${target.provenance}", 96),
            lastRevisedAt = nowMs
        )
        return BeliefUpdateOutcome(
            primaryBelief = updated,
            relation = if (supports) BeliefEvidenceRelation.CORROBORATES else BeliefEvidenceRelation.CONTRADICTS,
            summary = "Belief rev=$nextRev -> $nextStatus (${(target.confidence * 100).toInt()}% -> ${(nextConf * 100).toInt()}%) [$cleanNote]"
        )
    }
}

data class EmpiricalFitnessScore(
    val harnessPassed: Int,
    val harnessTotal: Int,
    val harnessAllGreen: Boolean,
    val formalPressure: Float,
    val integrity: Float,
    val operationalFit: Float,
    val detail: String
)

data class EmpiricalModificationVerdict(
    val approved: Boolean,
    val preScore: EmpiricalFitnessScore,
    val postScore: EmpiricalFitnessScore,
    val deltaFit: Float,
    val summary: String
)

/**
 * Empirically tests candidate self-modifications before committing them to live configuration.
 * Runs AriaTestHarness invariants + workload-calibrated fitness metrics before and after,
 * rejecting or rolling back modifications that violate invariants or regress operational fitness.
 */
object EmpiricalSelfModEngine {

    fun measureEmpiricalBaseline(
        config: RuntimeConfigSnapshot,
        formal: FormalKernel,
        goals: GoalStore,
        observer: CreativeObserver,
        stakes: Stakes,
        memoryCount: Int,
        residueCount: Int
    ): EmpiricalFitnessScore {
        val harness = AriaTestHarness.run(formal, goals, observer, stakes)
        val harnessRatio = if (harness.total == 0) 0f else harness.passed.toFloat() / harness.total.toFloat()
        val pressure = formal.pressure()

        // 1. Short-term window fit relative to active residue load & memory pressure
        val targetStm = max(16, (residueCount * 2).coerceIn(16, 80))
        val stmDistance = abs(config.maxStm - targetStm).toFloat() / 80f
        val stmFit = (1f - stmDistance).coerceIn(0.25f, 1f)

        // 2. LTM headroom fit
        val ltmUtilization = memoryCount.toFloat() / config.maxLtmEntries.coerceAtLeast(200).toFloat()
        val ltmFit = when {
            ltmUtilization > 0.90f -> 0.35f
            ltmUtilization > 0.75f -> 0.72f
            else -> 0.96f
        }

        // 3. Book chunk/overlap proportion fit
        val overlapRatio = config.bookOverlapChars.toFloat() / config.bookChunkChars.coerceAtLeast(500).toFloat()
        val chunkFit = when {
            overlapRatio in 0.04f..0.22f -> 0.95f
            overlapRatio < 0.04f -> 0.78f
            else -> 0.65f
        }

        // 4. Healer anomaly calibration relative to formal pressure & integrity
        val desiredAnomaly = if (pressure >= 0.55f || stakes.integrity < 0.75f) 0.38f else 0.48f
        val healerFit = (1f - abs(config.healerAnomalyThreshold - desiredAnomaly) * 1.4f).coerceIn(0.35f, 1f)

        // 5. Vision cadence fit relative to pressure
        val visionFit = when {
            pressure >= 0.60f && config.visionIntervalSec < 5 -> 0.60f
            config.visionIntervalSec in 3..12 -> 0.92f
            else -> 0.78f
        }

        val operationalFit = (
            0.36f * harnessRatio +
                0.20f * stmFit +
                0.14f * ltmFit +
                0.10f * chunkFit +
                0.12f * healerFit +
                0.08f * visionFit
            ).coerceIn(0f, 1f)

        val detail = "Harness ${harness.passed}/${harness.total} | Fit=${"%.2f".format(operationalFit)} " +
            "(stm=${"%.2f".format(stmFit)}, healer=${"%.2f".format(healerFit)}, p=${"%.2f".format(pressure)})"
        return EmpiricalFitnessScore(
            harnessPassed = harness.passed,
            harnessTotal = harness.total,
            harnessAllGreen = harness.allGreen,
            formalPressure = pressure,
            integrity = stakes.integrity,
            operationalFit = operationalFit,
            detail = detail
        )
    }

    fun verifyCandidateConfigModification(
        currentConfig: RuntimeConfigSnapshot,
        candidateConfig: RuntimeConfigSnapshot,
        key: String,
        formal: FormalKernel,
        goals: GoalStore,
        observer: CreativeObserver,
        stakes: Stakes,
        memoryCount: Int,
        residueCount: Int,
        strictEmpiricalImprovement: Boolean
    ): EmpiricalModificationVerdict {
        val pre = measureEmpiricalBaseline(currentConfig, formal, goals, observer, stakes, memoryCount, residueCount)
        if (SelfRevisionEngine.isProtectedConfigKey(key)) {
            return EmpiricalModificationVerdict(
                approved = false,
                preScore = pre,
                postScore = pre,
                deltaFit = 0f,
                summary = "Empirical gate refused protected key '$key'."
            )
        }
        val post = measureEmpiricalBaseline(candidateConfig, formal, goals, observer, stakes, memoryCount, residueCount)
        val delta = post.operationalFit - pre.operationalFit
        val harnessPreserved = post.harnessAllGreen || post.harnessPassed >= pre.harnessPassed
        val approved = when {
            !harnessPreserved -> false
            strictEmpiricalImprovement && delta < -0.03f -> false
            !strictEmpiricalImprovement && delta < -0.18f -> false
            else -> true
        }
        val sign = if (delta >= 0f) "+" else ""
        val verb = if (approved) "PASS" else "FAIL"
        val summary = "Empirical $verb · Harness ${post.harnessPassed}/${post.harnessTotal} · " +
            "Fit ${"%.2f".format(pre.operationalFit)} -> ${"%.2f".format(post.operationalFit)} ($sign${"%.2f".format(delta)})"
        return EmpiricalModificationVerdict(
            approved = approved,
            preScore = pre,
            postScore = post,
            deltaFit = delta,
            summary = summary
        )
    }

    fun buildTransparentArchitectureReport(
        runtimeConfig: RuntimeConfigSnapshot,
        formalKernel: FormalKernel,
        goalStore: GoalStore,
        observer: CreativeObserver,
        stakes: Stakes,
        beliefs: List<BeliefEntity>,
        customModels: List<AriaCustomModelEntity>,
        configProposals: List<ConfigProposalEntity>,
        selfWriteProposals: List<SelfWriteProposalEntity>,
        sharedReceiptsCount: Int,
        conscienceCount: Int,
        harnessReport: HarnessRunReport? = null
    ): String {
        val activeHarness = harnessReport ?: AriaTestHarness.run(formalKernel, goalStore, observer, stakes)
        val activeBeliefs = beliefs.count { it.status == "active" || it.status == "open" }
        val revisedBeliefs = beliefs.count { it.status == "revised" || it.revision > 0 }
        val refutedBeliefs = beliefs.count { it.status == "refuted" }
        val appliedCfg = configProposals.count { it.status == "accepted" || it.status == "auto_applied" }
        val rolledBackCfg = configProposals.count { it.status == "rolled_back" }
        val stagedSw = selfWriteProposals.count { it.status == "applied" }
        val deployedModels = customModels.count { it.deployedInCognition }

        return buildString {
            appendLine("ARIA TRANSPARENT ARCHITECTURE & CHANGE LEDGER (${AriaIdentityCore.VERSION})")
            appendLine("1. Kernel & Governance: stepN=${formalKernel.stepN}, kernelHash=${formalKernel.kernelHash().take(12)}, stateHash=${formalKernel.stateHash().take(12)}")
            appendLine("   Constitution v${AriaConstitution.VERSION} (${AriaConstitution.ARTICLES.size} articles) | Harness ${activeHarness.passed}/${activeHarness.total} green | pressure=${"%.3f".format(formalKernel.pressure())}")
            appendLine("   Stakes: integrity=${"%.2f".format(stakes.integrity)}, trust=${"%.2f".format(stakes.trust)}, refusals=${stakes.refusals}, recoveries=${stakes.recoveries}")
            appendLine("2. Live Runtime Config (Empirical Self-Revision Surface):")
            runtimeConfig.asMap().forEach { (k, v) -> appendLine("   • $k = $v") }
            appendLine("   Protected read-only keys: ${SelfRevisionEngine.PROTECTED_CONFIG_KEYS.sorted().joinToString(", ")}")
            appendLine("3. Epistemic Understanding & Beliefs: ${beliefs.size} total (active=$activeBeliefs, evidence-revised=$revisedBeliefs, refuted=$refutedBeliefs)")
            appendLine("   Observer Traits (${observer.traits.size}): ${observer.traits.values.sortedByDescending { it.strength }.take(6).joinToString(", ") { "${it.id}=${"%.2f".format(it.strength)}(ev=${it.evidence})" }}")
            appendLine("4. Neural Self-Model Foundry: ${customModels.size} functional models ($deployedModels deployed in cognition)")
            customModels.take(4).forEach { m ->
                appendLine("   • ${m.name} [${m.kind}] loss=${"%.4f".format(m.latestLoss)} ${m.primaryMetricLabel}=${(m.primaryMetricValue * 100).toInt()}% deployed=${m.deployedInCognition}")
            }
            appendLine("5. Change History Audit:")
            appendLine("   • Config revisions: ${configProposals.size} total ($appliedCfg active, $rolledBackCfg rolled back)")
            configProposals.take(3).forEach { c ->
                appendLine("     - [${c.id}] ${c.status}: ${c.diffText} (${c.decisionNote.ifBlank { "no note" }})")
            }
            appendLine("   • Source Self-Write diffs: ${selfWriteProposals.size} total ($stagedSw staged; APK bytecode is immutable on Android)")
            appendLine("   • SharedHub=$sharedReceiptsCount receipts | Conscience=$conscienceCount verdicts | Goals=${goalStore.goals.size}")
        }
    }
}
