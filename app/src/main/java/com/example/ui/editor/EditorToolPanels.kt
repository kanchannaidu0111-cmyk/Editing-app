package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.TransformState
import com.example.model.AspectRatioPreset
import com.example.model.ClipAnimation
import com.example.model.ColorFilterPreset
import com.example.model.EasingType
import com.example.model.TextFontStyle
import com.example.model.VideoProject
import com.example.ui.components.formatTimecode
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
import kotlin.math.abs

@Composable
fun TransportAndKeyframeBar(
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    hasSelectedTransformable: Boolean,
    hasKeyframeAtPlayhead: Boolean,
    onTogglePlayPause: () -> Unit,
    onStepFrame: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleKeyframe: () -> Unit,
    onJumpKeyframe: (Boolean) -> Unit
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Timecode
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = formatTimecode(playheadMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    fontSize = 11.sp
                )
                Text(
                    text = "/ ${formatTimecode(totalDurationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }

            // Center: Frame Step + Play/Pause + Keyframe Diamond Control
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { onStepFrame(false) },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronLeft,
                        contentDescription = "Previous frame",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = ElectricCyan,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_pause),
                            tint = StudioObsidian,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { onStepFrame(true) },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = "Next frame",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (hasSelectedTransformable) {
                    Surface(
                        onClick = onToggleKeyframe,
                        shape = RoundedCornerShape(10.dp),
                        color = if (hasKeyframeAtPlayhead) CoralKeyframe else StudioSurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (hasKeyframeAtPlayhead) CoralKeyframe else CoralKeyframe.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .height(34.dp)
                            .testTag("toggle_keyframe_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Diamond,
                                contentDescription = stringResource(R.string.cd_add_keyframe),
                                tint = if (hasKeyframeAtPlayhead) Color.White else CoralKeyframe,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (hasKeyframeAtPlayhead) "KF" else "+KF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasKeyframeAtPlayhead) Color.White else CoralKeyframe,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Right: Undo / Redo & Keyframe Jump
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasSelectedTransformable) {
                    IconButton(
                        onClick = { onJumpKeyframe(false) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronLeft,
                            contentDescription = "Previous keyframe",
                            tint = CoralKeyframe,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onJumpKeyframe(true) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Next keyframe",
                            tint = CoralKeyframe,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.size(36.dp).testTag("undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.cd_undo),
                        tint = if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.size(36.dp).testTag("redo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.cd_redo),
                        tint = if (canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ContextualInspectorPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel
) {
    val project = uiState.project ?: return
    val panel = uiState.activePanel
    val sel = uiState.selectedItem

    AnimatedVisibility(visible = panel != EditorToolPanel.NONE) {
        Surface(
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val header = when (panel) {
                        EditorToolPanel.KEYFRAME -> "Keyframe & Transform"
                        EditorToolPanel.ANIMATION -> "Motion Animation"
                        EditorToolPanel.ADJUST -> "Color Grade & Filters"
                        EditorToolPanel.SPEED_AUDIO -> "Speed & Audio Mix"
                        EditorToolPanel.TEXT_STYLE -> "Text & Title Style"
                        EditorToolPanel.CANVAS_RATIO -> "Canvas Aspect Ratio"
                        EditorToolPanel.NONE -> ""
                    }
                    Text(text = header, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                    IconButton(
                        onClick = { viewModel.setActivePanel(EditorToolPanel.NONE) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close inspector", modifier = Modifier.size(18.dp))
                    }
                }

                when (panel) {
                    EditorToolPanel.KEYFRAME -> {
                        val t = viewModel.currentEvaluatedTransformForSelected() ?: TransformState()
                        val (localMs, _) = viewModel.getSelectedLocalTimeMs() ?: (0L to 1000L)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "At ${formatTimecode(localMs)} inside clip",
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralKeyframe
                            )
                            Surface(
                                onClick = { viewModel.toggleKeyframeAtPlayhead() },
                                shape = RoundedCornerShape(8.dp),
                                color = CoralKeyframe.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, CoralKeyframe)
                            ) {
                                Text(
                                    text = "◆ Toggle Keyframe",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralKeyframe,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        StudioCompactSlider(
                            label = "Scale",
                            valueText = String.format(Locale.US, "%.2fx", t.scale),
                            value = t.scale,
                            range = 0.25f..2.5f,
                            onValueChange = { viewModel.updateTransformAtPlayhead(scale = it) }
                        )
                        StudioCompactSlider(
                            label = "Rotate",
                            valueText = "${t.rotationDeg.toInt()}°",
                            value = t.rotationDeg,
                            range = -180f..180f,
                            onValueChange = { viewModel.updateTransformAtPlayhead(rotationDeg = it) }
                        )
                        StudioCompactSlider(
                            label = "Opacity",
                            valueText = "${(t.opacity * 100).toInt()}%",
                            value = t.opacity,
                            range = 0.1f..1f,
                            onValueChange = { viewModel.updateTransformAtPlayhead(opacity = it) }
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(EasingType.entries) { easing ->
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.updateTransformAtPlayhead(easing = easing) },
                                    label = { Text(easing.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    EditorToolPanel.ANIMATION -> {
                        val currentAnim = when (sel) {
                            is SelectedTimelineItem.MainClip ->
                                project.clips.find { it.id == sel.id }?.animationIn ?: ClipAnimation.NONE
                            is SelectedTimelineItem.Overlay ->
                                project.overlayClips.find { it.id == sel.id }?.animationIn ?: ClipAnimation.NONE
                            is SelectedTimelineItem.TextItem ->
                                project.textOverlays.find { it.id == sel.id }?.animationIn ?: ClipAnimation.NONE
                            else -> ClipAnimation.NONE
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ClipAnimation.entries) { anim ->
                                val selected = anim == currentAnim
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updateSelectedAnimation(animIn = anim) },
                                    label = { Text(anim.label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = VioletMotion.copy(alpha = 0.22f),
                                        selectedLabelColor = VioletMotion
                                    )
                                )
                            }
                        }
                    }

                    EditorToolPanel.ADJUST -> {
                        val clip = (sel as? SelectedTimelineItem.MainClip)?.let { s ->
                            project.clips.find { it.id == s.id }
                        }
                        if (clip != null) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ColorFilterPreset.entries) { preset ->
                                    val selected = preset == clip.colorFilter
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.updateSelectedColorGrading(preset = preset) },
                                        label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                            selectedLabelColor = ElectricCyan
                                        )
                                    )
                                }
                            }
                            StudioCompactSlider(
                                label = "Brightness",
                                valueText = String.format(Locale.US, "%+.2f", clip.brightness),
                                value = clip.brightness,
                                range = -0.5f..0.5f,
                                onValueChange = { viewModel.updateSelectedColorGrading(brightness = it) }
                            )
                            StudioCompactSlider(
                                label = "Contrast",
                                valueText = String.format(Locale.US, "%+.2f", clip.contrast),
                                value = clip.contrast,
                                range = -0.4f..0.7f,
                                onValueChange = { viewModel.updateSelectedColorGrading(contrast = it) }
                            )
                            StudioCompactSlider(
                                label = "Saturation",
                                valueText = "${clip.saturation.toInt()}",
                                value = clip.saturation,
                                range = -100f..100f,
                                onValueChange = { viewModel.updateSelectedColorGrading(saturation = it) }
                            )
                        } else {
                            Text("Select a main video/photo clip to color grade.", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    EditorToolPanel.SPEED_AUDIO -> {
                        when (sel) {
                            is SelectedTimelineItem.MainClip -> {
                                val clip = project.clips.find { it.id == sel.id }
                                if (clip != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { spd ->
                                            FilterChip(
                                                selected = abs(clip.speed - spd) < 0.05f,
                                                onClick = { viewModel.updateSelectedSpeedAndAudio(speed = spd) },
                                                label = { Text("${spd}x", style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    StudioCompactSlider(
                                        label = "Speed",
                                        valueText = String.format(Locale.US, "%.2fx", clip.speed),
                                        value = clip.speed,
                                        range = 0.25f..4.0f,
                                        onValueChange = { viewModel.updateSelectedSpeedAndAudio(speed = it) }
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(
                                                imageVector = if (clip.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                                contentDescription = null,
                                                tint = EmeraldAudio,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text("Clip Audio", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Switch(
                                            checked = !clip.isMuted,
                                            onCheckedChange = { viewModel.updateSelectedSpeedAndAudio(isMuted = !it) }
                                        )
                                    }
                                    if (!clip.isMuted) {
                                        StudioCompactSlider(
                                            label = "Volume",
                                            valueText = "${(clip.volume * 100).toInt()}%",
                                            value = clip.volume,
                                            range = 0f..1.5f,
                                            onValueChange = { viewModel.updateSelectedSpeedAndAudio(volume = it) }
                                        )
                                    }
                                }
                            }
                            is SelectedTimelineItem.AudioTrack -> {
                                val audio = project.audioTracks.find { it.id == sel.id }
                                if (audio != null) {
                                    StudioCompactSlider(
                                        label = "Track Vol",
                                        valueText = "${(audio.volume * 100).toInt()}%",
                                        value = audio.volume,
                                        range = 0f..1.5f,
                                        onValueChange = { viewModel.updateSelectedSpeedAndAudio(volume = it) }
                                    )
                                }
                            }
                            else -> Text("Select a video clip or audio track.", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    EditorToolPanel.TEXT_STYLE -> {
                        val txt = (sel as? SelectedTimelineItem.TextItem)?.let { s ->
                            project.textOverlays.find { it.id == s.id }
                        }
                        if (txt != null) {
                            OutlinedTextField(
                                value = txt.text,
                                onValueChange = { viewModel.updateSelectedTextStyle(text = it) },
                                label = { Text("Overlay Text") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AmberTextTrack,
                                    unfocusedBorderColor = StudioBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("text_overlay_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextFontStyle.entries.forEach { font ->
                                        FilterChip(
                                            selected = txt.fontStyle == font,
                                            onClick = { viewModel.updateSelectedTextStyle(fontStyle = font) },
                                            label = { Text(font.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0xFFFFFFFF, 0xFF00E5C3, 0xFFFF6B4A, 0xFFF5A623).forEach { hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .clickable { viewModel.updateSelectedTextStyle(textColorHex = hex) }
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("Select a text title on the timeline or stage.", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    EditorToolPanel.CANVAS_RATIO -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AspectRatioPreset.entries) { ratio ->
                                val selected = ratio == project.aspectRatio
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setAspectRatio(ratio) },
                                    label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                        selectedLabelColor = ElectricCyan
                                    )
                                )
                            }
                        }
                    }

                    EditorToolPanel.NONE -> {}
                }
            }
        }
    }
}

@Composable
fun EditorBottomToolDock(
    selectedItem: SelectedTimelineItem?,
    activePanel: EditorToolPanel,
    onAddClip: () -> Unit,
    onAddOverlay: () -> Unit,
    onAddText: () -> Unit,
    onAddAudio: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onOpenPanel: (EditorToolPanel) -> Unit
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selectedItem != null) {
                item {
                    DockToolButton(
                        icon = Icons.Filled.ContentCut,
                        label = "Split",
                        accent = ElectricCyan,
                        onClick = onSplit,
                        tag = "tool_split"
                    )
                }
                if (selectedItem !is SelectedTimelineItem.AudioTrack) {
                    item {
                        DockToolButton(
                            icon = Icons.Filled.Diamond,
                            label = "Keyframe",
                            accent = CoralKeyframe,
                            isActive = activePanel == EditorToolPanel.KEYFRAME,
                            onClick = { onOpenPanel(EditorToolPanel.KEYFRAME) },
                            tag = "tool_keyframe"
                        )
                    }
                    item {
                        DockToolButton(
                            icon = Icons.Filled.Animation,
                            label = "Animate",
                            accent = VioletMotion,
                            isActive = activePanel == EditorToolPanel.ANIMATION,
                            onClick = { onOpenPanel(EditorToolPanel.ANIMATION) },
                            tag = "tool_animate"
                        )
                    }
                }
                if (selectedItem is SelectedTimelineItem.MainClip) {
                    item {
                        DockToolButton(
                            icon = Icons.Filled.Tune,
                            label = "Adjust",
                            accent = ElectricCyan,
                            isActive = activePanel == EditorToolPanel.ADJUST,
                            onClick = { onOpenPanel(EditorToolPanel.ADJUST) },
                            tag = "tool_adjust"
                        )
                    }
                }
                if (selectedItem is SelectedTimelineItem.MainClip || selectedItem is SelectedTimelineItem.AudioTrack) {
                    item {
                        DockToolButton(
                            icon = Icons.Filled.Speed,
                            label = "Speed/Vol",
                            accent = EmeraldAudio,
                            isActive = activePanel == EditorToolPanel.SPEED_AUDIO,
                            onClick = { onOpenPanel(EditorToolPanel.SPEED_AUDIO) },
                            tag = "tool_speed_audio"
                        )
                    }
                }
                if (selectedItem is SelectedTimelineItem.TextItem) {
                    item {
                        DockToolButton(
                            icon = Icons.Filled.Subtitles,
                            label = "Edit Text",
                            accent = AmberTextTrack,
                            isActive = activePanel == EditorToolPanel.TEXT_STYLE,
                            onClick = { onOpenPanel(EditorToolPanel.TEXT_STYLE) },
                            tag = "tool_text_style"
                        )
                    }
                }
                item {
                    DockToolButton(
                        icon = Icons.Filled.ContentCopy,
                        label = "Duplicate",
                        accent = MaterialTheme.colorScheme.onSurface,
                        onClick = onDuplicate,
                        tag = "tool_duplicate"
                    )
                }
                item {
                    DockToolButton(
                        icon = Icons.Filled.DeleteOutline,
                        label = "Delete",
                        accent = CoralKeyframe,
                        onClick = onDelete,
                        tag = "tool_delete"
                    )
                }
            }

            item {
                DockToolButton(
                    icon = Icons.Filled.Add,
                    label = "Add Clip",
                    accent = ElectricCyan,
                    onClick = onAddClip,
                    tag = "tool_add_clip"
                )
            }
            item {
                DockToolButton(
                    icon = Icons.Filled.Layers,
                    label = "Overlay",
                    accent = VioletMotion,
                    onClick = onAddOverlay,
                    tag = "tool_add_overlay"
                )
            }
            item {
                DockToolButton(
                    icon = Icons.Filled.Subtitles,
                    label = "Text",
                    accent = AmberTextTrack,
                    onClick = onAddText,
                    tag = "tool_add_text"
                )
            }
            item {
                DockToolButton(
                    icon = Icons.Filled.MusicNote,
                    label = "Audio",
                    accent = EmeraldAudio,
                    onClick = onAddAudio,
                    tag = "tool_add_audio"
                )
            }
            item {
                DockToolButton(
                    icon = Icons.Filled.AspectRatio,
                    label = "Ratio",
                    accent = MaterialTheme.colorScheme.onSurface,
                    isActive = activePanel == EditorToolPanel.CANVAS_RATIO,
                    onClick = { onOpenPanel(EditorToolPanel.CANVAS_RATIO) },
                    tag = "tool_ratio"
                )
            }
        }
    }
}

@Composable
private fun DockToolButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    isActive: Boolean = false,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) accent.copy(alpha = 0.18f) else StudioSurfaceElevated,
        border = BorderStroke(1.dp, if (isActive) accent else StudioBorder),
        modifier = Modifier
            .width(68.dp)
            .height(54.dp)
            .testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) accent else MaterialTheme.colorScheme.onSurface,
                fontSize = 9.5.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StudioCompactSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(68.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(46.dp)
        )
    }
}
