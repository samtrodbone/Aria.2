package com.example.ai

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import com.example.aria.CorpusEntry
import com.example.aria.FacultyCortexSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

enum class AiBackendMode(val label: String, val shortLabel: String) {
    AUTO("Auto (Onboard -> LAN Qwen)", "Auto"),
    ONBOARD_LITERT("Onboard LLM (LiteRT-LM)", "Onboard"),
    OLLAMA_QWEN("LAN / Ollama Qwen Server", "LAN Qwen")
}

enum class QwenProtocol(val label: String, val shortLabel: String) {
    OLLAMA("Ollama (/api/chat)", "Ollama"),
    OPENAI_COMPATIBLE("OpenAI-Compatible (/v1/chat)", "Local /v1")
}

enum class QwenProviderPreset(
    val label: String,
    val host: String,
    val defaultModel: String,
    val protocol: QwenProtocol
) {
    LOCALHOST_OLLAMA(
        label = "Device 127.0.0.1",
        host = "http://127.0.0.1:11434",
        defaultModel = "qwen2.5",
        protocol = QwenProtocol.OLLAMA
    ),
    EMULATOR_OLLAMA(
        label = "Emulator 10.0.2.2",
        host = "http://10.0.2.2:11434",
        defaultModel = "qwen2.5",
        protocol = QwenProtocol.OLLAMA
    ),
    LM_STUDIO_LOCAL(
        label = "LM Studio :1234",
        host = "http://127.0.0.1:1234",
        defaultModel = "qwen2.5-7b-instruct",
        protocol = QwenProtocol.OPENAI_COMPATIBLE
    ),
    LLAMA_CPP_LOCAL(
        label = "llama.cpp / vLLM",
        host = "http://127.0.0.1:8000",
        defaultModel = "qwen2.5",
        protocol = QwenProtocol.OPENAI_COMPATIBLE
    )
}

enum class ResolvedEngine {
    ONBOARD,
    LOCAL_QWEN
}

class LocalEngineUnavailableException(message: String) : IllegalStateException(message)

data class QwenEndpointConfig(
    val backendMode: AiBackendMode = AiBackendMode.AUTO,
    val protocol: QwenProtocol = QwenProtocol.OLLAMA,
    val host: String = OllamaClient.DEFAULT_HOST,
    val model: String = OllamaClient.DEFAULT_MODEL,
    val onboardEngine: OnboardLlmEngine? = null,
    val preferGpu: Boolean = false,
    val facultySettings: FacultyCortexSettings = FacultyCortexSettings(),
    val facultyEntries: List<CorpusEntry> = emptyList()
) {
    fun localQwenDisplayName(): String = when (protocol) {
        QwenProtocol.OLLAMA -> "LAN Qwen via Ollama ($model)"
        QwenProtocol.OPENAI_COMPATIBLE -> "LAN Qwen ($model)"
    }
}

data class OllamaStatus(
    val reachable: Boolean = false,
    val host: String = OllamaClient.DEFAULT_HOST,
    val targetModel: String = OllamaClient.DEFAULT_MODEL,
    val protocol: QwenProtocol = QwenProtocol.OLLAMA,
    val qwenAvailable: Boolean = false,
    val installedModels: List<String> = emptyList(),
    val message: String = "No API keys used. Load an onboard .litertlm model in Studio → Self & Config or connect LAN Ollama.",
    val checkedAt: Long = 0L
)

object OllamaClient {
    const val DEFAULT_HOST = "http://127.0.0.1:11434"
    const val DEFAULT_MODEL = "qwen2.5"
    const val ARIA_TIMEOUT_MS = 300_000L
    const val ARIA_TIMEOUT_INT_MS = 300_000

    fun isEmulatorLoopbackHost(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase()
        return h.contains("10.0.2.2")
    }

    fun isEmulatorEnvironment(): Boolean {
        val fingerprint = Build.FINGERPRINT ?: return false
        val model = Build.MODEL.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val device = Build.DEVICE.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            model.contains("google_sdk") ||
            model.contains("Emulator") ||
            model.contains("Android SDK built for x86") ||
            manufacturer.contains("Genymotion") ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            product == "google_sdk" ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu")
    }

