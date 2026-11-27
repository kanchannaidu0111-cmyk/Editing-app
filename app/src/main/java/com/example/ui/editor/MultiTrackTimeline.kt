package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.ThumbnailExtractor
import com.example.model.AudioTrackItem
import com.example.model.Keyframe
import com.example.model.OverlayClip
import com.example.model.TextOverlayItem
import com.example.model.TimelineClip
import com.example.model.VideoProject
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.CoralKeyframe
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAudio
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VioletMotion
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun MultiTrackTimeline(
    project: VideoProject,
    playheadMs: Long,
    isPlaying: Boolean,
    pxPerSecond: Float,
    selectedItem: SelectedTimelineItem?,
    onScrubMs: (Long) -> Unit,
    onSelectItem: (SelectedTimelineItem) -> Unit,
    onAddMainClip: () -> Unit,
    onAddOverlay: () -> Unit,
    onAddText: () -> Unit,
    onAddAudio: () -> Unit,
    onTrimMainClip: (clipId: String, trimStartMs: Long, trimEndMs: Long) -> Unit,
    onShiftOverlay: (id: String, startMs: Long, durMs: Long) -> Unit,
    onShiftText: (id: String, startMs: Long, durMs: Long) -> Unit,
    onShiftAudio: (id: String, startMs: Long, durMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val dpPerSecond = pxPerSecond.dp
    val totalMs = project.totalDurationMs.coerceAtLeast(4000L)
    val contentWidthDp = ((totalMs / 1000f) * pxPerSecond).dp + 80.dp

    // Sync scroll position from playhead when playing or when user taps jump buttons
    LaunchedEffect(playheadMs, pxPerSecond) {
        if (!scrollState.isScrollInProgress) {
            val targetPx = with(density) { ((playheadMs / 1000f) * pxPerSecond).dp.toPx() }.roundToInt()
            if (kotlin.math.abs(scrollState.value - targetPx) > 2) {
                scrollState.scrollTo(targetPx)
            }
        }
    }

    // Sync playhead from user horizontal scroll drag
    LaunchedEffect(scrollState.value, scrollState.isScrollInProgress, pxPerSecond) {
        if (scrollState.isScrollInProgress && !isPlaying) {
            val ms = with(density) {
                ((scrollState.value.toDp().value / pxPerSecond) * 1000f).roundToLong()
            }.coerceIn(0L, project.totalDurationMs)
            onScrubMs(ms)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioObsidian)
    ) {
        val halfViewportDp = maxWidth / 2f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
            ) {
                Row(modifier = Modifier.padding(bottom = 12.dp)) {
                    // Leading center-playhead padding
                    Spacer(modifier = Modifier.width(halfViewportDp))

                    Column(
                        modifier = Modifier.width(contentWidthDp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Time Ruler
                        TimelineRuler(
                            totalDurationMs = totalMs,
                            pxPerSecond = pxPerSecond
                        )

                        // 2. Track V1: Main Video Track
                        MainVideoTrackRow(
                            clips = project.clips,
                            pxPerSecond = pxPerSecond,
                            selectedItem = selectedItem,
                            onSelect = { onSelectItem(SelectedTimelineItem.MainClip(it)) },
                            onTrim = onTrimMainClip,
                            onAddMainClip = onAddMainClip
                        )

                        // 3. Track V2: Overlay / PiP Track
                        OverlayTrackRow(
                            overlays = project.overlayClips,
                            pxPerSecond = pxPerSecond,
                            selectedItem = selectedItem,
                            onSelect = { onSelectItem(SelectedTimelineItem.Overlay(it)) },
                            onShift = onShiftOverlay,
                            onAddOverlay = onAddOverlay
                        )

                        // 4. Track T1: Text & Titles Track
                        TextTrackRow(
                            textOverlays = project.textOverlays,
                            pxPerSecond = pxPerSecond,
                            selectedItem = selectedItem,
                            onSelect = { onSelectItem(SelectedTimelineItem.TextItem(it)) },
                            onShift = onShiftText,
                            onAddText = onAddText
                        )

                        // 5. Track A1: Audio & Waveform Track
                        AudioTrackRow(
                            audioTracks = project.audioTracks,
                            pxPerSecond = pxPerSecond,
                            selectedItem = selectedItem,
                            onSelect = { onSelectItem(SelectedTimelineItem.AudioTrack(it)) },
                            onShift = onShiftAudio,
                            onAddAudio = onAddAudio
                        )
                    }

                    // Trailing center-playhead padding
                    Spacer(modifier = Modifier.width(halfViewportDp))
                }
            }
        }

        // Fixed Center Laser Playhead
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight()
                .width(16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                // Top playhead diamond/cap
                val cap = Path().apply {
                    moveTo(centerX - 6.dp.toPx(), 0f)
                    lineTo(centerX + 6.dp.toPx(), 0f)
                    lineTo(centerX + 6.dp.toPx(), 7.dp.toPx())
                    lineTo(centerX, 14.dp.toPx())
                    lineTo(centerX - 6.dp.toPx(), 7.dp.toPx())
                    close()
                }
                drawPath(cap, color = ElectricCyan)
                // Vertical laser line
                drawLine(
                    color = ElectricCyan,
                    start = Offset(centerX, 12.dp.toPx()),
                    end = Offset(centerX, size.height),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // Floating Track Labels on Left Edge
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, top = 28.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            TrackChipBadge("V1", ElectricCyan)
            TrackChipBadge("PiP", VioletMotion)
            TrackChipBadge("TXT", AmberTextTrack)
            TrackChipBadge("AUD", EmeraldAudio)
        }
    }
}

@Composable
private fun TrackChipBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = StudioSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontSize = 9.sp,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun TimelineRuler(
    totalDurationMs: Long,
    pxPerSecond: Float
) {
    val seconds = ((totalDurationMs / 1000L) + 2L).toInt()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val secPx = pxPerSecond.dp.toPx()
            val tickColor = Color(0xFF636D82)
            for (s in 0..seconds) {
                val x = s * secPx
                drawLine(
                    color = tickColor,
                    start = Offset(x, size.height - 9.dp.toPx()),
                    end = Offset(x, size.height),
                    strokeWidth = 1.2.dp.toPx()
                )
                if (s < seconds) {
                    val halfX = x + secPx * 0.5f
                    drawLine(
                        color = tickColor.copy(alpha = 0.45f),
                        start = Offset(halfX, size.height - 5.dp.toPx()),
                        end = Offset(halfX, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
        }
        for (s in 0..seconds) {
            val offsetDp = (s * pxPerSecond).dp
            Text(
                text = String.format(Locale.US, "%02d:%02d", s / 60, s % 60),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 9.sp,
                modifier = Modifier.offset(x = offsetDp + 3.dp, y = 1.dp)
            )
        }
    }
}

@Composable
private fun MainVideoTrackRow(
    clips: List<TimelineClip>,
    pxPerSecond: Float,
    selectedItem: SelectedTimelineItem?,
    onSelect: (String) -> Unit,
    onTrim: (clipId: String, trimStartMs: Long, trimEndMs: Long) -> Unit,
    onAddMainClip: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        clips.forEach { clip ->
            val clipWidthDp = ((clip.effectiveDurationMs / 1000f) * pxPerSecond).dp.coerceAtLeast(36.dp)
            val isSelected = selectedItem == SelectedTimelineItem.MainClip(clip.id)

            MainClipTile(
                clip = clip,
                widthDp = clipWidthDp,
                pxPerSecond = pxPerSecond,
                isSelected = isSelected,
                onClick = { onSelect(clip.id) },
                onTrim = onTrim
            )
        }

        Spacer(modifier = Modifier.width(6.dp))
        Surface(
            onClick = onAddMainClip,
            shape = RoundedCornerShape(10.dp),
            color = StudioSurfaceElevated,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            modifier = Modifier
                .size(40.dp)
                .testTag("timeline_add_main_clip")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Add video or photo clip",
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MainClipTile(
    clip: TimelineClip,
    widthDp: Dp,
    pxPerSecond: Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTrim: (clipId: String, trimStartMs: Long, trimEndMs: Long) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var filmstrip by remember(clip.id, clip.sourceUri, clip.trimStartMs, clip.trimEndMs) {
        mutableStateOf<List<ImageBitmap>>(emptyList())
    }
    LaunchedEffect(clip.sourceUri, clip.trimStartMs, clip.trimEndMs) {
        filmstrip = ThumbnailExtractor.extractFilmstrip(
            context = context,
            uriString = clip.sourceUri,
            mediaType = clip.mediaType,
            trimStartMs = clip.trimStartMs,
            trimEndMs = clip.trimEndMs,
            frameCount = 5
        )
    }

    Box(
        modifier = Modifier
            .width(widthDp)
            .fillMaxHeight()
            .padding(end = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurfaceElevated)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) ElectricCyan else StudioBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .testTag("main_clip_${clip.id}")
    ) {
        // Filmstrip frames
        if (filmstrip.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                filmstrip.forEach { bmp ->
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // Subtle dark overlay for legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
        )

        // Clip label & speed chip
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xB30B0D12)
            ) {
                Text(
                    text = clip.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            if (kotlin.math.abs(clip.speed - 1f) > 0.05f) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = ElectricCyan.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx", clip.speed),
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioObsidian,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        // Keyframe Diamond Markers
        KeyframeDiamondsOverlay(
            keyframes = clip.keyframes,
            durationMs = clip.effectiveDurationMs,
            pxPerSecond = pxPerSecond,
            modifier = Modifier.align(Alignment.BottomStart)
        )

        // Left & Right Trim Handles when selected
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(14.dp)
                    .fillMaxHeight()
                    .background(ElectricCyan)
                    .pointerInput(clip.id, clip.trimStartMs, clip.trimEndMs, pxPerSecond) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaDp = with(density) { dragAmount.toDp().value }
                            val deltaMs = ((deltaDp / pxPerSecond) * 1000f * clip.speed).roundToLong()
                            onTrim(clip.id, clip.trimStartMs + deltaMs, clip.trimEndMs)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 2.dp, height = 18.dp)
                        .background(StudioObsidian, RoundedCornerShape(1.dp))
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(14.dp)
                    .fillMaxHeight()
                    .background(ElectricCyan)
                    .pointerInput(clip.id, clip.trimStartMs, clip.trimEndMs, pxPerSecond) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val deltaDp = with(density) { dragAmount.toDp().value }
                            val deltaMs = ((deltaDp / pxPerSecond) * 1000f * clip.speed).roundToLong()
                            onTrim(clip.id, clip.trimStartMs, clip.trimEndMs + deltaMs)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 2.dp, height = 18.dp)
                        .background(StudioObsidian, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}

@Composable
private fun OverlayTrackRow(
    overlays: List<OverlayClip>,
    pxPerSecond: Float,
    selectedItem: SelectedTimelineItem?,
    onSelect: (String) -> Unit,
    onShift: (id: String, startMs: Long, durMs: Long) -> Unit,
    onAddOverlay: () -> Unit
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        if (overlays.isEmpty()) {
            Surface(
                onClick = onAddOverlay,
                shape = RoundedCornerShape(8.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, VioletMotion.copy(alpha = 0.35f)),
                modifier = Modifier
                    .padding(start = 36.dp)
                    .height(30.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.Layers, contentDescription = null, tint = VioletMotion, modifier = Modifier.size(14.dp))
                    Text("Add PiP / Overlay", style = MaterialTheme.typography.labelSmall, color = VioletMotion)
                }
            }
        } else {
            overlays.forEach { ov ->
                val startDp = ((ov.startMs / 1000f) * pxPerSecond).dp
                val widthDp = ((ov.durationMs / 1000f) * pxPerSecond).dp.coerceAtLeast(42.dp)
                val isSelected = selectedItem == SelectedTimelineItem.Overlay(ov.id)
                Box(
                    modifier = Modifier
                        .offset(x = startDp)
                        .width(widthDp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(VioletMotion.copy(alpha = 0.25f))
                        .border(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) VioletMotion else VioletMotion.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelect(ov.id) }
                        .pointerInput(ov.id, ov.startMs, pxPerSecond) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { dragAmount.toDp().value }
                                val deltaMs = ((deltaDp / pxPerSecond) * 1000f).roundToLong()
                                onShift(ov.id, ov.startMs + deltaMs, ov.durationMs)
                            }
                        }
                ) {
                    Text(
                        text = ov.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 8.dp)
                    )
                    KeyframeDiamondsOverlay(
                        keyframes = ov.keyframes,
                        durationMs = ov.durationMs,
                        pxPerSecond = pxPerSecond,
                        modifier = Modifier.align(Alignment.BottomStart)
                    )
                }
            }
        }
    }
}

