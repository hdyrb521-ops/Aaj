package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiHindiTranslator
import com.example.audio.HindiDubbingEngine
import com.example.data.ClipTranslationResult
import com.example.data.DubbingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ClipTranslatorVM"
private const val MAX_INLINE_MEDIA_BYTES = 18 * 1024 * 1024L // Stay safely under Gemini 20 MB inline limit

sealed interface ClipUiState {
    data object Idle : ClipUiState
    data class Processing(val fileName: String, val statusText: String) : ClipUiState
    data class Ready(
        val result: ClipTranslationResult,
        val savedToHistory: Boolean,
        val activeSegmentIndex: Int? = null
    ) : ClipUiState
    data class Error(val message: String) : ClipUiState
}

class ClipTranslatorViewModel(
    private val translator: GeminiHindiTranslator,
    private val repository: DubbingRepository,
    private val dubbingEngine: HindiDubbingEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow<ClipUiState>(ClipUiState.Idle)
    val uiState: StateFlow<ClipUiState> = _uiState.asStateFlow()

    private var playingQueue = false

    fun translateUri(context: Context, uri: Uri, fallbackMime: String) {
        viewModelScope.launch {
            val fileInfo = withContext(Dispatchers.IO) { resolveDisplayNameAndSize(context, uri) }
            val fileName = fileInfo.first
            val reportedSize = fileInfo.second

            if (reportedSize > MAX_INLINE_MEDIA_BYTES) {
                val mb = reportedSize / (1024f * 1024f)
                _uiState.value = ClipUiState.Error(
                    String.format(
                        "This clip is %.1f MB. Please select a clip smaller than 18 MB for inline Gemini analysis.",
                        mb
                    )
                )
                return@launch
            }

            _uiState.value = ClipUiState.Processing(fileName, "Reading clip from device…")

            try {
                val mediaBytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes()
                    } ?: throw IllegalStateException("Could not open the selected file.")
                }

                if (mediaBytes.isEmpty()) {
                    _uiState.value = ClipUiState.Error("Selected file appears to be empty.")
                    return@launch
                }
                if (mediaBytes.size > MAX_INLINE_MEDIA_BYTES) {
                    _uiState.value = ClipUiState.Error(
                        "This clip exceeds the 18 MB inline analysis limit. Please trim it and try again."
                    )
                    return@launch
                }

                val mimeType = context.contentResolver.getType(uri) ?: fallbackMime
                val cleanTitle = fileName.substringBeforeLast('.').ifBlank { "Translated Clip" }

                val result = translator.translateMediaClip(
                    title = cleanTitle,
                    mediaBytes = mediaBytes,
                    mimeType = mimeType,
                    onStatusUpdate = { status ->
                        _uiState.value = ClipUiState.Processing(fileName, status)
                    }
                )

                repository.saveClipSession(result)
                _uiState.value = ClipUiState.Ready(
                    result = result,
                    savedToHistory = true,
                    activeSegmentIndex = null
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Clip translation timed out", e)
                _uiState.value = ClipUiState.Error("Translation timed out. Try a shorter clip and retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Clip translation failed", e)
                _uiState.value = ClipUiState.Error(e.localizedMessage ?: "Failed to translate this clip.")
            }
        }
    }

    fun playAllSegments() {
        val state = _uiState.value as? ClipUiState.Ready ?: return
        val segments = state.result.segments
        if (segments.isEmpty()) return

        stopPlayback()
        playingQueue = true
        playSegmentAt(0)
    }

    fun playSingleSegment(index: Int) {
        val state = _uiState.value as? ClipUiState.Ready ?: return
        val segment = state.result.segments.getOrNull(index) ?: return
        playingQueue = false
        _uiState.value = state.copy(activeSegmentIndex = index)
        dubbingEngine.setCallbacks(
            onCompleted = { id ->
                if (id == "clip_single_$index") {
                    val latest = _uiState.value as? ClipUiState.Ready ?: return@setCallbacks
                    _uiState.value = latest.copy(activeSegmentIndex = null)
                }
            }
        )
        dubbingEngine.speak(segment.hindiText, flushQueue = true, utteranceId = "clip_single_$index", ignoreMute = true)
    }

    private fun playSegmentAt(index: Int) {
        if (!playingQueue) return
        val state = _uiState.value as? ClipUiState.Ready ?: return
        val segment = state.result.segments.getOrNull(index)
        if (segment == null) {
            playingQueue = false
            _uiState.value = state.copy(activeSegmentIndex = null)
            return
        }
        _uiState.value = state.copy(activeSegmentIndex = index)
        val uttId = "clip_seq_$index"
        dubbingEngine.setCallbacks(
            onCompleted = { completedId ->
                if (completedId == uttId && playingQueue) {
                    playSegmentAt(index + 1)
                }
            }
        )
        val ok = dubbingEngine.speak(
            text = segment.hindiText,
            flushQueue = true,
            utteranceId = uttId,
            ignoreMute = true
        )
        if (!ok) {
            playingQueue = false
            _uiState.value = state.copy(activeSegmentIndex = null)
        }
    }

    fun stopPlayback() {
        playingQueue = false
        dubbingEngine.stop()
        val state = _uiState.value as? ClipUiState.Ready
        if (state != null) {
            _uiState.value = state.copy(activeSegmentIndex = null)
        }
    }

    fun reset() {
        stopPlayback()
        _uiState.value = ClipUiState.Idle
    }

    private fun resolveDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "Selected Clip"
        var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                if (sizeIndex >= 0) size = cursor.getLong(sizeIndex)
            }
        }
        return name to size
    }

    class Factory(
        private val translator: GeminiHindiTranslator,
        private val repository: DubbingRepository,
        private val dubbingEngine: HindiDubbingEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ClipTranslatorViewModel(translator, repository, dubbingEngine) as T
        }
    }
}
