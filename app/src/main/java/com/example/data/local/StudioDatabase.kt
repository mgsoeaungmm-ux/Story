package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AudioTrackDao
import com.example.data.local.dao.CharacterDao
import com.example.data.local.dao.CharacterImageDao
import com.example.data.local.dao.ImageJobDao
import com.example.data.local.dao.ProjectDao
import com.example.data.local.dao.ProviderConfigDao
import com.example.data.local.dao.SceneAudioDao
import com.example.data.local.dao.SceneDao
import com.example.data.local.dao.SceneImageDao
import com.example.data.local.dao.SceneSfxDao
import com.example.data.local.dao.StoryDao
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.ImageGenerationJobEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.StoryEntity
import com.example.domain.model.AiProviderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ProjectEntity::class,
        StoryEntity::class,
        CharacterEntity::class,
        SceneEntity::class,
        ProviderConfigEntity::class,
        CharacterImageEntity::class,
        SceneImageEntity::class,
        ImageGenerationJobEntity::class,
        SceneAudioEntity::class,
        AudioTrackEntity::class,
        SceneSoundEffectEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun storyDao(): StoryDao
    abstract fun characterDao(): CharacterDao
    abstract fun sceneDao(): SceneDao
    abstract fun providerConfigDao(): ProviderConfigDao
    abstract fun characterImageDao(): CharacterImageDao
    abstract fun sceneImageDao(): SceneImageDao
    abstract fun imageJobDao(): ImageJobDao
    abstract fun sceneAudioDao(): SceneAudioDao
    abstract fun audioTrackDao(): AudioTrackDao
    abstract fun sceneSfxDao(): SceneSfxDao

    companion object {
        private const val DB_NAME = "ai_story_studio.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `character_images` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `projectId` TEXT NOT NULL,
                        `characterId` TEXT NOT NULL,
                        `referenceType` TEXT NOT NULL,
                        `localImagePath` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `negativePrompt` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `providerUsed` TEXT NOT NULL,
                        `modelUsed` TEXT NOT NULL,
                        `isPrimary` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`characterId`) REFERENCES `characters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_character_images_characterId` ON `character_images` (`characterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_character_images_projectId` ON `character_images` (`projectId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scene_images` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `projectId` TEXT NOT NULL,
                        `sceneId` TEXT NOT NULL,
                        `localImagePath` TEXT NOT NULL,
                        `aspectRatio` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `negativePrompt` TEXT NOT NULL,
                        `lighting` TEXT NOT NULL,
                        `composition` TEXT NOT NULL,
                        `cameraAngle` TEXT NOT NULL,
                        `mood` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `providerUsed` TEXT NOT NULL,
                        `modelUsed` TEXT NOT NULL,
                        `usedCharacterConditioning` INTEGER NOT NULL,
                        `isSelectedCandidate` INTEGER NOT NULL,
                        `isApproved` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_images_sceneId` ON `scene_images` (`sceneId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_images_projectId` ON `scene_images` (`projectId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `image_generation_jobs` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `projectId` TEXT NOT NULL,
                        `targetType` TEXT NOT NULL,
                        `targetId` TEXT NOT NULL,
                        `targetSubType` TEXT NOT NULL,
                        `targetTitle` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `negativePrompt` TEXT NOT NULL,
                        `aspectRatio` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `workRequestId` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `progress` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        `resultImagePath` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_image_generation_jobs_projectId` ON `image_generation_jobs` (`projectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_image_generation_jobs_status` ON `image_generation_jobs` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scene_audio` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `projectId` TEXT NOT NULL,
                        `sceneId` TEXT NOT NULL,
                        `narrationText` TEXT NOT NULL,
                        `voiceId` TEXT NOT NULL,
                        `providerUsed` TEXT NOT NULL,
                        `endpointUsed` TEXT NOT NULL,
                        `localAudioPath` TEXT NOT NULL,
                        `actualDurationMs` INTEGER NOT NULL,
                        `audioStartTimeMs` INTEGER NOT NULL,
                        `audioEndTimeMs` INTEGER NOT NULL,
                        `volume` REAL NOT NULL,
                        `isApproved` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_audio_sceneId` ON `scene_audio` (`sceneId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_audio_projectId` ON `scene_audio` (`projectId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audio_tracks` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `projectId` TEXT NOT NULL,
                        `trackType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `localAudioPath` TEXT NOT NULL,
                        `actualDurationMs` INTEGER NOT NULL,
                        `startPositionMs` INTEGER NOT NULL,
                        `trimStartMs` INTEGER NOT NULL,
                        `trimEndMs` INTEGER NOT NULL,
                        `volume` REAL NOT NULL,
                        `fadeInMs` INTEGER NOT NULL,
                        `fadeOutMs` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_tracks_projectId` ON `audio_tracks` (`projectId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scene_sound_effects` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `projectId` TEXT NOT NULL,
                        `sceneId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `localAudioPath` TEXT NOT NULL,
                        `actualDurationMs` INTEGER NOT NULL,
                        `offsetInSceneMs` INTEGER NOT NULL,
                        `trimStartMs` INTEGER NOT NULL,
                        `trimEndMs` INTEGER NOT NULL,
                        `volume` REAL NOT NULL,
                        `fadeInMs` INTEGER NOT NULL,
                        `fadeOutMs` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_sound_effects_sceneId` ON `scene_sound_effects` (`sceneId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_sound_effects_projectId` ON `scene_sound_effects` (`projectId`)")
            }
        }

        fun create(context: Context): StudioDatabase {
            lateinit var db: StudioDatabase
            db = Room.databaseBuilder(
                context.applicationContext,
                StudioDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaultProviders(db.providerConfigDao())
                        }
                    }
                })
                .build()
            return db
        }

        suspend fun seedDefaultProviders(dao: ProviderConfigDao) {
            if (dao.getAllConfigs().isEmpty()) {
                dao.insertConfigs(defaultProviderConfigs())
            }
        }

        fun defaultProviderConfigs(): List<ProviderConfigEntity> = listOf(
            ProviderConfigEntity(
                providerId = AiProviderType.GROQ.id,
                displayName = "Groq Cloud API",
                baseUrl = "https://api.groq.com/openai/v1/",
                selectedModel = "llama-3.3-70b-versatile",
                isPrimary = true,
                isEnabled = true,
                supportsVisionConditioning = false
            ),
            ProviderConfigEntity(
                providerId = AiProviderType.GEMINI.id,
                displayName = "Google Gemini API",
                baseUrl = "https://generativelanguage.googleapis.com/",
                selectedModel = "gemini-2.5-flash",
                isPrimary = false,
                isEnabled = true,
                supportsVisionConditioning = true
            )
        )
    }
}
