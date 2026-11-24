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

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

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
                    _isSpeaking.value = false
                    onSpeakingChanged(false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    onSpeakingChanged(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    onSpeakingChanged(false)
                }
            })
            pendingUtterance?.let { (text, lang, flush) ->
                pendingUtterance = null
                speak(text, lang, flush)
            }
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
        val mode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val rc = tts?.speak(clean, mode, null, UUID.randomUUID().toString())
        if (rc == TextToSpeech.ERROR) {
            _isSpeaking.value = false
            onSpeakingChanged(false)
        }
    }

    fun stop() {
        pendingUtterance = null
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

        fun languageToLocale(language: String): Locale = when (language.trim().lowercase()) {
            "english", "" -> Locale.US
            "spanish" -> Locale("es", "ES")
            "french" -> Locale.FRENCH
            "japanese" -> Locale.JAPANESE
            "german" -> Locale.GERMAN
            "mandarin", "chinese" -> Locale.SIMPLIFIED_CHINESE
            "korean" -> Locale.KOREAN
            "arabic" -> Locale("ar", "SA")
            "portuguese" -> Locale("pt", "BR")
            "italian" -> Locale.ITALIAN
            else -> Locale.US
        }
    }
}
