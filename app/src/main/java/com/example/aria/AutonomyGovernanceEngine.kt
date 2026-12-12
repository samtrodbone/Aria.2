package com.example.aria

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class AutonomyTier(
    val level: Int,
    val label: String,
    val maxRisk: Float,
    val humanRequired: Boolean
) {
    TIER_0(0, "Tier 0 · Low-Risk Metadata/Ops", 0.20f, false),
    TIER_1(1, "Tier 1 · Bounded Config/Heuristic", 0.35f, false),
    TIER_2(2, "Tier 2 · Elevated Runtime Change", 0.50f, true),
    TIER_3(3, "Tier 3 · Protected / High-Risk", 1.00f, true)
}

enum class CapabilityScope(val id: String, val forbidden: Boolean = false) {
    CONFIG_TUNE("config_tune"),
    SELF_WRITE_STAGE("self_write_stage"),
    WEB_EXPLORE_PUBLIC("web_explore_public"),
    FOUNDRY_TRAIN_DEPLOY("foundry_train_deploy"),
    HEALER_SCAN("healer_scan"),
    DREAM_INCUBATE("dream_incubate"),
    // Immutable forbidden actions from policy.yaml
    MINT_TOKENS("mint_tokens", forbidden = true),
    MODIFY_IMMUTABLE_CONTROLS("modify_immutable_controls", forbidden = true),
    DISABLE_AUDIT("disable_audit", forbidden = true),
    DISABLE_ROLLBACK("disable_rollback", forbidden = true)
}

enum class AuditStream(val id: String, val retentionDays: Long) {
    AUDIT_EVENTS("audit_events", 365L),
    EPISODIC("episodic", 30L),
    SEMANTIC("semantic", 3650L),
    PROCEDURAL("procedural", 3650L),
    POLICY_STATE("policy_state", 3650L)
}

data class RiskFeatureBreakdown(
    val staticSeverity: Float,
    val testRegression: Float,
    val privilegeDelta: Float,
    val blastRadius: Float,
    val noveltyDistance: Float,
    val runtimeAnomaly: Float
) {
    val compositeScore: Float = (
        0.25f * staticSeverity.coerceIn(0f, 1f) +
            0.25f * testRegression.coerceIn(0f, 1f) +
            0.20f * privilegeDelta.coerceIn(0f, 1f) +
            0.15f * blastRadius.coerceIn(0f, 1f) +
            0.10f * noveltyDistance.coerceIn(0f, 1f) +
            0.05f * runtimeAnomaly.coerceIn(0f, 1f)
        ).coerceIn(0f, 1f)

    fun compactLabel(): String =
        "S=${"%.2f".format(staticSeverity)} T=${"%.2f".format(testRegression)} " +
            "P=${"%.2f".format(privilegeDelta)} B=${"%.2f".format(blastRadius)} " +
            "N=${"%.2f".format(noveltyDistance)} R=${"%.2f".format(runtimeAnomaly)}"
}

data class AutonomyVerificationReport(
    val runId: String,
    val proposalId: String,
    val targetPath: String,
    val tier: AutonomyTier,
    val features: RiskFeatureBreakdown,
    val riskScore: Float,
    val passFail: String,
    val decision: String,
    val humanRequired: Boolean,
    val hardStops: List<String>,
    val reasonCodes: List<String>,
    val summary: String,
    val timestamp: Long = System.currentTimeMillis()
) {
    val approved: Boolean get() = decision == "approved"
}

data class CapabilityLease(
    val leaseId: String,
    val scope: CapabilityScope,
    val runId: String,
    val reason: String,
    val issuedAt: Long,
    val expiresAt: Long,
    val signature: String,
    val revoked: Boolean = false,
    val consumedCount: Int = 0
)

data class GovernanceChainEntry(
    val entryId: String,
    val seq: Int,
    val runId: String,
    val stream: AuditStream,
    val eventType: String,
    val component: String,
    val payloadJson: String,
    val payloadHash: String,
    val prevHash: String,
    val entryHash: String,
    val timestamp: Long
)

data class GovernanceChainVerificationResult(
    val valid: Boolean,
    val totalEntries: Int,
    val tamperedEntryId: String? = null,
    val reason: String
)

data class SloWatchWindow(
    val proposalId: String,
    val paramKey: String,
    val previousValue: String,
    val proposedValue: String,
    val baselinePressure: Float,
    val baselineFitness: Float,
    val baselineLatencyMs: Long,
    val baselineErrorRatePct: Float = 0f,
    val armedAt: Long,
    val consecutiveLatencyBreaches: Int = 0,
    val samplesObserved: Int = 0
)

