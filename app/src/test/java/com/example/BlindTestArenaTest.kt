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
        assertTrue(formatted.endsWith("Respond as YOU:"))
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
