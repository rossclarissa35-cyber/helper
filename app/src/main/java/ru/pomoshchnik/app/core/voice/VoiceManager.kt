package ru.pomoshchnik.app.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface VoiceState {
    data object Idle : VoiceState
    data object Listening : VoiceState
    data object Thinking : VoiceState
    data object Speaking : VoiceState
    data class Error(val message: String) : VoiceState
}

class VoiceManager(private val context: Context) {
    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<String>>(listOf("По умолчанию (RU)"))
    val availableVoices: StateFlow<List<String>> = _availableVoices.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var speechRate: Float = 1.0f

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val ruLocale = Locale("ru", "RU")
                tts?.language = ruLocale
                tts?.setSpeechRate(speechRate)
                val ruVoices = tts?.voices
                    ?.filter { it.locale.language == "ru" }
                    ?.map { it.name }
                    ?.sorted()
                    .orEmpty()
                if (ruVoices.isNotEmpty()) {
                    _availableVoices.value = listOf("По умолчанию (RU)") + ruVoices
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.value = VoiceState.Speaking
                    }

                    override fun onDone(utteranceId: String?) {
                        _state.value = VoiceState.Idle
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = VoiceState.Error("Не удалось озвучить ответ")
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _state.value = VoiceState.Error("Не удалось озвучить ответ")
                    }
                })
            }
        }
    }

    fun startListening(onResult: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = VoiceState.Error("Распознавание речи недоступно на устройстве")
            return
        }
        stopSpeaking()
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = VoiceState.Listening
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (text.isNullOrBlank()) {
                        _state.value = VoiceState.Error("Не удалось распознать речь")
                    } else {
                        _state.value = VoiceState.Thinking
                        onResult(text)
                    }
                }

                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет доступа к микрофону"
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Не удалось распознать речь"
                        else -> "Ошибка микрофона"
                    }
                    _state.value = VoiceState.Error(msg)
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        if (_state.value is VoiceState.Listening) {
            _state.value = VoiceState.Idle
        }
    }

    fun setThinking() {
        _state.value = VoiceState.Thinking
    }

    fun setIdle() {
        if (_state.value !is VoiceState.Speaking) {
            _state.value = VoiceState.Idle
        }
    }

    fun setError(message: String) {
        _state.value = VoiceState.Error(message)
    }

    fun speak(text: String) {
        tts?.setSpeechRate(speechRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "resp_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
        if (_state.value is VoiceState.Speaking) {
            _state.value = VoiceState.Idle
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(speechRate)
    }

    fun setVoice(voiceName: String) {
        if (voiceName == "По умолчанию (RU)") {
            tts?.language = Locale("ru", "RU")
            return
        }
        val selected = tts?.voices?.firstOrNull { it.name == voiceName }
        if (selected != null) {
            tts?.voice = selected
        }
    }

    fun release() {
        speechRecognizer?.destroy()
        tts?.shutdown()
    }
}