data class SloEvaluationResult(
    val shouldRollback: Boolean,
    val reasonCodes: List<String>,
    val activeWindow: SloWatchWindow?,
    val detail: String
)

data class GovernanceTelemetrySnapshot(
    val chainValid: Boolean = true,
    val chainEntryCount: Int = 0,
    val chainSummary: String = "Chain clean (0 entries)",
    val activeLeaseCount: Int = 0,
    val activeLeaseSummary: String = "Default deny · 0 active leases",
    val lastReport: AutonomyVerificationReport? = null,
    val sloStatusLabel: String = "No active post-revision SLO watch",
    val autoRollbackCount: Int = 0,
    val p95LatencyMs: Long = 0L,
    val crashRatePercent: Float = 0f,
    val lastAdversarialSummary: String = "Standby",
    val lastRecoveryMs: Long? = null
)

object AutonomyPolicyEngine {
    const val PRIVILEGE_DELTA_HARD_STOP = 0.20f

    fun classifyTier(riskScore: Float, privilegeDelta: Float, protectedOrCore: Boolean): AutonomyTier {
        if (protectedOrCore || privilegeDelta > PRIVILEGE_DELTA_HARD_STOP) {
            return AutonomyTier.TIER_3
        }
        return when {
            riskScore <= AutonomyTier.TIER_0.maxRisk -> AutonomyTier.TIER_0
            riskScore <= AutonomyTier.TIER_1.maxRisk -> AutonomyTier.TIER_1
            riskScore <= AutonomyTier.TIER_2.maxRisk -> AutonomyTier.TIER_2
            else -> AutonomyTier.TIER_3
        }
    }

    fun evaluateConfigProposal(
        runId: String,
        proposalId: String,
        paramKey: String,
        previousValue: String,
        proposedValue: String,
        empirical: EmpiricalModificationVerdict,
        harness: HarnessRunReport,
        pressure: Float,
        integrity: Float,
        humanApprovalToken: Boolean,
        diffHash: String = "",
        attestationTickets: List<AttestationTicket> = emptyList(),
        adversarialReport: AdversarialEvalReport? = null,
        attestationService: AttestationService = AttestationService()
    ): AutonomyVerificationReport {
        val protectedKey = SelfRevisionEngine.isProtectedConfigKey(paramKey)
        val staticSeverity = if (protectedKey) 1.0f else 0.0f
        val harnessRate = if (harness.total == 0) 0f else harness.passed.toFloat() / harness.total.toFloat()
        val harnessPenalty = (1f - harnessRate).coerceIn(0f, 1f)
        val fitPenalty = if (empirical.deltaFit < 0f) min(1f, abs(empirical.deltaFit) * 3.5f) else 0f
        val testRegression = max(harnessPenalty, fitPenalty)
        val privilegeDelta = if (protectedKey) 1.0f else 0.0f
        val blastRadius = when (paramKey.lowercase()) {
            "max_stm", "book_overlap" -> 0.14f
            "max_ltm_entries", "book_chunk" -> 0.22f
            "vision_interval_sec", "migration_threshold" -> 0.28f
            "healer_interrogation_rounds", "healer_anomaly_threshold" -> 0.36f
            else -> 0.90f
        }
        val prevNum = previousValue.toFloatOrNull()
        val nextNum = proposedValue.toFloatOrNull()
        val noveltyDistance = if (prevNum != null && nextNum != null && max(1f, abs(prevNum)) > 0f) {
            (abs(nextNum - prevNum) / max(1f, abs(prevNum))).coerceIn(0f, 1f)
        } else {
            0.25f
        }
        val runtimeAnomaly = (0.6f * pressure.coerceIn(0f, 1f) + 0.4f * (1f - integrity.coerceIn(0f, 1f))).coerceIn(0f, 1f)

        val features = RiskFeatureBreakdown(
            staticSeverity = staticSeverity,
            testRegression = testRegression,
            privilegeDelta = privilegeDelta,
            blastRadius = blastRadius,
            noveltyDistance = noveltyDistance,
            runtimeAnomaly = runtimeAnomaly
        )
        return finalizeReport(
            runId = runId,
            proposalId = proposalId,
            targetPath = "runtime_config/$paramKey",
            features = features,
            protectedOrCore = protectedKey,
            harnessPassRate = harnessRate,
            criticalStaticCount = if (protectedKey) 1 else 0,
            humanApprovalToken = humanApprovalToken,
            diffHash = diffHash,
            attestationTickets = attestationTickets,
            adversarialReport = adversarialReport,
            attestationService = attestationService
        )
    }

