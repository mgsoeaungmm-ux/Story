package com.example.data.local.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.ImageGenerationJobEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.RenderJobEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.SceneTimelineConfigEntity
import com.example.data.local.entity.StoryEntity
import com.example.data.local.entity.SubtitleSegmentEntity

data class ProjectWithDetails(
    @Embedded val project: ProjectEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val stories: List<StoryEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val characters: List<CharacterEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val scenes: List<SceneEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val characterImages: List<CharacterImageEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val sceneImages: List<SceneImageEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val imageJobs: List<ImageGenerationJobEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val sceneAudios: List<SceneAudioEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val audioTracks: List<AudioTrackEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val sceneSoundEffects: List<SceneSoundEffectEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val timelineConfigs: List<SceneTimelineConfigEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val subtitles: List<SubtitleSegmentEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val renderJobs: List<RenderJobEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId"
    )
    val voiceComparisons: List<com.example.data.local.entity.VoiceComparisonEntryEntity> = emptyList()
) {
    val currentStory: StoryEntity?
        get() = stories.firstOrNull { it.isCurrent } ?: stories.maxByOrNull { it.version }

    val orderedScenes: List<SceneEntity>
        get() = scenes.sortedBy { it.sceneOrder }

    val orderedSubtitles: List<SubtitleSegmentEntity>
        get() = subtitles.sortedBy { it.startTimeMs }

    val orderedRenderJobs: List<RenderJobEntity>
        get() = renderJobs.sortedByDescending { it.createdAt }

    fun timelineConfigForScene(sceneId: String): SceneTimelineConfigEntity =
        timelineConfigs.firstOrNull { it.sceneId == sceneId }
            ?: SceneTimelineConfigEntity(projectId = project.id, sceneId = sceneId)

    fun imagesForCharacter(characterId: String): List<CharacterImageEntity> =
        characterImages.filter { it.characterId == characterId }.sortedByDescending { it.createdAt }

    fun imagesForScene(sceneId: String): List<SceneImageEntity> =
        sceneImages.filter { it.sceneId == sceneId }.sortedByDescending { it.createdAt }

    fun approvedImageForScene(sceneId: String): SceneImageEntity? =
        sceneImages.firstOrNull { it.sceneId == sceneId && it.isApproved }

    fun selectedImageForScene(sceneId: String): SceneImageEntity? =
        approvedImageForScene(sceneId)
            ?: sceneImages.firstOrNull { it.sceneId == sceneId && it.isSelectedCandidate }
            ?: sceneImages.filter { it.sceneId == sceneId }.maxByOrNull { it.createdAt }

    fun audioForScene(sceneId: String): SceneAudioEntity? =
        sceneAudios.filter { it.sceneId == sceneId }.maxByOrNull { it.updatedAt }

    fun sfxForScene(sceneId: String): List<SceneSoundEffectEntity> =
        sceneSoundEffects.filter { it.sceneId == sceneId }.sortedBy { it.offsetInSceneMs }
}