    fun isPhysicalAndroidDevice(): Boolean =
        Build.FINGERPRINT != null && !isEmulatorEnvironment()

    fun sanitizeHostForDevice(rawHost: String): String {
        val normalized = normalizeHost(rawHost)
        return if (isPhysicalAndroidDevice() && isEmulatorLoopbackHost(normalized)) {
            DEFAULT_HOST
        } else {
            normalized
        }
    }

    fun noLocalEngineMessage(forVision: Boolean = false): String = if (forVision) {
        "No onboard model is loaded and no LAN Qwen server is connected. " +
            "Tap Open AI Config (Studio → Self & Config) and download 'Qwen 3 0.6B Compact (INT4)' (328 MB) to run ARIA's cognition + on-device ML Kit vision completely offline."
    } else {
        "No onboard model is loaded and no LAN Qwen server is connected. " +
            "Tap Open AI Config (Studio → Self & Config) and download 'Qwen 3 0.6B Compact (INT4)' (328 MB) to run ARIA 100% locally on your phone."
    }

    fun normalizeHost(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return DEFAULT_HOST
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun openAiChatUrl(rawHost: String): String {
        val base = normalizeHost(rawHost)
        return when {
            base.endsWith("/chat/completions", ignoreCase = true) -> base
            base.endsWith("/v1", ignoreCase = true) -> "$base/chat/completions"
            else -> "$base/v1/chat/completions"
        }
    }

    fun openAiModelsUrl(rawHost: String): String {
        val base = normalizeHost(rawHost)
        return when {
            base.endsWith("/chat/completions", ignoreCase = true) ->
                base.removeSuffix("/chat/completions") + "/models"
            base.endsWith("/v1", ignoreCase = true) -> "$base/models"
            else -> "$base/v1/models"
        }
    }

    fun matchesTargetModel(installedName: String, targetModel: String): Boolean {
        val inst = installedName.trim().lowercase()
        val tgt = targetModel.trim().lowercase()
        if (inst == tgt) return true
        val tgtBase = tgt.substringBefore(':')
        val instBase = inst.substringBefore(':')
        return instBase == tgtBase && !tgt.contains(':')
    }

    fun formatThrowableDetail(error: Throwable): String {
        val base = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        val cause = error.cause
        val causeMsg = cause?.localizedMessage?.takeIf { it.isNotBlank() } ?: cause?.javaClass?.simpleName
        val combined = if (!causeMsg.isNullOrBlank() && !base.contains(causeMsg, ignoreCase = true)) {
            "$base ($causeMsg)"
        } else {
            base
        }
        val low = combined.lowercase()
        val looksLikeConnectionError = "failed to connect" in low ||
            "connection refused" in low ||
            "econnrefused" in low ||
            "10.0.2.2" in low ||
            ":11434" in low ||
            "sockettimeoutexception" in low ||
            "connectexception" in low
        return if (looksLikeConnectionError) {
            "LAN Qwen server unreachable ($combined). Open AI Config (Studio → Self & Config), switch Routing to Auto or Onboard, and load an onboard .litertlm model—or enter your computer's LAN IP."
        } else {
            combined
        }
    }

    fun stripThinkingTags(rawText: String): String {
        val noClosedThink = rawText.replace(Regex("(?is)<think>[\\s\\S]*?</think>"), "")
        val noDanglingThink = noClosedThink.replace(Regex("(?is)<think>[\\s\\S]*$"), "")
        return noDanglingThink.trim()
    }

    fun extractJsonObject(rawText: String): String {
        val trimmed = stripThinkingTags(rawText)
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val fenced = fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val candidate = fenced ?: trimmed
        val start = candidate.indexOf('{')
        val end = candidate.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            candidate.substring(start, end + 1)
        } else {
            candidate
        }
    }

