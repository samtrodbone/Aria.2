package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.AiBackendMode
import com.example.ai.OllamaClient
import com.example.ai.QwenProtocol
import com.example.aria.FacultyCortexSettings
import com.example.aria.RuntimeConfigSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ariaDataStore by preferencesDataStore(name = "aria_awareness_prefs")

enum class VisionOperatingMode(val label: String, val shortLabel: String) {
    AWARENESS("Continuous Awareness", "Aware"),
    OBJECT_RECOGNITION("Object Recognition", "Objects"),
    REALTIME_TRANSLATION("Real-Time Translation", "Translate"),
    DUAL_LIVE("Dual Objects + Translate", "Dual Live")
}

data class AriaPrefsSnapshot(
    val continuousVisionEnabled: Boolean = false,
    val continuousMicEnabled: Boolean = false,
    val continuousVoiceEnabled: Boolean = true,
    val deepBicameralMode: Boolean = false,
    val targetLanguage: String = "English",
    val visionMode: VisionOperatingMode = VisionOperatingMode.DUAL_LIVE,
    val stakesIntegrity: Float = 1.0f,
    val stakesTrust: Float = 1.0f,
    val refusalCount: Int = 0,
    val recoveryCount: Int = 0,
    val formalStepN: Int = 0,
    val sharedExchangeSeq: Int = 0,
    val aiBackendMode: AiBackendMode = AiBackendMode.AUTO,
    val qwenProtocol: QwenProtocol = QwenProtocol.OLLAMA,
    val ollamaHost: String = OllamaClient.DEFAULT_HOST,
    val ollamaModel: String = OllamaClient.DEFAULT_MODEL,
    val onboardModelPath: String = "",
    val onboardPreferGpu: Boolean = false,
    val facultySettings: FacultyCortexSettings = FacultyCortexSettings(),
    val runtimeConfig: RuntimeConfigSnapshot = RuntimeConfigSnapshot()
)

class AriaPreferences(private val context: Context) {

    private object Keys {
        val VISION_ENABLED = booleanPreferencesKey("continuous_vision_enabled")
        val MIC_ENABLED = booleanPreferencesKey("continuous_mic_enabled")
        val VOICE_ENABLED = booleanPreferencesKey("continuous_voice_enabled")
        val DEEP_BICAMERAL = booleanPreferencesKey("deep_bicameral_mode")
        val TARGET_LANG = stringPreferencesKey("target_language")
        val VISION_MODE = stringPreferencesKey("vision_mode")
        val STAKES_INTEGRITY = floatPreferencesKey("stakes_integrity")
        val STAKES_TRUST = floatPreferencesKey("stakes_trust")
        val REFUSALS = intPreferencesKey("refusal_count")
        val RECOVERIES = intPreferencesKey("recovery_count")
        val FORMAL_STEP_N = intPreferencesKey("formal_step_n")
        val SHARED_SEQ = intPreferencesKey("shared_exchange_seq")
        val AI_BACKEND_MODE = stringPreferencesKey("ai_backend_mode")
        val QWEN_PROTOCOL = stringPreferencesKey("qwen_protocol")
        val OLLAMA_HOST = stringPreferencesKey("ollama_host")
        val OLLAMA_MODEL = stringPreferencesKey("ollama_model")
        val ONBOARD_MODEL_PATH = stringPreferencesKey("onboard_model_path")
        val ONBOARD_PREFER_GPU = booleanPreferencesKey("onboard_prefer_gpu")

        val FACULTY_PIPE_ENABLED = booleanPreferencesKey("faculty_pipe_enabled")
        val FACULTY_LOOP_REFINE = booleanPreferencesKey("faculty_loop_refine")
        val FACULTY_ALPHA_MODEL = stringPreferencesKey("faculty_alpha_model")
        val FACULTY_BETA_MODEL = stringPreferencesKey("faculty_beta_model")
        val FACULTY_ARBITER_MODEL = stringPreferencesKey("faculty_arbiter_model")

