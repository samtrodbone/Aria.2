package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.OllamaClient
import com.example.aria.MigrationOfficerEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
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
}
