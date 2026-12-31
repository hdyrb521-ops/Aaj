package com.example.ai

import android.util.Log
import com.example.data.ClipTranslationResult
import com.example.data.LiveTranslationResult
import com.example.data.TranslatedSegmentDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiHindiTranslator"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val LIVE_SYSTEM_PROMPT =
    """You are a real-time dubbing interpreter. Listen to the provided audio chunk, automatically detect the spoken language, transcribe what was spoken, and translate it into natural, conversational, everyday Hindi in Devanagari script suitable for voice-over dubbing. Preserve speaker tone and proper nouns. If there is no intelligible human speech (only silence, noise, or background music), set hasSpeech to false and leave text fields empty. Keep Hindi phrasing concise so it fits naturally while spoken aloud."""

private const val CLIP_SYSTEM_PROMPT =
    """You are a professional Hindi dubbing script translator. Analyze the provided audio or video clip, automatically detect the spoken language, and break all spoken dialogue into chronological segments. For each segment provide an accurate timestamp label (MM:SS), approximate timestamp in milliseconds, original transcript, and natural spoken Hindi translation in Devanagari script suitable for voice-over dubbing. Also include a short Hindi summary of the clip."""

class GeminiHindiTranslator {

    private val liveSchema = Schema.obj(
        properties = mapOf(
            "hasSpeech" to Schema.boolean(description = "True if intelligible speech is heard"),
            "detectedLanguageCode" to Schema.string(description = "Short ISO code like EN, JA, ES, KO, FR, HI"),
            "detectedLanguageName" to Schema.string(description = "Readable language name like English or Japanese"),
            "originalText" to Schema.string(description = "Exact transcription in the spoken language"),
            "hindiText" to Schema.string(description = "Natural conversational Hindi translation in Devanagari script")
        )
    )

    private val clipSegmentSchema = Schema.obj(
        properties = mapOf(
            "timestampLabel" to Schema.string(description = "Start time formatted as MM:SS"),
            "timestampMs" to Schema.integer(description = "Approximate start time in milliseconds"),
            "detectedLanguageCode" to Schema.string(description = "Short ISO code of spoken language"),
            "detectedLanguageName" to Schema.string(description = "Readable spoken language name"),
            "originalText" to Schema.string(description = "Original transcript for this segment"),
            "hindiText" to Schema.string(description = "Natural spoken Hindi translation in Devanagari")
        )
    )

    private val clipSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguageCode" to Schema.string(description = "Primary ISO code of spoken language"),
            "detectedLanguageName" to Schema.string(description = "Primary spoken language name"),
            "summaryHindi" to Schema.string(description = "Short 1-2 sentence Hindi summary of the clip"),
            "segments" to Schema.array(
                items = clipSegmentSchema,
                description = "Chronological translated dialogue segments"
            )
        )
    )

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        systemInstructionText: String,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemInstructionText) }
    )

    private val livePrimary by lazy {
        buildModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            schema = liveSchema,
            systemInstructionText = LIVE_SYSTEM_PROMPT,
            maxTokens = 2048
        )
    }

    private val liveFallback by lazy {
        buildModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            schema = liveSchema,
            systemInstructionText = LIVE_SYSTEM_PROMPT,
            maxTokens = 2048
        )
    }

    private val clipPrimary by lazy {
        buildModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            schema = clipSchema,
            systemInstructionText = CLIP_SYSTEM_PROMPT,
            maxTokens = 8192
        )
    }

    private val clipFallback by lazy {
        buildModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            schema = clipSchema,
            systemInstructionText = CLIP_SYSTEM_PROMPT,
            maxTokens = 8192
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun translateLiveChunk(
        wavBytes: ByteArray,
        mimeType: String = "audio/wav"
    ): LiveTranslationResult {
        val requestContent = content {
            inlineData(wavBytes, mimeType)
            text("Auto-detect the spoken language and translate this live audio chunk into concise conversational Hindi.")
        }

        val jsonText = runWithFallback(livePrimary, liveFallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Translation returned an empty response.")
        }

        val json = JSONObject(jsonText)
        return LiveTranslationResult(
            hasSpeech = json.optBoolean("hasSpeech", false),
            detectedLanguageCode = json.optString("detectedLanguageCode", "AUTO").uppercase(),
            detectedLanguageName = json.optString("detectedLanguageName", "Auto"),
            originalText = json.optString("originalText", "").trim(),
            hindiText = json.optString("hindiText", "").trim()
        )
    }

    suspend fun translateMediaClip(
        title: String,
        mediaBytes: ByteArray,
        mimeType: String,
        onStatusUpdate: (String) -> Unit = {}
    ): ClipTranslationResult {
        val requestContent = content {
            inlineData(mediaBytes, mimeType)
            text("Create a timestamped Hindi dubbing script with auto-detected spoken language for this media clip.")
        }

        val jsonText = runWithFallback(clipPrimary, clipFallback) { model ->
            onStatusUpdate("Analyzing audio & translating to Hindi…")
            val buffer = StringBuilder()
            var receivedChars = 0
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    receivedChars += delta.length
                    onStatusUpdate("Building Hindi script… ($receivedChars chars)")
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Clip translation returned an empty response.")
        }

        val json = JSONObject(jsonText)
        val primaryCode = json.optString("detectedLanguageCode", "AUTO").uppercase()
        val primaryName = json.optString("detectedLanguageName", "Auto")
        val summaryHindi = json.optString("summaryHindi", "").trim()
        val segmentsJson = json.optJSONArray("segments")
        val segments = buildList {
            if (segmentsJson != null) {
                for (i in 0 until segmentsJson.length()) {
                    val obj = segmentsJson.optJSONObject(i) ?: continue
                    val orig = obj.optString("originalText", "").trim()
                    val hindi = obj.optString("hindiText", "").trim()
                    if (orig.isNotEmpty() || hindi.isNotEmpty()) {
                        add(
                            TranslatedSegmentDraft(
                                timestampLabel = obj.optString("timestampLabel", "00:00"),
                                timestampMs = obj.optLong("timestampMs", 0L),
                                detectedLanguageCode = obj.optString("detectedLanguageCode", primaryCode).uppercase(),
                                detectedLanguageName = obj.optString("detectedLanguageName", primaryName),
                                originalText = orig,
                                hindiText = hindi
                            )
                        )
                    }
                }
            }
        }

        if (segments.isEmpty()) {
            throw IllegalStateException("No spoken dialogue was detected in this clip.")
        }

        return ClipTranslationResult(
            title = title,
            detectedLanguageCode = primaryCode,
            detectedLanguageName = primaryName,
            summaryHindi = summaryHindi,
            segments = segments
        )
    }
}