@Composable
private fun TextTrackRow(
    textOverlays: List<TextOverlayItem>,
    pxPerSecond: Float,
    selectedItem: SelectedTimelineItem?,
    onSelect: (String) -> Unit,
    onShift: (id: String, startMs: Long, durMs: Long) -> Unit,
    onAddText: () -> Unit
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        if (textOverlays.isEmpty()) {
            Surface(
                onClick = onAddText,
                shape = RoundedCornerShape(8.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, AmberTextTrack.copy(alpha = 0.35f)),
                modifier = Modifier
                    .padding(start = 36.dp)
                    .height(30.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.Subtitles, contentDescription = null, tint = AmberTextTrack, modifier = Modifier.size(14.dp))
                    Text("Add Text / Title", style = MaterialTheme.typography.labelSmall, color = AmberTextTrack)
                }
            }
        } else {
            textOverlays.forEach { txt ->
                val startDp = ((txt.startMs / 1000f) * pxPerSecond).dp
                val widthDp = ((txt.durationMs / 1000f) * pxPerSecond).dp.coerceAtLeast(44.dp)
                val isSelected = selectedItem == SelectedTimelineItem.TextItem(txt.id)
                Box(
                    modifier = Modifier
                        .offset(x = startDp)
                        .width(widthDp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(AmberTextTrack.copy(alpha = 0.22f))
                        .border(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) AmberTextTrack else AmberTextTrack.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelect(txt.id) }
                        .pointerInput(txt.id, txt.startMs, pxPerSecond) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { dragAmount.toDp().value }
                                val deltaMs = ((deltaDp / pxPerSecond) * 1000f).roundToLong()
                                onShift(txt.id, txt.startMs + deltaMs, txt.durationMs)
                            }
                        }
                ) {
                    Text(
                        text = txt.text.ifBlank { "Text" },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 8.dp)
                    )
                    KeyframeDiamondsOverlay(
                        keyframes = txt.keyframes,
                        durationMs = txt.durationMs,
                        pxPerSecond = pxPerSecond,
                        modifier = Modifier.align(Alignment.BottomStart)
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioTrackRow(
    audioTracks: List<AudioTrackItem>,
    pxPerSecond: Float,
    selectedItem: SelectedTimelineItem?,
    onSelect: (String) -> Unit,
    onShift: (id: String, startMs: Long, durMs: Long) -> Unit,
    onAddAudio: () -> Unit
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
    ) {
        if (audioTracks.isEmpty()) {
            Surface(
                onClick = onAddAudio,
                shape = RoundedCornerShape(8.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, EmeraldAudio.copy(alpha = 0.35f)),
                modifier = Modifier
                    .padding(start = 36.dp)
                    .height(30.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = EmeraldAudio, modifier = Modifier.size(14.dp))
                    Text("Add Audio Track", style = MaterialTheme.typography.labelSmall, color = EmeraldAudio)
                }
            }
        } else {
            audioTracks.forEach { audio ->
                val startDp = ((audio.startMs / 1000f) * pxPerSecond).dp
                val widthDp = ((audio.durationMs / 1000f) * pxPerSecond).dp.coerceAtLeast(48.dp)
                val isSelected = selectedItem == SelectedTimelineItem.AudioTrack(audio.id)
                Box(
                    modifier = Modifier
                        .offset(x = startDp)
                        .width(widthDp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(EmeraldAudio.copy(alpha = 0.16f))
                        .border(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) EmeraldAudio else EmeraldAudio.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelect(audio.id) }
                        .pointerInput(audio.id, audio.startMs, pxPerSecond) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { dragAmount.toDp().value }
                                val deltaMs = ((deltaDp / pxPerSecond) * 1000f).roundToLong()
                                onShift(audio.id, audio.startMs + deltaMs, audio.durationMs)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 4.dp)) {
                        val peaks = if (audio.waveformPeaks.isNotEmpty()) audio.waveformPeaks else List(32) { 0.45f }
                        val barCount = peaks.size
                        val step = size.width / barCount.coerceAtLeast(1)
                        val barW = (step * 0.62f).coerceAtLeast(2f)
                        peaks.forEachIndexed { index, peak ->
                            val h = (size.height * peak * audio.volume.coerceIn(0.2f, 1.2f)).coerceIn(3f, size.height)
                            val x = index * step
                            val y = (size.height - h) / 2f
                            drawRoundRect(
                                color = EmeraldAudio.copy(alpha = 0.72f),
                                topLeft = Offset(x, y),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(2f, 2f)
                            )
                        }
                    }
                    Text(
                        text = audio.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyframeDiamondsOverlay(
    keyframes: List<Keyframe>,
    durationMs: Long,
    pxPerSecond: Float,
    modifier: Modifier = Modifier
) {
    if (keyframes.isEmpty()) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        keyframes.forEach { kf ->
            val clampedMs = kf.timeOffsetMs.coerceIn(0L, durationMs)
            val offsetDp = ((clampedMs / 1000f) * pxPerSecond).dp - 5.dp
            Canvas(
                modifier = Modifier
                    .offset(x = offsetDp.coerceAtLeast(2.dp), y = 1.dp)
                    .size(10.dp)
            ) {
                val path = Path().apply {
                    moveTo(size.width / 2f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(size.width / 2f, size.height)
                    lineTo(0f, size.height / 2f)
                    close()
                }
                drawPath(path, color = CoralKeyframe)
            }
        }
    }
}
