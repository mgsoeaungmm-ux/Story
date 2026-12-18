package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.ImageGenerationJobEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.local.entity.RenderJobEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.SceneTimelineConfigEntity
import com.example.data.local.entity.StoryEntity
import com.example.data.local.entity.SubtitleSegmentEntity
import com.example.data.local.relation.ProjectWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Transaction
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAllProjectsWithDetails(): Flow<List<ProjectWithDetails>>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProjectWithDetails(projectId: String): Flow<ProjectWithDetails?>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProjectWithDetails(projectId: String): ProjectWithDetails?

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("UPDATE projects SET title = :newTitle, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun renameProject(projectId: String, newTitle: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun setProjectArchived(projectId: String, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET status = :status, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProjectStatus(projectId: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)
}

@Dao
interface StoryDao {
    @Query("SELECT * FROM stories WHERE projectId = :projectId ORDER BY version DESC")
    fun observeStoriesForProject(projectId: String): Flow<List<StoryEntity>>

    @Query("SELECT * FROM stories WHERE projectId = :projectId ORDER BY version DESC")
    suspend fun getStoriesForProject(projectId: String): List<StoryEntity>

    @Query("SELECT COALESCE(MAX(version), 0) FROM stories WHERE projectId = :projectId")
    suspend fun getMaxVersion(projectId: String): Int

    @Query("UPDATE stories SET isCurrent = 0 WHERE projectId = :projectId")
    suspend fun clearCurrentFlag(projectId: String)

