package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StickerRepository
import com.example.model.AnimationSpec
import com.example.model.MediaKind
import com.example.model.StickerDraft
import com.example.model.StickerFont
import com.example.model.StickerItem
import com.example.model.StickerTextLayer
import com.example.model.StickerTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pure Undo/Redo history manager supporting at least 30 (up to 60) editor actions.
 */
class EditorHistoryStack<T>(private val maxHistory: Int = 60) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoCount: Int get() = undoStack.size

    fun pushState(previousState: T) {
        if (undoStack.lastOrNull() == previousState) return
        undoStack.addLast(previousState)
        if (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(currentState: T): T? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(currentState)
        return prev
    }

    fun redo(currentState: T): T? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(currentState)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

class StickerStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StickerRepository(application.applicationContext)

    private val history = EditorHistoryStack<StickerDraft>(maxHistory = 60)

    private val _sticker = MutableStateFlow<StickerItem?>(null)
    val sticker: StateFlow<StickerItem?> = _sticker.asStateFlow()

    private val _draft = MutableStateFlow(StickerDraft())
    val draft: StateFlow<StickerDraft> = _draft.asStateFlow()

    private val _previewFrames = MutableStateFlow<List<Bitmap>>(emptyList())
    val previewFrames: StateFlow<List<Bitmap>> = _previewFrames.asStateFlow()

    private val _frameDurations = MutableStateFlow<List<Int>>(emptyList())
    val frameDurations: StateFlow<List<Int>> = _frameDurations.asStateFlow()

    private val _selectedTextId = MutableStateFlow<String?>(null)
    val selectedTextId: StateFlow<String?> = _selectedTextId.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private var preGestureSnapshot: StickerDraft? = null

    fun loadSticker(packId: String, stickerId: String) {
        viewModelScope.launch {
            val pack = repository.getPackOnce(packId) ?: return@launch
            val item = pack.stickers.firstOrNull { it.id == stickerId } ?: return@launch
            history.clear()
            _sticker.value = item
            _draft.value = item.draft
            _selectedTextId.value = item.draft.textLayers.firstOrNull()?.id
            syncHistoryFlags()
            val (frames, durs) = withContext(Dispatchers.IO) {
                repository.mediaProcessor.loadPreviewFrames(
                    packId = packId,
                    sourceFileName = item.sourceFileName,
                    mediaKind = item.mediaKind,
                    maxFrames = 50,
                    maxDurationSec = item.draft.trimDurationSec,
                    startSec = item.draft.trimStartSec,
                )
            }
            _previewFrames.value = frames
            _frameDurations.value = durs
        }
    }

    private fun commitDraftChange(transform: (StickerDraft) -> StickerDraft) {
        val prev = _draft.value
        val next = transform(prev)
        if (next != prev) {
            history.pushState(prev)
            _draft.value = next
            syncHistoryFlags()
        }
    }

    fun beginGesture() {
        if (preGestureSnapshot == null) {
            preGestureSnapshot = _draft.value
        }
    }

    fun applyMediaGesture(dxFraction: Float, dyFraction: Float, zoomFactor: Float, rotateDeltaDeg: Float) {
        val current = _draft.value
        val m = current.mediaTransform
        _draft.value = current.copy(
            mediaTransform = StickerTransform(
                offsetX = (m.offsetX + dxFraction).coerceIn(-0.8f, 0.8f),
                offsetY = (m.offsetY + dyFraction).coerceIn(-0.8f, 0.8f),
                scale = (m.scale * zoomFactor).coerceIn(0.25f, 4.0f),
                rotationDeg = (m.rotationDeg + rotateDeltaDeg) % 360f,
            )
        )
    }

    fun applyTextGesture(
        layerId: String,
        dxFraction: Float,
        dyFraction: Float,
        zoomFactor: Float,
        rotateDeltaDeg: Float,
    ) {
        val current = _draft.value
        val updatedLayers = current.textLayers.map { layer ->
            if (layer.id == layerId) {
                layer.copy(
                    offsetX = (layer.offsetX + dxFraction).coerceIn(-0.8f, 0.8f),
                    offsetY = (layer.offsetY + dyFraction).coerceIn(-0.8f, 0.8f),
                    scale = (layer.scale * zoomFactor).coerceIn(0.35f, 3.5f),
                    rotationDeg = (layer.rotationDeg + rotateDeltaDeg) % 360f,
                )
            } else {
                layer
            }
        }
        _draft.value = current.copy(textLayers = updatedLayers)
    }

    fun endGesture() {
        val before = preGestureSnapshot ?: return
        preGestureSnapshot = null
        val after = _draft.value
        if (before != after) {
            history.pushState(before)
            syncHistoryFlags()
        }
    }

    fun selectTextLayer(id: String?) {
        _selectedTextId.value = id
    }

    fun addTextLayer(initialText: String = "MOH") {
        val newLayer = StickerTextLayer(
            text = initialText,
            fontId = StickerFont.ANTON.id,
        )
        commitDraftChange { d ->
            d.copy(textLayers = d.textLayers + newLayer)
        }
        _selectedTextId.value = newLayer.id
    }

    fun updateSelectedText(transform: (StickerTextLayer) -> StickerTextLayer) {
        val targetId = _selectedTextId.value ?: return
        commitDraftChange { d ->
            d.copy(
                textLayers = d.textLayers.map { layer ->
                    if (layer.id == targetId) transform(layer) else layer
                }
            )
        }
    }

    fun deleteSelectedText() {
        val targetId = _selectedTextId.value ?: return
        commitDraftChange { d ->
            val remaining = d.textLayers.filterNot { it.id == targetId }
            _selectedTextId.value = remaining.lastOrNull()?.id
            d.copy(textLayers = remaining)
        }
    }

    fun updateEntranceAnimation(spec: AnimationSpec) {
        updateSelectedText { it.copy(entranceAnim = spec) }
    }

    fun updateLoopAnimation(spec: AnimationSpec) {
        updateSelectedText { it.copy(loopAnim = spec) }
    }

    fun updateExitAnimation(spec: AnimationSpec) {
        updateSelectedText { it.copy(exitAnim = spec) }
    }

    fun updateTrimDuration(sec: Float) {
        val clamped = sec.coerceIn(1f, 10f)
        commitDraftChange { d -> d.copy(trimDurationSec = clamped) }
    }

    /** Choose which part of the video becomes the sticker (start + length, length <= 9.5 s). */
    fun updateTrimRange(startSec: Float, durationSec: Float) {
        val total = _draft.value.sourceDurationMs / 1000f
        val dur = durationSec.coerceIn(1f, 9.5f)
        val start = if (total > 0f) startSec.coerceIn(0f, (total - dur).coerceAtLeast(0f)) else 0f
        commitDraftChange { d -> d.copy(trimStartSec = start, trimDurationSec = dur) }
    }

    fun reloadPreviewFrames() {
        val item = _sticker.value ?: return
        val d = _draft.value
        viewModelScope.launch {
            val (frames, durs) = withContext(Dispatchers.IO) {
                repository.mediaProcessor.loadPreviewFrames(
                    packId = item.packId,
                    sourceFileName = item.sourceFileName,
                    mediaKind = item.mediaKind,
                    maxFrames = 50,
                    maxDurationSec = d.trimDurationSec,
                    startSec = d.trimStartSec,
                )
            }
            _previewFrames.value = frames
            _frameDurations.value = durs
        }
    }

    fun undo() {
        val prev = history.undo(_draft.value) ?: return
        _draft.value = prev
        if (_selectedTextId.value != null && prev.textLayers.none { it.id == _selectedTextId.value }) {
            _selectedTextId.value = prev.textLayers.lastOrNull()?.id
        }
        syncHistoryFlags()
    }

    fun redo() {
        val next = history.redo(_draft.value) ?: return
        _draft.value = next
        if (_selectedTextId.value == null) {
            _selectedTextId.value = next.textLayers.firstOrNull()?.id
        }
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        _canUndo.value = history.canUndo
        _canRedo.value = history.canRedo
    }

    fun saveAndExportSticker(
        onError: () -> Unit = {},
        onSaved: (StickerItem) -> Unit,
    ) {
        val st = _sticker.value ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val updated = repository.saveEditedSticker(st.packId, st, _draft.value)
                _sticker.value = updated
                onSaved(updated)
            } catch (_: Throwable) {
                onError()
            } finally {
                _isSaving.value = false
            }
        }
    }
}
