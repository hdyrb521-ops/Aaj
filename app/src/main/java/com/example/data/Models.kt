package com.example.data

enum class DubbingSourceType(val label: String) {
    LIVE("Live"),
    CLIP("Clip")
}

enum class LiveStatus {
    IDLE,
    STARTING,
    LISTENING,
    TRANSLATING,
    SPEAKING,
    PAUSED,
    BLOCKED_OR_SILENT,
    ERROR
}

data class VoiceSettings(
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val duckBackgroundAudio: Boolean = true,
    val muteDubbingVoice: Boolean = false,
    val showFloatingCaptions: Boolean = true,
    val captionFontScale: Float = 1.0f,
    val captionOpacity: Float = 0.88f,
    val autoSaveHistory: Boolean = true
)

data class LiveSessionState(
    val status: LiveStatus = LiveStatus.IDLE,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val audioLevel: Float = 0f,
    val detectedLanguageCode: String = "",
    val detectedLanguageName: String = "",
    val latestOriginal: String = "",
    val latestHindi: String = "",
    val errorMessage: String? = null,
    val activeSessionId: Long? = null,
    val segmentCount: Int = 0,
    val sessionStartedAtMs: Long = 0L
)

data class TranslatedSegmentDraft(
    val timestampLabel: String,
    val timestampMs: Long,
    val detectedLanguageCode: String,
    val detectedLanguageName: String,
    val originalText: String,
    val hindiText: String
)

data class LiveTranslationResult(
    val hasSpeech: Boolean,
    val detectedLanguageCode: String,
    val detectedLanguageName: String,
    val originalText: String,
    val hindiText: String
)

data class ClipTranslationResult(
    val title: String,
    val detectedLanguageCode: String,
    val detectedLanguageName: String,
    val summaryHindi: String,
    val segments: List<TranslatedSegmentDraft>
)

data class PermissionStatus(
    val hasOverlay: Boolean = false,
    val hasRecordAudio: Boolean = false,
    val hasNotifications: Boolean = true
) {
    val allReady: Boolean
        get() = hasOverlay && hasRecordAudio && hasNotifications
}

object AppRoutes {
    const val LIVE = "live"
    const val CLIPS = "clips"
    const val VOICE = "voice"
    const val HISTORY = "history"
}