    fun parseJsonSafe(rawText: String): JSONObject? {
        val candidate = extractJsonObject(rawText).trim()
        if (!candidate.startsWith("{")) return null
        return try {
            JSONObject(candidate)
        } catch (_: Exception) {
            null
        }
    }

    fun isExpectedUnavailableError(error: Throwable): Boolean {
        if (error is LocalEngineUnavailableException) return true
        val msg = formatThrowableDetail(error).lowercase()
        return "no onboard model is loaded" in msg ||
            "lan qwen server unreachable" in msg ||
            "download in progress" in msg ||
            "no .litertlm model is loaded" in msg
    }

    private suspend fun ensureOnboardReady(
        onboard: OnboardLlmEngine?,
        preferGpu: Boolean
    ): Boolean {
        if (onboard == null) return false
        if (onboard.isReady()) return true
        val initial = onboard.state.value
        if (initial.downloading) return false
        if (initial.loading) {
            repeat(32) {
                delay(250L)
                if (onboard.isReady()) return true
                if (!onboard.state.value.loading) return@repeat
            }
            if (onboard.isReady()) return true
        }
        val latest = onboard.state.value
        if (latest.installedModels.isEmpty() && latest.errorMessage == null) {
            withContext(Dispatchers.IO) { onboard.refreshInstalledModels() }
        }
        val afterRefresh = onboard.state.value
        if (!afterRefresh.ready &&
            !afterRefresh.loading &&
            !afterRefresh.downloading &&
            afterRefresh.errorMessage == null &&
            !afterRefresh.canRecoverCpuSafe &&
            afterRefresh.installedModels.isNotEmpty()
        ) {
            val path = afterRefresh.lastAttemptedModelPath
                .takeIf { it.isNotBlank() && afterRefresh.installedModels.any { m -> m.path == it } }
                ?: afterRefresh.installedModels.first().path
            onboard.loadModel(path, preferGpu = preferGpu)
        }
        return onboard.isReady()
    }

    suspend fun resolveEngine(config: QwenEndpointConfig): Pair<ResolvedEngine, String> =
        when (config.backendMode) {
            AiBackendMode.ONBOARD_LITERT -> {
                val onboard = config.onboardEngine
                if (!ensureOnboardReady(onboard, config.preferGpu)) {
                    val dl = onboard?.state?.value
                    if (dl != null && dl.downloading) {
                        throw LocalEngineUnavailableException(
                            "Onboard model download in progress (${(dl.downloadProgress * 100).toInt()}%). Open AI Config (Studio → Self & Config) to track progress."
                        )
                    }
                    throw LocalEngineUnavailableException(
                        "Onboard LLM is selected, but no .litertlm model is loaded. Download or import one in Studio -> Self & Config."
                    )
                }
                val active = checkNotNull(onboard)
                ResolvedEngine.ONBOARD to "Onboard (${active.activeModelLabel()})"
            }
            AiBackendMode.OLLAMA_QWEN -> {
                val onboard = config.onboardEngine
                if (isPhysicalAndroidDevice() && isEmulatorLoopbackHost(config.host)) {
                    if (ensureOnboardReady(onboard, config.preferGpu)) {
                        ResolvedEngine.ONBOARD to "Onboard (${checkNotNull(onboard).activeModelLabel()})"
                    } else {
                        throw LocalEngineUnavailableException(
                            "10.0.2.2 only works on an Android Emulator, not on a physical phone. " +
                                noLocalEngineMessage()
                        )
                    }
                } else {
                    ResolvedEngine.LOCAL_QWEN to config.localQwenDisplayName()
                }
            }
            AiBackendMode.AUTO -> {
                val onboard = config.onboardEngine
                if (ensureOnboardReady(onboard, config.preferGpu)) {
                    ResolvedEngine.ONBOARD to "Onboard (${checkNotNull(onboard).activeModelLabel()})"
                } else if (onboard?.state?.value?.downloading == true) {
                    val pct = (onboard.state.value.downloadProgress * 100).toInt()
                    throw LocalEngineUnavailableException(
                        "Onboard Qwen download in progress ($pct%). Open AI Config (Studio → Self & Config) to track progress."
                    )
                } else if (isPhysicalAndroidDevice() && isEmulatorLoopbackHost(config.host)) {
                    throw LocalEngineUnavailableException(noLocalEngineMessage())
                } else {
                    val status = checkStatus(
                        rawHost = config.host,
                        targetModel = config.model,
                        protocol = config.protocol,
                        timeoutMs = 1200
                    )
                    if (status.reachable && status.qwenAvailable) {
                        ResolvedEngine.LOCAL_QWEN to config.localQwenDisplayName()
                    } else {
                        throw LocalEngineUnavailableException(noLocalEngineMessage())
                    }
                }
            }
        }