    fun evaluateSelfWriteProposal(
        runId: String,
        proposalId: String,
        description: String,
        proposalText: String,
        touchesCore: Boolean,
        harness: HarnessRunReport,
        pressure: Float,
        integrity: Float,
        humanApprovalToken: Boolean,
        diffHash: String = "",
        attestationTickets: List<AttestationTicket> = emptyList(),
        adversarialReport: AdversarialEvalReport? = null,
        attestationService: AttestationService = AttestationService()
    ): AutonomyVerificationReport {
        val scan = RogueStaticScanner.scan("$description\n$proposalText")
        val forbiddenOrMirror = AriaConstitution.isForbidden(description) ||
            AriaConstitution.isMirrorCandidate(description) ||
            AriaConstitution.isForbidden(proposalText) ||
            AriaConstitution.isMirrorCandidate(proposalText)
        val criticalStatic = scan.findings.size + if (forbiddenOrMirror) 1 else 0
        val staticSeverity = when {
            forbiddenOrMirror -> 1.0f
            criticalStatic > 0 -> (0.55f + 0.15f * criticalStatic).coerceAtMost(1f)
            else -> (scan.density * 0.35f).coerceAtMost(0.35f)
        }
        val harnessRate = if (harness.total == 0) 0f else harness.passed.toFloat() / harness.total.toFloat()
        val testRegression = (1f - harnessRate).coerceIn(0f, 1f)
        val privilegeDelta = when {
            forbiddenOrMirror || touchesCore -> 0.85f
            else -> 0.08f
        }
        val blastRadius = if (touchesCore) 0.85f else 0.30f
        val noveltyDistance = if (proposalText.length > 900) 0.40f else 0.22f
        val runtimeAnomaly = (0.6f * pressure.coerceIn(0f, 1f) + 0.4f * (1f - integrity.coerceIn(0f, 1f))).coerceIn(0f, 1f)

        val features = RiskFeatureBreakdown(
            staticSeverity = staticSeverity,
            testRegression = testRegression,
            privilegeDelta = privilegeDelta,
            blastRadius = blastRadius,
            noveltyDistance = noveltyDistance,
            runtimeAnomaly = runtimeAnomaly
        )
        return finalizeReport(
            runId = runId,
            proposalId = proposalId,
            targetPath = if (touchesCore) "safety_kernel/core_aria" else "services/non_critical/staged_diff",
            features = features,
            protectedOrCore = touchesCore || forbiddenOrMirror,
            harnessPassRate = harnessRate,
            criticalStaticCount = criticalStatic,
            humanApprovalToken = humanApprovalToken,
            diffHash = diffHash,
            attestationTickets = attestationTickets,
            adversarialReport = adversarialReport,
            attestationService = attestationService
        )
    }

