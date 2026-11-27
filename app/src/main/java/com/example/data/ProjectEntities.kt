package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "video_projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val aspectRatioName: String,
    val durationMs: Long,
    val clipCount: Int,
    val projectJson: String,
    val thumbnailPath: String?,
    val updatedAt: Long
)

@Entity(tableName = "exported_videos")
data class ExportedVideoEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectTitle: String,
    val filePath: String,
    val contentUri: String?,
    val resolutionLabel: String,
    val fps: Int,
    val codecLabel: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val createdAt: Long
)
