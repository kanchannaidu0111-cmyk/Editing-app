package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import kotlin.math.abs

@Composable
fun EditorScreen(
    projectId: String,
    viewModel: EditorViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToExport: (String) -> Unit
) {
    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val project = uiState.project
    val snackbarHostState = remember { SnackbarHostState() }
    var showRenameDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    BackHandler {
        if (uiState.activePanel != EditorToolPanel.NONE) {
            viewModel.setActivePanel(EditorToolPanel.NONE)
        } else {
            viewModel.pausePlayback()
            onNavigateBack()
        }
    }

    val addClipsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addMainMediaClips(uris)
    }

    val addOverlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.addOverlayClip(uri)
    }

    val addAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.addAudioTrack(uri)
    }

    Scaffold(
        containerColor = StudioObsidian,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            EditorTopBar(
                title = project?.title ?: "Loading...",
                aspectRatioLabel = project?.aspectRatio?.label ?: "9:16",
                zoomPxPerSec = uiState.timelinePxPerSecond,
                onBack = {
                    viewModel.pausePlayback()
                    onNavigateBack()
                },
                onRenameClick = { showRenameDialog = true },
                onCycleZoom = {
                    val nextZoom = when {
                        uiState.timelinePxPerSecond < 70f -> 95f
                        uiState.timelinePxPerSecond < 130f -> 150f
                        else -> 56f
                    }
                    viewModel.setTimelineZoom(nextZoom)
                },
                onExport = {
                    viewModel.pausePlayback()
                    onNavigateToExport(projectId)
                }
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading || project == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ElectricCyan)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                // 1. Live Interactive Preview Canvas
                PreviewStage(
                    project = project,
                    playheadMs = uiState.playheadMs,
                    isPlaying = uiState.isPlaying,
                    selectedItem = uiState.selectedItem,
                    onSelectItem = { viewModel.selectItem(it) },
                    onDragSelectedPosition = { dx, dy ->
                        val cur = viewModel.currentEvaluatedTransformForSelected()
                        if (cur != null) {
                            viewModel.updateTransformAtPlayhead(
                                posX = cur.posX + dx,
                                posY = cur.posY + dy
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.46f)
                )

                // 2. Transport + Keyframe Diamond Bar
                val hasTransformable = uiState.selectedItem != null &&
                    uiState.selectedItem !is SelectedTimelineItem.AudioTrack
                val hasKfAtPlayhead = remember(uiState.playheadMs, uiState.selectedItem, project) {
                    val localInfo = viewModel.getSelectedLocalTimeMs() ?: return@remember false
                    val localMs = localInfo.first
                    when (val sel = uiState.selectedItem) {
                        is SelectedTimelineItem.MainClip ->
                            project.clips.find { it.id == sel.id }?.keyframes?.any { abs(it.timeOffsetMs - localMs) <= 90L } == true
                        is SelectedTimelineItem.Overlay ->
                            project.overlayClips.find { it.id == sel.id }?.keyframes?.any { abs(it.timeOffsetMs - localMs) <= 90L } == true
                        is SelectedTimelineItem.TextItem ->
                            project.textOverlays.find { it.id == sel.id }?.keyframes?.any { abs(it.timeOffsetMs - localMs) <= 90L } == true
                        else -> false
                    }
                }

                TransportAndKeyframeBar(
                    playheadMs = uiState.playheadMs,
                    totalDurationMs = project.totalDurationMs,
                    isPlaying = uiState.isPlaying,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    hasSelectedTransformable = hasTransformable,
                    hasKeyframeAtPlayhead = hasKfAtPlayhead,
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onStepFrame = { fwd -> viewModel.stepFrame(fwd) },
                    onUndo = { viewModel.undo() },
                    onRedo = { viewModel.redo() },
                    onToggleKeyframe = { viewModel.toggleKeyframeAtPlayhead() },
                    onJumpKeyframe = { next -> viewModel.jumpToKeyframe(next) }
                )

                // 3. Multi-Track Timeline
                MultiTrackTimeline(
                    project = project,
                    playheadMs = uiState.playheadMs,
                    isPlaying = uiState.isPlaying,
                    pxPerSecond = uiState.timelinePxPerSecond,
                    selectedItem = uiState.selectedItem,
                    onScrubMs = { viewModel.setPlayheadMs(it) },
                    onSelectItem = { viewModel.selectItem(it) },
                    onAddMainClip = {
                        addClipsLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onAddOverlay = {
                        addOverlayLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onAddText = { viewModel.addTextOverlay() },
                    onAddAudio = { addAudioLauncher.launch("audio/*") },
                    onTrimMainClip = { id, s, e -> viewModel.trimMainClip(id, s, e) },
                    onShiftOverlay = { id, s, d -> viewModel.shiftOverlayTiming(id, s, d) },
                    onShiftText = { id, s, d -> viewModel.shiftTextTiming(id, s, d) },
                    onShiftAudio = { id, s, d -> viewModel.shiftAudioTiming(id, s, d) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.54f)
                )

                // 4. Contextual Inspector Drawer
                ContextualInspectorPanel(uiState = uiState, viewModel = viewModel)

                // 5. Bottom Studio Dock
                EditorBottomToolDock(
                    selectedItem = uiState.selectedItem,
                    activePanel = uiState.activePanel,
                    onAddClip = {
                        addClipsLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onAddOverlay = {
                        addOverlayLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onAddText = { viewModel.addTextOverlay() },
                    onAddAudio = { addAudioLauncher.launch("audio/*") },
                    onSplit = { viewModel.splitSelectedAtPlayhead() },
                    onDuplicate = { viewModel.duplicateSelectedItem() },
                    onDelete = { viewModel.deleteSelectedItem() },
                    onOpenPanel = { panel -> viewModel.setActivePanel(panel) }
                )
            }
        }
    }

    if (showRenameDialog && project != null) {
        var draftTitle by remember(project.title) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = StudioSurface,
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    label = { Text("Project Title") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameProject(draftTitle)
                        showRenameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EditorTopBar(
    title: String,
    aspectRatioLabel: String,
    zoomPxPerSec: Float,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onCycleZoom: () -> Unit,
    onExport: () -> Unit
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("editor_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clickable(onClick = onRenameClick)
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Rename project",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onCycleZoom,
                    shape = RoundedCornerShape(8.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ZoomIn,
                            contentDescription = "Cycle timeline zoom",
                            tint = ElectricCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${(zoomPxPerSec / 84f).let { String.format(java.util.Locale.US, "%.1fx", it) }}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Text(
                        text = aspectRatioLabel,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                Button(
                    onClick = onExport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = StudioObsidian
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("export_nav_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileUpload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
