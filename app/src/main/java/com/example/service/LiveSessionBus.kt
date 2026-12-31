package com.example.service

import com.example.data.LiveSessionState
import com.example.data.LiveStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object LiveSessionBus {
    private val _state = MutableStateFlow(LiveSessionState())
    val state: StateFlow<LiveSessionState> = _state.asStateFlow()

    fun update(transform: (LiveSessionState) -> LiveSessionState) {
        _state.update(transform)
    }

    fun resetToIdle(errorMessage: String? = null) {
        _state.value = LiveSessionState(
            status = if (errorMessage != null) LiveStatus.ERROR else LiveStatus.IDLE,
            isRunning = false,
            errorMessage = errorMessage
        )
    }
}
