package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.HindiDubbingEngine
import com.example.data.DubbingRepository
import com.example.data.LiveSessionState
import com.example.data.PermissionStatus
import com.example.data.SessionWithSegments
import com.example.data.VoiceSettings
import com.example.service.LiveSessionBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val repository: DubbingRepository,
    val dubbingEngine: HindiDubbingEngine
) : ViewModel() {

    val voiceSettings: StateFlow<VoiceSettings> = repository.voiceSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VoiceSettings())

    val liveState: StateFlow<LiveSessionState> = LiveSessionBus.state

    val hindiVoiceAvailable: StateFlow<Boolean> = dubbingEngine.hindiVoiceAvailable
    val isPreviewSpeaking: StateFlow<Boolean> = dubbingEngine.isSpeaking

    private val _permissions = MutableStateFlow(PermissionStatus())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    private val _selectedSessionId = MutableStateFlow<Long?>(null)
    val selectedSessionId: StateFlow<Long?> = _selectedSessionId.asStateFlow()

    val filteredHistory: StateFlow<List<SessionWithSegments>> = combine(
        repository.sessionsWithSegments,
        _historyQuery
    ) { sessions, rawQuery ->
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) {
            sessions
        } else {
            sessions.filter { item ->
                item.session.title.lowercase().contains(q) ||
                    item.session.primaryLanguageName.lowercase().contains(q) ||
                    item.session.primaryLanguageCode.lowercase().contains(q) ||
                    item.segments.any { seg ->
                        seg.hindiText.lowercase().contains(q) ||
                            seg.originalText.lowercase().contains(q)
                    }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.voiceSettings.collect { settings ->
                dubbingEngine.applySettings(settings)
            }
        }
    }

    fun refreshPermissions(context: Context) {
        val overlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        val audio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notif = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        _permissions.value = PermissionStatus(
            hasOverlay = overlay,
            hasRecordAudio = audio,
            hasNotifications = notif
        )
    }

    fun updateSettings(transform: (VoiceSettings) -> VoiceSettings) {
        viewModelScope.launch {
            repository.updateVoiceSettings(transform)
        }
    }

    fun previewHindiVoice(sampleText: String) {
        dubbingEngine.applySettings(voiceSettings.value)
        dubbingEngine.speak(sampleText, flushQueue = true, ignoreMute = true)
    }

    fun speakLine(text: String) {
        dubbingEngine.applySettings(voiceSettings.value)
        dubbingEngine.speak(text, flushQueue = true, ignoreMute = true)
    }

    fun stopSpeaking() {
        dubbingEngine.stop()
    }

    fun setHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun selectSession(sessionId: Long?) {
        _selectedSessionId.value = sessionId
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_selectedSessionId.value == sessionId) {
                _selectedSessionId.value = null
            }
            repository.deleteSession(sessionId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _selectedSessionId.value = null
            repository.clearAllSessions()
        }
    }

    fun dismissLiveError() {
        LiveSessionBus.update {
            if (it.isRunning) it.copy(errorMessage = null)
            else LiveSessionState()
        }
    }

    class Factory(
        private val repository: DubbingRepository,
        private val dubbingEngine: HindiDubbingEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, dubbingEngine) as T
        }
    }
}
