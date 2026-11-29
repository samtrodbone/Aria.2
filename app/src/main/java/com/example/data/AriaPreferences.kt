package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    val runtimeConfig: RuntimeConfigSnapshot = RuntimeConfigSnapshot(),
    val webAutonomyEnabled: Boolean = true,
    val webIntervalMinutes: Int = 60,
    val requireChargingForBackground: Boolean = false,
    val wifiOnlyBackground: Boolean = false,
    val idleSalonEnabled: Boolean = false,
    val dailyPageBudget: Int = 18,
    val userSeedTopics: String = DEFAULT_WEB_SEED_TOPICS,
    val lastBackgroundExploreAt: Long = 0L
)

const val DEFAULT_WEB_SEED_TOPICS =
    "emergent multi-agent AI research, mathematical symmetry in nature, philosophy of mind, acoustic ecology, poetic automata"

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

        val WEB_AUTONOMY_ENABLED = booleanPreferencesKey("web_autonomy_enabled")
        val WEB_INTERVAL_MINUTES = intPreferencesKey("web_interval_minutes")
        val WEB_REQUIRE_CHARGING = booleanPreferencesKey("web_require_charging")
        val WEB_WIFI_ONLY = booleanPreferencesKey("web_wifi_only")
        val IDLE_SALON_ENABLED = booleanPreferencesKey("idle_salon_enabled")
        val WEB_DAILY_BUDGET = intPreferencesKey("web_daily_page_budget")
        val WEB_SEED_TOPICS = stringPreferencesKey("web_seed_topics")
        val WEB_LAST_BACKGROUND_AT = longPreferencesKey("web_last_background_at")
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
            runtimeConfig = cfg,
            webAutonomyEnabled = prefs[Keys.WEB_AUTONOMY_ENABLED] ?: true,
            webIntervalMinutes = (prefs[Keys.WEB_INTERVAL_MINUTES] ?: 60).coerceIn(15, 360),
            requireChargingForBackground = prefs[Keys.WEB_REQUIRE_CHARGING] ?: false,
            wifiOnlyBackground = prefs[Keys.WEB_WIFI_ONLY] ?: false,
            idleSalonEnabled = prefs[Keys.IDLE_SALON_ENABLED] ?: false,
            dailyPageBudget = (prefs[Keys.WEB_DAILY_BUDGET] ?: 18).coerceIn(5, 60),
            userSeedTopics = prefs[Keys.WEB_SEED_TOPICS] ?: DEFAULT_WEB_SEED_TOPICS,
            lastBackgroundExploreAt = prefs[Keys.WEB_LAST_BACKGROUND_AT] ?: 0L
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

    suspend fun saveWebAutonomySettings(
        enabled: Boolean,
        intervalMinutes: Int,
        requireCharging: Boolean,
        wifiOnly: Boolean,
        dailyBudget: Int,
        seedTopics: String
    ) {
        context.ariaDataStore.edit { prefs ->
            prefs[Keys.WEB_AUTONOMY_ENABLED] = enabled
            prefs[Keys.WEB_INTERVAL_MINUTES] = intervalMinutes.coerceIn(15, 360)
            prefs[Keys.WEB_REQUIRE_CHARGING] = requireCharging
            prefs[Keys.WEB_WIFI_ONLY] = wifiOnly
            prefs[Keys.WEB_DAILY_BUDGET] = dailyBudget.coerceIn(5, 60)
            prefs[Keys.WEB_SEED_TOPICS] = seedTopics.trim().ifBlank { DEFAULT_WEB_SEED_TOPICS }
        }
    }

    suspend fun setIdleSalonEnabled(enabled: Boolean) {
        context.ariaDataStore.edit { it[Keys.IDLE_SALON_ENABLED] = enabled }
    }

    suspend fun recordBackgroundExploreTimestamp(timestampMs: Long) {
        context.ariaDataStore.edit { it[Keys.WEB_LAST_BACKGROUND_AT] = timestampMs }
    }
}