    suspend fun autoDiscoverLocal(preferredModel: String = DEFAULT_MODEL): OllamaStatus = coroutineScope {
        val candidates = buildList {
            add("http://127.0.0.1:11434" to QwenProtocol.OLLAMA)
            add("http://127.0.0.1:1234" to QwenProtocol.OPENAI_COMPATIBLE)
            add("http://127.0.0.1:8080" to QwenProtocol.OPENAI_COMPATIBLE)
            if (!isPhysicalAndroidDevice()) {
                add("http://10.0.2.2:11434" to QwenProtocol.OLLAMA)
                add("http://10.0.2.2:1234" to QwenProtocol.OPENAI_COMPATIBLE)
                add("http://10.0.2.2:8080" to QwenProtocol.OPENAI_COMPATIBLE)
                add("http://10.0.2.2:8000" to QwenProtocol.OPENAI_COMPATIBLE)
            }
        }
        val results = candidates.map { (host, proto) ->
            async(Dispatchers.IO) {
                checkStatus(host, preferredModel, proto, timeoutMs = 1100)
            }
        }.awaitAll()

        results.firstOrNull { it.reachable && it.qwenAvailable }
            ?: results.firstOrNull { it.reachable }
            ?: OllamaStatus(
                reachable = false,
                host = DEFAULT_HOST,
                targetModel = preferredModel,
                message = "No Ollama / LM Studio server found on device localhost. Enter your PC's LAN IP or download an onboard .litertlm model above.",
                checkedAt = System.currentTimeMillis()
            )
    }

