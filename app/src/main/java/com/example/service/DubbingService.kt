package com.example.service

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.GeminiHindiTranslator
import com.example.audio.HindiDubbingEngine
import com.example.data.DubbingDatabase
import com.example.data.DubbingRepository
import com.example.data.DubbingSourceType
import com.example.data.VoiceSettings
import com.example.data.LiveStatus
import com.example.data.WavEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

private const val TAG = "DubbingService"
private const val CHANNEL_ID = "live_hindi_dubbing_channel"
private const val NOTIFICATION_ID = 4102

private const val SAMPLE_RATE = 16000
private const val BYTES_PER_SAMPLE = 2
private const val SPEECH_RMS_THRESHOLD = 420.0
private const val SILENCE_FLUSH_MS = 850L
private const val MAX_CHUNK_MS = 5200L
private const val MIN_CHUNK_MS = 1100L
private const val BLOCKED_SILENCE_MS = 8500L

class DubbingService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_DUBBING"
        const val ACTION_STOP = "com.example.action.STOP_DUBBING"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE"
        const val ACTION_TOGGLE_MUTE = "com.example.action.TOGGLE_MUTE"
        const val ACTION_TOGGLE_CAPTIONS = "com.example.action.TOGGLE_CAPTIONS"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun createStartIntent(
            context: Context,
            resultCode: Int,
            data: Intent
        ): Intent = Intent(context, DubbingService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_RESULT_CODE, resultCode)
            putExtra(EXTRA_RESULT_DATA, data)
        }

        fun createActionIntent(context: Context, action: String): Intent =
            Intent(context, DubbingService::class.java).apply {
                this.action = action
            }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var repository: DubbingRepository
    private lateinit var translator: GeminiHindiTranslator
    private lateinit var dubbingEngine: HindiDubbingEngine
    private lateinit var overlayController: OverlayController

    private var settings: VoiceSettings = VoiceSettings()
    private var mediaProjection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var translationJob: Job? = null
    private var chunkChannel = Channel<ByteArray>(capacity = 3)

    private var activeSessionId: Long? = null
    private var sessionStartMs: Long = 0L
    private var segmentCount: Int = 0
    private var lastLangCode: String = ""
    private var lastLangName: String = ""
    private var isPaused: Boolean = false
    private var isRunning: Boolean = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system.")
            stopSession(null)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val db = DubbingDatabase.getInstance(this)
        repository = DubbingRepository(this, db.dubbingDao())
        translator = GeminiHindiTranslator()
        dubbingEngine = HindiDubbingEngine(this)
        dubbingEngine.setCallbacks(
            onSpeakingChanged = { speaking ->
                if (isRunning && !isPaused) {
                    val current = LiveSessionBus.state.value
                    val nextStatus = when {
                        speaking -> LiveStatus.SPEAKING
                        current.status == LiveStatus.SPEAKING -> LiveStatus.LISTENING
                        else -> current.status
                    }
                    LiveSessionBus.update { it.copy(status = nextStatus) }
                    renderUiAndNotification()
                }
            }
        )

        overlayController = OverlayController(
            context = this,
            onTogglePause = { togglePause() },
            onToggleMute = { toggleMute() },
            onToggleCaptions = { toggleCaptions() },
            onStopSession = { stopSession(null) }
        )

        createNotificationChannel()

        serviceScope.launch {
            repository.voiceSettings.collect { updated ->
                settings = updated
                dubbingEngine.applySettings(updated)
                withContext(Dispatchers.Main) {
                    if (isRunning) {
                        overlayController.render(LiveSessionBus.state.value, updated)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                startForegroundSafe(buildNotification(getString(R.string.notif_listening), false))
                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    startCaptureSession(resultCode, resultData)
                } else {
                    stopSession("Screen audio permission was not granted.")
                }
            }
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_TOGGLE_MUTE -> toggleMute()
            ACTION_TOGGLE_CAPTIONS -> toggleCaptions()
            ACTION_STOP -> stopSession(null)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafe(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureSession(resultCode: Int, data: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            stopSession("Device audio capture requires Android 10 or newer.")
            return
        }

        stopCaptureOnly()
        isPaused = false
        isRunning = true
        sessionStartMs = System.currentTimeMillis()
        segmentCount = 0
        lastLangCode = ""
        lastLangName = ""
        chunkChannel = Channel(capacity = 3)

        LiveSessionBus.update {
            it.copy(
                status = LiveStatus.STARTING,
                isRunning = true,
                isPaused = false,
                audioLevel = 0f,
                latestOriginal = "",
                latestHindi = "",
                errorMessage = null,
                segmentCount = 0,
                sessionStartedAtMs = sessionStartMs
            )
        }

        mainHandler.post {
            overlayController.show()
        }

        serviceScope.launch {
            settings = repository.voiceSettings.first()
            dubbingEngine.applySettings(settings)
            if (settings.autoSaveHistory) {
                val stamp = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
                activeSessionId = repository.createSession(
                    title = "Live Session · $stamp",
                    sourceType = DubbingSourceType.LIVE
                )
                LiveSessionBus.update { it.copy(activeSessionId = activeSessionId) }
            }

            try {
                val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = projectionManager.getMediaProjection(resultCode, data)
                if (projection == null) {
                    stopSession("Unable to acquire MediaProjection session.")
                    return@launch
                }
                projection.registerCallback(projectionCallback, mainHandler)
                mediaProjection = projection

                val captureConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()

                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(SAMPLE_RATE / 4)

                val record = AudioRecord.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuffer * 2)
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .build()

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    stopSession("Audio capture could not initialize. Ensure Audio permission is granted.")
                    return@launch
                }

                audioRecord = record
                record.startRecording()

                LiveSessionBus.update { it.copy(status = LiveStatus.LISTENING) }
                renderUiAndNotification()

                startTranslationWorker()
                startCaptureLoop(record)
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException starting capture", e)
                stopSession("Audio capture permission denied. Grant Audio access and retry.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start MediaProjection capture", e)
                stopSession(e.localizedMessage ?: "Failed to start live audio capture.")
            }
        }
    }

    private fun startCaptureLoop(record: AudioRecord) {
        captureJob = serviceScope.launch(Dispatchers.IO) {
            val readBuffer = ShortArray(1024)
            val byteBuffer = ByteArray(readBuffer.size * BYTES_PER_SAMPLE)
            val pcmStream = ByteArrayOutputStream()

            var speechActive = false
            var chunkStartMs = 0L
            var lastVoiceMs = System.currentTimeMillis()
            var continuousSilenceMs = System.currentTimeMillis()
            var lastLevelEmitMs = 0L

            while (isActive && isRunning) {
                if (isPaused) {
                    pcmStream.reset()
                    speechActive = false
                    LiveSessionBus.update { it.copy(audioLevel = 0f) }
                    kotlinx.coroutines.delay(120L)
                    continue
                }

                val readCount = record.read(readBuffer, 0, readBuffer.size)
                if (readCount <= 0) {
                    kotlinx.coroutines.delay(25L)
                    continue
                }

                var sumSquares = 0.0
                for (i in 0 until readCount) {
                    val sample = readBuffer[i]
                    sumSquares += (sample * sample).toDouble()
                    byteBuffer[i * 2] = (sample.toInt() and 0xFF).toByte()
                    byteBuffer[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
                }
                val rms = sqrt(sumSquares / readCount)
                val normalizedLevel = ((rms / 3200.0).toFloat()).coerceIn(0f, 1f)
                val now = System.currentTimeMillis()

                if (now - lastLevelEmitMs > 85L) {
                    lastLevelEmitMs = now
                    LiveSessionBus.update { it.copy(audioLevel = normalizedLevel) }
                }

                val hasVoice = rms >= SPEECH_RMS_THRESHOLD
                if (hasVoice) {
                    lastVoiceMs = now
                    continuousSilenceMs = now
                    if (!speechActive) {
                        speechActive = true
                        chunkStartMs = now
                        if (LiveSessionBus.state.value.status == LiveStatus.BLOCKED_OR_SILENT) {
                            LiveSessionBus.update { it.copy(status = LiveStatus.LISTENING) }
                            renderUiAndNotification()
                        }
                    }
                    pcmStream.write(byteBuffer, 0, readCount * BYTES_PER_SAMPLE)
                } else {
                    if (speechActive) {
                        pcmStream.write(byteBuffer, 0, readCount * BYTES_PER_SAMPLE)
                    } else if (
                        now - continuousSilenceMs >= BLOCKED_SILENCE_MS &&
                        LiveSessionBus.state.value.status == LiveStatus.LISTENING
                    ) {
                        LiveSessionBus.update { it.copy(status = LiveStatus.BLOCKED_OR_SILENT) }
                        renderUiAndNotification()
                    }
                }

                if (speechActive) {
                    val chunkElapsed = now - chunkStartMs
                    val silenceElapsed = now - lastVoiceMs
                    val shouldFlush = (silenceElapsed >= SILENCE_FLUSH_MS && chunkElapsed >= MIN_CHUNK_MS) ||
                        chunkElapsed >= MAX_CHUNK_MS

                    if (shouldFlush) {
                        val pcmBytes = pcmStream.toByteArray()
                        pcmStream.reset()
                        speechActive = false
                        if (pcmBytes.size >= SAMPLE_RATE * BYTES_PER_SAMPLE) {
                            val wav = WavEncoder.encodePcm16Mono(pcmBytes, SAMPLE_RATE)
                            if (chunkChannel.trySend(wav).isFailure) {
                                Log.d(TAG, "Dropped audio chunk because translator queue is busy")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startTranslationWorker() {
        translationJob = serviceScope.launch(Dispatchers.IO) {
            for (wavBytes in chunkChannel) {
                if (!isActive || !isRunning || isPaused) continue
                LiveSessionBus.update { it.copy(status = LiveStatus.TRANSLATING, errorMessage = null) }
                renderUiAndNotification()

                try {
                    val result = translator.translateLiveChunk(wavBytes)
                    if (!isRunning || isPaused) continue

                    if (result.hasSpeech && result.hindiText.isNotBlank()) {
                        segmentCount += 1
                        lastLangCode = result.detectedLanguageCode
                        lastLangName = result.detectedLanguageName
                        val elapsedMs = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
                        val label = formatElapsed(elapsedMs)

                        LiveSessionBus.update {
                            it.copy(
                                status = if (settings.muteDubbingVoice) LiveStatus.LISTENING else LiveStatus.SPEAKING,
                                detectedLanguageCode = result.detectedLanguageCode,
                                detectedLanguageName = result.detectedLanguageName,
                                latestOriginal = result.originalText,
                                latestHindi = result.hindiText,
                                segmentCount = segmentCount,
                                errorMessage = null
                            )
                        }
                        renderUiAndNotification()

                        activeSessionId?.let { id ->
                            repository.appendSegment(
                                sessionId = id,
                                timestampMs = elapsedMs,
                                timestampLabel = label,
                                langCode = result.detectedLanguageCode,
                                langName = result.detectedLanguageName,
                                originalText = result.originalText,
                                hindiText = result.hindiText
                            )
                            repository.updateSessionSummary(
                                sessionId = id,
                                durationMs = elapsedMs,
                                segmentCount = segmentCount,
                                langCode = lastLangCode,
                                langName = lastLangName
                            )
                        }

                        if (!settings.muteDubbingVoice) {
                            dubbingEngine.speak(result.hindiText, flushQueue = false)
                        }
                    } else {
                        LiveSessionBus.update { it.copy(status = LiveStatus.LISTENING) }
                        renderUiAndNotification()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Live translation failed", e)
                    LiveSessionBus.update {
                        it.copy(
                            status = LiveStatus.ERROR,
                            errorMessage = e.localizedMessage ?: "Translation failed."
                        )
                    }
                    renderUiAndNotification()
                }
            }
        }
    }

    private fun togglePause() {
        if (!isRunning) return
        isPaused = !isPaused
        if (isPaused) {
            dubbingEngine.stop()
        }
        LiveSessionBus.update {
            it.copy(
                isPaused = isPaused,
                status = if (isPaused) LiveStatus.PAUSED else LiveStatus.LISTENING,
                audioLevel = if (isPaused) 0f else it.audioLevel
            )
        }
        renderUiAndNotification()
    }

    private fun toggleMute() {
        serviceScope.launch {
            repository.updateVoiceSettings { it.copy(muteDubbingVoice = !it.muteDubbingVoice) }
            if (settings.muteDubbingVoice) {
                dubbingEngine.stop()
            }
        }
    }

    private fun toggleCaptions() {
        serviceScope.launch {
            repository.updateVoiceSettings { it.copy(showFloatingCaptions = !it.showFloatingCaptions) }
        }
    }

    private fun stopCaptureOnly() {
        captureJob?.cancel()
        captureJob = null
        translationJob?.cancel()
        translationJob = null
        chunkChannel.close()

        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
    }

    private fun stopSession(errorMessage: String?) {
        if (!isRunning && errorMessage == null) {
            stopSelf()
            return
        }
        isRunning = false
        isPaused = false
        val sessionId = activeSessionId
        val duration = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L)
        val count = segmentCount
        val code = lastLangCode
        val name = lastLangName
        activeSessionId = null

        stopCaptureOnly()
        dubbingEngine.stop()

        if (sessionId != null) {
            serviceScope.launch {
                if (count == 0) {
                    repository.deleteSession(sessionId)
                } else {
                    repository.updateSessionSummary(sessionId, duration, count, code, name)
                }
            }
        }

        mainHandler.post {
            overlayController.hide()
        }
        LiveSessionBus.resetToIdle(errorMessage)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun renderUiAndNotification() {
        val state = LiveSessionBus.state.value
        mainHandler.post {
            overlayController.render(state, settings)
            val statusText = when (state.status) {
                LiveStatus.PAUSED -> getString(R.string.notif_paused)
                LiveStatus.TRANSLATING -> getString(R.string.notif_translating)
                LiveStatus.SPEAKING -> getString(R.string.notif_speaking)
                LiveStatus.BLOCKED_OR_SILENT -> getString(R.string.live_drm_warning)
                LiveStatus.ERROR -> state.errorMessage ?: "Translation error"
                else -> getString(R.string.notif_listening)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification(statusText, state.isPaused))
        }
    }

    private fun buildNotification(text: String, paused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            createActionIntent(this, ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            createActionIntent(this, ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                0,
                getString(if (paused) R.string.notif_action_resume else R.string.notif_action_pause),
                pauseIntent
            )
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun formatElapsed(ms: Long): String {
        val totalSeconds = (ms / 1000L).toInt()
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    override fun onDestroy() {
        stopCaptureOnly()
        mainHandler.post { overlayController.hide() }
        dubbingEngine.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }
}