        val CFG_MAX_STM = intPreferencesKey("cfg_max_stm")
        val CFG_MAX_LTM = intPreferencesKey("cfg_max_ltm")
        val CFG_BOOK_CHUNK = intPreferencesKey("cfg_book_chunk")
        val CFG_BOOK_OVERLAP = intPreferencesKey("cfg_book_overlap")
        val CFG_VISION_INTERVAL = intPreferencesKey("cfg_vision_interval_sec")
        val CFG_HEALER_ROUNDS = intPreferencesKey("cfg_healer_rounds")
        val CFG_HEALER_THRESHOLD = floatPreferencesKey("cfg_healer_threshold")
        val CFG_MIGRATION_THRESHOLD = floatPreferencesKey("cfg_migration_threshold")
    }

    val prefsFlow: Flow<AriaPrefsSnapshot> = context.ariaDataStore.data.map { prefs ->
        val modeName = prefs[Keys.VISION_MODE] ?: VisionOperatingMode.DUAL_LIVE.name
        val mode = VisionOperatingMode.entries.firstOrNull { it.name == modeName }
            ?: VisionOperatingMode.DUAL_LIVE
        val backendName = prefs[Keys.AI_BACKEND_MODE] ?: AiBackendMode.AUTO.name
        val backendMode = AiBackendMode.entries.firstOrNull { it.name == backendName }
            ?: AiBackendMode.AUTO
        val protocolName = prefs[Keys.QWEN_PROTOCOL] ?: QwenProtocol.OLLAMA.name
        val qwenProtocol = QwenProtocol.entries.firstOrNull { it.name == protocolName }
            ?: QwenProtocol.OLLAMA
        val cfg = RuntimeConfigSnapshot(
            maxStm = prefs[Keys.CFG_MAX_STM] ?: 48,
            maxLtmEntries = prefs[Keys.CFG_MAX_LTM] ?: 6000,
            bookChunkChars = prefs[Keys.CFG_BOOK_CHUNK] ?: 2400,
            bookOverlapChars = prefs[Keys.CFG_BOOK_OVERLAP] ?: 280,
            visionIntervalSec = prefs[Keys.CFG_VISION_INTERVAL] ?: 5,
            healerInterrogationRounds = prefs[Keys.CFG_HEALER_ROUNDS] ?: 3,
            healerAnomalyThreshold = prefs[Keys.CFG_HEALER_THRESHOLD] ?: 0.45f,
            migrationThreshold = prefs[Keys.CFG_MIGRATION_THRESHOLD] ?: 0.65f
        )
        AriaPrefsSnapshot(
            continuousVisionEnabled = prefs[Keys.VISION_ENABLED] ?: false,
            continuousMicEnabled = prefs[Keys.MIC_ENABLED] ?: false,
            continuousVoiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            deepBicameralMode = prefs[Keys.DEEP_BICAMERAL] ?: false,
            targetLanguage = prefs[Keys.TARGET_LANG] ?: "English",
            visionMode = mode,
            stakesIntegrity = prefs[Keys.STAKES_INTEGRITY] ?: 1.0f,
            stakesTrust = prefs[Keys.STAKES_TRUST] ?: 1.0f,
            refusalCount = prefs[Keys.REFUSALS] ?: 0,
            recoveryCount = prefs[Keys.RECOVERIES] ?: 0,
            formalStepN = prefs[Keys.FORMAL_STEP_N] ?: 0,
            sharedExchangeSeq = prefs[Keys.SHARED_SEQ] ?: 0,
            aiBackendMode = backendMode,
            qwenProtocol = qwenProtocol,
            ollamaHost = prefs[Keys.OLLAMA_HOST] ?: OllamaClient.DEFAULT_HOST,
            ollamaModel = prefs[Keys.OLLAMA_MODEL] ?: OllamaClient.DEFAULT_MODEL,
            onboardModelPath = prefs[Keys.ONBOARD_MODEL_PATH] ?: "",
            onboardPreferGpu = prefs[Keys.ONBOARD_PREFER_GPU] ?: false,
            facultySettings = FacultyCortexSettings(
                pipeEnabled = prefs[Keys.FACULTY_PIPE_ENABLED] ?: true,
                loopBackRefineEnabled = prefs[Keys.FACULTY_LOOP_REFINE] ?: true,
                alphaModelOverride = prefs[Keys.FACULTY_ALPHA_MODEL] ?: "",
                betaModelOverride = prefs[Keys.FACULTY_BETA_MODEL] ?: "",
                arbiterModelOverride = prefs[Keys.FACULTY_ARBITER_MODEL] ?: ""
            ),
            runtimeConfig = cfg
        )
    }

