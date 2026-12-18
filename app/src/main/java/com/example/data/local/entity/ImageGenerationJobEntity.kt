package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "image_generation_jobs",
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
data class ImageGenerationJobEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val targetType: String, // SCENE or CHARACTER
    val targetId: String,
    val targetSubType: String = "", // e.g., PORTRAIT / FULL_BODY for character, or sceneOrder
    val targetTitle: String = "",
    val prompt: String,
    val negativePrompt: String = "",
    val aspectRatio: String = "9:16",
    val providerId: String,
    val modelId: String,
    val workRequestId: String = "",
    val status: String = "QUEUED", // QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED
    val progress: Int = 0,
    val errorMessage: String? = null,
    val resultImagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
