package com.example.ui.home

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExportedVideoEntity
import com.example.data.FrameForgeDatabase
import com.example.data.ProjectRepository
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(
        FrameForgeDatabase.getInstance(application).projectDao()
    )

    val projects: StateFlow<List<VideoProject>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exports: StateFlow<List<ExportedVideoEntity>> = repository.allExports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun createProjectFromMedia(
        uris: List<Uri>,
        aspectRatio: AspectRatioPreset,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val context = getApplication<Application>()
                val clips = uris.mapIndexed { index, uri ->
                    val meta = ThumbnailExtractor.probeMediaMetadata(context, uri)
                    TimelineClip(
                        sourceUri = uri.toString(),
                        mediaType = meta.mediaType,
                        displayName = meta.displayName.ifBlank { "Clip ${index + 1}" },
                        sourceDurationMs = meta.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = meta.durationMs
                    )
                }
                val project = VideoProject(
                    title = if (clips.isNotEmpty()) "${clips.first().displayName} Edit" else "New Studio Edit",
                    aspectRatio = aspectRatio,
                    clips = clips,
                    thumbnailPath = clips.firstOrNull()?.sourceUri
                )
                repository.saveProject(project)
                onCreated(project.id)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun createSampleMultiTrackProject(onCreated: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val context = getApplication<Application>()
                val assets = SampleMediaGenerator.ensureSampleAssets(context)
                val audioPeaks = ThumbnailExtractor.extractAudioPeaks(context, assets.synthAudioUri, 48)

                val clip1 = TimelineClip(
                    sourceUri = assets.sceneImageUri,
                    mediaType = ClipMediaType.IMAGE,
                    displayName = "Neon Tokyo",
                    sourceDurationMs = 4200L,
                    trimStartMs = 0L,
                    trimEndMs = 4200L,
                    animationIn = ClipAnimation.KEN_BURNS,
                    animationDurationMs = 700L,
                    colorFilter = ColorFilterPreset.TEAL_ORANGE,
                    keyframes = listOf(
                        Keyframe(
                            timeOffsetMs = 0L,
                            posX = -0.05f,
                            posY = 0f,
                            scale = 1.05f,
                            rotationDeg = 0f,
                            opacity = 1f,
                            easing = EasingType.EASE_IN_OUT
                        ),
                        Keyframe(
                            timeOffsetMs = 2200L,
                            posX = 0.06f,
                            posY = -0.03f,
                            scale = 1.22f,
                            rotationDeg = -1.5f,
                            opacity = 1f,
                            easing = EasingType.EASE_IN_OUT
                        ),
                        Keyframe(
                            timeOffsetMs = 4000L,
                            posX = 0f,
                            posY = 0f,
                            scale = 1.12f,
                            rotationDeg = 0f,
                            opacity = 1f,
                            easing = EasingType.EASE_OUT
                        )
                    )
                )

                val clip2 = TimelineClip(
                    sourceUri = assets.kineticVideoUri,
                    mediaType = if (assets.kineticIsVideo) ClipMediaType.VIDEO else ClipMediaType.IMAGE,
                    displayName = "Studio Pulse",
                    sourceDurationMs = 3500L,
                    trimStartMs = 0L,
                    trimEndMs = 3500L,
                    animationIn = ClipAnimation.POP_ZOOM,
                    animationOut = ClipAnimation.FADE,
                    animationDurationMs = 550L,
                    colorFilter = ColorFilterPreset.CYBER_NEON
                )

                val pipOverlay = OverlayClip(
                    sourceUri = assets.studioPrismUri,
                    mediaType = ClipMediaType.IMAGE,
                    displayName = "Prism PiP",
                    startMs = 900L,
                    durationMs = 3200L,
                    sourceDurationMs = 3200L,
                    posX = 0.30f,
                    posY = -0.32f,
                    scale = 0.36f,
                    rotationDeg = -4f,
                    opacity = 0.94f,
                    animationIn = ClipAnimation.POP_ZOOM,
                    keyframes = listOf(
                        Keyframe(
                            timeOffsetMs = 0L,
                            posX = 0.30f,
                            posY = -0.35f,
                            scale = 0.32f,
                            rotationDeg = -6f,
                            opacity = 0.9f,
                            easing = EasingType.SPRING
                        ),
                        Keyframe(
                            timeOffsetMs = 2400L,
                            posX = -0.26f,
                            posY = -0.28f,
                            scale = 0.38f,
                            rotationDeg = 4f,
                            opacity = 1f,
                            easing = EasingType.EASE_IN_OUT
                        )
                    )
                )

                val title1 = TextOverlayItem(
                    text = "NEON TOKYO // 01",
                    startMs = 250L,
                    durationMs = 3400L,
                    posX = 0f,
                    posY = 0.36f,
                    scale = 1f,
                    textColorHex = 0xFF00E5C3,
                    backgroundColorHex = 0xCC0B0D12,
                    hasBackgroundPill = true,
                    fontStyle = TextFontStyle.EDITORIAL_MONO,
                    animationIn = ClipAnimation.SLIDE_UP,
                    keyframes = listOf(
                        Keyframe(
                            timeOffsetMs = 0L,
                            posX = 0f,
                            posY = 0.40f,
                            scale = 0.94f,
                            opacity = 1f,
                            easing = EasingType.EASE_OUT
                        ),
                        Keyframe(
                            timeOffsetMs = 2800L,
                            posX = 0f,
                            posY = 0.32f,
                            scale = 1.04f,
                            opacity = 1f,
                            easing = EasingType.EASE_IN_OUT
                        )
                    )
                )

                val title2 = TextOverlayItem(
                    text = "4K STUDIO CUT",
                    startMs = 4300L,
                    durationMs = 2900L,
                    posX = 0f,
                    posY = -0.34f,
                    scale = 1.05f,
                    textColorHex = 0xFFFFFFFF,
                    backgroundColorHex = 0xCCFF6B4A,
                    hasBackgroundPill = true,
                    fontStyle = TextFontStyle.MODERN_BOLD,
                    animationIn = ClipAnimation.POP_ZOOM
                )

                val audio = AudioTrackItem(
                    sourceUri = assets.synthAudioUri,
                    displayName = "Synth Pulse 116 BPM",
                    startMs = 0L,
                    durationMs = 7700L,
                    sourceDurationMs = 12000L,
                    trimStartMs = 0L,
                    volume = 0.85f,
                    waveformPeaks = audioPeaks
                )

                val sampleProject = VideoProject(
                    title = "Neon Tokyo Reel",
                    aspectRatio = AspectRatioPreset.RATIO_9_16,
                    fps = 30,
                    clips = listOf(clip1, clip2),
                    overlayClips = listOf(pipOverlay),
                    textOverlays = listOf(title1, title2),
                    audioTracks = listOf(audio),
                    thumbnailPath = assets.sceneImageUri
                )

                repository.saveProject(sampleProject)
                onCreated(sampleProject.id)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun duplicateProject(project: VideoProject) {
        viewModelScope.launch {
            val copy = project.copy(
                id = UUID.randomUUID().toString(),
                title = "${project.title} Copy",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.saveProject(copy)
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
        }
    }

    fun deleteExport(exportId: String) {
        viewModelScope.launch {
            repository.deleteExport(exportId)
        }
    }
}
