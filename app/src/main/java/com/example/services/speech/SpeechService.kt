package com.example.services.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

object SpeechPronunciationNormalizer {

    private val BRAND_AI_REGEX = Regex("\\b(?:raah\\s*saathi|raaha\\s*saathi|rahasathi|raahsathi)\\s*ai\\b", RegexOption.IGNORE_CASE)
    private val BRAND_ONLY_REGEX = Regex("\\b(?:raah\\s*saathi|raaha\\s*saathi|rahasathi|raahsathi)\\b", RegexOption.IGNORE_CASE)
    private val STANDALONE_AI_REGEX = Regex("\\bAI\\b")
    private val OSRM_REGEX = Regex("\\bOSRM\\b", RegexOption.IGNORE_CASE)
    private val GPS_REGEX = Regex("\\bGPS\\b")
    private val SOS_REGEX = Regex("\\bSOS\\b")
    private val ATM_REGEX = Regex("\\bATMs?\\b")
    private val MARKDOWN_REGEX = Regex("[*_`#~]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    /**
     * Normalizes brand name and acronyms for clear, accurate Text-To-Speech pronunciation.
     * Ensures "RaahSaathi" is always spoken as "Raaha Saathi" (Hindi: "राहा साथी").
     */
    fun normalizeForSpeech(rawText: String, language: AppLanguage): String {
        var text = rawText.trim()
        if (text.isEmpty()) return ""

        text = MARKDOWN_REGEX.replace(text, "")
            .replace("•", ", ")
            .replace("—", ", ")
            .replace("–", ", ")

        if (language == AppLanguage.HINDI) {
            text = BRAND_AI_REGEX.replace(text, "राहा साथी ए आई")
            text = BRAND_ONLY_REGEX.replace(text, "राहा साथी")
            text = STANDALONE_AI_REGEX.replace(text, "ए आई")
            text = GPS_REGEX.replace(text, "जी पी एस")
            text = SOS_REGEX.replace(text, "एस ओ एस")
            text = ATM_REGEX.replace(text, "ए टी एम")
        } else {
            text = BRAND_AI_REGEX.replace(text, "Raaha Saathi A. I.")
            text = BRAND_ONLY_REGEX.replace(text, "Raaha Saathi")
            text = STANDALONE_AI_REGEX.replace(text, "A. I.")
            text = OSRM_REGEX.replace(text, "O. S. R. M.")
            text = GPS_REGEX.replace(text, "G. P. S.")
            text = SOS_REGEX.replace(text, "S. O. S.")
            text = ATM_REGEX.replace(text, "A. T. M.")
        }

        return MULTI_SPACE_REGEX.replace(text, " ")
            .replace(Regex("\\.{2,}"), ".")
            .trim()
    }
}

class SpeechEngine(private val context: Context) {

