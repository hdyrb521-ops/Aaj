package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.VoiceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "HindiDubbingEngine"

class HindiDubbingEngine(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _hindiVoiceAvailable = MutableStateFlow(true)
    val hindiVoiceAvailable: StateFlow<Boolean> = _hindiVoiceAvailable.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var tts: TextToSpeech? = null
    private var currentSettings: VoiceSettings = VoiceSettings()
    private var activeFocusRequest: AudioFocusRequest? = null
    private var onSpeakingStateChanged: ((Boolean) -> Unit)? = null
    private var onUtteranceComplete: ((String) -> Unit)? = null

    private val audioAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val hindiLocale = Locale.forLanguageTag("hi-IN")
                    val langResult = tts?.setLanguage(hindiLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    val supported = langResult != TextToSpeech.LANG_MISSING_DATA &&
                        langResult != TextToSpeech.LANG_NOT_SUPPORTED
                    _hindiVoiceAvailable.value = supported
                    if (!supported) {
                        Log.w(TAG, "Hindi (hi-IN) TTS voice data missing or not supported: $langResult")
                    }
                    tts?.setAudioAttributes(audioAttrs)
                    applySettings(currentSettings)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                            onSpeakingStateChanged?.invoke(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            abandonAudioFocus()
                            onSpeakingStateChanged?.invoke(false)
                            if (utteranceId != null) {
                                onUtteranceComplete?.invoke(utteranceId)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            abandonAudioFocus()
                            onSpeakingStateChanged?.invoke(false)
                            if (utteranceId != null) {
                                onUtteranceComplete?.invoke(utteranceId)
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            Log.w(TAG, "TTS error code=$errorCode utterance=$utteranceId")
                            _isSpeaking.value = false
                            abandonAudioFocus()
                            onSpeakingStateChanged?.invoke(false)
                            if (utteranceId != null) {
                                onUtteranceComplete?.invoke(utteranceId)
                            }
                        }
                    })
                    _isReady.value = true
                } else {
                    Log.e(TAG, "TextToSpeech initialization failed with status=$status")
                    _isReady.value = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize TextToSpeech", e)
            _isReady.value = false
        }
    }

    fun setCallbacks(
        onSpeakingChanged: ((Boolean) -> Unit)? = null,
        onCompleted: ((String) -> Unit)? = null
    ) {
        onSpeakingStateChanged = onSpeakingChanged
        onUtteranceComplete = onCompleted
    }

    fun applySettings(settings: VoiceSettings) {
        currentSettings = settings
        tts?.setSpeechRate(settings.speechRate.coerceIn(0.7f, 1.6f))
        tts?.setPitch(settings.pitch.coerceIn(0.7f, 1.4f))
    }

    fun speak(
        text: String,
        flushQueue: Boolean = false,
        utteranceId: String = UUID.randomUUID().toString(),
        ignoreMute: Boolean = false
    ): Boolean {
        val cleanText = text.trim()
        if (cleanText.isEmpty() || (!_isReady.value)) return false
        if (currentSettings.muteDubbingVoice && !ignoreMute) return false

        if (currentSettings.duckBackgroundAudio) {
            requestDuckingFocus()
        }

        val queueMode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val result = tts?.speak(cleanText, queueMode, null, utteranceId) ?: TextToSpeech.ERROR
        if (result == TextToSpeech.ERROR) {
            abandonAudioFocus()
            return false
        }
        return true
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        } finally {
            _isSpeaking.value = false
            abandonAudioFocus()
            onSpeakingStateChanged?.invoke(false)
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        }
        tts = null
        _isReady.value = false
    }

    @Suppress("DEPRECATION")
    private fun requestDuckingFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(audioAttrs)
                    .setOnAudioFocusChangeListener { }
                    .build()
                activeFocusRequest = request
                audioManager.requestAudioFocus(request)
            } else {
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to request audio ducking focus", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                audioManager.abandonAudioFocus(null)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to abandon audio focus", e)
        }
    }
}
