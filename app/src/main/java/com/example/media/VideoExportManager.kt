package com.example.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.ExportedVideoEntity
import com.example.model.ExportConfig
import com.example.model.VideoProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.util.UUID

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(
        val progressPercent: Int,
        val stageLabel: String
    ) : ExportUiState
    data class Completed(
        val record: ExportedVideoEntity
    ) : ExportUiState
    data class Failed(
        val message: String
    ) : ExportUiState
}

@OptIn(UnstableApi::class)
class VideoExportManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    fun resetState() {
        _exportState.value = ExportUiState.Idle
    }

    fun startExport(
        project: VideoProject,
        config: ExportConfig,
        onCompleted: (ExportedVideoEntity) -> Unit
    ) {
        if (project.clips.isEmpty()) {
            _exportState.value = ExportUiState.Failed("Add at least one video or image clip before exporting.")
            return
        }

        cancelExport()
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeTitle = project.title.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "FrameForge" }
        val outFile = File(exportDir, "${safeTitle}_${System.currentTimeMillis()}.mp4")

        val composition = Media3CompositionBuilder.buildForExport(context, project, config)
        val (width, height) = config.resolution.computeOutputDimensions(project.aspectRatio)

        _exportState.value = ExportUiState.Exporting(
            progressPercent = 0,
            stageLabel = "Preparing ${width}x${height} · ${config.fps}fps (${config.codec.label})"
        )

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(config.targetBitrateBps())
                    .build()
            )
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(config.codec.mimeType)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopProgressPolling()
                    activeTransformer = null
                    val galleryUri = saveToMediaStore(outFile, safeTitle)
                    val record = ExportedVideoEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = project.id,
                        projectTitle = project.title,
                        filePath = outFile.absolutePath,
                        contentUri = galleryUri?.toString(),
                        resolutionLabel = "${config.resolution.label} (${width}x${height})",
                        fps = config.fps,
                        codecLabel = config.codec.label,
                        fileSizeBytes = outFile.length(),
                        durationMs = exportResult.durationMs.takeIf { it > 0L } ?: project.totalDurationMs,
                        createdAt = System.currentTimeMillis()
                    )
                    _exportState.value = ExportUiState.Completed(record)
                    onCompleted(record)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopProgressPolling()
                    activeTransformer = null
                    outFile.delete()
                    _exportState.value = ExportUiState.Failed(
                        exportException.localizedMessage ?: "Export failed during hardware encoding."
                    )
                }
            })
            .build()

        activeTransformer = transformer
        mainHandler.post {
            runCatching {
                transformer.start(composition, outFile.absolutePath)
                startProgressPolling(transformer, width, height, config)
            }.onFailure { err ->
                stopProgressPolling()
                activeTransformer = null
                outFile.delete()
                _exportState.value = ExportUiState.Failed(
                    err.localizedMessage ?: "Unable to start export pipeline."
                )
            }
        }
    }

    fun cancelExport() {
        stopProgressPolling()
        val toCancel = activeTransformer
        activeTransformer = null
        if (toCancel != null) {
            mainHandler.post {
                runCatching { toCancel.cancel() }
            }
        }
        if (_exportState.value is ExportUiState.Exporting) {
            _exportState.value = ExportUiState.Idle
        }
    }

    private fun startProgressPolling(
        transformer: Transformer,
        width: Int,
        height: Int,
        config: ExportConfig
    ) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(0, 99)
                    _exportState.value = ExportUiState.Exporting(
                        progressPercent = pct,
                        stageLabel = "Rendering ${width}x${height} @ ${config.fps}fps"
                    )
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 250L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun saveToMediaStore(sourceFile: File, title: String): Uri? {
        if (!sourceFile.exists() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "${title}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FrameForge")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }
}
