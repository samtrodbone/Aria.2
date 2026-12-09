package com.example.ai

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

private const val TAG = "OnboardLlmEngine"

enum class OnboardModelPreset(
    val title: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeLabel: String,
    val expectedMinBytes: Long
) {
    QWEN_25_15B(
        title = "Qwen 2.5 1.5B Instruct (Q8)",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        approxSizeLabel = "~1.6 GB",
        expectedMinBytes = 400_000_000L
    ),
    QWEN_3_06B_INT8(
        title = "Qwen 3 0.6B (INT8)",
        fileName = "Qwen3-0.6B.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
        approxSizeLabel = "586 MB",
        expectedMinBytes = 350_000_000L
    ),
    QWEN_3_06B_COMPACT(
        title = "Qwen 3 0.6B Compact (INT4)",
        fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        approxSizeLabel = "328 MB",
        expectedMinBytes = 200_000_000L
    )
}

data class InstalledOnboardModel(
    val fileName: String,
    val path: String,
    val sizeMb: Long
)

data class OnboardLlmState(
    val ready: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadDetail: String = "",
    val loadedModelName: String = "",
    val loadedModelPath: String = "",
    val activeBackend: String = "CPU",
    val preferGpu: Boolean = false,
    val installedModels: List<InstalledOnboardModel> = emptyList(),
    val availableStorageMb: Long = 0L,
    val lastAttemptedModelPath: String = "",
    val canRecoverCpuSafe: Boolean = false,
    val statusMessage: String = "No onboard .litertlm model loaded. Download Qwen below or import a local .litertlm file.",
    val errorMessage: String? = null
)

class OnboardLlmEngine(context: Context) {

    private val appContext = context.applicationContext
    private val modelsDir: File by lazy {
        File(appContext.noBackupFilesDir, "onboard_models").apply { mkdirs() }
    }
    private val legacyModelsDir: File by lazy {
        File(appContext.filesDir, "onboard_models")
    }
    private val executor = Executors.newSingleThreadExecutor()
    private val engineDispatcher = executor.asCoroutineDispatcher()
    private val engineScope = CoroutineScope(SupervisorJob() + engineDispatcher)
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedPath: String = ""

    private val _state = MutableStateFlow(OnboardLlmState())
    val state: StateFlow<OnboardLlmState> = _state.asStateFlow()

    init {
        engineScope.launch {
            cleanupStalePartFiles()
            refreshInstalledModels()
        }
    }

    fun isReady(): Boolean = _state.value.ready

    fun activeModelLabel(): String = _state.value.loadedModelName.ifBlank { "Onboard LiteRT-LM" }

    private fun computeAvailableStorageMb(): Long =
        runCatching { (modelsDir.usableSpace / (1024L * 1024L)).coerceAtLeast(0L) }.getOrDefault(0L)