    @Query("UPDATE stories SET isCurrent = 1 WHERE id = :storyId")
    suspend fun setCurrentStory(storyId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStory(story: StoryEntity)

    @Update
    suspend fun updateStory(story: StoryEntity)
}

@Dao
interface CharacterDao {
    @Query("SELECT * FROM characters WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeCharactersForProject(projectId: String): Flow<List<CharacterEntity>>

    @Query("SELECT * FROM characters WHERE projectId = :projectId ORDER BY createdAt ASC")
    suspend fun getCharactersForProject(projectId: String): List<CharacterEntity>

    @Query("SELECT * FROM characters WHERE id = :characterId")
    suspend fun getCharacterById(characterId: String): CharacterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCharacter(character: CharacterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCharacters(characters: List<CharacterEntity>)

    @Update
    suspend fun updateCharacter(character: CharacterEntity)

    @Query("UPDATE characters SET referenceImageUri = :uri, updatedAt = :updatedAt WHERE id = :characterId")
    suspend fun updatePrimaryReferenceUri(characterId: String, uri: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM characters WHERE id = :characterId")
    suspend fun deleteCharacterById(characterId: String)

    @Query("DELETE FROM characters WHERE projectId = :projectId")
    suspend fun deleteCharactersForProject(projectId: String)
}

@Dao
interface SceneDao {
    @Query("SELECT * FROM scenes WHERE projectId = :projectId ORDER BY sceneOrder ASC")
    fun observeScenesForProject(projectId: String): Flow<List<SceneEntity>>

    @Query("SELECT * FROM scenes WHERE projectId = :projectId ORDER BY sceneOrder ASC")
    suspend fun getScenesForProject(projectId: String): List<SceneEntity>

    @Query("SELECT * FROM scenes WHERE id = :sceneId")
    suspend fun getSceneById(sceneId: String): SceneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScene(scene: SceneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScenes(scenes: List<SceneEntity>)

    @Update
    suspend fun updateScene(scene: SceneEntity)

    @Update
    suspend fun updateScenes(scenes: List<SceneEntity>)

    @Query("DELETE FROM scenes WHERE id = :sceneId")
    suspend fun deleteSceneById(sceneId: String)

    @Query("DELETE FROM scenes WHERE projectId = :projectId")
    suspend fun deleteScenesForProject(projectId: String)
}

@Dao
interface ProviderConfigDao {
    @Query("SELECT * FROM provider_configs ORDER BY isPrimary DESC, displayName ASC")
    fun observeAllConfigs(): Flow<List<ProviderConfigEntity>>

    @Query("SELECT * FROM provider_configs ORDER BY isPrimary DESC, displayName ASC")
    suspend fun getAllConfigs(): List<ProviderConfigEntity>

    @Query("SELECT * FROM provider_configs WHERE providerId = :providerId")
    suspend fun getConfigById(providerId: String): ProviderConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConfigs(configs: List<ProviderConfigEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: ProviderConfigEntity)

    @Query("UPDATE provider_configs SET isPrimary = (providerId = :providerId), updatedAt = :updatedAt")
    suspend fun setPrimaryProvider(providerId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE provider_configs SET selectedModel = :model, updatedAt = :updatedAt WHERE providerId = :providerId")
    suspend fun updateSelectedModel(providerId: String, model: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE provider_configs SET lastValidatedAt = :validatedAt, updatedAt = :validatedAt WHERE providerId = :providerId")
    suspend fun markValidated(providerId: String, validatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM provider_configs WHERE providerId = :providerId")
    suspend fun deleteConfigById(providerId: String)
}

@Dao
interface CharacterImageDao {
    @Query("SELECT * FROM character_images WHERE characterId = :characterId ORDER BY createdAt DESC")
    suspend fun getImagesForCharacter(characterId: String): List<CharacterImageEntity>

    @Query("SELECT * FROM character_images WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeImagesForProject(projectId: String): Flow<List<CharacterImageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCharacterImage(image: CharacterImageEntity)

    @Query("UPDATE character_images SET isPrimary = (id = :imageId) WHERE characterId = :characterId")
    suspend fun setPrimaryCharacterImage(characterId: String, imageId: String)

    @Query("DELETE FROM character_images WHERE id = :imageId")
    suspend fun deleteCharacterImageById(imageId: String)
}

@Dao
interface SceneImageDao {
    @Query("SELECT * FROM scene_images WHERE sceneId = :sceneId ORDER BY createdAt DESC")
    suspend fun getImagesForScene(sceneId: String): List<SceneImageEntity>

    @Query("SELECT * FROM scene_images WHERE id = :imageId")
    suspend fun getSceneImageById(imageId: String): SceneImageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSceneImage(image: SceneImageEntity)

    @Update
    suspend fun updateSceneImage(image: SceneImageEntity)

    @Query("UPDATE scene_images SET isSelectedCandidate = (id = :imageId) WHERE sceneId = :sceneId")
    suspend fun selectCandidateImage(sceneId: String, imageId: String)

    @Query("UPDATE scene_images SET isApproved = (id = :imageId), isSelectedCandidate = CASE WHEN id = :imageId THEN 1 ELSE isSelectedCandidate END WHERE sceneId = :sceneId")
    suspend fun approveSceneImage(sceneId: String, imageId: String)

    @Query("UPDATE scene_images SET isApproved = 0 WHERE sceneId = :sceneId")
    suspend fun clearSceneImageApproval(sceneId: String)

    @Query("DELETE FROM scene_images WHERE id = :imageId")
    suspend fun deleteSceneImageById(imageId: String)
}

@Dao
interface ImageJobDao {
    @Query("SELECT * FROM image_generation_jobs ORDER BY createdAt DESC")
    fun observeAllJobs(): Flow<List<ImageGenerationJobEntity>>

    @Query("SELECT * FROM image_generation_jobs WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeJobsForProject(projectId: String): Flow<List<ImageGenerationJobEntity>>

    @Query("SELECT * FROM image_generation_jobs WHERE id = :jobId")
    suspend fun getJobById(jobId: String): ImageGenerationJobEntity?

    @Query("SELECT * FROM image_generation_jobs WHERE status IN ('QUEUED', 'RUNNING')")
    suspend fun getPendingJobs(): List<ImageGenerationJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: ImageGenerationJobEntity)

    @Update
    suspend fun updateJob(job: ImageGenerationJobEntity)

    @Query("UPDATE image_generation_jobs SET status = :status, progress = :progress, errorMessage = :errorMessage, resultImagePath = :resultPath, updatedAt = :updatedAt WHERE id = :jobId")
    suspend fun updateJobStatus(
        jobId: String,
        status: String,
        progress: Int,
        errorMessage: String? = null,
        resultPath: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM image_generation_jobs WHERE id = :jobId")
    suspend fun deleteJobById(jobId: String)
}

@Dao
interface SceneAudioDao {
    @Query("SELECT * FROM scene_audio WHERE projectId = :projectId ORDER BY audioStartTimeMs ASC")
    suspend fun getAudiosForProject(projectId: String): List<SceneAudioEntity>

    @Query("SELECT * FROM scene_audio WHERE sceneId = :sceneId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestAudioForScene(sceneId: String): SceneAudioEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceAudio(audio: SceneAudioEntity)

    @Update
    suspend fun updateAudio(audio: SceneAudioEntity)

    @Query("UPDATE scene_audio SET isApproved = :approved, updatedAt = :updatedAt WHERE id = :audioId")
    suspend fun setAudioApproved(audioId: String, approved: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM scene_audio WHERE id = :audioId")
    suspend fun deleteAudioById(audioId: String)
}

@Dao
interface AudioTrackDao {
    @Query("SELECT * FROM audio_tracks WHERE projectId = :projectId ORDER BY createdAt ASC")
    suspend fun getTracksForProject(projectId: String): List<AudioTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: AudioTrackEntity)

    @Update
    suspend fun updateTrack(track: AudioTrackEntity)

    @Query("DELETE FROM audio_tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: String)
}

@Dao
interface SceneSfxDao {
    @Query("SELECT * FROM scene_sound_effects WHERE projectId = :projectId ORDER BY offsetInSceneMs ASC")
    suspend fun getSfxForProject(projectId: String): List<SceneSoundEffectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSfx(sfx: SceneSoundEffectEntity)

    @Update
    suspend fun updateSfx(sfx: SceneSoundEffectEntity)

    @Query("DELETE FROM scene_sound_effects WHERE id = :sfxId")
    suspend fun deleteSfxById(sfxId: String)
}

@Dao
interface TimelineConfigDao {
    @Query("SELECT * FROM scene_timeline_configs WHERE projectId = :projectId")
    suspend fun getConfigsForProject(projectId: String): List<SceneTimelineConfigEntity>

    @Query("SELECT * FROM scene_timeline_configs WHERE sceneId = :sceneId LIMIT 1")
    suspend fun getConfigForScene(sceneId: String): SceneTimelineConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: SceneTimelineConfigEntity)
}

@Dao
interface SubtitleDao {
    @Query("SELECT * FROM subtitle_segments WHERE projectId = :projectId ORDER BY startTimeMs ASC")
    suspend fun getSubtitlesForProject(projectId: String): List<SubtitleSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtitles(subtitles: List<SubtitleSegmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubtitle(subtitle: SubtitleSegmentEntity)

    @Query("DELETE FROM subtitle_segments WHERE projectId = :projectId")
    suspend fun deleteSubtitlesForProject(projectId: String)

    @Query("DELETE FROM subtitle_segments WHERE id = :subtitleId")
    suspend fun deleteSubtitleById(subtitleId: String)
}

@Dao
interface RenderJobDao {
    @Query("SELECT * FROM render_jobs ORDER BY createdAt DESC")
    fun observeAllRenderJobs(): Flow<List<RenderJobEntity>>

    @Query("SELECT * FROM render_jobs WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeRenderJobsForProject(projectId: String): Flow<List<RenderJobEntity>>

    @Query("SELECT * FROM render_jobs WHERE id = :jobId")
    suspend fun getRenderJobById(jobId: String): RenderJobEntity?

    @Query("SELECT * FROM render_jobs WHERE status IN ('QUEUED', 'RUNNING')")
    suspend fun getInterruptedJobs(): List<RenderJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRenderJob(job: RenderJobEntity)

    @Update
    suspend fun updateRenderJob(job: RenderJobEntity)

    @Query("UPDATE render_jobs SET status = :status, progress = :progress, statusMessage = :statusMessage, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :jobId")
    suspend fun updateRenderProgress(
        jobId: String,
        status: String,
        progress: Int,
        statusMessage: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE render_jobs SET galleryUri = :galleryUri, updatedAt = :updatedAt WHERE id = :jobId")
    suspend fun updateGalleryUri(
        jobId: String,
        galleryUri: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM render_jobs WHERE id = :jobId")
    suspend fun deleteRenderJobById(jobId: String)
}

@Dao
interface VoiceComparisonDao {
    @Query("SELECT * FROM voice_comparison_entries WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeComparisonsForProject(projectId: String): Flow<List<com.example.data.local.entity.VoiceComparisonEntryEntity>>

    @Query("SELECT * FROM voice_comparison_entries WHERE projectId = :projectId ORDER BY createdAt DESC")
    suspend fun getComparisonsForProject(projectId: String): List<com.example.data.local.entity.VoiceComparisonEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComparisons(entries: List<com.example.data.local.entity.VoiceComparisonEntryEntity>)

    @Update
    suspend fun updateComparison(entry: com.example.data.local.entity.VoiceComparisonEntryEntity)

    @Query("DELETE FROM voice_comparison_entries WHERE projectId = :projectId")
    suspend fun clearComparisonsForProject(projectId: String)
}
