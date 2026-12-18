package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class AudioTrackType(val id: String) {
    NARRATION("NARRATION"),
    BACKGROUND_MUSIC("BACKGROUND_MUSIC"),
    SOUND_EFFECT("SOUND_EFFECT")
}

@Entity(
    tableName = "audio_tracks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class AudioTrackEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val trackType: String = AudioTrackType.BACKGROUND_MUSIC.id,
    val title: String,
    val sourceType: String = "STUDIO_ROYALTY_FREE", // STUDIO_ROYALTY_FREE or USER_UPLOAD
    val localAudioPath: String,
    val actualDurationMs: Long,
    val startPositionMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = actualDurationMs,
    val volume: Float = 0.25f,
    val fadeInMs: Long = 1000L,
    val fadeOutMs: Long = 1500L,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
