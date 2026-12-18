package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class SceneMotionEffect(val id: String, val labelEn: String, val labelMy: String) {
    NONE("NONE", "Static", "အငြိမ်"),
    ZOOM_IN("ZOOM_IN", "Zoom In", "Zoom ချဲ့"),
    ZOOM_OUT("ZOOM_OUT", "Zoom Out", "Zoom ချုံ့"),
    PAN_LEFT("PAN_LEFT", "Pan Left", "ဘယ်ရွေ့"),
    PAN_RIGHT("PAN_RIGHT", "Pan Right", "ညာရွေ့"),
    PUSH_IN("PUSH_IN", "Cinematic Push", "ရှေ့တိုး"),
    PULL_OUT("PULL_OUT", "Cinematic Pull", "နောက်ဆုတ်"),
    KEN_BURNS("KEN_BURNS", "Ken Burns", "Ken Burns");

    companion object {
        fun fromId(id: String): SceneMotionEffect =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KEN_BURNS
    }
}

enum class SceneTransitionType(val id: String, val labelEn: String, val labelMy: String) {
    CUT("CUT", "Cut", "တိုက်ရိုက်ပြောင်း"),
    CROSSFADE("CROSSFADE", "Crossfade", "Crossfade"),
    FADE_THROUGH_BLACK("FADE_THROUGH_BLACK", "Fade Through Black", "အနက်မှဖြတ်ပြောင်း"),
    DISSOLVE("DISSOLVE", "Dissolve", "Dissolve"),
    FADE_IN("FADE_IN", "Fade In", "Fade In"),
    FADE_OUT("FADE_OUT", "Fade Out", "Fade Out");

    companion object {
        fun fromId(id: String): SceneTransitionType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CROSSFADE
    }
}

@Entity(
    tableName = "scene_timeline_configs",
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
    indices = [Index(value = ["sceneId"], unique = true), Index("projectId")]
)
data class SceneTimelineConfigEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val sceneId: String,
    val motionEffect: String = SceneMotionEffect.KEN_BURNS.id,
    val transitionType: String = SceneTransitionType.CROSSFADE.id,
    val transitionDurationMs: Long = 500L,
    val imageScale: Float = 1.0f,
    val imageOffsetX: Float = 0.0f,
    val imageOffsetY: Float = 0.0f,
    val updatedAt: Long = System.currentTimeMillis()
)
