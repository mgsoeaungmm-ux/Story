package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class SubtitlePosition(val id: String, val labelEn: String, val labelMy: String) {
    BOTTOM("BOTTOM", "Bottom Safe", "အောက်ခြေ"),
    CENTER("CENTER", "Center", "အလယ်"),
    TOP("TOP", "Top Safe", "အပေါ်");

    companion object {
        fun fromId(id: String): SubtitlePosition =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BOTTOM
    }
}

@Entity(
    tableName = "subtitle_segments",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SceneEntity::class,
            parentColumns = ["id"],
            childColumns = ["sceneId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("sceneId")]
)
data class SubtitleSegmentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val sceneId: String,
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val position: String = SubtitlePosition.BOTTOM.id,
    val fontSizeSp: Float = 22f,
    val textColorHex: String = "#F5F1E8",
    val outlineColorHex: String = "#090909",
    val outlineWidthPx: Float = 4f,
    val safeMarginPx: Int = 52,
    val maxLines: Int = 2,
    val isEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)
