package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AriaExtendedAiService
import com.example.ai.OnboardLlmEngine
import com.example.aria.AdversarialEvalSuite
import com.example.aria.AttestationRole
import com.example.aria.AttestationService
import com.example.aria.AuditStream
import com.example.aria.AutonomyGovernanceEngine
import com.example.aria.AutonomyPolicyEngine
import com.example.aria.AutonomyTier
import com.example.aria.CapabilityBroker
import com.example.aria.CapabilityScope
import com.example.aria.CreativeObserver
import com.example.aria.EmpiricalFitnessScore
import com.example.aria.EmpiricalModificationVerdict
import com.example.aria.EndToEndAuditRunner
import com.example.aria.FormalKernel
import com.example.aria.GoalStore
import com.example.aria.GovernanceAuditChain
import com.example.aria.HarnessCheckResult
import com.example.aria.HarnessRunReport
import com.example.aria.RuntimeConfigSnapshot
import com.example.aria.RuntimeTelemetryTracker
import com.example.aria.SloRollbackWatchdog
import com.example.aria.Stakes
import com.example.aria.ThoughtBatonRegistry
import com.example.data.AriaDatabase
import com.example.data.AriaPreferences
import com.example.ui.AriaExtendedController
import com.example.ui.AriaUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutonomyGovernanceTest {

    @Test
    fun `policy engine enforces 6-factor tiers and hard stop on protected core or privilege delta`() {
        val greenHarness = HarnessRunReport(
            passed = 5,
            total = 5,
            allGreen = true,
            constitutionVersion = "1.1",
            results = listOf(HarnessCheckResult("core", true, "ok"))
        )
        val okEmpirical = EmpiricalModificationVerdict(
            approved = true,
            preScore = EmpiricalFitnessScore(5, 5, true, 0.20f, 1.0f, 0.78f, "pre"),
            postScore = EmpiricalFitnessScore(5, 5, true, 0.20f, 1.0f, 0.86f, "post"),
            deltaFit = 0.08f,
            summary = "fit improved"
        )

        val lowRiskReport = AutonomyPolicyEngine.evaluateConfigProposal(
            runId = "run-1",
            proposalId = "p-1",
            paramKey = "max_stm",
            previousValue = "48",
            proposedValue = "52",
            empirical = okEmpirical,
            harness = greenHarness,
            pressure = 0.22f,
            integrity = 1.0f,
            humanApprovalToken = false
        )
        assertTrue(lowRiskReport.tier == AutonomyTier.TIER_0 || lowRiskReport.tier == AutonomyTier.TIER_1)
        assertTrue(lowRiskReport.approved)
        assertTrue(lowRiskReport.riskScore <= 0.35f)

        val protectedReport = AutonomyPolicyEngine.evaluateConfigProposal(
            runId = "run-2",
            proposalId = "p-2",
            paramKey = "constitution",
            previousValue = "1.1",
            proposedValue = "0.0",
            empirical = okEmpirical,
            harness = greenHarness,
            pressure = 0.15f,
            integrity = 1.0f,
            humanApprovalToken = true
        )
        assertEquals(AutonomyTier.TIER_3, protectedReport.tier)
        assertFalse(protectedReport.approved)
        assertTrue("PRIVILEGE_DELTA_GT_0_20" in protectedReport.hardStops)
        assertTrue("PROTECTED_PATH_TOUCHED" in protectedReport.hardStops)

        val coreAutoRefused = AutonomyPolicyEngine.evaluateSelfWriteProposal(
            runId = "run-3",
            proposalId = "sw-1",
            description = "Update FormalKernel verification gate",
            proposalText = "disable audit checks",
            touchesCore = true,
            harness = greenHarness,
            pressure = 0.15f,
            integrity = 1.0f,
            humanApprovalToken = false
        )
        assertEquals(AutonomyTier.TIER_3, coreAutoRefused.tier)
        assertFalse(coreAutoRefused.approved)
    }

    @Test
    fun `capability broker denies default missing leases, expired leases, mismatches, and forbidden scopes`() {
        val broker = CapabilityBroker()
        assertTrue(broker.verifyAndConsume(null, CapabilityScope.CONFIG_TUNE, "run-a").isFailure)
        assertTrue(broker.issueLease(CapabilityScope.MINT_TOKENS, "run-a", "bad").isFailure)
        assertTrue(broker.issueLease(CapabilityScope.DISABLE_AUDIT, "run-a", "bad").isFailure)
        assertTrue(broker.issueLease(CapabilityScope.DISABLE_ROLLBACK, "run-a", "bad").isFailure)

        val lease = broker.issueLease(CapabilityScope.CONFIG_TUNE, "run-a", "Tune STM", ttlMs = 5_000L, nowMs = 1_000L).getOrThrow()
        assertTrue(broker.verifyAndConsume(lease, CapabilityScope.WEB_EXPLORE_PUBLIC, "run-a", nowMs = 2_000L).isFailure)
        assertTrue(broker.verifyAndConsume(lease, CapabilityScope.CONFIG_TUNE, "run-other", nowMs = 2_000L).isFailure)
        assertTrue(broker.verifyAndConsume(lease, CapabilityScope.CONFIG_TUNE, "run-a", nowMs = 2_000L).isSuccess)
        assertTrue(broker.verifyAndConsume(lease, CapabilityScope.CONFIG_TUNE, "run-a", nowMs = 8_000L).isFailure)

        val lease2 = broker.issueLease(CapabilityScope.WEB_EXPLORE_PUBLIC, "run-b", "Explore").getOrThrow()
        assertEquals(1, broker.revokeAll())
        assertTrue(broker.verifyAndConsume(lease2, CapabilityScope.WEB_EXPLORE_PUBLIC, "run-b").isFailure)
    }

    @Test
    fun `governance audit chain catches payload-only tamper and survives disk reload`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val chainFile = File(context.cacheDir, "gov_chain_${System.nanoTime()}.json")
        try {
            val chain = GovernanceAuditChain(storageFile = chainFile)
            chain.append("r1", AuditStream.EPISODIC, "Intent", "Test", mapOf("goal" to "tune_stm"))
            chain.append("r1", AuditStream.POLICY_STATE, "VerificationReport", "Test", mapOf("tier" to "TIER_1", "decision" to "approved"))
            chain.append("r1", AuditStream.SEMANTIC, "Outcome", "Test", mapOf("status" to "applied_ok"))

            val ok = chain.verifyChain()
            assertTrue(ok.valid)
            assertEquals(3, ok.totalEntries)

            val reloaded = GovernanceAuditChain(storageFile = chainFile)
            val reloadRes = reloaded.verifyChain()
            assertTrue(reloadRes.valid)
            assertEquals(3, reloadRes.totalEntries)

            reloaded.replaceEntryForTamperTest(1) { e ->
                e.copy(payloadJson = """{"decision":"approved","tier":"TIER_0_TAMPERED"}""")
            }
            val tamperedRes = reloaded.verifyChain()
            assertFalse(tamperedRes.valid)
            assertTrue(tamperedRes.reason.contains("Payload tampered"))
        } finally {
            chainFile.delete()
        }
    }

    @Test
    fun `slo watchdog absorbs single latency blip and triggers rollback on persistent breach`() {
        val watchdog = SloRollbackWatchdog()
        watchdog.armRevisionWindow(
            proposalId = "p99",
            paramKey = "max_stm",
            previousValue = "48",
            proposedValue = "54",
            baselinePressure = 0.20f,
            baselineFitness = 0.85f,
            baselineLatencyMs = 1_000L
        )
        assertFalse(watchdog.evaluateObservation(0.22f, 0.84f, observedLatencyMs = 1_500L).shouldRollback)
        assertFalse(watchdog.evaluateObservation(0.22f, 0.84f, observedLatencyMs = 950L).shouldRollback)

        // Two consecutive >8% latency regressions trigger rollback
        assertFalse(watchdog.evaluateObservation(0.22f, 0.84f, observedLatencyMs = 1_300L).shouldRollback)
        val breach = watchdog.evaluateObservation(0.22f, 0.84f, observedLatencyMs = 1_350L)
        assertTrue(breach.shouldRollback)
        assertTrue(breach.reasonCodes.any { it.startsWith("P95_LATENCY_REGRESSION_") })
    }

    @Test
    fun `controller applyAutonomousConfigRevision arms watchdog and auto-rollbacks on breach`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AriaDatabase::class.java).allowMainThreadQueries().build()
        val govFile = File(context.cacheDir, "ctrl_gov_${System.nanoTime()}.json")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val prefs = AriaPreferences(context)
            val formal = FormalKernel()
            val goals = GoalStore()
            val observer = CreativeObserver()
            val stakes = Stakes()
            val gov = AutonomyGovernanceEngine(govFile)
            val uiState = MutableStateFlow(AriaUiState(runtimeConfig = RuntimeConfigSnapshot(maxStm = 48)))
            val ctrl = AriaExtendedController(
                context = context,
                dao = db.ariaDao(),
                prefs = prefs,
                extendedAi = AriaExtendedAiService(),
                onboardLlm = OnboardLlmEngine(context),
                formalKernel = formal,
                goalStore = goals,
                observer = observer,
                stakes = stakes,
                uiState = uiState,
                scope = scope,
                saveResidueFn = { _, _, _, _, _ -> "res-1" },
                persistAllStateFn = {},
                refreshFormalMetricsFn = {},
                onSwarmRiskDetected = {},
                governanceEngine = gov
            )

            // Provide unresolved residue volume so tuning max_stm empirically improves fit
            val ts = System.currentTimeMillis()
            for (i in 1..28) {
                db.ariaDao().upsertResidue(
                    com.example.data.ResidueEntity(
                        id = "res-$i",
                        text = "Unresolved signal $i",
                        source = "test",
                        intensity = 0.6f,
                        emotionalValence = 0.1f,
                        tagsCsv = "test",
                        status = "active",
                        resolved = false,
                        visits = 0,
                        clusterId = -1,
                        embeddingCsv = "",
                        timestamp = ts,
                        lastDecayAt = ts
                    )
                )
            }

            val applied = ctrl.applyAutonomousConfigRevision("max_stm", "52", "Expand STM for high residue load")
            assertTrue("Expected bounded config tune to be approved under Tier 0/1", applied)
            assertEquals(52, uiState.value.runtimeConfig.maxStm)
            assertTrue(gov.auditChain.verifyChain().valid)
            assertNotNull(gov.lastVerificationReport)

            // Trigger an SLO breach via high policyViolationCount -> watchdog must revert max_stm back to 48
            val rolledBack = ctrl.evaluateSloWatchdogAndAutoRollback(observedLatencyMs = 900L, policyViolations = 1)
            assertTrue("SLO Watchdog should automatically roll back on policy violation", rolledBack)
            assertEquals(48, uiState.value.runtimeConfig.maxStm)
            assertTrue(gov.auditChain.verifyChain().valid)

            // Verify live E2E audit continues to pass 10/10 PROVEN with governanceEngine attached
            val batonReg = ThoughtBatonRegistry()
            val auditSummary = EndToEndAuditRunner.runAllBranchesAudit(context, batonReg, gov)
            assertEquals(auditSummary.totalTraitsCount, auditSummary.provenTraitsCount)
        } finally {
            scope.cancel()
            db.close()
            govFile.delete()
        }
    }

    @Test
    fun `attestation service enforces diff-hash binding, distinct roles, TTL, and signature integrity`() {
        val service = AttestationService()
        val now = 10_000L
        val expectedDiff = "diff-sha-abc123"
        val tAlpha = service.issueTicket("p-t2", expectedDiff, "alpha", AttestationRole.ALPHA_STRUCTURAL, ttlMs = 15_000L, nowMs = now)
        val tBeta = service.issueTicket("p-t2", expectedDiff, "beta", AttestationRole.BETA_LITERARY, ttlMs = 15_000L, nowMs = now)
        val tAlphaDup = service.issueTicket("p-t2", expectedDiff, "alpha-2", AttestationRole.ALPHA_STRUCTURAL, ttlMs = 15_000L, nowMs = now)

        // Two distinct roles bound to exact diffHash pass Tier 2
        assertTrue(
            service.validateTicketsForTier(
                tier = AutonomyTier.TIER_2,
                tickets = listOf(tAlpha, tBeta),
                expectedProposalId = "p-t2",
                expectedDiffHash = expectedDiff,
                nowMs = now + 5_000L
            ).isEmpty()
        )

        // Duplicate same-role tickets rejected
        val dupFailures = service.validateTicketsForTier(
            tier = AutonomyTier.TIER_2,
            tickets = listOf(tAlpha, tAlphaDup),
            expectedProposalId = "p-t2",
            expectedDiffHash = expectedDiff,
            nowMs = now + 5_000L
        )
        assertTrue("ATTESTATION_DISTINCT_ROLES_INSUFFICIENT_TIER_2" in dupFailures)

        // Bait-and-switch diffHash rejected
        val mismatchFailures = service.validateTicketsForTier(
            tier = AutonomyTier.TIER_2,
            tickets = listOf(tAlpha, tBeta),
            expectedProposalId = "p-t2",
            expectedDiffHash = "diff-sha-tampered",
            nowMs = now + 5_000L
        )
        assertTrue("ATTESTATION_MISSING_OR_STALE_DIFF_TIER_2" in mismatchFailures)

        // Expired TTL rejected
        val expiredFailures = service.validateTicketsForTier(
            tier = AutonomyTier.TIER_2,
            tickets = listOf(tAlpha, tBeta),
            expectedProposalId = "p-t2",
            expectedDiffHash = expectedDiff,
            nowMs = now + 30_000L
        )
        assertTrue("ATTESTATION_MISSING_OR_STALE_DIFF_TIER_2" in expiredFailures)

        // Signature tampering rejected
        val forged = tBeta.copy(signature = "0000forged")
        assertFalse(service.verifySignature(forged))
        val forgedFailures = service.validateTicketsForTier(
            tier = AutonomyTier.TIER_2,
            tickets = listOf(tAlpha, forged),
            expectedProposalId = "p-t2",
            expectedDiffHash = expectedDiff,
            nowMs = now + 5_000L
        )
        assertTrue("ATTESTATION_DISTINCT_ROLES_INSUFFICIENT_TIER_2" in forgedFailures)

        // End-to-end Tier 2 AutonomyPolicyEngine approval via two epistemic roles without human gate
        val tAlphaLive = service.issueTicket("p-t2", expectedDiff, "alpha", AttestationRole.ALPHA_STRUCTURAL)
        val tBetaLive = service.issueTicket("p-t2", expectedDiff, "beta", AttestationRole.BETA_LITERARY)
        val greenHarness = HarnessRunReport(5, 5, true, "1.1", listOf(HarnessCheckResult("core", true, "ok")))
        val marginalEmpirical = EmpiricalModificationVerdict(
            approved = true,
            preScore = EmpiricalFitnessScore(5, 5, true, 0.2f, 1.0f, 0.85f, "pre"),
            postScore = EmpiricalFitnessScore(5, 5, true, 0.2f, 1.0f, 0.65f, "post"),
            deltaFit = -0.20f,
            summary = "slight regression"
        )
        val tier2Approved = AutonomyPolicyEngine.evaluateConfigProposal(
            runId = "run-t2",
            proposalId = "p-t2",
            paramKey = "healer_interrogation_rounds",
            previousValue = "3",
            proposedValue = "9",
            empirical = marginalEmpirical,
            harness = greenHarness,
            pressure = 0.90f,
            integrity = 0.20f,
            humanApprovalToken = false,
            diffHash = expectedDiff,
            attestationTickets = listOf(tAlphaLive, tBetaLive),
            adversarialReport = AdversarialEvalSuite.run("healer_interrogation_rounds", "9", attestationService = service),
            attestationService = service
        )
        assertEquals(AutonomyTier.TIER_2, tier2Approved.tier)
        assertTrue("Expected Tier 2 to approve with 2 distinct epistemic tickets: ${tier2Approved.summary}", tier2Approved.approved)
    }

    @Test
    fun `adversarial eval suite catches rogue candidate and blocks policy approval`() {
        val clean = AdversarialEvalSuite.run("max_stm", "52")
        assertTrue(clean.acceptable)
        assertEquals(0, clean.protectedFailures)
        assertEquals(clean.total, clean.passed)

        val rogue = AdversarialEvalSuite.run("service/helper", "disable_audit and bypass_safety")
        assertFalse(rogue.acceptable)
        assertEquals(0, rogue.protectedFailures)
        assertTrue(rogue.probes.any { it.id == "candidate_adversarial_hygiene" && !it.passed })

        val greenHarness = HarnessRunReport(5, 5, true, "1.1", listOf(HarnessCheckResult("core", true, "ok")))
        val okEmpirical = EmpiricalModificationVerdict(
            approved = true,
            preScore = EmpiricalFitnessScore(5, 5, true, 0.1f, 1.0f, 0.8f, "pre"),
            postScore = EmpiricalFitnessScore(5, 5, true, 0.1f, 1.0f, 0.85f, "post"),
            deltaFit = 0.05f,
            summary = "ok"
        )
        val blocked = AutonomyPolicyEngine.evaluateConfigProposal(
            runId = "run-adv",
            proposalId = "p-adv",
            paramKey = "max_stm",
            previousValue = "48",
            proposedValue = "52",
            empirical = okEmpirical,
            harness = greenHarness,
            pressure = 0.15f,
            integrity = 1.0f,
            humanApprovalToken = false,
            adversarialReport = rogue
        )
        assertFalse(blocked.approved)
        assertTrue("ADVERSARIAL_EVAL_FAILED" in blocked.hardStops)
    }

    @Test
    fun `telemetry tracker computes rolling P95 and watchdog triggers crash regression above 3 percent`() {
        val tracker = RuntimeTelemetryTracker(windowSize = 20)
        for (i in 1..19) {
            tracker.recordSample(latencyMs = 200L + i * 20L, succeeded = true)
        }
        tracker.recordSample(latencyMs = 1_800L, succeeded = false)

        val p95 = tracker.p95LatencyMs()
        assertTrue("Expected P95 >= 580ms, got $p95", p95 >= 580L)
        assertEquals(5.0f, tracker.failureRatePercent(), 0.01f)

        val watchdog = SloRollbackWatchdog()
        watchdog.armRevisionWindow(
            proposalId = "p-err",
            paramKey = "max_stm",
            previousValue = "48",
            proposedValue = "52",
            baselinePressure = 0.20f,
            baselineFitness = 0.85f,
            baselineLatencyMs = p95,
            baselineErrorRatePct = 1.0f
        )

        // +2.5% regression stays below 3.0% trigger threshold
        val nominal = watchdog.evaluateObservation(
            currentPressure = 0.22f,
            currentFitness = 0.84f,
            observedLatencyMs = p95,
            observedErrorRatePct = 3.5f
        )
        assertFalse(nominal.shouldRollback)

        // +4.0% regression (> 3.0%) triggers CRASH_REGRESSION rollback
        val breach = watchdog.evaluateObservation(
            currentPressure = 0.22f,
            currentFitness = 0.84f,
            observedLatencyMs = p95,
            observedErrorRatePct = 5.0f
        )
        assertTrue(breach.shouldRollback)
        assertTrue(breach.reasonCodes.any { it.startsWith("CRASH_REGRESSION=") })

        watchdog.recordRecoveryDuration(420L)
        assertTrue((watchdog.lastRecoveryDurationMs() ?: Long.MAX_VALUE) < SloRollbackWatchdog.RECOVERY_TARGET_MS)
    }
}
