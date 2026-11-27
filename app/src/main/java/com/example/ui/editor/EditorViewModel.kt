package com.example.ui.editor

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FrameForgeDatabase
import com.example.data.ProjectRepository
import com.example.engine.KeyframeInterpolator
import com.example.engine.TransformState
import com.example.media.SampleMediaGenerator
import com.example.media.ThumbnailExtractor
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipAnimation
import com.example.model.ClipMediaType
import com.example.model.ColorFilterPreset
import com.example.model.EasingType
import com.example.model.Keyframe
import com.example.model.OverlayClip
import com.example.model.TextFontStyle
import com.example.model.TextOverlayItem
import com.example.model.TimelineClip
import com.example.model.VideoProject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

sealed interface SelectedTimelineItem {
    data class MainClip(val id: String) : SelectedTimelineItem
    data class Overlay(val id: String) : SelectedTimelineItem
    data class TextItem(val id: String) : SelectedTimelineItem
    data class AudioTrack(val id: String) : SelectedTimelineItem
}

enum class EditorToolPanel {
    NONE,
    KEYFRAME,
    ANIMATION,
    ADJUST,
    SPEED_AUDIO,
    TEXT_STYLE,
    CANVAS_RATIO
}

data class EditorUiState(
    val project: VideoProject? = null,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val timelinePxPerSecond: Float = 84f,
    val selectedItem: SelectedTimelineItem? = null,
    val activePanel: EditorToolPanel = EditorToolPanel.NONE,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isLoading: Boolean = true,
    val statusBanner: String? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(
        FrameForgeDatabase.getInstance(application).projectDao()
    )

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()
    private var saveJob: Job? = null
    private var playbackJob: Job? = null

    fun loadProject(projectId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val loaded = repository.getProject(projectId)
            _uiState.update {
                it.copy(
                    project = loaded,
                    isLoading = false,
                    selectedItem = loaded?.clips?.firstOrNull()?.let { c -> SelectedTimelineItem.MainClip(c.id) }
                )
            }
        }
    }

    fun setPlayheadMs(ms: Long) {
        val project = _uiState.value.project ?: return
        val clamped = ms.coerceIn(0L, project.totalDurationMs)
        _uiState.update { it.copy(playheadMs = clamped) }
    }

    fun togglePlayPause() {
        val currentlyPlaying = _uiState.value.isPlaying
        if (currentlyPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    fun pausePlayback() {
        if (_uiState.value.isPlaying) {
            stopPlayback()
        }
    }

    private fun startPlayback() {
        val project = _uiState.value.project ?: return
        if (_uiState.value.playheadMs >= project.totalDurationMs - 40L) {
            _uiState.update { it.copy(playheadMs = 0L) }
        }
        _uiState.update { it.copy(isPlaying = true) }
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (true) {
                delay(16L)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick).coerceIn(1L, 80L)
                lastTick = now
                val current = _uiState.value
                val proj = current.project ?: break
                val nextMs = current.playheadMs + delta
                if (nextMs >= proj.totalDurationMs) {
                    _uiState.update { it.copy(playheadMs = 0L, isPlaying = false) }
                    break
                } else {
                    _uiState.update { it.copy(playheadMs = nextMs) }
                }
            }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun stepFrame(forward: Boolean) {
        pausePlayback()
        val project = _uiState.value.project ?: return
        val frameMs = (1000L / project.fps.coerceAtLeast(24)).coerceAtLeast(16L)
        val next = _uiState.value.playheadMs + if (forward) frameMs else -frameMs
        setPlayheadMs(next)
    }

    fun setTimelineZoom(pxPerSecond: Float) {
        _uiState.update { it.copy(timelinePxPerSecond = pxPerSecond.coerceIn(36f, 220f)) }
    }

    fun selectItem(item: SelectedTimelineItem?) {
        _uiState.update { state ->
            val nextPanel = when {
                item == null -> EditorToolPanel.NONE
                state.activePanel == EditorToolPanel.TEXT_STYLE && item !is SelectedTimelineItem.TextItem ->
                    EditorToolPanel.NONE
                state.activePanel == EditorToolPanel.SPEED_AUDIO &&
                    item !is SelectedTimelineItem.MainClip && item !is SelectedTimelineItem.AudioTrack ->
                    EditorToolPanel.NONE
                else -> state.activePanel
            }
            state.copy(selectedItem = item, activePanel = nextPanel)
        }
    }

    fun setActivePanel(panel: EditorToolPanel) {
        _uiState.update {
            val toggled = if (it.activePanel == panel) EditorToolPanel.NONE else panel
            it.copy(activePanel = toggled)
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun mutateProject(recordUndo: Boolean = true, transform: (VideoProject) -> VideoProject) {
        val current = _uiState.value.project ?: return
        val updated = transform(current)
        if (updated == current) return
        if (recordUndo) {
            undoStack.addLast(current)
            if (undoStack.size > 30) undoStack.removeFirst()
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                project = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleSave(updated)
    }

    private fun scheduleSave(project: VideoProject) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(250L)
            repository.saveProject(project)
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value.project ?: return
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                project = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusBanner = "Undid edit"
            )
        }
        scheduleSave(prev)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value.project ?: return
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                project = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusBanner = "Redid edit"
            )
        }
        scheduleSave(next)
    }

    fun renameProject(newTitle: String) {
        val trimmed = newTitle.trim().take(30)
        if (trimmed.isEmpty()) return
        mutateProject { it.copy(title = trimmed) }
    }

    fun setAspectRatio(ratio: AspectRatioPreset) {
        mutateProject { it.copy(aspectRatio = ratio) }
    }

    fun addMainMediaClips(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val context = getApplication<Application>()
            val newClips = uris.map { uri ->
                val meta = ThumbnailExtractor.probeMediaMetadata(context, uri)
                TimelineClip(
                    sourceUri = uri.toString(),
                    mediaType = meta.mediaType,
                    displayName = meta.displayName,
                    sourceDurationMs = meta.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = meta.durationMs
                )
            }
            mutateProject { proj ->
                proj.copy(
                    clips = proj.clips + newClips,
                    thumbnailPath = proj.thumbnailPath ?: newClips.firstOrNull()?.sourceUri
                )
            }
            newClips.lastOrNull()?.let { selectItem(SelectedTimelineItem.MainClip(it.id)) }
        }
    }

    fun addSampleClipToMainTrack() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val assets = SampleMediaGenerator.ensureSampleAssets(context)
            val clip = TimelineClip(
                sourceUri = assets.sceneImageUri,
                mediaType = ClipMediaType.IMAGE,
                displayName = "Tokyo Clip",
                sourceDurationMs = 3500L,
                trimStartMs = 0L,
                trimEndMs = 3500L,
                animationIn = ClipAnimation.KEN_BURNS
            )
            mutateProject { proj ->
                proj.copy(
                    clips = proj.clips + clip,
                    thumbnailPath = proj.thumbnailPath ?: clip.sourceUri
                )
            }
            selectItem(SelectedTimelineItem.MainClip(clip.id))
        }
    }

    fun addOverlayClip(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val meta = ThumbnailExtractor.probeMediaMetadata(context, uri)
            val startAt = _uiState.value.playheadMs
            val overlay = OverlayClip(
                sourceUri = uri.toString(),
                mediaType = meta.mediaType,
                displayName = meta.displayName,
                startMs = startAt,
                durationMs = meta.durationMs.coerceAtMost(5000L),
                sourceDurationMs = meta.durationMs
            )
            mutateProject { it.copy(overlayClips = it.overlayClips + overlay) }
            selectItem(SelectedTimelineItem.Overlay(overlay.id))
        }
    }

    fun addTextOverlay(initialText: String = "CREATOR TITLE") {
        val startAt = _uiState.value.playheadMs
        val item = TextOverlayItem(
            text = initialText,
            startMs = startAt,
            durationMs = 3000L
        )
        mutateProject { it.copy(textOverlays = it.textOverlays + item) }
        _uiState.update {
            it.copy(
                selectedItem = SelectedTimelineItem.TextItem(item.id),
                activePanel = EditorToolPanel.TEXT_STYLE
            )
        }
    }

    fun addAudioTrack(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val (name, duration) = ThumbnailExtractor.probeAudioDurationMs(context, uri)
            val peaks = ThumbnailExtractor.extractAudioPeaks(context, uri.toString(), 48)
            val startAt = _uiState.value.playheadMs
            val track = AudioTrackItem(
                sourceUri = uri.toString(),
                displayName = name,
                startMs = startAt,
                durationMs = duration.coerceAtMost(15000L),
                sourceDurationMs = duration,
                waveformPeaks = peaks
            )
            mutateProject { it.copy(audioTracks = it.audioTracks + track) }
            selectItem(SelectedTimelineItem.AudioTrack(track.id))
        }
    }

    fun splitSelectedAtPlayhead() {
        val project = _uiState.value.project ?: return
        val playhead = _uiState.value.playheadMs
        when (val sel = _uiState.value.selectedItem) {
            is SelectedTimelineItem.MainClip -> {
                var cursor = 0L
                val idx = project.clips.indexOfFirst { clip ->
                    val end = cursor + clip.effectiveDurationMs
                    val match = clip.id == sel.id
                    if (!match) cursor = end
                    match
                }
                if (idx < 0) return
                val clip = project.clips[idx]
                val clipStart = cursor
                val clipEnd = clipStart + clip.effectiveDurationMs
                val localSplitMs = playhead - clipStart
                if (localSplitMs < 350L || (clipEnd - playhead) < 350L) {
                    _uiState.update { it.copy(statusBanner = "Move playhead inside the clip to split") }
                    return
                }
                val sourceDelta = (localSplitMs * clip.speed).toLong()
                val splitSourceMs = (clip.trimStartMs + sourceDelta).coerceIn(clip.trimStartMs + 200L, clip.trimEndMs - 200L)
                val firstHalf = clip.copy(
                    trimEndMs = splitSourceMs,
                    keyframes = clip.keyframes.filter { it.timeOffsetMs <= localSplitMs }
                )
                val secondHalf = clip.copy(
                    id = UUID.randomUUID().toString(),
                    trimStartMs = splitSourceMs,
                    keyframes = clip.keyframes.filter { it.timeOffsetMs > localSplitMs }
                        .map { it.copy(timeOffsetMs = it.timeOffsetMs - localSplitMs) }
                )
                val newList = project.clips.toMutableList().apply {
                    removeAt(idx)
                    add(idx, firstHalf)
                    add(idx + 1, secondHalf)
                }
                mutateProject { it.copy(clips = newList) }
                selectItem(SelectedTimelineItem.MainClip(secondHalf.id))
            }
            is SelectedTimelineItem.Overlay -> {
                val overlay = project.overlayClips.find { it.id == sel.id } ?: return
                val localSplit = playhead - overlay.startMs
                if (localSplit < 350L || (overlay.durationMs - localSplit) < 350L) {
                    _uiState.update { it.copy(statusBanner = "Move playhead inside the overlay to split") }
                    return
                }
                val first = overlay.copy(
                    durationMs = localSplit,
                    keyframes = overlay.keyframes.filter { it.timeOffsetMs <= localSplit }
                )
                val second = overlay.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = playhead,
                    durationMs = overlay.durationMs - localSplit,
                    trimStartMs = overlay.trimStartMs + localSplit,
                    keyframes = overlay.keyframes.filter { it.timeOffsetMs > localSplit }
                        .map { it.copy(timeOffsetMs = it.timeOffsetMs - localSplit) }
                )
                mutateProject { p ->
                    p.copy(overlayClips = p.overlayClips.flatMap { if (it.id == sel.id) listOf(first, second) else listOf(it) })
                }
                selectItem(SelectedTimelineItem.Overlay(second.id))
            }
            is SelectedTimelineItem.TextItem -> {
                val item = project.textOverlays.find { it.id == sel.id } ?: return
                val localSplit = playhead - item.startMs
                if (localSplit < 350L || (item.durationMs - localSplit) < 350L) {
                    _uiState.update { it.copy(statusBanner = "Move playhead inside the text clip to split") }
                    return
                }
                val first = item.copy(durationMs = localSplit)
                val second = item.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = playhead,
                    durationMs = item.durationMs - localSplit
                )
                mutateProject { p ->
                    p.copy(textOverlays = p.textOverlays.flatMap { if (it.id == sel.id) listOf(first, second) else listOf(it) })
                }
                selectItem(SelectedTimelineItem.TextItem(second.id))
            }
            is SelectedTimelineItem.AudioTrack -> {
                val track = project.audioTracks.find { it.id == sel.id } ?: return
                val localSplit = playhead - track.startMs
                if (localSplit < 350L || (track.durationMs - localSplit) < 350L) {
                    _uiState.update { it.copy(statusBanner = "Move playhead inside the audio track to split") }
                    return
                }
                val first = track.copy(durationMs = localSplit)
                val second = track.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = playhead,
                    durationMs = track.durationMs - localSplit,
                    trimStartMs = track.trimStartMs + localSplit
                )
                mutateProject { p ->
                    p.copy(audioTracks = p.audioTracks.flatMap { if (it.id == sel.id) listOf(first, second) else listOf(it) })
                }
                selectItem(SelectedTimelineItem.AudioTrack(second.id))
            }
            null -> _uiState.update { it.copy(statusBanner = "Select a clip or track to split") }
        }
    }

    fun deleteSelectedItem() {
        val sel = _uiState.value.selectedItem ?: return
        mutateProject { proj ->
            when (sel) {
                is SelectedTimelineItem.MainClip -> proj.copy(clips = proj.clips.filterNot { it.id == sel.id })
                is SelectedTimelineItem.Overlay -> proj.copy(overlayClips = proj.overlayClips.filterNot { it.id == sel.id })
                is SelectedTimelineItem.TextItem -> proj.copy(textOverlays = proj.textOverlays.filterNot { it.id == sel.id })
                is SelectedTimelineItem.AudioTrack -> proj.copy(audioTracks = proj.audioTracks.filterNot { it.id == sel.id })
            }
        }
        _uiState.update { it.copy(selectedItem = null, activePanel = EditorToolPanel.NONE) }
    }

    fun duplicateSelectedItem() {
        val sel = _uiState.value.selectedItem ?: return
        val proj = _uiState.value.project ?: return
        when (sel) {
            is SelectedTimelineItem.MainClip -> {
                val orig = proj.clips.find { it.id == sel.id } ?: return
                val copy = orig.copy(id = UUID.randomUUID().toString())
                val idx = proj.clips.indexOfFirst { it.id == sel.id }
                val updated = proj.clips.toMutableList().apply { add(idx + 1, copy) }
                mutateProject { it.copy(clips = updated) }
                selectItem(SelectedTimelineItem.MainClip(copy.id))
            }
            is SelectedTimelineItem.Overlay -> {
                val orig = proj.overlayClips.find { it.id == sel.id } ?: return
                val copy = orig.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = orig.startMs + orig.durationMs
                )
                mutateProject { it.copy(overlayClips = it.overlayClips + copy) }
                selectItem(SelectedTimelineItem.Overlay(copy.id))
            }
            is SelectedTimelineItem.TextItem -> {
                val orig = proj.textOverlays.find { it.id == sel.id } ?: return
                val copy = orig.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = orig.startMs + orig.durationMs
                )
                mutateProject { it.copy(textOverlays = it.textOverlays + copy) }
                selectItem(SelectedTimelineItem.TextItem(copy.id))
            }
            is SelectedTimelineItem.AudioTrack -> {
                val orig = proj.audioTracks.find { it.id == sel.id } ?: return
                val copy = orig.copy(
                    id = UUID.randomUUID().toString(),
                    startMs = orig.startMs + orig.durationMs
                )
                mutateProject { it.copy(audioTracks = it.audioTracks + copy) }
                selectItem(SelectedTimelineItem.AudioTrack(copy.id))
            }
        }
    }

    fun trimMainClip(clipId: String, newTrimStartMs: Long, newTrimEndMs: Long) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                clips = proj.clips.map { c ->
                    if (c.id == clipId) {
                        val maxDur = if (c.mediaType == ClipMediaType.IMAGE) 15000L else c.sourceDurationMs
                        val clampedStart = newTrimStartMs.coerceIn(0L, (newTrimEndMs - 400L).coerceAtLeast(0L))
                        val clampedEnd = newTrimEndMs.coerceIn(clampedStart + 400L, maxDur)
                        c.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
                    } else c
                }
            )
        }
    }

    fun shiftOverlayTiming(overlayId: String, newStartMs: Long, newDurationMs: Long) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                overlayClips = proj.overlayClips.map { o ->
                    if (o.id == overlayId) {
                        o.copy(
                            startMs = newStartMs.coerceAtLeast(0L),
                            durationMs = newDurationMs.coerceIn(400L, 20000L)
                        )
                    } else o
                }
            )
        }
    }

    fun shiftTextTiming(textId: String, newStartMs: Long, newDurationMs: Long) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                textOverlays = proj.textOverlays.map { t ->
                    if (t.id == textId) {
                        t.copy(
                            startMs = newStartMs.coerceAtLeast(0L),
                            durationMs = newDurationMs.coerceIn(400L, 20000L)
                        )
                    } else t
                }
            )
        }
    }

    fun shiftAudioTiming(audioId: String, newStartMs: Long, newDurationMs: Long) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                audioTracks = proj.audioTracks.map { a ->
                    if (a.id == audioId) {
                        a.copy(
                            startMs = newStartMs.coerceAtLeast(0L),
                            durationMs = newDurationMs.coerceIn(500L, a.sourceDurationMs.coerceAtLeast(1000L))
                        )
                    } else a
                }
            )
        }
    }

    fun moveMainClipOrder(clipId: String, moveEarlier: Boolean) {
        mutateProject { proj ->
            val list = proj.clips.toMutableList()
            val idx = list.indexOfFirst { it.id == clipId }
            if (idx < 0) return@mutateProject proj
            val targetIdx = if (moveEarlier) idx - 1 else idx + 1
            if (targetIdx !in list.indices) return@mutateProject proj
            val item = list.removeAt(idx)
            list.add(targetIdx, item)
            proj.copy(clips = list)
        }
    }

    // --- Keyframe & Transform Operations ---

    fun getSelectedLocalTimeMs(): Pair<Long, Long>? {
        val project = _uiState.value.project ?: return null
        val playhead = _uiState.value.playheadMs
        return when (val sel = _uiState.value.selectedItem) {
            is SelectedTimelineItem.MainClip -> {
                var start = 0L
                for (c in project.clips) {
                    val dur = c.effectiveDurationMs
                    if (c.id == sel.id) {
                        return (playhead - start).coerceIn(0L, dur) to dur
                    }
                    start += dur
                }
                null
            }
            is SelectedTimelineItem.Overlay -> {
                val o = project.overlayClips.find { it.id == sel.id } ?: return null
                (playhead - o.startMs).coerceIn(0L, o.durationMs) to o.durationMs
            }
            is SelectedTimelineItem.TextItem -> {
                val t = project.textOverlays.find { it.id == sel.id } ?: return null
                (playhead - t.startMs).coerceIn(0L, t.durationMs) to t.durationMs
            }
            else -> null
        }
    }

    fun currentEvaluatedTransformForSelected(): TransformState? {
        val project = _uiState.value.project ?: return null
        val (localMs, _) = getSelectedLocalTimeMs() ?: return null
        return when (val sel = _uiState.value.selectedItem) {
            is SelectedTimelineItem.MainClip ->
                project.clips.find { it.id == sel.id }?.let { KeyframeInterpolator.evaluateClip(it, localMs) }
            is SelectedTimelineItem.Overlay ->
                project.overlayClips.find { it.id == sel.id }?.let { KeyframeInterpolator.evaluateOverlay(it, localMs) }
            is SelectedTimelineItem.TextItem ->
                project.textOverlays.find { it.id == sel.id }?.let { KeyframeInterpolator.evaluateText(it, localMs) }
            else -> null
        }
    }

    fun toggleKeyframeAtPlayhead() {
        val (localMs, _) = getSelectedLocalTimeMs() ?: return
        val currentTransform = currentEvaluatedTransformForSelected() ?: TransformState()
        val thresholdMs = 90L

        mutateProject { proj ->
            when (val sel = _uiState.value.selectedItem) {
                is SelectedTimelineItem.MainClip -> proj.copy(
                    clips = proj.clips.map { clip ->
                        if (clip.id != sel.id) clip
                        else {
                            val existing = clip.keyframes.find { abs(it.timeOffsetMs - localMs) <= thresholdMs }
                            val updatedKfs = if (existing != null) {
                                clip.keyframes.filterNot { it.id == existing.id }
                            } else {
                                (clip.keyframes + Keyframe(
                                    timeOffsetMs = localMs,
                                    posX = currentTransform.posX,
                                    posY = currentTransform.posY,
                                    scale = currentTransform.scale,
                                    rotationDeg = currentTransform.rotationDeg,
                                    opacity = currentTransform.opacity
                                )).sortedBy { it.timeOffsetMs }
                            }
                            clip.copy(keyframes = updatedKfs)
                        }
                    }
                )
                is SelectedTimelineItem.Overlay -> proj.copy(
                    overlayClips = proj.overlayClips.map { ov ->
                        if (ov.id != sel.id) ov
                        else {
                            val existing = ov.keyframes.find { abs(it.timeOffsetMs - localMs) <= thresholdMs }
                            val updatedKfs = if (existing != null) {
                                ov.keyframes.filterNot { it.id == existing.id }
                            } else {
                                (ov.keyframes + Keyframe(
                                    timeOffsetMs = localMs,
                                    posX = currentTransform.posX,
                                    posY = currentTransform.posY,
                                    scale = currentTransform.scale,
                                    rotationDeg = currentTransform.rotationDeg,
                                    opacity = currentTransform.opacity
                                )).sortedBy { it.timeOffsetMs }
                            }
                            ov.copy(keyframes = updatedKfs)
                        }
                    }
                )
                is SelectedTimelineItem.TextItem -> proj.copy(
                    textOverlays = proj.textOverlays.map { txt ->
                        if (txt.id != sel.id) txt
                        else {
                            val existing = txt.keyframes.find { abs(it.timeOffsetMs - localMs) <= thresholdMs }
                            val updatedKfs = if (existing != null) {
                                txt.keyframes.filterNot { it.id == existing.id }
                            } else {
                                (txt.keyframes + Keyframe(
                                    timeOffsetMs = localMs,
                                    posX = currentTransform.posX,
                                    posY = currentTransform.posY,
                                    scale = currentTransform.scale,
                                    rotationDeg = currentTransform.rotationDeg,
                                    opacity = currentTransform.opacity
                                )).sortedBy { it.timeOffsetMs }
                            }
                            txt.copy(keyframes = updatedKfs)
                        }
                    }
                )
                else -> proj
            }
        }
    }

    fun updateTransformAtPlayhead(
        posX: Float? = null,
        posY: Float? = null,
        scale: Float? = null,
        rotationDeg: Float? = null,
        opacity: Float? = null,
        easing: EasingType? = null
    ) {
        val (localMs, _) = getSelectedLocalTimeMs() ?: return
        val current = currentEvaluatedTransformForSelected() ?: TransformState()
        val nextPosX = (posX ?: current.posX).coerceIn(-1f, 1f)
        val nextPosY = (posY ?: current.posY).coerceIn(-1f, 1f)
        val nextScale = (scale ?: current.scale).coerceIn(0.2f, 3.0f)
        val nextRot = (rotationDeg ?: current.rotationDeg).coerceIn(-180f, 180f)
        val nextOp = (opacity ?: current.opacity).coerceIn(0.05f, 1f)

        fun upsertKeyframe(list: List<Keyframe>): List<Keyframe> {
            val near = list.find { abs(it.timeOffsetMs - localMs) <= 90L }
            val updated = Keyframe(
                id = near?.id ?: UUID.randomUUID().toString(),
                timeOffsetMs = near?.timeOffsetMs ?: localMs,
                posX = nextPosX,
                posY = nextPosY,
                scale = nextScale,
                rotationDeg = nextRot,
                opacity = nextOp,
                easing = easing ?: near?.easing ?: EasingType.EASE_IN_OUT
            )
            return (list.filterNot { it.id == updated.id } + updated).sortedBy { it.timeOffsetMs }
        }

        mutateProject(recordUndo = false) { proj ->
            when (val sel = _uiState.value.selectedItem) {
                is SelectedTimelineItem.MainClip -> proj.copy(
                    clips = proj.clips.map { c ->
                        if (c.id != sel.id) c
                        else if (c.keyframes.isNotEmpty()) c.copy(keyframes = upsertKeyframe(c.keyframes))
                        else c.copy(posX = nextPosX, posY = nextPosY, scale = nextScale, rotationDeg = nextRot, opacity = nextOp)
                    }
                )
                is SelectedTimelineItem.Overlay -> proj.copy(
                    overlayClips = proj.overlayClips.map { o ->
                        if (o.id != sel.id) o
                        else if (o.keyframes.isNotEmpty()) o.copy(keyframes = upsertKeyframe(o.keyframes))
                        else o.copy(posX = nextPosX, posY = nextPosY, scale = nextScale, rotationDeg = nextRot, opacity = nextOp)
                    }
                )
                is SelectedTimelineItem.TextItem -> proj.copy(
                    textOverlays = proj.textOverlays.map { t ->
                        if (t.id != sel.id) t
                        else if (t.keyframes.isNotEmpty()) t.copy(keyframes = upsertKeyframe(t.keyframes))
                        else t.copy(posX = nextPosX, posY = nextPosY, scale = nextScale, rotationDeg = nextRot, opacity = nextOp)
                    }
                )
                else -> proj
            }
        }
    }

    fun jumpToKeyframe(next: Boolean) {
        val project = _uiState.value.project ?: return
        val playhead = _uiState.value.playheadMs
        val globalKeyframeTimes = when (val sel = _uiState.value.selectedItem) {
            is SelectedTimelineItem.MainClip -> {
                var start = 0L
                var times = emptyList<Long>()
                for (c in project.clips) {
                    if (c.id == sel.id) {
                        times = c.keyframes.map { start + it.timeOffsetMs }
                        break
                    }
                    start += c.effectiveDurationMs
                }
                times
            }
            is SelectedTimelineItem.Overlay -> {
                val o = project.overlayClips.find { it.id == sel.id }
                o?.keyframes?.map { o.startMs + it.timeOffsetMs } ?: emptyList()
            }
            is SelectedTimelineItem.TextItem -> {
                val t = project.textOverlays.find { it.id == sel.id }
                t?.keyframes?.map { t.startMs + it.timeOffsetMs } ?: emptyList()
            }
            else -> emptyList()
        }.sorted()

        if (globalKeyframeTimes.isEmpty()) return
        val target = if (next) {
            globalKeyframeTimes.firstOrNull { it > playhead + 40L } ?: globalKeyframeTimes.last()
        } else {
            globalKeyframeTimes.lastOrNull { it < playhead - 40L } ?: globalKeyframeTimes.first()
        }
        setPlayheadMs(target)
    }

    // --- Animations, Color Grading, Speed, Audio, Text ---

    fun updateSelectedAnimation(animIn: ClipAnimation, animOut: ClipAnimation? = null, durationMs: Long? = null) {
        val sel = _uiState.value.selectedItem ?: return
        mutateProject { proj ->
            when (sel) {
                is SelectedTimelineItem.MainClip -> proj.copy(
                    clips = proj.clips.map { c ->
                        if (c.id == sel.id) c.copy(
                            animationIn = animIn,
                            animationOut = animOut ?: c.animationOut,
                            animationDurationMs = durationMs ?: c.animationDurationMs
                        ) else c
                    }
                )
                is SelectedTimelineItem.Overlay -> proj.copy(
                    overlayClips = proj.overlayClips.map { o ->
                        if (o.id == sel.id) o.copy(
                            animationIn = animIn,
                            animationDurationMs = durationMs ?: o.animationDurationMs
                        ) else o
                    }
                )
                is SelectedTimelineItem.TextItem -> proj.copy(
                    textOverlays = proj.textOverlays.map { t ->
                        if (t.id == sel.id) t.copy(
                            animationIn = animIn,
                            animationDurationMs = durationMs ?: t.animationDurationMs
                        ) else t
                    }
                )
                else -> proj
            }
        }
    }

    fun updateSelectedColorGrading(
        preset: ColorFilterPreset? = null,
        brightness: Float? = null,
        contrast: Float? = null,
        saturation: Float? = null
    ) {
        val sel = _uiState.value.selectedItem as? SelectedTimelineItem.MainClip ?: return
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                clips = proj.clips.map { c ->
                    if (c.id == sel.id) c.copy(
                        colorFilter = preset ?: c.colorFilter,
                        brightness = brightness ?: c.brightness,
                        contrast = contrast ?: c.contrast,
                        saturation = saturation ?: c.saturation
                    ) else c
                }
            )
        }
    }

    fun updateSelectedSpeedAndAudio(speed: Float? = null, volume: Float? = null, isMuted: Boolean? = null) {
        val sel = _uiState.value.selectedItem ?: return
        mutateProject(recordUndo = false) { proj ->
            when (sel) {
                is SelectedTimelineItem.MainClip -> proj.copy(
                    clips = proj.clips.map { c ->
                        if (c.id == sel.id) c.copy(
                            speed = (speed ?: c.speed).coerceIn(0.25f, 4.0f),
                            volume = (volume ?: c.volume).coerceIn(0f, 1.5f),
                            isMuted = isMuted ?: c.isMuted
                        ) else c
                    }
                )
                is SelectedTimelineItem.AudioTrack -> proj.copy(
                    audioTracks = proj.audioTracks.map { a ->
                        if (a.id == sel.id) a.copy(
                            volume = (volume ?: a.volume).coerceIn(0f, 1.5f)
                        ) else a
                    }
                )
                else -> proj
            }
        }
    }

    fun updateSelectedTextStyle(
        text: String? = null,
        fontStyle: TextFontStyle? = null,
        textColorHex: Long? = null,
        bgColorHex: Long? = null,
        hasBackgroundPill: Boolean? = null
    ) {
        val sel = _uiState.value.selectedItem as? SelectedTimelineItem.TextItem ?: return
        mutateProject(recordUndo = false) { proj ->
            proj.copy(
                textOverlays = proj.textOverlays.map { t ->
                    if (t.id == sel.id) t.copy(
                        text = text ?: t.text,
                        fontStyle = fontStyle ?: t.fontStyle,
                        textColorHex = textColorHex ?: t.textColorHex,
                        backgroundColorHex = bgColorHex ?: t.backgroundColorHex,
                        hasBackgroundPill = hasBackgroundPill ?: t.hasBackgroundPill
                    ) else t
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
    }
}
