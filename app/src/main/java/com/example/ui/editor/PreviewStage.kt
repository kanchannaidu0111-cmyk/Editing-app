package com.example.ui.editor

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.engine.KeyframeInterpolator
import com.example.media.ThumbnailExtractor
import com.example.model.ClipMediaType
import com.example.model.ColorFilterPreset
import com.example.model.TextFontStyle
import com.example.model.TimelineClip
import com.example.model.VideoProject
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.CoralKeyframe
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.VioletMotion
import kotlin.math.roundToInt

@Composable
fun PreviewStage(
    project: VideoProject,
    playheadMs: Long,
    isPlaying: Boolean,
    selectedItem: SelectedTimelineItem?,
    onSelectItem: (SelectedTimelineItem) -> Unit,
    onDragSelectedPosition: (deltaNormX: Float, deltaNormY: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Locate active main track clip at playheadMs
    val activeMainClipInfo = remember(project.clips, playheadMs) {
        var cursor = 0L
        var result: Pair<TimelineClip, Long>? = null
        for (clip in project.clips) {
            val end = cursor + clip.effectiveDurationMs
            if (playheadMs in cursor..end || clip == project.clips.lastOrNull()) {
                if (playheadMs <= end) {
                    result = clip to (playheadMs - cursor).coerceIn(0L, clip.effectiveDurationMs)
                    break
                }
            }
            cursor = end
        }
        result
    }

    // Audio player synced to Audio Track A1
    val activeAudio = remember(project.audioTracks, playheadMs) {
        project.audioTracks.firstOrNull { playheadMs in it.startMs..(it.startMs + it.durationMs) }
    }
    val audioPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(audioPlayer) {
        onDispose { audioPlayer.release() }
    }

    LaunchedEffect(activeAudio?.id, activeAudio?.sourceUri, isPlaying) {
        if (activeAudio == null || !isPlaying) {
            audioPlayer.pause()
        } else {
            val currentUri = audioPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
            if (currentUri != activeAudio.sourceUri) {
                audioPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(activeAudio.sourceUri)))
                audioPlayer.prepare()
            }
            val targetPos = (playheadMs - activeAudio.startMs + activeAudio.trimStartMs).coerceAtLeast(0L)
            if (kotlin.math.abs(audioPlayer.currentPosition - targetPos) > 250L) {
                audioPlayer.seekTo(targetPos)
            }
            audioPlayer.volume = activeAudio.volume.coerceIn(0f, 1f)
            audioPlayer.playWhenReady = true
        }
    }
    LaunchedEffect(activeAudio?.volume) {
        if (activeAudio != null) {
            audioPlayer.volume = activeAudio.volume.coerceIn(0f, 1f)
        }
    }

    // Video ExoPlayer for live main video clip playback
    val mainClip = activeMainClipInfo?.first
    val mainLocalMs = activeMainClipInfo?.second ?: 0L
    val videoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(videoPlayer) {
        onDispose { videoPlayer.release() }
    }

    LaunchedEffect(mainClip?.id, mainClip?.sourceUri, isPlaying) {
        if (mainClip == null || mainClip.mediaType != ClipMediaType.VIDEO || !isPlaying) {
            videoPlayer.pause()
        } else {
            val currentUri = videoPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
            if (currentUri != mainClip.sourceUri) {
                videoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(mainClip.sourceUri)))
                videoPlayer.prepare()
            }
            val sourcePos = (mainClip.trimStartMs + (mainLocalMs * mainClip.speed).toLong())
                .coerceIn(mainClip.trimStartMs, mainClip.trimEndMs)
            if (kotlin.math.abs(videoPlayer.currentPosition - sourcePos) > 220L) {
                videoPlayer.seekTo(sourcePos)
            }
            videoPlayer.setPlaybackSpeed(mainClip.speed.coerceIn(0.25f, 4f))
            videoPlayer.volume = if (mainClip.isMuted) 0f else mainClip.volume.coerceIn(0f, 1f)
            videoPlayer.playWhenReady = true
        }
    }

    // Scrubbed video frame bitmap when paused on a video clip
    var scrubbedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(mainClip?.id, mainLocalMs, isPlaying) {
        if (mainClip != null && mainClip.mediaType == ClipMediaType.VIDEO && !isPlaying) {
            val targetMs = mainClip.trimStartMs + (mainLocalMs * mainClip.speed).toLong()
            scrubbedBitmap = ThumbnailExtractor.extractSingleFrameAt(
                context = context,
                uriString = mainClip.sourceUri,
                mediaType = ClipMediaType.VIDEO,
                timeMs = targetMs
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioObsidian)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val ratio = project.aspectRatio.floatRatio
        val stageModifier = if (maxWidth / maxHeight.coerceAtLeast(1.dp) > ratio) {
            Modifier
                .height(maxHeight)
                .aspectRatio(ratio)
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
        }

        BoxWithConstraints(
            modifier = stageModifier
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            // 1. Main Video Track Layer (V1)
            if (mainClip != null) {
                val transform = KeyframeInterpolator.evaluateClip(mainClip, mainLocalMs)
                val colorFilter = buildComposeColorFilter(mainClip)
                val isSelectedMain = selectedItem == SelectedTimelineItem.MainClip(mainClip.id)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = transform.posX * stageW * 0.5f
                            translationY = transform.posY * stageH * 0.5f
                            scaleX = transform.scale
                            scaleY = transform.scale
                            rotationZ = transform.rotationDeg
                            alpha = transform.opacity
                            transformOrigin = TransformOrigin.Center
                        }
                        .pointerInput(mainClip.id, isSelectedMain) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onSelectItem(SelectedTimelineItem.MainClip(mainClip.id))
                                onDragSelectedPosition(
                                    (dragAmount.x / (stageW * 0.5f)),
                                    (dragAmount.y / (stageH * 0.5f))
                                )
                            }
                        }
                ) {
                    if (mainClip.mediaType == ClipMediaType.IMAGE) {
                        AsyncImage(
                            model = mainClip.sourceUri,
                            contentDescription = mainClip.displayName,
                            contentScale = ContentScale.Crop,
                            colorFilter = colorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isPlaying) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = videoPlayer
                                    useController = false
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val bmp = scrubbedBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = mainClip.displayName,
                                contentScale = ContentScale.Crop,
                                colorFilter = colorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            AsyncImage(
                                model = mainClip.sourceUri,
                                contentDescription = mainClip.displayName,
                                contentScale = ContentScale.Crop,
                                colorFilter = colorFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MovieCreation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            // 2. Picture-in-Picture Overlay Layer (V2)
            project.overlayClips.forEach { overlay ->
                if (playheadMs in overlay.startMs..(overlay.startMs + overlay.durationMs)) {
                    val localMs = playheadMs - overlay.startMs
                    val t = KeyframeInterpolator.evaluateOverlay(overlay, localMs)
                    val isSelected = selectedItem == SelectedTimelineItem.Overlay(overlay.id)

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (t.posX * stageW * 0.45f).roundToInt(),
                                    (t.posY * stageH * 0.45f).roundToInt()
                                )
                            }
                            .graphicsLayer {
                                scaleX = t.scale
                                scaleY = t.scale
                                rotationZ = t.rotationDeg
                                alpha = t.opacity
                            }
                            .size(width = 180.dp, height = 180.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) VioletMotion else Color.White.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectItem(SelectedTimelineItem.Overlay(overlay.id)) }
                            .pointerInput(overlay.id) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    onSelectItem(SelectedTimelineItem.Overlay(overlay.id))
                                    onDragSelectedPosition(
                                        dragAmount.x / (stageW * 0.45f),
                                        dragAmount.y / (stageH * 0.45f)
                                    )
                                }
                            }
                    ) {
                        AsyncImage(
                            model = overlay.sourceUri,
                            contentDescription = overlay.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // 3. Text & Title Overlay Layer (T1)
            project.textOverlays.forEach { textItem ->
                if (playheadMs in textItem.startMs..(textItem.startMs + textItem.durationMs)) {
                    val localMs = playheadMs - textItem.startMs
                    val t = KeyframeInterpolator.evaluateText(textItem, localMs)
                    val isSelected = selectedItem == SelectedTimelineItem.TextItem(textItem.id)
                    val fontFamily: FontFamily = when (textItem.fontStyle) {
                        TextFontStyle.MODERN_BOLD -> SpaceGroteskFontFamily
                        TextFontStyle.EDITORIAL_MONO -> JetBrainsMonoFontFamily
                        TextFontStyle.CLEAN_SANS -> PlusJakartaSansFontFamily
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (textItem.hasBackgroundPill) Color(textItem.backgroundColorHex) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.5.dp, AmberTextTrack) else null,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (t.posX * stageW * 0.42f).roundToInt(),
                                    (t.posY * stageH * 0.42f).roundToInt()
                                )
                            }
                            .graphicsLayer {
                                scaleX = t.scale
                                scaleY = t.scale
                                rotationZ = t.rotationDeg
                                alpha = t.opacity
                            }
                            .clickable { onSelectItem(SelectedTimelineItem.TextItem(textItem.id)) }
                            .pointerInput(textItem.id) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    onSelectItem(SelectedTimelineItem.TextItem(textItem.id))
                                    onDragSelectedPosition(
                                        dragAmount.x / (stageW * 0.42f),
                                        dragAmount.y / (stageH * 0.42f)
                                    )
                                }
                            }
                    ) {
                        Text(
                            text = textItem.text.ifBlank { "Text" },
                            color = Color(textItem.textColorHex),
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Subtle filter/keyframe HUD indicator in top-left of preview
            if (mainClip != null && (mainClip.colorFilter != ColorFilterPreset.ORIGINAL || mainClip.keyframes.isNotEmpty())) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioSurface.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    val badges = buildList {
                        if (mainClip.colorFilter != ColorFilterPreset.ORIGINAL) add(mainClip.colorFilter.label)
                        if (mainClip.keyframes.isNotEmpty()) add("◆ ${mainClip.keyframes.size}")
                    }.joinToString(" · ")
                    Text(
                        text = badges,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

private fun buildComposeColorFilter(clip: TimelineClip): ColorFilter? {
    val preset = clip.colorFilter
    val sat = (1f + (preset.saturationDelta + clip.saturation) / 100f).coerceIn(0f, 2.5f)
    val con = (1f + preset.contrastDelta + clip.contrast).coerceIn(0.2f, 2.2f)
    val brightOffset = (clip.brightness * 120f)
    val translate = (1f - con) * 127.5f + brightOffset

    val satMatrix = ColorMatrix().apply { setToSaturation(sat) }
    val scaleContrastMatrix = ColorMatrix(
        floatArrayOf(
            con * preset.redGain, 0f, 0f, 0f, translate,
            0f, con * preset.greenGain, 0f, 0f, translate,
            0f, 0f, con * preset.blueGain, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.timesAssign(scaleContrastMatrix)
    return ColorFilter.colorMatrix(satMatrix)
}
