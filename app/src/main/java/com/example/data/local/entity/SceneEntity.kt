package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "scenes",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("projectId"), Index("storyId")]
)
data class SceneEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val storyId: String? = null,
    val sceneOrder: Int,
    val title: String,
    val location: String = "",
    val environment: String,
    val mood: String,
    val cameraAngle: String,
    val narration: String,
    val dialogue: String,
    val imagePrompt: String,
    val negativePrompt: String,
    val durationSeconds: Int,
    val characterIdsCsv: String = "",
    val isApproved: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
