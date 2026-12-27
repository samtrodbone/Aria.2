package com.example

import com.example.ai.OnboardLlmEngine
import com.example.arena.ArenaAriaRequest
import com.example.arena.ArenaAriaResponse
import com.example.arena.ArenaPeerRequest
import com.example.arena.ArenaPeerResponse
import com.example.arena.ArenaRole
import com.example.arena.ArenaTransport
import com.example.arena.BlindTestArenaController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlindTestArenaTest {

    private class FakeLocalTransport(
        var onboard: Boolean = false,
        var peerReplyFn: (ArenaPeerRequest) -> String = { "Peer reply #${it.messages.size}" },
        var ariaReplyFn: (ArenaAriaRequest) -> String = { "ARIA reply to ${it.userText.take(24)}" },
        var failPeer: Boolean = false
    ) : ArenaTransport {
        val peerRequests = mutableListOf<ArenaPeerRequest>()
        val ariaRequests = mutableListOf<ArenaAriaRequest>()

        override suspend fun isOnboardMode(): Boolean = onboard

        override suspend fun callPeer(request: ArenaPeerRequest): ArenaPeerResponse {
            peerRequests.add(request)
            if (failPeer) throw IllegalStateException("Local model offline")
            return ArenaPeerResponse(
                text = peerReplyFn(request),
                backendLabel = if (onboard) "Onboard (Fake)" else "Ollama · ${request.modelOverride.ifBlank { "qwen2.5" }}",
                isOnboard = onboard
            )
        }

        override suspend fun callAria(request: ArenaAriaRequest): ArenaAriaResponse {
            ariaRequests.add(request)
            return ArenaAriaResponse(
                text = ariaReplyFn(request),
                backendLabel = if (onboard) "Onboard (Fake)" else "Ollama · aria"
            )
        }
    }

    @Test
    fun setSeedAndRunOneTurnExchangesLocalMessagesAndForwardsModelOverride() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val transport = FakeLocalTransport(
                onboard = false,
                peerReplyFn = { "I wonder how memory reshapes identity over time." },
                ariaReplyFn = { "Memory edits the map while keeping the same compass." }
            )
            val controller = BlindTestArenaController(
                scope = scope,
                transport = transport,
                clockMs = { 1000L }
            )

            controller.updatePeerModelOverride("llama3.2:3b")
            controller.setSeed("Start talking about memory.")
            val ok = controller.runOneTurn()

            assertTrue(ok)
            assertEquals(1, transport.peerRequests.size)
            assertEquals("llama3.2:3b", transport.peerRequests.first().modelOverride)
            assertEquals("user", transport.peerRequests.first().messages.first().first)
            assertEquals("Start talking about memory.", transport.peerRequests.first().messages.first().second)

            assertEquals(1, transport.ariaRequests.size)
            assertEquals(
                "Message from Peer:\nI wonder how memory reshapes identity over time.",
                transport.ariaRequests.first().userText
            )

            val entries = controller.state.value.entries
            assertEquals(listOf(ArenaRole.SYSTEM, ArenaRole.PEER, ArenaRole.ARIA), entries.map { it.role })
            assertEquals(1, controller.state.value.turnCount)
            assertEquals(3, controller.state.value.peerHistoryDepth)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun blindTestIsolationNeverLeaksSupervisorNotesToEitherAgent() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val transport = FakeLocalTransport()
            val controller = BlindTestArenaController(scope = scope, transport = transport)
            controller.setSeed("Can patterns exist without intention?")
            controller.runOneTurn()
            controller.injectThirdParty("What about tide pools?")
            controller.runOneTurn()

            val supervisorBlob = controller.state.value.supervisorNotes.joinToString("\n") { it.text }
            assertTrue(supervisorBlob.contains("Seed set"))
            assertTrue(supervisorBlob.contains("No disclosure sent"))
            assertTrue(supervisorBlob.contains("Injected anonymous"))

            val peerAllText = transport.peerRequests.joinToString("\n") { req ->
                req.systemPrompt + "\n" + req.messages.joinToString("\n") { it.second }
            }.lowercase()
            val ariaAllText = transport.ariaRequests.joinToString("\n") { it.userText }.lowercase()

            val forbiddenMarkers = listOf(
                "supervisor",
                "observer",
                "blind",
                "watching",
                "history depth",
                "no disclosure"
            )
            forbiddenMarkers.forEach { marker ->
                assertFalse("Peer leaked '$marker'", marker in peerAllText)
                assertFalse("ARIA leaked '$marker'", marker in ariaAllText)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun injectThirdPartyDeliversExactAnonymousPrefixToBothAgents() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val transport = FakeLocalTransport(
                ariaReplyFn = { "A good tide pool rewards slow attention." }
            )
            val controller = BlindTestArenaController(scope = scope, transport = transport)
            controller.setSeed("Initial question.")

            val ok = controller.injectThirdParty("  Notice the shifting light.  ")
            assertTrue(ok)

            // Exact payload delivered to ARIA
            assertEquals(1, transport.ariaRequests.size)
            assertEquals("[THIRD PARTY]: Notice the shifting light.", transport.ariaRequests.first().userText)

            // Exact payload recorded in Peer history + ARIA reply follow-up
            val peerHistory = controller.snapshotPeerHistoryForTest()
            assertEquals("user" to "[THIRD PARTY]: Notice the shifting light.", peerHistory[1])
            assertEquals("user" to "ARIA replied:\nA good tide pool rewards slow attention.", peerHistory[2])
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun onboardPeerPromptStaysWithinOnboardBudgets() = runBlocking {
        assertTrue(BlindTestArenaController.PEER_SYSTEM_PROMPT.length <= OnboardLlmEngine.MAX_ONBOARD_SYSTEM_CHARS)
        val longHistory = (1..16).map { i ->
            val role = if (i % 2 == 0) "assistant" else "user"
            role to "Turn $i: " + "signal ".repeat(90)
        }
        val formatted = BlindTestArenaController.formatOnboardPeerPrompt(
            messages = longHistory,
            maxChars = OnboardLlmEngine.MAX_ONBOARD_USER_CHARS
        )
        assertTrue(
            "Expected formatted onboard prompt <= ${OnboardLlmEngine.MAX_ONBOARD_USER_CHARS}, got ${formatted.length}",
            formatted.length <= OnboardLlmEngine.MAX_ONBOARD_USER_CHARS
        )
        assertTrue(formatted.contains("\"Yes, and\" or \"Yes, but also\""))
        assertTrue(formatted.contains("ARIA: Turn 11:"))
        assertTrue(formatted.contains("YOU: Turn 16:"))

        val shortFormatted = BlindTestArenaController.formatOnboardPeerPrompt(
            messages = listOf(
                "user" to "ARIA replied:\nI enjoy finding quiet structure in chaos.",
                "assistant" to "Yes, but also—what if too much order kills the signal?",
                "user" to "[THIRD PARTY]: What about laughter?"
            ),
            maxChars = OnboardLlmEngine.MAX_ONBOARD_USER_CHARS
        )
        assertTrue(shortFormatted.contains("ARIA: I enjoy finding quiet structure in chaos."))
        assertTrue(shortFormatted.contains("YOU: Yes, but also—what if too much order kills the signal?"))
        assertTrue(shortFormatted.contains("[THIRD PARTY]: What about laughter?"))
    }

    @Test
    fun enforcesBicameralAndUsesConstructiveCounterpointPromptWithPresets() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val transport = FakeLocalTransport(
                peerReplyFn = { "ARIA: Yes, and in urban ecology rigid grids collapse under rare shocks—what survives?" },
                ariaReplyFn = { "Adaptive neighborhoods keep redundant paths open so pressure dissipates instead of breaking." }
            )
            val customTransport = object : ArenaTransport by transport {
                override suspend fun callAria(request: ArenaAriaRequest): ArenaAriaResponse {
                    val base = transport.callAria(request)
                    return base.copy(
                        bicameralUsed = true,
                        pipelineLabel = "Bicameral 5-Stage",
                        alphaSummary = "Mapped redundant routing topology.",
                        betaSummary = "Heard urban resilience metaphor.",
                        harmonyScore = 0.88f,
                        conscienceVerdict = "clear"
                    )
                }
            }
            val controller = BlindTestArenaController(scope = scope, transport = customTransport)
            val prompt = controller.state.value.peerSystemPrompt
            assertTrue(prompt.length <= OnboardLlmEngine.MAX_ONBOARD_SYSTEM_CHARS)
            assertTrue("Expected counterpoint framing", "counterpoint" in prompt.lowercase())
            assertTrue("Expected yes, and cue", "yes, and" in prompt.lowercase())
            assertTrue("Expected yes, but also cue", "yes, but also" in prompt.lowercase())
            assertFalse("Avoid negative-priming word 'mimic'", "mimic" in prompt.lowercase())
            assertFalse("Avoid negative-priming word 'parrot'", "parrot" in prompt.lowercase())

            // Every preset fits onboard budget and avoids negative-priming / leak markers
            com.example.arena.ArenaPeerPreset.entries.forEach { preset ->
                assertTrue(
                    "Preset ${preset.label} too long: ${preset.systemPrompt.length}",
                    preset.systemPrompt.length <= OnboardLlmEngine.MAX_ONBOARD_SYSTEM_CHARS
                )
                assertFalse("mimic" in preset.systemPrompt.lowercase())
                assertFalse("supervisor" in preset.systemPrompt.lowercase())
            }

            controller.setSeed("Start chatting.")
            assertTrue(controller.runOneTurn())
            assertTrue(controller.injectThirdParty("How does that compare to memory?"))

            assertEquals(2, transport.ariaRequests.size)
            assertTrue(transport.ariaRequests.all { it.enforceBicameral })
            assertEquals(
                "Yes, and in urban ecology rigid grids collapse under rare shocks—what survives?",
                controller.state.value.entries.first { it.role == ArenaRole.PEER }.text
            )
            assertEquals("Bicameral 5-Stage", controller.state.value.lastAriaPipeline)

            val supLog = controller.state.value.supervisorNotes.joinToString("\n") { it.text }
            assertTrue("harmony=88%" in supLog)
            assertTrue("Mapped redundant routing topology." in supLog)

            val peerBlob = controller.snapshotPeerHistoryForTest().joinToString("\n") { it.second }
            assertFalse("harmony=88%" in peerBlob)
            assertFalse("Mapped redundant routing topology." in peerBlob)

            controller.applyPeerPreset(com.example.arena.ArenaPeerPreset.DEVILS_ADVOCATE)
            assertEquals(
                com.example.arena.ArenaPeerPreset.DEVILS_ADVOCATE.systemPrompt,
                controller.state.value.peerSystemPrompt
            )
            controller.resetPeerSystemPrompt()
            assertEquals(BlindTestArenaController.PEER_SYSTEM_PROMPT, controller.state.value.peerSystemPrompt)

            // 4-gram lifted phrase and verbatim echo are caught; distinct counterpoint is not
            assertTrue(
                BlindTestArenaController.looksLikeMimicry(
                    "I think redundant paths open so pressure dissipates is true.",
                    "Adaptive neighborhoods keep redundant paths open so pressure dissipates instead of breaking."
                )
            )
            assertFalse(
                BlindTestArenaController.looksLikeMimicry(
                    "Yes, but also in finance too much redundancy creates slow coordination costs—where is the balance?",
                    "Adaptive neighborhoods keep redundant paths open so pressure dissipates instead of breaking."
                )
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun retriesPeerWithCounterpointHintWhenDraftEchoesAria() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var peerCalls = 0
            val ariaLine = "Memory edits the map carefully while keeping the same compass steady."
            val transport = FakeLocalTransport(
                peerReplyFn = { req ->
                    peerCalls++
                    when {
                        peerCalls == 1 -> "Yes, and what happens when a map outlives the coastline it charted?"
                        req.retryHint == null -> "Memory edits the map carefully while keeping the same compass steady."
                        else -> "Yes, but also cartographers erase borders for politics, not accuracy—who gets to rewrite yours?"
                    }
                },
                ariaReplyFn = { ariaLine }
            )
            val controller = BlindTestArenaController(scope = scope, transport = transport)
            controller.setSeed("Discuss memory.")

            assertTrue(controller.runOneTurn()) // Turn 1 seeds ARIA reply
            assertTrue(controller.runOneTurn()) // Turn 2 first draft echoes ARIA -> retry triggers

            assertEquals(3, transport.peerRequests.size)
            assertTrue("Expected retryHint on 3rd peer call", transport.peerRequests[2].retryHint != null)
            val secondPeerEntry = controller.state.value.entries.filter { it.role == ArenaRole.PEER }[1]
            assertTrue(secondPeerEntry.text.startsWith("Yes, but also cartographers"))

            val supNotes = controller.state.value.supervisorNotes.joinToString("\n") { it.text }
            assertTrue("Expected retry log in supervisor notes", "Accepted counterpoint retry" in supNotes)
            // Echoed draft must NOT contaminate Peer history
            val peerBlob = controller.snapshotPeerHistoryForTest().joinToString("\n") { it.second }
            assertFalse("Supervisor note leaked", "Accepted counterpoint retry" in peerBlob)
            assertTrue(peerBlob.contains("cartographers erase borders"))
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun startAndStopControlsAutoLoopAndErrorStopsLoopCleanly() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val transport = FakeLocalTransport()
            val controller = BlindTestArenaController(scope = scope, transport = transport)
            controller.updateDelaySeconds("0.2")
            controller.setSeed("Begin loop.")

            controller.start()
            delay(320L)
            controller.stop()
            val turnsAfterStop = controller.state.value.turnCount
            assertTrue("Expected at least 1 turn during auto-loop, got $turnsAfterStop", turnsAfterStop >= 1)
            assertFalse(controller.state.value.running)

            delay(350L)
            assertEquals(turnsAfterStop, controller.state.value.turnCount)

            // Failure cleanly stops auto-loop and reports ERROR entry
            transport.failPeer = true
            controller.start()
            delay(150L)
            assertFalse(controller.state.value.running)
            assertEquals("Error", controller.state.value.status)
            assertTrue(controller.state.value.entries.any { it.role == ArenaRole.ERROR })
        } finally {
            scope.cancel()
        }
    }
}
