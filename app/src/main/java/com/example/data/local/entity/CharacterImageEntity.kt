package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class CharacterReferenceType(val id: String, val labelEn: String, val labelMy: String) {
    PORTRAIT("PORTRAIT", "Portrait", "မျက်နှာပုံတူ"),
    FULL_BODY("FULL_BODY", "Full Body", "ကိုယ်လုံးပြည့်"),
    FACIAL_FEATURES("FACIAL_FEATURES", "Facial Features", "မျက်နှာအစိတ်အပိုင်း"),
    CLOTHING("CLOTHING", "Clothing", "ဝတ်စားဆင်ယင်မှု");

    companion object {
        fun fromId(id: String): CharacterReferenceType =
            entries.firstOrNull { it.id == id } ?: PORTRAIT
    }
}

@Entity(
    tableName = "character_images",
    foreignKeys = [
        ForeignKey(
            entity = CharacterEntity::class,
            parentColumns = ["id"],
            childColumns = ["characterId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("characterId"), Index("projectId")]
)
data class CharacterImageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val characterId: String,
    val referenceType: String = CharacterReferenceType.PORTRAIT.id,
    val localImagePath: String,
    val prompt: String = "",
    val negativePrompt: String = "",
    val sourceType: String = "MANUAL_UPLOAD", // AI_GENERATED or MANUAL_UPLOAD
    val providerUsed: String = "",
    val modelUsed: String = "",
    val isPrimary: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
