package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "scene_audio",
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
data class SceneAudioEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val sceneId: String,
    val narrationText: String,
    val voiceId: String,
    val providerUsed: String = "NARA_MINI_V1",
    val endpointUsed: String = "",
    val localAudioPath: String,
    val processedAudioPath: String? = null,
    val actualDurationMs: Long,
    val audioStartTimeMs: Long = 0L,
    val audioEndTimeMs: Long = actualDurationMs,
    val volume: Float = 1.0f,
    val isApproved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
