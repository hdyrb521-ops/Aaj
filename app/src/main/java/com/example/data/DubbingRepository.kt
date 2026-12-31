package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voice_studio_prefs"
)

class DubbingRepository(
    context: Context,
    private val dao: DubbingDao
) {
    private val dataStore = context.applicationContext.studioDataStore

    private object Keys {
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("pitch")
        val DUCK_BACKGROUND = booleanPreferencesKey("duck_background_audio")
        val MUTE_DUBBING = booleanPreferencesKey("mute_dubbing_voice")
        val SHOW_CAPTIONS = booleanPreferencesKey("show_floating_captions")
        val CAPTION_FONT_SCALE = floatPreferencesKey("caption_font_scale")
        val CAPTION_OPACITY = floatPreferencesKey("caption_opacity")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_history")
    }

    val voiceSettings: Flow<VoiceSettings> = dataStore.data.map { prefs ->
        VoiceSettings(
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.7f, 1.6f),
            pitch = (prefs[Keys.PITCH] ?: 1.0f).coerceIn(0.7f, 1.4f),
            duckBackgroundAudio = prefs[Keys.DUCK_BACKGROUND] ?: true,
            muteDubbingVoice = prefs[Keys.MUTE_DUBBING] ?: false,
            showFloatingCaptions = prefs[Keys.SHOW_CAPTIONS] ?: true,
            captionFontScale = (prefs[Keys.CAPTION_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.4f),
            captionOpacity = (prefs[Keys.CAPTION_OPACITY] ?: 0.88f).coerceIn(0.45f, 1.0f),
            autoSaveHistory = prefs[Keys.AUTO_SAVE] ?: true
        )
    }

    val sessionsWithSegments: Flow<List<SessionWithSegments>> = dao.observeSessionsWithSegments()

    suspend fun updateVoiceSettings(transform: (VoiceSettings) -> VoiceSettings) {
        dataStore.edit { prefs ->
            val current = VoiceSettings(
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                pitch = prefs[Keys.PITCH] ?: 1.0f,
                duckBackgroundAudio = prefs[Keys.DUCK_BACKGROUND] ?: true,
                muteDubbingVoice = prefs[Keys.MUTE_DUBBING] ?: false,
                showFloatingCaptions = prefs[Keys.SHOW_CAPTIONS] ?: true,
                captionFontScale = prefs[Keys.CAPTION_FONT_SCALE] ?: 1.0f,
                captionOpacity = prefs[Keys.CAPTION_OPACITY] ?: 0.88f,
                autoSaveHistory = prefs[Keys.AUTO_SAVE] ?: true
            )
            val updated = transform(current)
            prefs[Keys.SPEECH_RATE] = updated.speechRate.coerceIn(0.7f, 1.6f)
            prefs[Keys.PITCH] = updated.pitch.coerceIn(0.7f, 1.4f)
            prefs[Keys.DUCK_BACKGROUND] = updated.duckBackgroundAudio
            prefs[Keys.MUTE_DUBBING] = updated.muteDubbingVoice
            prefs[Keys.SHOW_CAPTIONS] = updated.showFloatingCaptions
            prefs[Keys.CAPTION_FONT_SCALE] = updated.captionFontScale.coerceIn(0.85f, 1.4f)
            prefs[Keys.CAPTION_OPACITY] = updated.captionOpacity.coerceIn(0.45f, 1.0f)
            prefs[Keys.AUTO_SAVE] = updated.autoSaveHistory
        }
    }

    suspend fun createSession(
        title: String,
        sourceType: DubbingSourceType,
        languageCode: String = "AUTO",
        languageName: String = "Detecting"
    ): Long {
        return dao.insertSession(
            DubbingSessionEntity(
                title = title,
                sourceType = sourceType.name,
                primaryLanguageCode = languageCode,
                primaryLanguageName = languageName,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun appendSegment(
        sessionId: Long,
        timestampMs: Long,
        timestampLabel: String,
        langCode: String,
        langName: String,
        originalText: String,
        hindiText: String
    ) {
        dao.insertSegment(
            TranscriptSegmentEntity(
                sessionId = sessionId,
                timestampMs = timestampMs,
                timestampLabel = timestampLabel,
                detectedLanguageCode = langCode,
                detectedLanguageName = langName,
                originalText = originalText,
                hindiText = hindiText
            )
        )
    }

    suspend fun updateSessionSummary(
        sessionId: Long,
        durationMs: Long,
        segmentCount: Int,
        langCode: String,
        langName: String
    ) {
        dao.updateSessionSummary(
            sessionId = sessionId,
            durationMs = durationMs,
            segmentCount = segmentCount,
            langCode = langCode.ifBlank { "AUTO" },
            langName = langName.ifBlank { "Auto" }
        )
    }

    suspend fun saveClipSession(result: ClipTranslationResult): Long {
        val lastTimestamp = result.segments.maxOfOrNull { it.timestampMs } ?: 0L
        val sessionId = dao.insertSession(
            DubbingSessionEntity(
                title = result.title.ifBlank { "Translated Clip" },
                sourceType = DubbingSourceType.CLIP.name,
                primaryLanguageCode = result.detectedLanguageCode.ifBlank { "AUTO" },
                primaryLanguageName = result.detectedLanguageName.ifBlank { "Auto" },
                createdAtMs = System.currentTimeMillis(),
                durationMs = lastTimestamp,
                segmentCount = result.segments.size
            )
        )
        val entities = result.segments.map { seg ->
            TranscriptSegmentEntity(
                sessionId = sessionId,
                timestampMs = seg.timestampMs,
                timestampLabel = seg.timestampLabel,
                detectedLanguageCode = seg.detectedLanguageCode.ifBlank { result.detectedLanguageCode },
                detectedLanguageName = seg.detectedLanguageName.ifBlank { result.detectedLanguageName },
                originalText = seg.originalText,
                hindiText = seg.hindiText
            )
        }
        dao.insertSegments(entities)
        return sessionId
    }

    suspend fun deleteSession(sessionId: Long) {
        dao.deleteSession(sessionId)
    }

    suspend fun clearAllSessions() {
        dao.clearAllSessions()
    }
}