    companion object {
        private const val TAG = "SpeechEngine"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady = false
    private var currentLanguage = AppLanguage.ENGLISH
    private var speechRate = 1.0f
    private var speechVolume = 1.0f
    private var lastSpokenText: String = ""
    private var lastAnnouncementKey: String = ""
    private var lastAnnouncementTimeMs: Long = 0L
    private var pendingSpeech: Pair<String, Boolean>? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                    }
                })
                applyLanguage(currentLanguage)
                tts?.setSpeechRate(speechRate)
                val queued = pendingSpeech
                pendingSpeech = null
                if (queued != null) {
                    speakNow(queued.first, queued.second)
                }
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    fun configure(language: AppLanguage, speed: Float, volume: Float) {
        currentLanguage = language
        speechRate = speed.coerceIn(0.6f, 1.8f)
        speechVolume = volume.coerceIn(0.2f, 1.0f)
        if (isReady) {
            applyLanguage(language)
            tts?.setSpeechRate(speechRate)
        }
    }

    private fun applyLanguage(language: AppLanguage) {
        val primaryLocale = when (language) {
            AppLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            AppLanguage.ENGLISH -> Locale.forLanguageTag("en-IN")
        }
        val result = tts?.setLanguage(primaryLocale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = if (language == AppLanguage.HINDI) Locale.forLanguageTag("en-IN") else Locale.US
            val fallbackRes = tts?.setLanguage(fallback)
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
        }
    }

    fun speak(text: String, flush: Boolean = true, dedupeKey: String? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        val now = System.currentTimeMillis()
        if (dedupeKey != null && dedupeKey == lastAnnouncementKey && now - lastAnnouncementTimeMs < 15_000L) {
            return
        }
        if (dedupeKey != null) {
            lastAnnouncementKey = dedupeKey
            lastAnnouncementTimeMs = now
        }
        lastSpokenText = clean

        val spokenText = SpeechPronunciationNormalizer.normalizeForSpeech(clean, currentLanguage)
        if (!isReady) {
            pendingSpeech = spokenText to flush
            return
        }
        speakNow(spokenText, flush)
    }

    private fun speakNow(spokenText: String, flush: Boolean) {
        mainHandler.post {
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, speechVolume)
            }
            val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(spokenText, queueMode, params, "raahasaathi_${System.currentTimeMillis()}")
        }
    }

    fun repeatLast(): Boolean {
        if (lastSpokenText.isBlank()) return false
        speak(lastSpokenText, flush = true)
        return true
    }

    fun getLastSpoken(): String = lastSpokenText

    fun stopSpeaking() {
        pendingSpeech = null
        _isSpeaking.value = false
        mainHandler.post {
            tts?.stop()
        }
    }

    fun shutdown() {
        pendingSpeech = null
        _isSpeaking.value = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

class VoiceInputController(private val context: Context) {

    companion object {
        private const val TAG = "VoiceInputController"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var lastPartialTranscript: String = ""
    private var deliveredFinalResult: Boolean = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: AppLanguage,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            startListeningOnMain(language, onResult, onError)
        }
    }

    private fun startListeningOnMain(
        language: AppLanguage,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isAvailable) {
            val msg = if (language == AppLanguage.HINDI) {
                "इस डिवाइस पर वॉइस पहचान उपलब्ध नहीं है। कृपया टाइप करके लिखें।"
            } else {
                "Voice recognition is not available on this device. Please use text input instead."
            }
            _errorMessage.value = msg
            onError(msg)
            return
        }

        destroyRecognizerOnMain()
        _errorMessage.value = null
        _partialTranscript.value = ""
        lastPartialTranscript = ""
        deliveredFinalResult = false

        val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (sr !== recognizer) return
                _isListening.value = true
                _errorMessage.value = null
            }

            override fun onBeginningOfSpeech() {
                if (sr !== recognizer) return
                _isListening.value = true
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (sr !== recognizer) return
                _isListening.value = false
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (sr !== recognizer) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    lastPartialTranscript = partial
                    _partialTranscript.value = partial
                }
            }

            override fun onResults(results: Bundle?) {
                if (sr !== recognizer || deliveredFinalResult) return
                deliveredFinalResult = true
                _isListening.value = false
                val matches = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.map { it.trim() }
                    ?.filter { it.isNotBlank() }
                    .orEmpty()

                val best = VoiceCommandParser.selectBestTranscript(matches)
                    .ifBlank { lastPartialTranscript }

                _partialTranscript.value = ""
                destroyRecognizerOnMain()

                if (best.isNotBlank()) {
                    onResult(best)
                } else {
                    val msg = if (language == AppLanguage.HINDI) {
                        "आवाज़ साफ़ सुनाई नहीं दी। कृपया फिर से बोलें।"
                    } else {
                        "No speech detected. Please tap and speak again."
                    }
                    _errorMessage.value = msg
                    onError(msg)
                }
            }

            override fun onError(error: Int) {
                if (sr !== recognizer || deliveredFinalResult) return
                _isListening.value = false

                // If Android reports timeout/no-match after already capturing usable partial speech,
                // recover gracefully instead of discarding what the user said.
                if ((error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                    lastPartialTranscript.isNotBlank()
                ) {
                    val recovered = lastPartialTranscript
                    deliveredFinalResult = true
                    _partialTranscript.value = ""
                    destroyRecognizerOnMain()
                    Log.i(TAG, "Recovered partial transcript on error=$error: '$recovered'")
                    onResult(recovered)
                    return
                }

                deliveredFinalResult = true
                _partialTranscript.value = ""
                destroyRecognizerOnMain()

                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        if (language == AppLanguage.HINDI) "आवाज़ सुनाई नहीं दी। फिर से प्रयास करें।"
                        else "Did not catch that. Please tap the microphone and speak clearly."
                    SpeechRecognizer.ERROR_AUDIO ->
                        if (language == AppLanguage.HINDI) "माइक्रोफ़ोन ऑडियो त्रुटि। कृपया फिर से प्रयास करें।"
                        else "Microphone audio error. Please pause any audio and tap again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission is required for voice commands."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        "Voice recognizer was busy. Please tap again now."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network unavailable for speech recognition. You can type your command below."
                    else -> "Voice input paused (code $error). Please tap to retry or type below."
                }
                _errorMessage.value = msg
                onError(msg)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val localeTag = if (language == AppLanguage.HINDI) "hi-IN" else "en-IN"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // Give pedestrians generous time to speak full sentences like
            // "I would like to go near by railway station" without cutting off mid-sentence
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }
        try {
            _isListening.value = true
            sr.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            destroyRecognizerOnMain()
            val msg = "Could not start microphone listening: ${e.localizedMessage ?: "unknown error"}"
            _errorMessage.value = msg
            onError(msg)
        }
    }

    fun stopListening() {
        mainHandler.post {
            _isListening.value = false
            _partialTranscript.value = ""
            destroyRecognizerOnMain()
        }
    }

    private fun destroyRecognizerOnMain() {
        val current = recognizer
        recognizer = null
        try {
            current?.cancel()
            current?.destroy()
        } catch (_: Exception) {
        }
    }
}
