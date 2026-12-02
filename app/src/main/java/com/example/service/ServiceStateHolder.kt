package com.example.service

import android.graphics.Rect
import com.example.data.model.OverlaySessionSnapshot
import com.example.data.model.TranslatedBlock
import com.example.data.model.TranslationMode
import com.example.data.model.TranslationSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ServiceStateHolder {
    private val _snapshot = MutableStateFlow(OverlaySessionSnapshot())
    val snapshot: StateFlow<OverlaySessionSnapshot> = _snapshot.asStateFlow()

    private val _translatedBlocks = MutableStateFlow<List<TranslatedBlock>>(emptyList())
    val translatedBlocks: StateFlow<List<TranslatedBlock>> = _translatedBlocks.asStateFlow()

    @Volatile
    var pendingCropRect: Rect? = null

    fun setBubbleRunning(running: Boolean) {
        _snapshot.update { it.copy(isBubbleRunning = running) }
    }

    fun setPaused(paused: Boolean) {
        _snapshot.update {
            it.copy(
                isPaused = paused,
                state = if (paused) TranslationSessionState.PAUSED else TranslationSessionState.IDLE
            )
        }
    }

    fun setHasActiveProjection(active: Boolean) {
        _snapshot.update { it.copy(hasActiveProjection = active) }
    }

    fun setState(state: TranslationSessionState, errorMessage: String? = null) {
        _snapshot.update {
            it.copy(
                state = state,
                isPaused = state == TranslationSessionState.PAUSED,
                errorMessage = errorMessage
            )
        }
    }

    fun setMode(mode: TranslationMode) {
        _snapshot.update { it.copy(mode = mode) }
    }

    fun updateResult(
        blocks: List<TranslatedBlock>,
        latencyMs: Long,
        detectedSourceLang: String?,
        engineLabel: String
    ) {
        _translatedBlocks.value = blocks
        _snapshot.update {
            it.copy(
                state = if (blocks.isEmpty()) TranslationSessionState.IDLE else TranslationSessionState.SHOWING_OVERLAY,
                isPaused = false,
                lastLatencyMs = latencyMs,
                blockCount = blocks.size,
                detectedSourceLang = detectedSourceLang,
                activeEngineLabel = engineLabel,
                errorMessage = null
            )
        }
    }

    fun incrementSkippedFrame() {
        _snapshot.update { it.copy(skippedUnchangedFrames = it.skippedUnchangedFrames + 1) }
    }

    fun clearTranslations() {
        _translatedBlocks.value = emptyList()
        _snapshot.update {
            it.copy(
                state = TranslationSessionState.IDLE,
                blockCount = 0,
                errorMessage = null
            )
        }
    }
}
