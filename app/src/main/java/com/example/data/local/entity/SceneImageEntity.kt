package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "scene_images",
    foreignKeys = [
        ForeignKey(
            entity = SceneEntity::class,
            parentColumns = ["id"],
            childColumns = ["sceneId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sceneId"), Index("projectId")]
)
data class SceneImageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val sceneId: String,
    val localImagePath: String,
    val aspectRatio: String = "9:16",
    val prompt: String = "",
    val negativePrompt: String = "",
    val lighting: String = "",
    val composition: String = "",
    val cameraAngle: String = "",
    val mood: String = "",
    val sourceType: String = "AI_GENERATED", // AI_GENERATED or MANUAL_UPLOAD
    val providerUsed: String = "",
    val modelUsed: String = "",
    val usedCharacterConditioning: Boolean = false,
    val isSelectedCandidate: Boolean = true,
    val isApproved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