    suspend fun setContinuousVision(enabled: Boolean) {
        context.ariaDataStore.edit { it[Keys.VISION_ENABLED] = enabled }
    }

    suspend fun setContinuousMic(enabled: Boolean) {
        context.ariaDataStore.edit { it[Keys.MIC_ENABLED] = enabled }
    }

    suspend fun setContinuousVoice(enabled: Boolean) {
        context.ariaDataStore.edit { it[Keys.VOICE_ENABLED] = enabled }
    }

    suspend fun setDeepBicameral(enabled: Boolean) {
        context.ariaDataStore.edit { it[Keys.DEEP_BICAMERAL] = enabled }
    }

    suspend fun setTargetLanguage(language: String) {
        context.ariaDataStore.edit { it[Keys.TARGET_LANG] = language }
    }

    suspend fun setVisionMode(mode: VisionOperatingMode) {
        context.ariaDataStore.edit { it[Keys.VISION_MODE] = mode.name }
    }

    suspend fun saveOllamaConfig(
        mode: AiBackendMode,
        protocol: QwenProtocol,
        host: String,
        model: String
    ) {
        context.ariaDataStore.edit { p ->
            p[Keys.AI_BACKEND_MODE] = mode.name
            p[Keys.QWEN_PROTOCOL] = protocol.name
            p[Keys.OLLAMA_HOST] = OllamaClient.normalizeHost(host)
            p[Keys.OLLAMA_MODEL] = model.trim().ifBlank { OllamaClient.DEFAULT_MODEL }
        }
    }

    suspend fun saveOnboardConfig(modelPath: String, preferGpu: Boolean) {
        context.ariaDataStore.edit { p ->
            p[Keys.ONBOARD_MODEL_PATH] = modelPath
            p[Keys.ONBOARD_PREFER_GPU] = preferGpu
        }
    }

    suspend fun saveFacultyCortexSettings(settings: FacultyCortexSettings) {
        context.ariaDataStore.edit { p ->
            p[Keys.FACULTY_PIPE_ENABLED] = settings.pipeEnabled
            p[Keys.FACULTY_LOOP_REFINE] = settings.loopBackRefineEnabled
            p[Keys.FACULTY_ALPHA_MODEL] = settings.alphaModelOverride.trim()
            p[Keys.FACULTY_BETA_MODEL] = settings.betaModelOverride.trim()
            p[Keys.FACULTY_ARBITER_MODEL] = settings.arbiterModelOverride.trim()
        }
    }

    suspend fun saveRuntimeConfig(cfg: RuntimeConfigSnapshot) {
        context.ariaDataStore.edit { p ->
            p[Keys.CFG_MAX_STM] = cfg.maxStm
            p[Keys.CFG_MAX_LTM] = cfg.maxLtmEntries
            p[Keys.CFG_BOOK_CHUNK] = cfg.bookChunkChars
            p[Keys.CFG_BOOK_OVERLAP] = cfg.bookOverlapChars
            p[Keys.CFG_VISION_INTERVAL] = cfg.visionIntervalSec
            p[Keys.CFG_HEALER_ROUNDS] = cfg.healerInterrogationRounds
            p[Keys.CFG_HEALER_THRESHOLD] = cfg.healerAnomalyThreshold
            p[Keys.CFG_MIGRATION_THRESHOLD] = cfg.migrationThreshold
        }
    }

    suspend fun saveStakesAndCounters(
        integrity: Float,
        trust: Float,
        refusals: Int,
        recoveries: Int,
        formalStepN: Int,
        sharedSeq: Int
    ) {
        context.ariaDataStore.edit { prefs ->
            prefs[Keys.STAKES_INTEGRITY] = integrity
            prefs[Keys.STAKES_TRUST] = trust
            prefs[Keys.REFUSALS] = refusals
            prefs[Keys.RECOVERIES] = recoveries
            prefs[Keys.FORMAL_STEP_N] = formalStepN
            prefs[Keys.SHARED_SEQ] = sharedSeq
        }
    }
}
