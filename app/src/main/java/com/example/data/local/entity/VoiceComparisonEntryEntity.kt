package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "voice_comparison_entries",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("engineId")]
)
data class VoiceComparisonEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val engineId: String,
    val engineName: String,
    val voiceId: String,
    val testSentence: String,
    val localAudioPath: String? = null,
    val processedAudioPath: String? = null,
    val actualDurationMs: Long = 0L,
    val generationSpeedMs: Long = 0L,
    val naturalnessRating: Int = 0, // 0..5
    val pronunciationRating: Int = 0, // 0..5
    val isFavorite: Boolean = false,
    val networkDependency: String = "",
    val memoryUsageNote: String = "",
    val reliabilityNote: String = "",
    val isSuccess: Boolean = false,
    val errorDetails: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