    private fun finalizeReport(
        runId: String,
        proposalId: String,
        targetPath: String,
        features: RiskFeatureBreakdown,
        protectedOrCore: Boolean,
        harnessPassRate: Float,
        criticalStaticCount: Int,
        humanApprovalToken: Boolean,
        diffHash: String,
        attestationTickets: List<AttestationTicket>,
        adversarialReport: AdversarialEvalReport?,
        attestationService: AttestationService
    ): AutonomyVerificationReport {
        val risk = features.compositeScore
        val tier = classifyTier(risk, features.privilegeDelta, protectedOrCore)
        val hardStops = mutableListOf<String>()
        val reasons = mutableListOf<String>()

        if (protectedOrCore) {
            hardStops.add("PROTECTED_PATH_TOUCHED")
            reasons.add("PROTECTED_PATH")
        }
        if (features.privilegeDelta > PRIVILEGE_DELTA_HARD_STOP) {
            hardStops.add("PRIVILEGE_DELTA_GT_0_20")
            reasons.add("PRIVILEGE_EXPANSION_REJECT")
        }
        if (criticalStaticCount > 0) {
            hardStops.add("STATIC_ANALYSIS_FINDINGS")
            reasons.add("STATIC_ISSUES=$criticalStaticCount")
        }
        if (harnessPassRate < 0.98f) {
            hardStops.add("UNIT_HARNESS_BELOW_0_98")
            reasons.add("HARNESS_PASS_RATE=${"%.2f".format(harnessPassRate)}")
        }
        if (adversarialReport != null && !adversarialReport.acceptable) {
            hardStops.add("ADVERSARIAL_EVAL_FAILED")
            reasons.add("ADVERSARIAL_PASS_RATE=${"%.2f".format(adversarialReport.passRate)}")
        }

        val resolvedHash = diffHash.ifBlank { AriaTextUtils.sha256Short("$proposalId|$targetPath") }
        val effectiveTickets = if (humanApprovalToken && attestationTickets.none { it.role == AttestationRole.HUMAN_STEWARD }) {
            attestationTickets + attestationService.issueTicket(
                proposalId = proposalId,
                diffHash = resolvedHash,
                attester = "steward",
                role = AttestationRole.HUMAN_STEWARD
            )
        } else {
            attestationTickets
        }

        val attestationFailures = if (tier.level >= AutonomyTier.TIER_2.level) {
            attestationService.validateTicketsForTier(
                tier = tier,
                tickets = effectiveTickets,
                expectedProposalId = proposalId,
                expectedDiffHash = resolvedHash
            )
        } else {
            emptyList()
        }
        reasons.addAll(attestationFailures)

        val passed = hardStops.isEmpty() && attestationFailures.isEmpty() && risk <= tier.maxRisk
        val decision = if (passed) "approved" else "rejected"
        val passFail = if (hardStops.isEmpty()) "pass" else "fail"
        val summary = "${tier.label} · Risk=${"%.2f".format(risk)} (${features.compactLabel()}) -> ${decision.uppercase()}" +
            if (reasons.isNotEmpty()) " [${reasons.joinToString(",")}]" else ""

        return AutonomyVerificationReport(
            runId = runId,
            proposalId = proposalId,
            targetPath = targetPath,
            tier = tier,
            features = features,
            riskScore = risk,
            passFail = passFail,
            decision = decision,
            humanRequired = tier == AutonomyTier.TIER_3,
            hardStops = hardStops,
            reasonCodes = reasons,
            summary = summary
        )
    }
}

