package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "scene_sound_effects",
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
data class SceneSoundEffectEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val sceneId: String,
    val title: String,
    val sourceType: String = "STUDIO_ROYALTY_FREE",
    val localAudioPath: String,
    val actualDurationMs: Long,
    val offsetInSceneMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = actualDurationMs,
    val volume: Float = 0.6f,
    val fadeInMs: Long = 150L,
    val fadeOutMs: Long = 300L,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
