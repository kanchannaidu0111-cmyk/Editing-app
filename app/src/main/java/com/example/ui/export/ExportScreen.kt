package com.example.ui.export

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.media.ExportUiState
import com.example.model.ExportBitrateQuality
import com.example.model.ExportCodec
import com.example.model.ExportResolution
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatShortDuration
import com.example.ui.theme.CoralKeyframe
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAudio
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VioletMotion
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    projectId: String,
    viewModel: ExportViewModel,
    onNavigateBack: () -> Unit
) {
    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
    }

    val project by viewModel.project.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    BackHandler {
        if (exportState is ExportUiState.Exporting) {
            viewModel.cancelExport()
        }
        onNavigateBack()
    }

    Scaffold(
        containerColor = StudioObsidian,
        topBar = {
            TopAppBar(
                title = { Text("Export High-Res Video", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (exportState is ExportUiState.Exporting) viewModel.cancelExport()
                        onNavigateBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioSurface)
            )
        }
    ) { innerPadding ->
        val proj = project
        if (proj == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Loading project...")
            }
            return@Scaffold
        }

        val (outW, outH) = config.resolution.computeOutputDimensions(proj.aspectRatio)
        val estMb = ((config.targetBitrateBps() / 8.0) * (proj.totalDurationMs / 1000.0) / (1024.0 * 1024.0))
            .coerceAtLeast(0.5)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Summary Banner
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(proj.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${proj.aspectRatio.label} · ${formatShortDuration(proj.totalDurationMs)} · ${proj.clips.size} main clips",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ElectricCyan.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "${outW}×${outH}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Active / Completed / Failed State Card
                when (val state = exportState) {
                    is ExportUiState.Exporting -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                                border = BorderStroke(1.dp, ElectricCyan)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(state.stageLabel, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${state.progressPercent}%",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ElectricCyan
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { state.progressPercent / 100f },
                                        color = ElectricCyan,
                                        trackColor = StudioBorder,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.cancelExport() },
                                        border = BorderStroke(1.dp, CoralKeyframe),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralKeyframe),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Cancel Render")
                                    }
                                }
                            }
                        }
                    }

                    is ExportUiState.Completed -> {
                        item {
                            ExportCompletedCard(
                                filePath = state.record.filePath,
                                contentUri = state.record.contentUri,
                                resolutionLabel = state.record.resolutionLabel,
                                fileSizeBytes = state.record.fileSizeBytes,
                                onShare = {
                                    val file = File(state.record.filePath)
                                    val shareUri = if (file.exists()) {
                                        FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                    } else {
                                        state.record.contentUri?.let { Uri.parse(it) }
                                    }
                                    if (shareUri != null) {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "video/mp4"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Exported Video"))
                                    }
                                },
                                onRenderAnother = { viewModel.resetExportState() }
                            )
                        }
                    }

                    is ExportUiState.Failed -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = CoralKeyframe.copy(alpha = 0.14f)),
                                border = BorderStroke(1.dp, CoralKeyframe)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = CoralKeyframe)
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    ExportUiState.Idle -> {}
                }

                // Resolution Selector
                item {
                    Text(
                        text = "RESOLUTION",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportResolution.entries.forEach { res ->
                            val selected = config.resolution == res
                            val (rw, rh) = res.computeOutputDimensions(proj.aspectRatio)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) ElectricCyan.copy(alpha = 0.14f) else StudioSurface,
                                border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = exportState !is ExportUiState.Exporting) {
                                        viewModel.setResolution(res)
                                    }
                                    .testTag("export_res_${res.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = res.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = res.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${rw}×${rh}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Frame Rate, Codec & Bitrate Quality
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("FRAME RATE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(24, 30, 60).forEach { fps ->
                                    FilterChip(
                                        selected = config.fps == fps,
                                        onClick = { viewModel.setFps(fps) },
                                        enabled = exportState !is ExportUiState.Exporting,
                                        label = { Text("$fps fps", style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                            selectedLabelColor = ElectricCyan
                                        )
                                    )
                                }
                            }

                            Text("VIDEO CODEC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExportCodec.entries.forEach { codec ->
                                    FilterChip(
                                        selected = config.codec == codec,
                                        onClick = { viewModel.setCodec(codec) },
                                        enabled = exportState !is ExportUiState.Exporting,
                                        label = { Text(codec.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = VioletMotion.copy(alpha = 0.2f),
                                            selectedLabelColor = VioletMotion
                                        )
                                    )
                                }
                            }

                            Text("BITRATE QUALITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExportBitrateQuality.entries.forEach { q ->
                                    FilterChip(
                                        selected = config.quality == q,
                                        onClick = { viewModel.setQuality(q) },
                                        enabled = exportState !is ExportUiState.Exporting,
                                        label = { Text(q.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldAudio.copy(alpha = 0.2f),
                                            selectedLabelColor = EmeraldAudio
                                        )
                                    )
                                }
                            }

                            Text(
                                text = String.format(
                                    java.util.Locale.US,
                                    "Target bitrate: %.1f Mbps · Est. size: ~%.1f MB",
                                    config.targetBitrateBps() / 1_000_000.0,
                                    estMb
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Export CTA Button
                if (exportState !is ExportUiState.Exporting) {
                    item {
                        Button(
                            onClick = { viewModel.startExport() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = StudioObsidian
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("start_export_button")
                        ) {
                            Icon(Icons.Filled.Hd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Render ${config.resolution.label} MP4",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun ExportCompletedCard(
    filePath: String,
    contentUri: String?,
    resolutionLabel: String,
    fileSizeBytes: Long,
    onShare: () -> Unit,
    onRenderAnother: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(filePath) {
        ExoPlayer.Builder(context).build().apply {
            val file = File(filePath)
            val uri = if (file.exists()) Uri.fromFile(file) else Uri.parse(contentUri ?: "")
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        border = BorderStroke(1.dp, EmeraldAudio)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldAudio)
                Column {
                    Text("Export Complete!", style = MaterialTheme.typography.titleSmall, color = EmeraldAudio)
                    Text(
                        text = "$resolutionLabel · ${formatFileSize(fileSizeBytes)} · Saved to Movies/FrameForge",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = StudioObsidian
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share MP4")
                }
                OutlinedButton(
                    onClick = onRenderAnother,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("New Settings")
                }
            }
        }
    }
}
