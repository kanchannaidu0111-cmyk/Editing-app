package com.example.data

import com.example.model.VideoProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class ProjectRepository(private val dao: ProjectDao) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val allProjects: Flow<List<VideoProject>> = dao.observeAllProjects().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }.getOrNull()
        }
    }

    val allExports: Flow<List<ExportedVideoEntity>> = dao.observeAllExports()

    suspend fun getProject(id: String): VideoProject? {
        val entity = dao.getProjectById(id) ?: return null
        return runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }.getOrNull()
    }

    suspend fun saveProject(project: VideoProject) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        val encoded = json.encodeToString(VideoProject.serializer(), updated)
        dao.upsertProject(
            ProjectEntity(
                id = updated.id,
                title = updated.title,
                aspectRatioName = updated.aspectRatio.label,
                durationMs = updated.totalDurationMs,
                clipCount = updated.clips.size + updated.overlayClips.size,
                projectJson = encoded,
                thumbnailPath = updated.thumbnailPath,
                updatedAt = updated.updatedAt
            )
        )
    }

    suspend fun deleteProject(id: String) {
        dao.deleteProjectById(id)
    }

    suspend fun recordExport(export: ExportedVideoEntity) {
        dao.insertExport(export)
    }

    suspend fun deleteExport(id: String) {
        dao.deleteExportById(id)
    }
}
