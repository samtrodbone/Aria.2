package com.example.sensors

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Manages ARIA's continuous spoken voice output via Android TextToSpeech,
 * switching language locales for live spoken translations and notifying listeners when speaking.
 */
class AriaVoiceManager(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit
) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var pendingUtterance: Triple<String, String, Boolean>? = null
    private val utteranceLock = Any()
    private val activeUtteranceIds = LinkedHashSet<String>()
    @Volatile
    private var lastSpeechFinishedAtMs: Long = 0L
    @Volatile
    private var activeSpeechExpectedEndAtMs: Long = 0L

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    fun isSpeakingOrCoolingDown(nowMs: Long = System.currentTimeMillis(), settleCooldownMs: Long = 2_800L): Boolean {
        if (_isSpeaking.value) return true
        val finishedAt = lastSpeechFinishedAtMs
        return finishedAt > 0L && (nowMs - finishedAt) in 0 until settleCooldownMs
    }

    fun msUntilSpeechClear(nowMs: Long = System.currentTimeMillis(), settleCooldownMs: Long = 2_800L): Long {
        if (_isSpeaking.value) {
            return (activeSpeechExpectedEndAtMs - nowMs).coerceAtLeast(1_500L) + settleCooldownMs
        }
        val finishedAt = lastSpeechFinishedAtMs
        if (finishedAt <= 0L) return 0L
        val elapsed = nowMs - finishedAt
        return (settleCooldownMs - elapsed).coerceAtLeast(0L)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true
            tts?.language = Locale.US
            tts?.setSpeechRate(1.02f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    onSpeakingChanged(true)
                }

                override fun onDone(utteranceId: String?) {
                    markUtteranceFinished(utteranceId)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    markUtteranceFinished(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    markUtteranceFinished(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    markUtteranceFinished(utteranceId)
                }
            })
            pendingUtterance?.let { (text, lang, flush) ->
                pendingUtterance = null
                speak(text, lang, flush)
            }
        }
    }

    private fun markUtteranceFinished(utteranceId: String?) {
        val remainingEmpty = synchronized(utteranceLock) {
            if (utteranceId != null) {
                activeUtteranceIds.remove(utteranceId)
            } else {
                activeUtteranceIds.clear()
            }
            activeUtteranceIds.isEmpty()
        }
        if (remainingEmpty) {
            lastSpeechFinishedAtMs = System.currentTimeMillis()
            activeSpeechExpectedEndAtMs = 0L
            _isSpeaking.value = false
            onSpeakingChanged(false)
        }
    }

    fun speak(text: String, targetLanguage: String = "English", flushQueue: Boolean = true) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!isReady) {
            pendingUtterance = Triple(clean, targetLanguage, flushQueue)
            return
        }
        val locale = languageToLocale(targetLanguage)
        val support = tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (support >= TextToSpeech.LANG_AVAILABLE) {
            tts?.language = locale
        } else {
            tts?.language = Locale.US
        }

        val maxChunk = runCatching { TextToSpeech.getMaxSpeechInputLength() }.getOrDefault(3800).coerceIn(1000, 3800) - 100
        val chunks = splitIntoSpokenChunks(clean, maxChunk)
        if (chunks.isEmpty()) return

        val chunkIds = chunks.map { UUID.randomUUID().toString() }
        synchronized(utteranceLock) {
            if (flushQueue) {
                activeUtteranceIds.clear()
            }
            activeUtteranceIds.addAll(chunkIds)
        }
        val now = System.currentTimeMillis()
        val estMs = estimateSpokenDurationMs(clean)
        activeSpeechExpectedEndAtMs = if (flushQueue) now + estMs else maxOf(activeSpeechExpectedEndAtMs, now) + estMs
        _isSpeaking.value = true
        onSpeakingChanged(true)

        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0 && flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val id = chunkIds[index]
            val rc = tts?.speak(chunk, mode, null, id)
            if (rc == TextToSpeech.ERROR) {
                markUtteranceFinished(id)
            }
        }
    }

    private fun splitIntoSpokenChunks(text: String, maxChunkSize: Int): List<String> {
        if (text.length <= maxChunkSize) return listOf(text)
        val chunks = mutableListOf<String>()
        val sentences = text.split(Regex("(?<=[.!?\\n])\\s+"))
        var current = StringBuilder()
        for (sentence in sentences) {
            if (current.length + sentence.length + 1 <= maxChunkSize) {
                if (current.isNotEmpty()) current.append(" ")
                current.append(sentence)
            } else {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current = StringBuilder()
                }
                if (sentence.length > maxChunkSize) {
                    val words = sentence.split(" ")
                    for (word in words) {
                        if (current.length + word.length + 1 <= maxChunkSize) {
                            if (current.isNotEmpty()) current.append(" ")
                            current.append(word)
                        } else {
                            if (current.isNotEmpty()) chunks.add(current.toString().trim())
                            current = StringBuilder(word)
                        }
                    }
                } else {
                    current.append(sentence)
                }
            }
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks.filter { it.isNotBlank() }
    }

    fun stop() {
        pendingUtterance = null
        synchronized(utteranceLock) {
            activeUtteranceIds.clear()
        }
        activeSpeechExpectedEndAtMs = 0L
        lastSpeechFinishedAtMs = System.currentTimeMillis()
        tts?.stop()
        _isSpeaking.value = false
        onSpeakingChanged(false)
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }

    companion object {
        val SUPPORTED_LANGUAGES = listOf(
            "English",
            "Spanish",
            "French",
            "Japanese",
            "German",
            "Mandarin",
            "Korean",
            "Arabic",
            "Portuguese",
            "Italian"
        )

        fun estimateSpokenDurationMs(text: String): Long {
            val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            return (words.coerceAtLeast(1) * 430L + 650L).coerceIn(1_400L, 18_000L)
        }

        fun languageToLocale(language: String): Locale = when (language.trim().lowercase()) {
            "english", "" -> Locale.US
            "spanish" -> Locale.forLanguageTag("es-ES")
            "french" -> Locale.FRENCH
            "japanese" -> Locale.JAPANESE
            "german" -> Locale.GERMAN
            "mandarin", "chinese" -> Locale.SIMPLIFIED_CHINESE
            "korean" -> Locale.KOREAN
            "arabic" -> Locale.forLanguageTag("ar-SA")
            "portuguese" -> Locale.forLanguageTag("pt-BR")
            "italian" -> Locale.ITALIAN
            else -> Locale.US
        }
    }
}
