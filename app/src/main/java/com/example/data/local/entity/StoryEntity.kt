package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "stories",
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
data class StoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val version: Int = 1,
    val title: String,
    val summary: String,
    val completeStory: String,
    val characterRelationships: String,
    val providerUsed: String,
    val modelUsed: String,
    val isCurrent: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
