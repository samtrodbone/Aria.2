package com.example.sensors

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SpeechStatus(
    val isAvailable: Boolean = true,
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val rmsDb: Float = 0f,
    val lastError: String? = null
)

/**
 * Wraps Android SpeechRecognizer on the main looper for continuous at-will listening.
 * Automatically yields when TTS is speaking to prevent acoustic feedback loops.
 */
class ContinuousSpeechManager(
    context: Context,
    private val onFinalUtterance: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var desiredContinuous: Boolean = false
    private var pausedForTts: Boolean = false
    private var isSessionActive: Boolean = false
    private var currentLocaleTag: String? = null

    private val _status = MutableStateFlow(
        SpeechStatus(isAvailable = isSpeechRecognitionAvailable(appContext))
    )
    val status: StateFlow<SpeechStatus> = _status.asStateFlow()

    private val restartRunnable = Runnable {
        if (desiredContinuous && !pausedForTts && !isSessionActive) {
            startListeningInternal()
        }
    }

    fun setContinuousEnabled(enabled: Boolean, localeTag: String? = currentLocaleTag) {
        val resolvedLocale = localeTag?.takeIf { it.isNotBlank() } ?: Locale.getDefault().toLanguageTag()
        mainHandler.post {
            val wasEnabled = desiredContinuous
            val localeChanged = currentLocaleTag != null && currentLocaleTag != resolvedLocale
            currentLocaleTag = resolvedLocale
            desiredContinuous = enabled
            if (enabled) {
                if (!pausedForTts) {
                    // Do NOT interrupt an active listening session when unrelated DataStore prefs emit.
                    if (!wasEnabled || localeChanged || (!isSessionActive && !hasScheduledRestart())) {
                        if (localeChanged && isSessionActive) {
                            stopListeningInternal()
                        }
                        if (!isSessionActive) {
                            startListeningInternal()
                        }
                    }
                }
            } else {
                mainHandler.removeCallbacks(restartRunnable)
                if (wasEnabled || isSessionActive) {
                    stopListeningInternal()
                }
            }
        }
    }

    fun restartListeningNow() {
        mainHandler.post {
            desiredContinuous = true
            pausedForTts = false
            mainHandler.removeCallbacks(restartRunnable)
            if (isSessionActive) {
                stopListeningInternal()
            }
            mainHandler.postDelayed(restartRunnable, 120L)
        }
    }

    fun setPausedForTts(paused: Boolean) {
        mainHandler.post {
            if (pausedForTts == paused) return@post
            pausedForTts = paused
            if (paused) {
                mainHandler.removeCallbacks(restartRunnable)
                stopListeningInternal()
            } else if (desiredContinuous) {
                scheduleRestart(800L)
            }
        }
    }

    private fun hasScheduledRestart(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            mainHandler.hasCallbacks(restartRunnable)
        } else {
            false
        }
    }

    private fun isSpeechRecognitionAvailable(ctx: Context): Boolean {
        val standard = SpeechRecognizer.isRecognitionAvailable(ctx)
        val onDevice = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        } else {
            false
        }
        return standard || onDevice
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (!isSpeechRecognitionAvailable(appContext)) {
            _status.value = _status.value.copy(
                isAvailable = false,
                isListening = false,
                lastError = "Speech recognition service unavailable on this device. Tap voice prompt or type below."
            )
            return null
        }
        if (recognizer == null) {
            recognizer = if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else {
                null
            }?.apply {
                setRecognitionListener(listener)
            }
        }
        return recognizer
    }

    private fun recreateRecognizer() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        isSessionActive = false
    }

    private fun startListeningInternal() {
        val sr = ensureRecognizer() ?: return
        if (isSessionActive) return
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    currentLocaleTag ?: Locale.getDefault().toLanguageTag()
                )
            }
            isSessionActive = true
            sr.startListening(intent)
            _status.value = _status.value.copy(isAvailable = true, isListening = true, lastError = null)
        } catch (e: Exception) {
            isSessionActive = false
            _status.value = _status.value.copy(
                isListening = false,
                lastError = e.localizedMessage ?: "Failed to start microphone listener."
            )
        }
    }

    private fun stopListeningInternal() {
        isSessionActive = false
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
        } catch (_: Exception) {
        }
        _status.value = _status.value.copy(isListening = false, partialTranscript = "", rmsDb = 0f)
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (desiredContinuous && !pausedForTts) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isSessionActive = true
            _status.value = _status.value.copy(isAvailable = true, isListening = true, lastError = null)
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _status.value = _status.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _status.value = _status.value.copy(isListening = false)
        }

        override fun onError(error: Int) {
            isSessionActive = false
            val isSoftTimeout = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            val isServerDisconnected = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
            val needsRecreate = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                isServerDisconnected
            val msg = when {
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                error == SpeechRecognizer.ERROR_AUDIO -> "Audio recording error — check emulator/device mic input."
                error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Speech recognition network unavailable."
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer resetting…"
                error == SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error — resetting."
                error == SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
                isServerDisconnected -> "Speech service disconnected — reconnecting."
                error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Selected spoken language unavailable."
                else -> if (isSoftTimeout) null else "Speech recognition error ($error)."
            }
            _status.value = _status.value.copy(
                isListening = false,
                lastError = if (isSoftTimeout) null else msg
            )
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                desiredContinuous = false
                return
            }
            if (needsRecreate) {
                recreateRecognizer()
            }
            if (desiredContinuous && !pausedForTts) {
                scheduleRestart(if (isSoftTimeout) 250L else 1_200L)
            }
        }

        override fun onResults(results: Bundle?) {
            isSessionActive = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            _status.value = _status.value.copy(partialTranscript = "", isListening = false)
            if (text.isNotBlank()) {
                onFinalUtterance(text)
            }
            if (desiredContinuous && !pausedForTts) {
                scheduleRestart(300L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotBlank()) {
                _status.value = _status.value.copy(partialTranscript = partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun release() {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post {
            isSessionActive = false
            try {
                recognizer?.destroy()
            } catch (_: Exception) {
            }
            recognizer = null
        }
    }
}
