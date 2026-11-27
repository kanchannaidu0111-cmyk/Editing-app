package com.example.ui.export

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FrameForgeDatabase
import com.example.data.ProjectRepository
import com.example.media.ExportUiState
import com.example.media.VideoExportManager
import com.example.model.ExportBitrateQuality
import com.example.model.ExportCodec
import com.example.model.ExportConfig
import com.example.model.ExportResolution
import com.example.model.VideoProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ExportViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProjectRepository(
        FrameForgeDatabase.getInstance(application).projectDao()
    )
    private val exportManager = VideoExportManager(application)

    private val _project = MutableStateFlow<VideoProject?>(null)
    val project: StateFlow<VideoProject?> = _project.asStateFlow()

    private val _config = MutableStateFlow(ExportConfig())
    val config: StateFlow<ExportConfig> = _config.asStateFlow()

    val exportState: StateFlow<ExportUiState> = exportManager.exportState

    fun loadProject(projectId: String) {
        viewModelScope.launch {
            _project.value = repository.getProject(projectId)
        }
    }

    fun setResolution(resolution: ExportResolution) {
        _config.update { it.copy(resolution = resolution) }
    }

    fun setFps(fps: Int) {
        _config.update { it.copy(fps = fps) }
    }

    fun setCodec(codec: ExportCodec) {
        _config.update { it.copy(codec = codec) }
    }

    fun setQuality(quality: ExportBitrateQuality) {
        _config.update { it.copy(quality = quality) }
    }

    fun startExport() {
        val currentProject = _project.value ?: return
        exportManager.startExport(currentProject, _config.value) { record ->
            viewModelScope.launch {
                repository.recordExport(record)
            }
        }
    }

    fun cancelExport() {
        exportManager.cancelExport()
    }

    fun resetExportState() {
        exportManager.resetState()
    }

    override fun onCleared() {
        super.onCleared()
        exportManager.cancelExport()
    }
}