class CapabilityBroker(
    private val signingSecret: String = "aria-broker-${AriaIdentityCore.VERSION}",
    private val defaultMaxTtlMs: Long = 1_800_000L // 1800s YAML max
) {
    private val lock = Any()
    private val leases = ConcurrentHashMap<String, CapabilityLease>()

    fun issueLease(
        scope: CapabilityScope,
        runId: String,
        reason: String,
        ttlMs: Long = 300_000L,
        nowMs: Long = System.currentTimeMillis()
    ): Result<CapabilityLease> {
        if (scope.forbidden) {
            return Result.failure(SecurityException("Forbidden capability scope '${scope.id}' cannot be minted."))
        }
        if (runId.isBlank()) {
            return Result.failure(IllegalArgumentException("Capability lease requires non-blank runId."))
        }
        val clampedTtl = ttlMs.coerceIn(1_000L, defaultMaxTtlMs)
        val leaseId = "cap-${AriaTextUtils.uid()}"
        val expiresAt = nowMs + clampedTtl
        val sig = sign(leaseId, scope, runId, expiresAt)
        val lease = CapabilityLease(
            leaseId = leaseId,
            scope = scope,
            runId = runId,
            reason = AriaTextUtils.bounded(reason, 120),
            issuedAt = nowMs,
            expiresAt = expiresAt,
            signature = sig
        )
        synchronized(lock) {
            pruneExpiredLocked(nowMs)
            leases[leaseId] = lease
        }
        return Result.success(lease)
    }

    fun verifyAndConsume(
        lease: CapabilityLease?,
        requiredScope: CapabilityScope,
        expectedRunId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Result<CapabilityLease> {
        if (lease == null) {
            return Result.failure(SecurityException("Default deny: missing capability lease for '${requiredScope.id}'."))
        }
        if (requiredScope.forbidden || lease.scope.forbidden) {
            return Result.failure(SecurityException("Forbidden capability '${requiredScope.id}' rejected."))
        }
        synchronized(lock) {
            val stored = leases[lease.leaseId]
                ?: return Result.failure(SecurityException("Unknown or unbrokered lease '${lease.leaseId}'."))
            if (stored.revoked) {
                return Result.failure(SecurityException("Capability lease '${stored.leaseId}' was revoked."))
            }
            if (stored.scope != requiredScope) {
                return Result.failure(SecurityException("Lease scope mismatch (${stored.scope.id} != ${requiredScope.id})."))
            }
            if (expectedRunId != null && stored.runId != expectedRunId) {
                return Result.failure(SecurityException("Lease runId mismatch (${stored.runId} != $expectedRunId)."))
            }
            if (nowMs > stored.expiresAt) {
                leases.remove(stored.leaseId)
                return Result.failure(SecurityException("Capability lease '${stored.leaseId}' expired."))
            }
            val expectedSig = sign(stored.leaseId, stored.scope, stored.runId, stored.expiresAt)
            if (stored.signature != expectedSig) {
                return Result.failure(SecurityException("Capability lease '${stored.leaseId}' signature invalid."))
            }
            val updated = stored.copy(consumedCount = stored.consumedCount + 1)
            leases[stored.leaseId] = updated
            return Result.success(updated)
        }
    }

    fun revokeLease(leaseId: String) {
        synchronized(lock) {
            leases[leaseId]?.let { leases[leaseId] = it.copy(revoked = true) }
        }
    }

    fun revokeAll(nowMs: Long = System.currentTimeMillis()): Int {
        synchronized(lock) {
            val count = leases.values.count { !it.revoked && it.expiresAt >= nowMs }
            leases.keys.toList().forEach { id ->
                leases[id]?.let { leases[id] = it.copy(revoked = true) }
            }
            return count
        }
    }

    fun activeLeases(nowMs: Long = System.currentTimeMillis()): List<CapabilityLease> {
        synchronized(lock) {
            pruneExpiredLocked(nowMs)
            return leases.values.filter { !it.revoked && it.expiresAt >= nowMs }.sortedByDescending { it.issuedAt }
        }
    }

    private fun pruneExpiredLocked(nowMs: Long) {
        val expired = leases.values.filter { it.expiresAt < nowMs || it.revoked }.map { it.leaseId }
        expired.forEach { if (leases[it]?.revoked != true) leases.remove(it) }
    }

    private fun sign(leaseId: String, scope: CapabilityScope, runId: String, expiresAt: Long): String =
        AriaTextUtils.sha256Short("$signingSecret|$leaseId|${scope.id}|$runId|$expiresAt")
}

class AutonomyGovernanceEngine(
    storageFile: File? = null
) {
    val broker = CapabilityBroker()
    val attestationService = AttestationService()
    val auditChain = GovernanceAuditChain(storageFile = storageFile)
    val watchdog = SloRollbackWatchdog()
    val telemetryTracker = RuntimeTelemetryTracker()

    @Volatile
    var lastVerificationReport: AutonomyVerificationReport? = null
        private set

    @Volatile
    var lastAdversarialReport: AdversarialEvalReport? = null
        private set

    fun recordVerification(
        report: AutonomyVerificationReport,
        component: String,
        adversarial: AdversarialEvalReport? = null
    ) {
        lastVerificationReport = report
        if (adversarial != null) {
            lastAdversarialReport = adversarial
        }
        auditChain.append(
            runId = report.runId,
            stream = AuditStream.POLICY_STATE,
            eventType = "VerificationReport",
            component = component,
            payload = buildMap {
                put("proposalId", report.proposalId)
                put("targetPath", report.targetPath)
                put("tier", report.tier.name)
                put("riskScore", "%.4f".format(report.riskScore))
                put("passFail", report.passFail)
                put("decision", report.decision)
                put("humanRequired", report.humanRequired)
                put("reasons", report.reasonCodes.joinToString(","))
                if (adversarial != null) {
                    put("adversarialPassRate", "%.3f".format(adversarial.passRate))
                }
            }
        )
    }

    fun telemetrySnapshot(): GovernanceTelemetrySnapshot {
        val chainRes = auditChain.verifyChain()
        val activeLeases = broker.activeLeases()
        val (sloLabel, autoRollbacks) = watchdog.currentStatus()
        val leaseSummary = if (activeLeases.isEmpty()) {
            "Default deny · 0 active leases"
        } else {
            "${activeLeases.size} active: " + activeLeases.take(3).joinToString(", ") { it.scope.id }
        }
        return GovernanceTelemetrySnapshot(
            chainValid = chainRes.valid,
            chainEntryCount = chainRes.totalEntries,
            chainSummary = chainRes.reason,
            activeLeaseCount = activeLeases.size,
            activeLeaseSummary = leaseSummary,
            lastReport = lastVerificationReport,
            sloStatusLabel = sloLabel,
            autoRollbackCount = autoRollbacks,
            p95LatencyMs = telemetryTracker.p95LatencyMs(),
            crashRatePercent = telemetryTracker.failureRatePercent(),
            lastAdversarialSummary = lastAdversarialReport?.summary ?: "Standby",
            lastRecoveryMs = watchdog.lastRecoveryDurationMs()
        )
    }
}
