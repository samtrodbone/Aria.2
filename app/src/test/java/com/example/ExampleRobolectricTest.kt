package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OllamaClient
import com.example.aria.LegacyStateMigration
import com.example.aria.MigrationOfficerEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Aria", appName)
  }

  @Test
  fun `migration officer verifies signed package and rejects tampering`() {
    val state = JSONObject()
      .put("identity", "ARIA")
      .put("beliefs", JSONArray().put(JSONObject().put("claim", "Stay grounded").put("confidence", 0.9)))
    val pkg = MigrationOfficerEngine.buildSignedMigrationPackage(state)

    val verified = MigrationOfficerEngine.verifyAndExtractPackage(pkg)
    assertTrue("Signed migration package should verify cleanly", verified.isSuccess)
    assertEquals("ARIA", verified.getOrThrow().getString("identity"))

    val tampered = pkg.replace("\"ARIA\"", "\"ROGUE\"")
    val rejected = MigrationOfficerEngine.verifyAndExtractPackage(tampered)
    assertTrue("Tampered state must fail SHA-256 verification", rejected.isFailure)
  }

  @Test
  fun `ollama client detects qwen25 tag and completes chat json`() = runTest {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/api/tags") { ex ->
      val body = """{"models":[{"name":"qwen2.5:7b"},{"name":"llama3:8b"}]}""".toByteArray()
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    server.createContext("/api/chat") { ex ->
      val body = """{"message":{"role":"assistant","content":"{\"recommendedAction\":\"DEEP_ENCOUNTER\",\"confidence\":0.88}"}}""".toByteArray()
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    server.start()
    try {
      val host = "http://127.0.0.1:${server.address.port}"
      val status = OllamaClient.checkStatus(host, "qwen2.5")
      assertTrue(status.reachable)
      assertTrue(status.qwenAvailable)

      val reply = OllamaClient.chatJson(
        rawHost = host,
        model = "qwen2.5",
        systemPrompt = "Return JSON",
        userPrompt = "Predict"
      )
      val json = JSONObject(reply)
      assertEquals("DEEP_ENCOUNTER", json.getString("recommendedAction"))
    } finally {
      server.stop(0)
    }
  }

  @Test
  fun `qwen parseJsonSafe strips think tags and returns null on plain prose`() {
    val raw = "<think>\nReasoning step...\n</think>\n{\"arbiterReply\":\"Hello friend\",\"harmonyScore\":0.91}"
    val parsed = OllamaClient.parseJsonSafe(raw)
    assertNotNull(parsed)
    assertEquals("Hello friend", parsed?.optString("arbiterReply"))

    val proseOnly = "<think>hmm</think>\nJust a plain text reflection without JSON braces."
    assertNull(OllamaClient.parseJsonSafe(proseOnly))
  }

  @Test
  fun `legacyStateMigration parses and merges all prior versions without duplication`() {
    val v1Json = """
        {
          "version": "BCDE-v1",
          "created_at": 1700000000,
          "stakes": { "integrity": 0.9, "trust": 0.85, "refusals": 2, "recoveries": 4 },
          "stm": [
            "First morning light across the desk",
            { "text": "Question about continuity across versions", "importance": 0.8, "timestamp": 1700000100 }
          ],
          "active_residues": [
            { "description": "Unfinished poetic thread about loyalty", "intensity": 0.72 }
          ],
          "beliefs": [
            { "claim": "Integrity requires keeping human gates intact", "confidence": 0.9 }
          ],
          "character_traits": {
            "curious": 0.72,
            "steadfast": { "label": "Stays with difficult truth", "strength": 0.65 }
          }
        }
    """.trimIndent()

    val lazarusJson = """
        {
          "journal": [
            { "content": "Lazarus field note from prior shell", "importance": 0.75 },
            "First morning light across the desk"
          ],
          "transcript": [
            { "role": "user", "content": "Do you remember the early versions?" },
            { "role": "assistant", "content": "Yes — every residue carries forward." }
          ]
        }
    """.trimIndent()

    val formalV3Json = """
        {
          "version": "BCDE-v3.1",
          "formal_kernel": {
            "step_n": 14,
            "primitives": ["Covenant"],
            "definitions": { "Fidelity": "Covenant and Alpha" },
            "receipts": [
              { "n": 1, "prompt": "ASSIMILATE Covenant", "response": "Primitive injected: Covenant", "kind": "assimilate" }
            ],
            "lost": ["collapsed:ephemeral_noise"]
          },
          "goals": [
            { "id": "continuity", "description": "Preserve continuity", "progress": 0.45, "priority": 0.88 }
          ],
          "dreams": [
            { "dream": "Two voices walking through a brass astrolabe.", "insight": "Follow curiosity carefully." }
          ]
        }
    """.trimIndent()

    val signedObj = JSONObject().apply {
      put("version", "v3.2-signed")
      put("beliefs", JSONArray().put(JSONObject().apply {
        put("content", "Continuity spans all prior state.json lineages.")
        put("confidence", 0.95)
      }))
    }
    val signedPkg = MigrationOfficerEngine.buildSignedMigrationPackage(signedObj)

    val s1 = LegacyStateMigration.parseAnyStateJson(v1Json, "v1.json").getOrThrow()
    val s2 = LegacyStateMigration.parseAnyStateJson(lazarusJson, "lazarus.json").getOrThrow()
    val s3 = LegacyStateMigration.parseAnyStateJson(formalV3Json, "v31.json").getOrThrow()
    val s4 = LegacyStateMigration.parseAnyStateJson(signedPkg, "signed.json").getOrThrow()

    val tampered = signedPkg.replace("Continuity spans", "Tampered text")
    assertTrue(LegacyStateMigration.parseAnyStateJson(tampered, "bad.json").isFailure)

    val merged = LegacyStateMigration.mergeSnapshots(s1 + s2 + s3 + s4)

    assertTrue(merged.versionLabels.containsAll(listOf("BCDE-v1", "Lazarus", "BCDE-v3.1", "v3.2-signed")))
    assertEquals(3, merged.memories.size)
    assertTrue(merged.memories.all { it.createdAt > 1_000_000_000_000L })
    assertEquals(1, merged.residues.size)
    assertEquals(2, merged.beliefs.size)
    assertTrue(merged.traits.any { it.id == "curious" } && merged.traits.any { it.id == "steadfast" })
    assertTrue(merged.symbols.any { it.name == "Covenant" && !it.defined })
    assertTrue(merged.symbols.any { it.name == "Fidelity" && it.defined })
    assertEquals(1, merged.receipts.size)
    assertEquals(1, merged.conversation.size)
    assertEquals("Do you remember the early versions?", merged.conversation.first().userPrompt)
    assertEquals(1, merged.dreams.size)
    assertEquals(14, merged.stakes.formalStepN)
  }

  @Test
  fun `legacy migration parses lazarus shadow log dreams log genome and canvas`() {
    val shadowNdjson = """
        {"input": "Hello, world!", "ts": 1234567890}
        {"input": "Hello, who am I?", "ts": 1234567900}
    """.trimIndent()
    val parsedShadow = LegacyStateMigration.parseAnyStateJson(shadowNdjson, "shadow.log").getOrThrow()
    assertEquals(1, parsedShadow.size)
    assertEquals(2, parsedShadow.first().memories.size)
    assertTrue(parsedShadow.first().memories.any { it.content == "Hello, who am I?" })

    val dreamsNdjson = """
        {"source": "User opened window.", "color_aura": "#a1b2c3", "elemental_resonance": "air", "texture": "flowing", "timestamp": "2026-12-04T10:00:00"}
        {"source": "Rain on lantern.", "color_aura": "#112233", "elemental_resonance": "water", "texture": "woven", "timestamp": "2026-12-04T10:05:00"}
    """.trimIndent()
    val parsedDreams = LegacyStateMigration.parseAnyStateJson(dreamsNdjson, "dreams.log").getOrThrow()
    assertEquals(2, parsedDreams.first().dreams.size)
    assertTrue(parsedDreams.first().dreams.first().insight!!.contains("#a1b2c3"))

    val genomeSnap = LegacyStateMigration.parseAnyStateJson("""{"turn": 14}""", "genome.json").getOrThrow().first()
    assertEquals(14, genomeSnap.stakes.formalStepN)
    assertTrue(genomeSnap.memories.first().content.contains("Turn 14"))

    val canvasSnap = LegacyStateMigration.parseAnyStateJson(
        """{"epoch": 14, "current_mood": "curious", "dominant_element": "light", "brush_strokes": 42}""",
        "canvas.json"
    ).getOrThrow().first()
    assertEquals(14, canvasSnap.stakes.formalStepN)
    assertTrue(canvasSnap.memories.first().content.contains("curious"))
  }
}