    suspend fun checkStatus(
        rawHost: String,
        targetModel: String = DEFAULT_MODEL,
        protocol: QwenProtocol = QwenProtocol.OLLAMA,
        timeoutMs: Int = 2500
    ): OllamaStatus = withContext(Dispatchers.IO) {
        val host = normalizeHost(rawHost)
        val model = targetModel.trim().ifBlank { DEFAULT_MODEL }
        val now = System.currentTimeMillis()
        if (isPhysicalAndroidDevice() && isEmulatorLoopbackHost(host)) {
            return@withContext OllamaStatus(
                reachable = false,
                host = host,
                targetModel = model,
                protocol = protocol,
                message = "10.0.2.2 is only for Android Emulators. Enter your PC's LAN IP or use an Onboard .litertlm model.",
                checkedAt = now
            )
        }
        var conn: HttpURLConnection? = null
        try {
            val probeUrl = when (protocol) {
                QwenProtocol.OLLAMA -> URL("$host/api/tags")
                QwenProtocol.OPENAI_COMPATIBLE -> URL(openAiModelsUrl(host))
            }
            conn = (probeUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs + 500
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                return@withContext OllamaStatus(
                    reachable = false,
                    host = host,
                    targetModel = model,
                    protocol = protocol,
                    message = "Local Qwen endpoint HTTP $code at $host",
                    checkedAt = now
                )
            }
            val json = JSONObject(body.ifBlank { "{}" })
            val models = when (protocol) {
                QwenProtocol.OLLAMA -> {
                    val arr = json.optJSONArray("models") ?: JSONArray()
                    buildList {
                        for (i in 0 until arr.length()) {
                            val m = arr.optJSONObject(i)?.optString("name", "").orEmpty().trim()
                            if (m.isNotEmpty()) add(m)
                        }
                    }
                }
                QwenProtocol.OPENAI_COMPATIBLE -> {
                    val arr = json.optJSONArray("data") ?: JSONArray()
                    buildList {
                        for (i in 0 until arr.length()) {
                            val m = arr.optJSONObject(i)?.optString("id", "").orEmpty().trim()
                            if (m.isNotEmpty()) add(m)
                        }
                    }
                }
            }
            val hasModel = if (protocol == QwenProtocol.OPENAI_COMPATIBLE && models.isEmpty()) {
                true
            } else {
                models.any { matchesTargetModel(it, model) }
            }
            val msg = when {
                hasModel && models.isNotEmpty() ->
                    "${protocol.shortLabel} connected at $host · $model ready (${models.size} model(s))"
                hasModel ->
                    "${protocol.shortLabel} connected at $host · ready for $model"
                models.isEmpty() ->
                    "Ollama reachable at $host, but no models installed. Run: ollama pull $model"
                else ->
                    "Connected at $host, but '$model' not listed. Found: ${models.take(4).joinToString()}"
            }
            OllamaStatus(
                reachable = true,
                host = host,
                targetModel = model,
                protocol = protocol,
                qwenAvailable = hasModel,
                installedModels = models,
                message = msg,
                checkedAt = now
            )
        } catch (e: Exception) {
            OllamaStatus(
                reachable = false,
                host = host,
                targetModel = model,
                protocol = protocol,
                message = "No ${protocol.shortLabel} server reachable at $host (${e.javaClass.simpleName}: ${e.localizedMessage ?: "connection refused"}).",
                checkedAt = now
            )
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun chatJson(
        rawHost: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        protocol: QwenProtocol = QwenProtocol.OLLAMA,
        numCtx: Int = 2048,
        temperature: Float = 0.4f,
        timeoutMs: Int = ARIA_TIMEOUT_INT_MS
    ): String {
        val raw = chatInternal(
            rawHost = rawHost,
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            protocol = protocol,
            expectJson = true,
            numCtx = numCtx,
            temperature = temperature,
            timeoutMs = timeoutMs
        )
        return extractJsonObject(raw)
    }

    suspend fun chatText(
        rawHost: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        protocol: QwenProtocol = QwenProtocol.OLLAMA,
        numCtx: Int = 2048,
        temperature: Float = 0.6f,
        timeoutMs: Int = ARIA_TIMEOUT_INT_MS
    ): String = chatInternal(
        rawHost = rawHost,
        model = model,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        protocol = protocol,
        expectJson = false,
        numCtx = numCtx,
        temperature = temperature,
        timeoutMs = timeoutMs
    )

    suspend fun chatMessages(
        rawHost: String,
        model: String,
        systemPrompt: String,
        historyMessages: List<Pair<String, String>>,
        protocol: QwenProtocol = QwenProtocol.OLLAMA,
        numCtx: Int = 2048,
        temperature: Float = 0.65f,
        timeoutMs: Int = ARIA_TIMEOUT_INT_MS,
        repeatPenalty: Float? = null,
        presencePenalty: Float? = null
    ): String = chatInternal(
        rawHost = rawHost,
        model = model,
        systemPrompt = systemPrompt,
        userPrompt = "",
        protocol = protocol,
        expectJson = false,
        numCtx = numCtx,
        temperature = temperature,
        timeoutMs = timeoutMs,
        historyMessages = historyMessages,
        repeatPenalty = repeatPenalty,
        presencePenalty = presencePenalty
    )

    suspend fun chatVisionJson(
        rawHost: String,
        model: String,
        bitmap: Bitmap,
        systemPrompt: String,
        userPrompt: String,
        protocol: QwenProtocol = QwenProtocol.OLLAMA,
        temperature: Float = 0.35f,
        timeoutMs: Int = ARIA_TIMEOUT_INT_MS
    ): String = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
        val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        val raw = chatInternal(
            rawHost = rawHost,
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            protocol = protocol,
            expectJson = true,
            numCtx = 2048,
            temperature = temperature,
            timeoutMs = timeoutMs,
            imageBase64 = base64
        )
        extractJsonObject(raw)
    }

    private suspend fun chatInternal(
        rawHost: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        protocol: QwenProtocol,
        expectJson: Boolean,
        numCtx: Int,
        temperature: Float,
        timeoutMs: Int,
        imageBase64: String? = null,
        historyMessages: List<Pair<String, String>>? = null,
        repeatPenalty: Float? = null,
        presencePenalty: Float? = null
    ): String = withContext(Dispatchers.IO) {
        val host = normalizeHost(rawHost)
        val modelName = model.trim().ifBlank { DEFAULT_MODEL }
        var conn: HttpURLConnection? = null
        try {
            val messages = JSONArray().apply {
                if (systemPrompt.isNotBlank()) {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                }
                if (!historyMessages.isNullOrEmpty()) {
                    historyMessages.forEach { (role, content) ->
                        val normalizedRole = when (role.lowercase()) {
                            "assistant", "system" -> role.lowercase()
                            else -> "user"
                        }
                        if (content.isNotBlank()) {
                            put(JSONObject().apply {
                                put("role", normalizedRole)
                                put("content", content)
                            })
                        }
                    }
                } else {
                    put(JSONObject().apply {
                        put("role", "user")
                        when {
                            imageBase64 != null && protocol == QwenProtocol.OLLAMA -> {
                            put("content", userPrompt)
                            put("images", JSONArray().apply { put(imageBase64) })
                        }
                        imageBase64 != null && protocol == QwenProtocol.OPENAI_COMPATIBLE -> {
                            put(
                                "content",
                                JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("type", "text")
                                        put("text", userPrompt)
                                    })
                                    put(JSONObject().apply {
                                        put("type", "image_url")
                                        put("image_url", JSONObject().apply {
                                            put("url", "data:image/jpeg;base64,$imageBase64")
                                        })
                                    })
                                }
                            )
                        }
                        else -> put("content", userPrompt)
                    }
                    })
                }
            }

