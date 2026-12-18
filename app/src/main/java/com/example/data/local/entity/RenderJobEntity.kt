package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "render_jobs",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("status")]
)
data class RenderJobEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val title: String,
    val resolutionLabel: String = "720x1280",
    val width: Int = 720,
    val height: Int = 1280,
    val fps: Int = 30,
    val videoCodec: String = "H.264",
    val audioCodec: String = "AAC",
    val audioSampleRate: Int = 48000,
    val engineUsed: String = "FFMPEG",
    val workRequestId: String = "",
    val status: String = "QUEUED", // QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED
    val progress: Int = 0,
    val statusMessage: String = "",
    val outputFilePath: String? = null,
    val galleryUri: String? = null,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