    private fun cleanupStalePartFiles() {
        val dirs = listOf(modelsDir, legacyModelsDir).distinctBy { it.absolutePath }
        dirs.forEach { dir ->
            dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".part", ignoreCase = true) }
                ?.forEach { runCatching { it.delete() } }
        }
    }

    fun refreshInstalledModels() {
        val dirs = listOf(modelsDir, legacyModelsDir).distinctBy { it.absolutePath }
        val files = dirs
            .flatMap { dir ->
                dir.listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) && it.length() > 1_000_000L }
                    .orEmpty()
            }
            .distinctBy { it.absolutePath }
            .sortedByDescending { it.lastModified() }
            .map {
                InstalledOnboardModel(
                    fileName = it.name,
                    path = it.absolutePath,
                    sizeMb = (it.length() / (1024L * 1024L)).coerceAtLeast(1L)
                )
            }
        val availMb = computeAvailableStorageMb()
        _state.update {
            it.copy(
                installedModels = files,
                availableStorageMb = availMb,
                canRecoverCpuSafe = it.canRecoverCpuSafe || (!it.ready && files.isNotEmpty() && it.errorMessage != null)
            )
        }
    }

    suspend fun loadModel(modelPath: String, preferGpu: Boolean): Boolean = withContext(engineDispatcher) {
        mutex.withLock {
            val file = File(modelPath)
            if (!file.exists() || file.length() < 1_000_000L) {
                _state.update {
                    it.copy(
                        loading = false,
                        ready = false,
                        errorMessage = "Model file missing or too small: ${file.name}"
                    )
                }
                return@withLock false
            }

            if (engine != null && loadedPath == modelPath && _state.value.preferGpu == preferGpu) {
                return@withLock true
            }

            releaseLocked()
            _state.update {
                it.copy(
                    loading = true,
                    preferGpu = preferGpu,
                    lastAttemptedModelPath = modelPath,
                    errorMessage = null,
                    statusMessage = "Initializing ${file.name} (${if (preferGpu) "GPU" else "CPU"})…"
                )
            }

            var usedBackend = if (preferGpu) "GPU" else "CPU"
            var initializedEngine: Engine? = null
            var loadError: Throwable? = null

            val requestedBackend = if (preferGpu) Backend.GPU() else Backend.CPU()
            try {
                initializedEngine = initializeEngineWithFallback(modelPath, requestedBackend)
            } catch (e: Throwable) {
                Log.w(TAG, "Primary backend ($usedBackend) init failed: ${e.message}", e)
                initializedEngine = null
                loadError = e
                if (preferGpu) {
                    try {
                        usedBackend = "CPU (GPU fallback)"
                        initializedEngine = initializeEngineWithFallback(modelPath, Backend.CPU())
                        loadError = null
                    } catch (cpuErr: Throwable) {
                        Log.e(TAG, "CPU fallback init also failed", cpuErr)
                        initializedEngine = null
                        loadError = cpuErr
                    }
                }
            }

            if (initializedEngine == null) {
                _state.update {
                    it.copy(
                        ready = false,
                        loading = false,
                        lastAttemptedModelPath = modelPath,
                        canRecoverCpuSafe = true,
                        errorMessage = loadError?.localizedMessage ?: "Failed to initialize LiteRT-LM engine.",
                        statusMessage = "Onboard model failed to initialize. Try CPU-safe recovery or Compact model."
                    )
                }
                return@withLock false
            }

            try {
                engine = initializedEngine
                loadedPath = modelPath
                _state.update {
                    it.copy(
                        ready = true,
                        loading = false,
                        loadedModelName = file.name,
                        loadedModelPath = modelPath,
                        lastAttemptedModelPath = modelPath,
                        activeBackend = usedBackend,
                        canRecoverCpuSafe = false,
                        errorMessage = null,
                        statusMessage = "Onboard ready: ${file.name} [$usedBackend]"
                    )
                }
                true
            } catch (e: Throwable) {
                releaseLocked()
                _state.update {
                    it.copy(
                        ready = false,
                        loading = false,
                        canRecoverCpuSafe = true,
                        errorMessage = e.localizedMessage ?: "Onboard engine setup error."
                    )
                }
                false
            }
        }
    }

    suspend fun recoverWithCpuFallback(): Boolean {
        val snap = _state.value
        val targetPath = snap.loadedModelPath
            .ifBlank { snap.lastAttemptedModelPath }
            .ifBlank { snap.installedModels.firstOrNull()?.path.orEmpty() }
        if (targetPath.isBlank()) {
            _state.update {
                it.copy(
                    ready = false,
                    canRecoverCpuSafe = false,
                    errorMessage = "No installed .litertlm model found. Download Compact Qwen 3 (0.6B) or import a .litertlm file."
                )
            }
            return false
        }
        val ok = loadModel(targetPath, preferGpu = false)
        if (ok) {
            _state.update {
                it.copy(
                    errorMessage = null,
                    canRecoverCpuSafe = false,
                    statusMessage = "Recovered on CPU-safe runtime: ${it.loadedModelName}"
                )
            }
        }
        return ok
    }

    suspend fun generate(
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        temperature: Float = 0.55f
    ): String = withContext(engineDispatcher) {
        mutex.withLock {
            val activeEngine = engine
                ?: throw IllegalStateException("No onboard .litertlm model is loaded.")
            _state.update { it.copy(busy = true, errorMessage = null) }
            try {
                conversation?.close()
                conversation = null

                val boundedSystem = boundPromptHeadTail(
                    text = systemPrompt.trim(),
                    maxChars = MAX_ONBOARD_SYSTEM_CHARS
                )
                val boundedUser = boundPromptHeadTail(
                    text = userPrompt.trim(),
                    maxChars = MAX_ONBOARD_USER_CHARS
                )
                val isQwen3 = "qwen3" in _state.value.loadedModelName.lowercase()
                val effectiveUserPrompt = if (isQwen3) "$boundedUser\n/no_think" else boundedUser
                val freshSeed = ((System.nanoTime() xor System.currentTimeMillis()) and 0x7FFFFFFFL)
                    .toInt()
                    .coerceAtLeast(1)
                val sampler = SamplerConfig(
                    topK = 20,
                    topP = 0.86,
                    temperature = temperature.toDouble().coerceIn(0.20, 0.58),
                    seed = freshSeed
                )

                var pass1Error: Throwable? = null
                var raw = try {
                    val convConfig = ConversationConfig(
                        systemInstruction = boundedSystem.takeIf { it.isNotBlank() }?.let { Contents.of(it) },
                        samplerConfig = sampler,
                        channels = emptyList(),
                        extraContext = if (isQwen3) mapOf("enable_thinking" to false) else emptyMap()
                    )
                    val conv = activeEngine.createConversation(convConfig)
                    conversation = conv
                    val mainBuf = StringBuilder()
                    val thoughtBuf = StringBuilder()
                    conv.sendMessageAsync(effectiveUserPrompt).collect { chunk ->
                        extractTextFromMessage(chunk, mainBuf, thoughtBuf)
                    }
                    val mainStr = mainBuf.toString()
                    val thoughtStr = thoughtBuf.toString()
                    if (mainStr.isBlank() && com.example.aria.FacultyCortexEngine.detectInstructionLeak(thoughtStr)) {
                        ""
                    } else {
                        resolveTextFromBuffers(mainStr, thoughtStr)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    pass1Error = e
                    Log.w(TAG, "Pass 1 async conversation failed (${e.message}); trying Pass 2 fallback", e)
                    ""
                } finally {
                    runCatching { conversation?.close() }
                    conversation = null
                }

                // Pass 2 fallback: synchronous sendMessage without extraContext while keeping systemInstruction separate.
                if (raw.isBlank()) {
                    var pass2Error: Throwable? = null
                    raw = try {
                        val fallbackConfig = ConversationConfig(
                            systemInstruction = boundedSystem.takeIf { it.isNotBlank() }?.let { Contents.of(it) },
                            samplerConfig = sampler,
                            channels = emptyList()
                        )
                        val conv = activeEngine.createConversation(fallbackConfig)
                        conversation = conv
                        val msg = conv.sendMessage(effectiveUserPrompt)
                        val mainBuf = StringBuilder()
                        val thoughtBuf = StringBuilder()
                        extractTextFromMessage(msg, mainBuf, thoughtBuf)
                        val resolved = resolveTextFromBuffers(mainBuf.toString(), thoughtBuf.toString())
                        if (com.example.aria.FacultyCortexEngine.detectInstructionLeak(resolved) && mainBuf.isBlank()) "" else resolved
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        pass2Error = e
                        Log.w(TAG, "Pass 2 sync systemInstruction fallback failed (${e.message}); trying plain user fallback")
                        ""
                    } finally {
                        runCatching { conversation?.close() }
                        conversation = null
                    }

                    // Pass 3 minimal plain prompt if template rejects systemInstruction completely.
                    if (raw.isBlank()) {
                        raw = try {
                            val minimalConfig = ConversationConfig(
                                samplerConfig = sampler,
                                channels = emptyList()
                            )
                            val conv = activeEngine.createConversation(minimalConfig)
                            conversation = conv
                            val msg = conv.sendMessage(effectiveUserPrompt)
                            val mainBuf = StringBuilder()
                            val thoughtBuf = StringBuilder()
                            extractTextFromMessage(msg, mainBuf, thoughtBuf)
                            resolveTextFromBuffers(mainBuf.toString(), thoughtBuf.toString())
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Throwable) {
                            pass2Error = e
                            Log.e(TAG, "Pass 3 plain sync fallback failed", e)
                            ""
                        } finally {
                            runCatching { conversation?.close() }
                            conversation = null
                        }
                    }

                    if (raw.isBlank()) {
                        val rootErr = pass2Error ?: pass1Error
                        if (rootErr != null) {
                            throw IllegalStateException(
                                "Onboard LiteRT-LM failed: ${OllamaClient.formatThrowableDetail(rootErr)}",
                                rootErr
                            )
                        }
                        val modelLabel = _state.value.loadedModelName.ifBlank { "LiteRT-LM" }
                        throw IllegalStateException(
                            "Onboard LiteRT-LM returned an empty reply ($modelLabel)."
                        )
                    }
                }

                if (expectJson) OllamaClient.extractJsonObject(raw) else raw
            } catch (e: CancellationException) {
                runCatching { conversation?.cancelProcess() }
                throw e
            } finally {
                runCatching { conversation?.close() }
                conversation = null
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun initializeEngineWithFallback(modelPath: String, backend: Backend): Engine {
        ensureNativeLibraryLoaded()
        val candidates = listOf(4096, 2048, null)
        var lastError: Throwable? = null
        for (maxTokens in candidates) {
            try {
                val cfg = EngineConfig(
                    modelPath = modelPath,
                    backend = backend,
                    maxNumTokens = maxTokens,
                    cacheDir = appContext.cacheDir.path
                )
                return Engine(cfg).also { it.initialize() }
            } catch (t: Throwable) {
                lastError = t
                Log.w(TAG, "Engine init with maxNumTokens=$maxTokens failed: ${t.message}")
            }
        }
        throw lastError ?: IllegalStateException("Unable to initialize LiteRT-LM engine.")
    }

    private fun extractTextFromMessage(
        message: Message,
        mainOut: StringBuilder,
        thoughtOut: StringBuilder
    ) {
        val mainText = message.toString()
        if (mainText.isNotEmpty()) {
            mainOut.append(mainText)
        }
        runCatching {
            message.channels.values.forEach { channelText ->
                if (channelText.isNotEmpty()) {
                    thoughtOut.append(channelText)
                }
            }
        }
    }

    suspend fun downloadPreset(preset: OnboardModelPreset, preferGpu: Boolean) = withContext(Dispatchers.IO) {
        if (_state.value.downloading) return@withContext
        val destFile = File(modelsDir, preset.fileName)
        if (destFile.exists() && destFile.length() >= preset.expectedMinBytes) {
            refreshInstalledModels()
            loadModel(destFile.absolutePath, preferGpu)
            return@withContext
        }

        val requiredBytes = preset.expectedMinBytes + 150_000_000L
        val usableBytes = modelsDir.usableSpace
        if (usableBytes in 1L until requiredBytes) {
            val availMb = usableBytes / (1024L * 1024L)
            val needMb = requiredBytes / (1024L * 1024L)
            _state.update {
                it.copy(
                    availableStorageMb = availMb,
                    downloading = false,
                    errorMessage = "Insufficient free space ($availMb MB free, need ~$needMb MB for ${preset.title}). Try Compact INT4 or free storage."
                )
            }
            return@withContext
        }

        val partFile = File(modelsDir, "${preset.fileName}.part")
        _state.update {
            it.copy(
                downloading = true,
                downloadProgress = 0f,
                downloadDetail = "Downloading ${preset.title} (${preset.approxSizeLabel})…",
                availableStorageMb = computeAvailableStorageMb(),
                errorMessage = null
            )
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(preset.downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 30_000
                readTimeout = OllamaClient.ARIA_TIMEOUT_INT_MS
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download failed with HTTP $code from Hugging Face.")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            val buf = ByteArray(64 * 1024)
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    var lastUiAt = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastUiAt > 250L) {
                            lastUiAt = now
                            val pct = if (totalBytes > 0L) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                            val dlMb = downloaded / (1024L * 1024L)
                            val totMb = if (totalBytes > 0L) totalBytes / (1024L * 1024L) else 0L
                            val detail = if (totMb > 0L) {
                                "Downloading ${preset.title}: $dlMb / $totMb MB (${(pct * 100).toInt()}%)"
                            } else {
                                "Downloading ${preset.title}: $dlMb MB"
                            }
                            _state.update { it.copy(downloadProgress = pct, downloadDetail = detail) }
                        }
                    }
                    output.flush()
                }
            }
            if (partFile.length() < preset.expectedMinBytes) {
                val gotMb = partFile.length() / (1024L * 1024L)
                partFile.delete()
                throw IllegalStateException(
                    "Downloaded file size ($gotMb MB) is smaller than expected for ${preset.fileName}."
                )
            }
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            _state.update {
                it.copy(
                    downloading = false,
                    downloadProgress = 1f,
                    downloadDetail = "Downloaded ${preset.fileName}. Loading onboard…"
                )
            }
            refreshInstalledModels()
            loadModel(destFile.absolutePath, preferGpu)
        } catch (e: CancellationException) {
            partFile.delete()
            _state.update { it.copy(downloading = false, downloadDetail = "Download cancelled.") }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Preset download failed", e)
            partFile.delete()
            _state.update {
                it.copy(
                    downloading = false,
                    downloadProgress = 0f,
                    downloadDetail = "",
                    errorMessage = e.localizedMessage ?: "Download failed."
                )
            }
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun importModelFromUri(uri: Uri, preferGpu: Boolean) = withContext(Dispatchers.IO) {
        val rawName = resolveDisplayName(uri) ?: "imported_model.litertlm"
        val safeName = if (rawName.endsWith(".litertlm", ignoreCase = true)) {
            rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        } else {
            "${rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.litertlm"
        }
        val destFile = File(modelsDir, safeName)
        val openableBytes = resolveOpenableSizeBytes(uri)
        if (openableBytes > 0L && modelsDir.usableSpace in 1L until (openableBytes + 80_000_000L)) {
            val availMb = computeAvailableStorageMb()
            val needMb = (openableBytes / (1024L * 1024L)) + 80L
            _state.update {
                it.copy(
                    availableStorageMb = availMb,
                    downloading = false,
                    errorMessage = "Insufficient storage to import $safeName ($availMb MB free, need ~$needMb MB)."
                )
            }
            return@withContext
        }
        _state.update {
            it.copy(
                downloading = true,
                downloadProgress = 0.2f,
                downloadDetail = "Importing $safeName into app storage…",
                availableStorageMb = computeAvailableStorageMb(),
                errorMessage = null
            )
        }
        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.flush()
                }
            } ?: throw IllegalStateException("Cannot open selected .litertlm file.")

            if (destFile.length() < 1_000_000L) {
                destFile.delete()
                throw IllegalStateException("Selected file is too small to be a valid .litertlm model.")
            }
            _state.update {
                it.copy(
                    downloading = false,
                    downloadProgress = 1f,
                    downloadDetail = "Imported $safeName (${destFile.length() / (1024L * 1024L)} MB)."
                )
            }
            refreshInstalledModels()
            loadModel(destFile.absolutePath, preferGpu)
        } catch (e: Exception) {
            runCatching { destFile.delete() }
            _state.update {
                it.copy(
                    downloading = false,
                    downloadDetail = "",
                    canRecoverCpuSafe = true,
                    errorMessage = e.localizedMessage ?: "Import failed."
                )
            }
        }
    }

    suspend fun deleteModel(path: String) = withContext(engineDispatcher) {
        mutex.withLock {
            if (loadedPath == path) {
                releaseLocked()
            }
            File(path).delete()
            refreshInstalledModels()
        }
    }

    suspend fun unloadModel() = withContext(engineDispatcher) {
        mutex.withLock {
            releaseLocked()
        }
    }

    private suspend fun releaseLocked() {
        _state.update { it.copy(ready = false) }
        while (_state.value.busy) {
            runCatching { conversation?.cancelProcess() }
            delay(100)
        }
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
        loadedPath = ""
        _state.update {
            it.copy(
                ready = false,
                loading = false,
                loadedModelName = "",
                loadedModelPath = "",
                statusMessage = "Onboard model unloaded."
            )
        }
    }

    fun shutdown() {
        engineScope.launch {
            mutex.withLock {
                releaseLocked()
            }
            executor.shutdown()
        }.invokeOnCompletion {
            engineScope.cancel()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private fun resolveOpenableSizeBytes(uri: Uri): Long {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    companion object {
        const val MAX_ONBOARD_SYSTEM_CHARS = 750
        const val MAX_ONBOARD_USER_CHARS = 1600

        @Volatile
        private var nativeLibLoaded = false

        @Synchronized
        fun ensureNativeLibraryLoaded(): Boolean {
            if (nativeLibLoaded) return true
            return try {
                System.loadLibrary("litertlm_jni")
                nativeLibLoaded = true
                true
            } catch (e: UnsatisfiedLinkError) {
                val abis = runCatching { Build.SUPPORTED_ABIS?.joinToString(",") }.getOrNull().orEmpty()
                Log.w(TAG, "Preload System.loadLibrary(litertlm_jni) skipped (ABIs=$abis): ${e.message}")
                false
            }
        }

        fun resolveTextFromBuffers(mainRaw: String, thoughtRaw: String): String {
            val strippedMain = OllamaClient.stripThinkingTags(mainRaw)
            if (strippedMain.isNotBlank()) return strippedMain

            val untaggedMain = mainRaw.replace(Regex("(?is)</?think>"), "").trim()
            if (untaggedMain.isNotBlank()) return untaggedMain

            return thoughtRaw.replace(Regex("(?is)</?think>"), "").trim()
        }

        fun boundPromptHeadTail(text: String, maxChars: Int): String {
            if (text.length <= maxChars || maxChars < 64) return text
            val headLen = (maxChars * 0.55).toInt()
            val marker = "\n...[trimmed for onboard context]...\n"
            val tailLen = (maxChars - headLen - marker.length).coerceAtLeast(32)
            return text.take(headLen) + marker + text.takeLast(tailLen)
        }
    }
}