            val (endpointUrl, payload) = when (protocol) {
                QwenProtocol.OLLAMA -> {
                    val body = JSONObject().apply {
                        put("model", modelName)
                        put("stream", false)
                        if (expectJson) put("format", "json")
                        put("messages", messages)
                        put(
                            "options",
                            JSONObject().apply {
                                put("temperature", temperature.toDouble())
                                put("num_ctx", numCtx)
                                repeatPenalty?.let { put("repeat_penalty", it.toDouble()) }
                                presencePenalty?.let { put("presence_penalty", it.toDouble()) }
                            }
                        )
                    }
                    URL("$host/api/chat") to body
                }
                QwenProtocol.OPENAI_COMPATIBLE -> {
                    val body = JSONObject().apply {
                        put("model", modelName)
                        put("stream", false)
                        put("temperature", temperature.toDouble())
                        presencePenalty?.let { put("presence_penalty", it.toDouble()) }
                        put("messages", messages)
                        if (expectJson) {
                            put("response_format", JSONObject().apply { put("type", "json_object") })
                        }
                    }
                    URL(openAiChatUrl(host)) to body
                }
            }

            conn = (endpointUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 30_000
                readTimeout = timeoutMs
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("${protocol.shortLabel} HTTP $code: ${body.take(220)}")
            }
            val root = JSONObject(body)
            val content = when (protocol) {
                QwenProtocol.OLLAMA -> {
                    root.optJSONObject("message")?.optString("content", "").orEmpty().trim()
                        .ifBlank { root.optString("response", "").trim() }
                }
                QwenProtocol.OPENAI_COMPATIBLE -> {
                    root.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        .orEmpty()
                        .trim()
                }
            }
            content.ifBlank { throw IllegalStateException("Local Qwen server returned empty response content.") }
        } finally {
            conn?.disconnect()
        }
    }
}
