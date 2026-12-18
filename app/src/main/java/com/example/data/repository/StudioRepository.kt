package com.example.data.repository

import android.net.Uri
import com.example.data.ai.AiOrchestrator
import com.example.data.ai.CustomHttpImageProvider
import com.example.data.ai.HuggingFaceImageProvider
import com.example.data.ai.LocalMyanmarTtsProviders
import com.example.data.ai.MyanmarTtsOrchestrator
import com.example.data.ai.NaraMiniTtsProvider
import com.example.data.local.StudioDatabase
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.AudioTrackType
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.CharacterReferenceType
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
import com.example.data.local.entity.SubtitlePosition
import com.example.data.local.entity.SubtitleSegmentEntity
import com.example.data.local.entity.VoiceComparisonEntryEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.AudioProcessingPipeline
import com.example.data.media.MediaStorageManager
import com.example.data.media.ProcessedAudioReport
import com.example.data.media.StudioBuiltInAudioPreset
import com.example.data.security.EncryptedApiKeyStore
import com.example.data.security.ImageProviderSettings
import com.example.data.security.MultiTtsSettings
import com.example.data.security.ProviderPolicySettings
import com.example.domain.audio.AudioSyncEngine
import com.example.domain.audio.AudioSyncResult
import com.example.domain.model.AiProviderType
import com.example.domain.model.CharacterIdentitySpec
import com.example.domain.model.CloudflareModelCatalogItem
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.GradioSchemaInfo
import com.example.domain.model.ImageAspectRatio
import com.example.domain.model.ImageProviderCheckResult
import com.example.domain.model.ImageProviderType
import com.example.domain.model.ProviderUsageSnapshot
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
import com.example.domain.prompt.CharacterConsistencyPromptBuilder
import com.example.domain.subtitle.MyanmarSubtitleEngine
import com.example.domain.timeline.TimelineCalculationEngine
import com.example.ui.strings.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID

data class TtsSceneGenerationOutcome(
    val audio: SceneAudioEntity,
    val fallbackNotice: String? = null
)

class StudioRepository(
    private val database: StudioDatabase,
    private val keyStore: EncryptedApiKeyStore,
    private val aiOrchestrator: AiOrchestrator,
    private val mediaStorage: MediaStorageManager,
    private val hfImageProvider: HuggingFaceImageProvider,
    private val customImageProvider: CustomHttpImageProvider,
    private val naraTtsProvider: NaraMiniTtsProvider,
    private val ttsOrchestrator: MyanmarTtsOrchestrator,
    private val localTtsProviders: LocalMyanmarTtsProviders,
    private val audioPipeline: AudioProcessingPipeline
) {
    private val projectDao = database.projectDao()
    private val storyDao = database.storyDao()
    private val characterDao = database.characterDao()
    private val sceneDao = database.sceneDao()
    private val providerConfigDao = database.providerConfigDao()
    private val characterImageDao = database.characterImageDao()
    private val sceneImageDao = database.sceneImageDao()
    private val imageJobDao = database.imageJobDao()
    private val sceneAudioDao = database.sceneAudioDao()
    private val audioTrackDao = database.audioTrackDao()
    private val sceneSfxDao = database.sceneSfxDao()
    private val timelineConfigDao = database.timelineConfigDao()
    private val subtitleDao = database.subtitleDao()
    private val renderJobDao = database.renderJobDao()
    private val voiceComparisonDao = database.voiceComparisonDao()

    val allProjectsWithDetails: Flow<List<ProjectWithDetails>> =
        projectDao.observeAllProjectsWithDetails()

    val providerConfigs: Flow<List<ProviderConfigEntity>> =
        providerConfigDao.observeAllConfigs()

    val configuredProviders: StateFlow<Map<AiProviderType, Boolean>> =
        keyStore.configuredProviders

    val uiLanguage: Flow<AppLanguage> = keyStore.uiLanguage

    val imageProviderSettings: Flow<ImageProviderSettings> = keyStore.imageProviderSettings

    val providerPolicySettings: Flow<ProviderPolicySettings> = keyStore.providerPolicySettings

    val usageSnapshot: Flow<ProviderUsageSnapshot> = keyStore.usageSnapshot

    val multiTtsSettings: Flow<MultiTtsSettings> = keyStore.multiTtsSettings

    val allImageJobs: Flow<List<ImageGenerationJobEntity>> = imageJobDao.observeAllJobs()

    val allRenderJobs: Flow<List<RenderJobEntity>> = renderJobDao.observeAllRenderJobs()

    fun observeProjectWithDetails(projectId: String): Flow<ProjectWithDetails?> =
        projectDao.observeProjectWithDetails(projectId)

    fun observeJobsForProject(projectId: String): Flow<List<ImageGenerationJobEntity>> =
        imageJobDao.observeJobsForProject(projectId)

    fun observeRenderJobsForProject(projectId: String): Flow<List<RenderJobEntity>> =
        renderJobDao.observeRenderJobsForProject(projectId)

    suspend fun getProjectWithDetails(projectId: String): ProjectWithDetails? =
        projectDao.getProjectWithDetails(projectId)

    suspend fun ensureProvidersSeeded() {
        StudioDatabase.seedDefaultProviders(providerConfigDao)
    }

    suspend fun setUiLanguage(language: AppLanguage) = keyStore.setUiLanguage(language)

    suspend fun updateImageProviderSettings(
        activeProvider: ImageProviderType? = null,
        hfModelId: String? = null,
        customEndpointUrl: String? = null,
        customModelId: String? = null,
        naraSpaceHost: String? = null
    ) = keyStore.updateImageProviderSettings(
        activeProvider = activeProvider,
        hfModelId = hfModelId,
        customEndpointUrl = customEndpointUrl,
        customModelId = customModelId,
        naraSpaceHost = naraSpaceHost
    )

    fun saveApiKey(provider: AiProviderType, key: String): Boolean =
        keyStore.saveApiKey(provider, key)

    fun deleteApiKey(provider: AiProviderType) = keyStore.deleteApiKey(provider)

    fun getMaskedKeyPreview(provider: AiProviderType): String? =
        keyStore.getMaskedKeyPreview(provider)

    suspend fun setPrimaryProvider(provider: AiProviderType) {
        ensureProvidersSeeded()
        providerConfigDao.setPrimaryProvider(provider.id)
    }

    suspend fun updateProviderModel(provider: AiProviderType, model: String) {
        ensureProvidersSeeded()
        providerConfigDao.updateSelectedModel(provider.id, model)
    }

    suspend fun updateProviderPolicySettings(
        freeOnlyMode: Boolean? = null,
        commercialUseMode: Boolean? = null,
        cloudflareAccountId: String? = null,
        cohereTestingEnabled: Boolean? = null
    ) = keyStore.updateProviderPolicySettings(
        freeOnlyMode = freeOnlyMode,
        commercialUseMode = commercialUseMode,
        cloudflareAccountId = cloudflareAccountId,
        cohereTestingEnabled = cohereTestingEnabled
    )

    suspend fun updateMultiTtsSettings(
        defaultEngine: TtsEngineType? = null,
        backupEngine: TtsEngineType? = null,
        edgeBridgeUrl: String? = null,
        myanmarTtsServerUrl: String? = null,
        f5MyanmarServerUrl: String? = null,
        f5ReferenceAudioPath: String? = null,
        f5ReferenceTranscript: String? = null
    ) = keyStore.updateMultiTtsSettings(
        defaultEngine = defaultEngine,
        backupEngine = backupEngine,
        edgeBridgeUrl = edgeBridgeUrl,
        myanmarTtsServerUrl = myanmarTtsServerUrl,
        f5MyanmarServerUrl = f5MyanmarServerUrl,
        f5ReferenceAudioPath = f5ReferenceAudioPath,
        f5ReferenceTranscript = f5ReferenceTranscript
    )

    suspend fun importF5ReferenceAudio(pickedUri: Uri): Result<String> = runCatching {
        val (file, _) = mediaStorage.importPickedAudioUri(pickedUri, prefix = "f5_ref")
        keyStore.updateMultiTtsSettings(f5ReferenceAudioPath = file.absolutePath)
        file.absolutePath
    }

    suspend fun fetchCloudflareDynamicModels(): Result<List<CloudflareModelCatalogItem>> =
        aiOrchestrator.fetchCloudflareModels()

    suspend fun testProviderConnection(
        provider: AiProviderType,
        candidateKey: String?,
        model: String
    ): Result<String> {
        val keyToUse = candidateKey?.takeIf { it.isNotBlank() } ?: keyStore.getApiKey(provider)
            ?: return Result.failure(IllegalStateException("Please enter an API key first."))
        return when (provider) {
            AiProviderType.GROQ,
            AiProviderType.CLOUDFLARE,
            AiProviderType.COHERE_TRIAL ->
                aiOrchestrator.validateKey(provider, keyToUse, model)
            AiProviderType.HUGGING_FACE -> {
                val check = hfImageProvider.checkAvailability(keyToUse, model)
                if (check.isAvailable) {
                    Result.success("${check.authStatus} • ${check.quotaOrRateNote}")
                } else {
                    Result.failure(IllegalStateException("${check.authStatus} — ${check.quotaOrRateNote}"))
                }
            }
            AiProviderType.CUSTOM_IMAGE -> {
                val settings = imageProviderSettings.first()
                val check = customImageProvider.checkAvailability(
                    keyToUse,
                    settings.customModelId,
                    settings.customEndpointUrl
                )
                if (check.isAvailable) Result.success(check.authStatus)
                else Result.failure(IllegalStateException(check.authStatus))
            }
        }
    }

    suspend fun checkImageProviderAvailability(
        providerType: ImageProviderType
    ): ImageProviderCheckResult {
        val settings = imageProviderSettings.first()
        return when (providerType) {
            ImageProviderType.HUGGING_FACE -> hfImageProvider.checkAvailability(
                apiKey = keyStore.getApiKey(AiProviderType.HUGGING_FACE),
                modelId = settings.hfModelId
            )
            ImageProviderType.CUSTOM_HTTP -> customImageProvider.checkAvailability(
                apiKey = keyStore.getApiKey(AiProviderType.CUSTOM_IMAGE),
                modelId = settings.customModelId,
                customEndpointUrl = settings.customEndpointUrl
            )
            ImageProviderType.MANUAL_UPLOAD -> ImageProviderCheckResult(
                providerId = providerType.id,
                modelId = "local-upload",
                isAvailable = true,
                supportsConditioning = true,
                authStatus = "Always available offline (Android Photo Picker)",
                quotaOrRateNote = "No API quota required."
            )
        }
    }

    // --- Part 1 Project & Story Management ---

    suspend fun createBlankProject(
        title: String,
        genre: String = "Drama",
        language: String = "Burmese",
        durationSeconds: Int = 60,
        style: String = "Cinematic Realistic",
        tone: String = "Emotional",
        targetAudience: String = "General",
        storyIdea: String = ""
    ): String {
        val now = System.currentTimeMillis()
        val project = ProjectEntity(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Untitled Film Project" },
            genre = genre,
            language = language,
            durationSeconds = durationSeconds,
            style = style,
            tone = tone,
            targetAudience = targetAudience,
            storyIdea = storyIdea,
            status = "DRAFT",
            createdAt = now,
            updatedAt = now
        )
        projectDao.insertProject(project)
        return project.id
    }

    suspend fun renameProject(projectId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        projectDao.renameProject(projectId, newTitle.trim())
    }

    suspend fun setProjectArchived(projectId: String, archived: Boolean) {
        projectDao.setProjectArchived(projectId, archived)
    }

    suspend fun deleteProject(projectId: String) {
        projectDao.deleteProjectById(projectId)
    }

    suspend fun duplicateProject(projectId: String): String? {
        val original = projectDao.getProjectWithDetails(projectId) ?: return null
        val now = System.currentTimeMillis()
        val newProjectId = UUID.randomUUID().toString()
        val copiedProject = original.project.copy(
            id = newProjectId,
            title = "${original.project.title} (Copy)",
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        projectDao.insertProject(copiedProject)

        val charIdMap = mutableMapOf<String, String>()
        val copiedCharacters = original.characters.map { ch ->
            val newCharId = UUID.randomUUID().toString()
            charIdMap[ch.id] = newCharId
            ch.copy(id = newCharId, projectId = newProjectId, createdAt = now, updatedAt = now)
        }
        if (copiedCharacters.isNotEmpty()) {
            characterDao.insertCharacters(copiedCharacters)
        }

        val storyIdMap = mutableMapOf<String, String>()
        original.stories.forEach { st ->
            val newStoryId = UUID.randomUUID().toString()
            storyIdMap[st.id] = newStoryId
            storyDao.insertStory(
                st.copy(id = newStoryId, projectId = newProjectId, createdAt = now)
            )
        }

        val copiedScenes = original.scenes.map { sc ->
            val mappedCharIds = sc.characterIdsCsv.split(",")
                .mapNotNull { charIdMap[it.trim()] }
                .joinToString(",")
            sc.copy(
                id = UUID.randomUUID().toString(),
                projectId = newProjectId,
                storyId = sc.storyId?.let { storyIdMap[it] },
                characterIdsCsv = mappedCharIds,
                updatedAt = now
            )
        }
        if (copiedScenes.isNotEmpty()) {
            sceneDao.insertScenes(copiedScenes)
        }
        return newProjectId
    }

    suspend fun generateAndPersistStory(
        request: StoryGenerationRequest,
        explicitProviderId: String? = null
    ): Result<String> {
        ensureProvidersSeeded()
        val result = aiOrchestrator.generateStoryPackage(request, explicitProviderId)
        val pkg = result.getOrElse { return Result.failure(it) }
        saveGeneratedPackage(request, pkg)
        return Result.success(request.projectId)
    }

    private suspend fun saveGeneratedPackage(
        request: StoryGenerationRequest,
        pkg: GeneratedStoryPackage
    ) {
        val now = System.currentTimeMillis()
        val existing = projectDao.getProjectById(request.projectId)
        val finalProject = (existing ?: ProjectEntity(
            id = request.projectId,
            title = pkg.title,
            genre = request.genre,
            language = request.language,
            durationSeconds = request.durationSeconds,
            style = request.style,
            tone = request.tone,
            targetAudience = request.targetAudience,
            storyIdea = request.storyIdea,
            createdAt = now
        )).copy(
            title = request.projectTitle.ifBlank { pkg.title },
            genre = request.genre,
            language = request.language,
            durationSeconds = request.durationSeconds,
            style = request.style,
            tone = request.tone,
            targetAudience = request.targetAudience,
            storyIdea = request.storyIdea,
            status = "GENERATED",
            updatedAt = now
        )
        projectDao.insertProject(finalProject)

        val nextVersion = storyDao.getMaxVersion(request.projectId) + 1
        storyDao.clearCurrentFlag(request.projectId)
        val storyId = UUID.randomUUID().toString()
        storyDao.insertStory(
            StoryEntity(
                id = storyId,
                projectId = request.projectId,
                version = nextVersion,
                title = pkg.title,
                summary = pkg.summary,
                completeStory = pkg.completeStory,
                characterRelationships = pkg.characterRelationships,
                providerUsed = pkg.providerUsed.id,
                modelUsed = pkg.modelUsed,
                isCurrent = true,
                createdAt = now
            )
        )

        characterDao.deleteCharactersForProject(request.projectId)
        val characterEntities = pkg.characters.map { ch ->
            val entity = CharacterEntity(
                id = UUID.randomUUID().toString(),
                projectId = request.projectId,
                name = ch.name,
                role = ch.role,
                ageDescription = ch.ageDescription,
                appearance = ch.appearance,
                hairStyle = ch.hairStyle,
                clothing = ch.clothing,
                bodyFeatures = ch.bodyFeatures,
                personality = ch.personality,
                voiceDescription = ch.voiceDescription,
                createdAt = now,
                updatedAt = now
            )
            entity.copy(
                visualPromptSeed = CharacterConsistencyPromptBuilder.buildCharacterIdentityDescriptor(entity)
            )
        }
        characterDao.insertCharacters(characterEntities)

        sceneDao.deleteScenesForProject(request.projectId)
        val sceneEntities = pkg.scenes.sortedBy { it.sceneOrder }.mapIndexed { index, sc ->
            val matchedIds = characterEntities.filter { charEntity ->
                sc.characterNames.any { it.equals(charEntity.name, ignoreCase = true) } ||
                    sc.dialogue.contains(charEntity.name, ignoreCase = true) ||
                    sc.narration.contains(charEntity.name, ignoreCase = true)
            }.joinToString(",") { it.id }

            SceneEntity(
                id = UUID.randomUUID().toString(),
                projectId = request.projectId,
                storyId = storyId,
                sceneOrder = index + 1,
                title = sc.title,
                location = sc.location,
                environment = sc.environment,
                mood = sc.mood,
                cameraAngle = sc.cameraAngle,
                narration = sc.narration,
                dialogue = sc.dialogue,
                imagePrompt = sc.imagePrompt,
                negativePrompt = sc.negativePrompt,
                durationSeconds = sc.durationSeconds,
                characterIdsCsv = matchedIds,
                isApproved = false,
                updatedAt = now
            )
        }
        sceneDao.insertScenes(sceneEntities)
    }

    suspend fun saveStorySnapshot(projectId: String) {
        val details = projectDao.getProjectWithDetails(projectId) ?: return
        val current = details.currentStory ?: return
        val nextVersion = storyDao.getMaxVersion(projectId) + 1
        storyDao.clearCurrentFlag(projectId)
        storyDao.insertStory(
            current.copy(
                id = UUID.randomUUID().toString(),
                version = nextVersion,
                isCurrent = true,
                createdAt = System.currentTimeMillis()
            )
        )
        projectDao.updateProjectStatus(projectId, details.project.status)
    }

    suspend fun restoreStoryVersion(projectId: String, storyId: String) {
        storyDao.clearCurrentFlag(projectId)
        storyDao.setCurrentStory(storyId)
        projectDao.updateProjectStatus(projectId, "GENERATED")
    }

    suspend fun updateStory(story: StoryEntity) {
        storyDao.updateStory(story)
        projectDao.updateProjectStatus(story.projectId, "EDITED")
    }

    suspend fun updateScene(scene: SceneEntity) {
        sceneDao.updateScene(scene.copy(updatedAt = System.currentTimeMillis()))
        projectDao.updateProjectStatus(scene.projectId, "EDITED")
    }

    suspend fun toggleSceneApproved(scene: SceneEntity) {
        sceneDao.updateScene(
            scene.copy(
                isApproved = !scene.isApproved,
                updatedAt = System.currentTimeMillis()
            )
        )
        val scenes = sceneDao.getScenesForProject(scene.projectId)
        val allApproved = scenes.isNotEmpty() && scenes.all { it.isApproved }
        projectDao.updateProjectStatus(scene.projectId, if (allApproved) "APPROVED" else "EDITED")
    }

    suspend fun addScene(projectId: String, storyId: String?) {
        val existing = sceneDao.getScenesForProject(projectId)
        val nextOrder = (existing.maxOfOrNull { it.sceneOrder } ?: 0) + 1
        sceneDao.insertScene(
            SceneEntity(
                projectId = projectId,
                storyId = storyId,
                sceneOrder = nextOrder,
                title = "Scene $nextOrder",
                environment = "Cinematic interior lighting",
                mood = "Dramatic, warm gold highlights",
                cameraAngle = "Medium Shot 50mm",
                narration = "",
                dialogue = "",
                imagePrompt = "",
                negativePrompt = "blurry, deformed anatomy, inconsistent face, watermark",
                durationSeconds = 10
            )
        )
        projectDao.updateProjectStatus(projectId, "EDITED")
    }

    suspend fun deleteScene(scene: SceneEntity) {
        sceneDao.deleteSceneById(scene.id)
        val remaining = sceneDao.getScenesForProject(scene.projectId)
            .sortedBy { it.sceneOrder }
            .mapIndexed { idx, s -> s.copy(sceneOrder = idx + 1) }
        sceneDao.updateScenes(remaining)
    }

    suspend fun moveScene(projectId: String, sceneId: String, moveUp: Boolean) {
        val scenes = sceneDao.getScenesForProject(projectId).sortedBy { it.sceneOrder }.toMutableList()
        val index = scenes.indexOfFirst { it.id == sceneId }
        if (index == -1) return
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in scenes.indices) return
        val item = scenes.removeAt(index)
        scenes.add(targetIndex, item)
        val reindexed = scenes.mapIndexed { i, sc ->
            sc.copy(sceneOrder = i + 1, updatedAt = System.currentTimeMillis())
        }
        sceneDao.updateScenes(reindexed)
    }

    suspend fun regenerateScene(
        projectId: String,
        sceneId: String,
        directorNotes: String = ""
    ): Result<SceneEntity> {
        val details = projectDao.getProjectWithDetails(projectId)
            ?: return Result.failure(IllegalStateException("Project not found."))
        val ordered = details.orderedScenes
        val targetIdx = ordered.indexOfFirst { it.id == sceneId }
        if (targetIdx == -1) return Result.failure(IllegalStateException("Scene not found."))
        val target = ordered[targetIdx]
        val story = details.currentStory

        val charSpecs = details.characters.map { ch ->
            CharacterIdentitySpec(
                id = ch.id,
                name = ch.name,
                ageDescription = ch.ageDescription,
                appearance = ch.appearance,
                hairStyle = ch.hairStyle,
                clothing = ch.clothing,
                bodyFeatures = ch.bodyFeatures,
                personality = ch.personality,
                voiceDescription = ch.voiceDescription,
                referenceImageUri = ch.referenceImageUri
            )
        }

        val req = SceneRegenerationRequest(
            storyTitle = story?.title ?: details.project.title,
            storySummary = story?.summary ?: details.project.storyIdea,
            completeStory = story?.completeStory ?: "",
            genre = details.project.genre,
            style = details.project.style,
            tone = details.project.tone,
            language = details.project.language,
            targetSceneOrder = target.sceneOrder,
            totalScenes = ordered.size,
            previousSceneSummary = ordered.getOrNull(targetIdx - 1)?.let { "${it.title}: ${it.narration}" },
            nextSceneSummary = ordered.getOrNull(targetIdx + 1)?.let { "${it.title}: ${it.narration}" },
            currentSceneTitle = target.title,
            currentSceneDuration = target.durationSeconds,
            characters = charSpecs,
            directorNotes = directorNotes
        )

        val dto = aiOrchestrator.regenerateScene(req).getOrElse { return Result.failure(it) }
        val matchedCharIds = details.characters.filter { ch ->
            dto.characterNames.any { it.equals(ch.name, ignoreCase = true) } ||
                dto.dialogue.contains(ch.name, ignoreCase = true) ||
                dto.narration.contains(ch.name, ignoreCase = true)
        }.joinToString(",") { it.id }

        val updated = target.copy(
            title = dto.title,
            location = dto.location,
            environment = dto.environment,
            mood = dto.mood,
            cameraAngle = dto.cameraAngle,
            narration = dto.narration,
            dialogue = dto.dialogue,
            imagePrompt = dto.imagePrompt,
            negativePrompt = dto.negativePrompt,
            durationSeconds = dto.durationSeconds,
            characterIdsCsv = matchedCharIds.ifEmpty { target.characterIdsCsv },
            isApproved = false,
            updatedAt = System.currentTimeMillis()
        )
        sceneDao.updateScene(updated)
        return Result.success(updated)
    }

    suspend fun improveProjectStory(
        projectId: String,
        notes: String = "",
        explicitProviderId: String? = null
    ): Result<StoryEntity> {
        ensureProvidersSeeded()
        val details = projectDao.getProjectWithDetails(projectId)
            ?: return Result.failure(IllegalStateException("Project not found."))
        val current = details.currentStory
            ?: return Result.failure(IllegalStateException("No story found to improve yet."))

        val improved = aiOrchestrator.improveStory(
            title = current.title,
            summary = current.summary,
            completeStory = current.completeStory,
            language = details.project.language,
            style = details.project.style,
            tone = details.project.tone,
            notes = notes,
            explicitProviderId = explicitProviderId
        ).getOrElse { return Result.failure(it) }

        val nextVersion = storyDao.getMaxVersion(projectId) + 1
        storyDao.clearCurrentFlag(projectId)
        val newEntity = StoryEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            version = nextVersion,
            title = improved.title,
            summary = improved.summary,
            completeStory = improved.completeStory,
            characterRelationships = current.characterRelationships,
            providerUsed = improved.providerUsed.id,
            modelUsed = improved.modelUsed,
            isCurrent = true,
            createdAt = System.currentTimeMillis()
        )
        storyDao.insertStory(newEntity)
        projectDao.updateProjectStatus(projectId, "EDITED")
        return Result.success(newEntity)
    }

    suspend fun generateAiCharacter(
        projectId: String,
        concept: String,
        explicitProviderId: String? = null
    ): Result<CharacterEntity> {
        ensureProvidersSeeded()
        val details = projectDao.getProjectWithDetails(projectId)
            ?: return Result.failure(IllegalStateException("Project not found."))
        val dto = aiOrchestrator.generateCharacterProfile(
            storyTitle = details.currentStory?.title ?: details.project.title,
            storySummary = details.currentStory?.summary ?: details.project.storyIdea,
            genre = details.project.genre,
            language = details.project.language,
            concept = concept,
            existingNames = details.characters.map { it.name },
            explicitProviderId = explicitProviderId
        ).getOrElse { return Result.failure(it) }

        val now = System.currentTimeMillis()
        val base = CharacterEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            name = dto.name,
            role = dto.role,
            ageDescription = dto.ageDescription,
            appearance = dto.appearance,
            hairStyle = dto.hairStyle,
            clothing = dto.clothing,
            bodyFeatures = dto.bodyFeatures,
            personality = dto.personality,
            voiceDescription = dto.voiceDescription,
            createdAt = now,
            updatedAt = now
        )
        val finalEntity = base.copy(
            visualPromptSeed = CharacterConsistencyPromptBuilder.buildCharacterIdentityDescriptor(base)
        )
        characterDao.insertCharacter(finalEntity)
        projectDao.updateProjectStatus(projectId, "EDITED")
        return Result.success(finalEntity)
    }

    suspend fun enhanceSceneDialogue(
        projectId: String,
        sceneId: String,
        notes: String = "",
        explicitProviderId: String? = null
    ): Result<SceneEntity> {
        ensureProvidersSeeded()
        val details = projectDao.getProjectWithDetails(projectId)
            ?: return Result.failure(IllegalStateException("Project not found."))
        val target = details.orderedScenes.firstOrNull { it.id == sceneId }
            ?: return Result.failure(IllegalStateException("Scene not found."))

        val charSpecs = details.characters.map { ch ->
            CharacterIdentitySpec(
                id = ch.id,
                name = ch.name,
                ageDescription = ch.ageDescription,
                appearance = ch.appearance,
                hairStyle = ch.hairStyle,
                clothing = ch.clothing,
                bodyFeatures = ch.bodyFeatures,
                personality = ch.personality,
                voiceDescription = ch.voiceDescription,
                referenceImageUri = ch.referenceImageUri
            )
        }

        val (newNarration, newDialogue) = aiOrchestrator.enhanceSceneDialogue(
            storyTitle = details.currentStory?.title ?: details.project.title,
            sceneTitle = target.title,
            narration = target.narration,
            currentDialogue = target.dialogue,
            language = details.project.language,
            tone = details.project.tone,
            characters = charSpecs,
            directorNotes = notes,
            explicitProviderId = explicitProviderId
        ).getOrElse { return Result.failure(it) }

        val updated = target.copy(
            narration = newNarration.ifBlank { target.narration },
            dialogue = newDialogue.ifBlank { target.dialogue },
            updatedAt = System.currentTimeMillis()
        )
        sceneDao.updateScene(updated)
        projectDao.updateProjectStatus(projectId, "EDITED")
        return Result.success(updated)
    }

    suspend fun generateAiImagePrompt(
        projectId: String,
        sceneId: String,
        notes: String = "",
        explicitProviderId: String? = null
    ): Result<SceneEntity> {
        ensureProvidersSeeded()
        val details = projectDao.getProjectWithDetails(projectId)
            ?: return Result.failure(IllegalStateException("Project not found."))
        val target = details.orderedScenes.firstOrNull { it.id == sceneId }
            ?: return Result.failure(IllegalStateException("Scene not found."))

        val charSpecs = details.characters.map { ch ->
            CharacterIdentitySpec(
                id = ch.id,
                name = ch.name,
                ageDescription = ch.ageDescription,
                appearance = ch.appearance,
                hairStyle = ch.hairStyle,
                clothing = ch.clothing,
                bodyFeatures = ch.bodyFeatures,
                personality = ch.personality,
                voiceDescription = ch.voiceDescription,
                referenceImageUri = ch.referenceImageUri
            )
        }

        val res = aiOrchestrator.generateSceneImagePrompt(
            sceneTitle = target.title,
            environment = target.environment,
            mood = target.mood,
            cameraAngle = target.cameraAngle,
            narration = target.narration,
            visualStyle = details.project.style,
            characters = charSpecs,
            notes = notes,
            explicitProviderId = explicitProviderId
        ).getOrElse { return Result.failure(it) }

        val updated = target.copy(
            imagePrompt = res.imagePrompt,
            negativePrompt = res.negativePrompt,
            cameraAngle = res.cameraAngle,
            mood = res.mood,
            updatedAt = System.currentTimeMillis()
        )
        sceneDao.updateScene(updated)
        return Result.success(updated)
    }

    suspend fun upsertCharacter(character: CharacterEntity) {
        val withSeed = character.copy(
            visualPromptSeed = CharacterConsistencyPromptBuilder.buildCharacterIdentityDescriptor(character),
            updatedAt = System.currentTimeMillis()
        )
        characterDao.insertCharacter(withSeed)
        projectDao.updateProjectStatus(character.projectId, "EDITED")
    }

    suspend fun deleteCharacter(characterId: String) {
        characterDao.deleteCharacterById(characterId)
    }

    // --- Part 2: Character Reference Images & Scene Images ---

    fun buildCharacterReferencePrompt(
        character: CharacterEntity,
        refType: CharacterReferenceType,
        visualStyle: String
    ): Pair<String, String> {
        val descriptor = CharacterConsistencyPromptBuilder.buildCharacterIdentityDescriptor(character)
        val shotSpec = when (refType) {
            CharacterReferenceType.PORTRAIT -> "Head and shoulders studio portrait, expressive face, sharp eye focus, neutral studio backdrop"
            CharacterReferenceType.FULL_BODY -> "Full body character turnaround sheet, standing neutral pose, head to toe clearly visible"
            CharacterReferenceType.FACIAL_FEATURES -> "Close-up facial features reference sheet, front and three-quarter angle, consistent skin & hair detail"
            CharacterReferenceType.CLOTHING -> "Detailed costume & wardrobe design sheet, clear fabric texture and accessories"
        }
        val positive = "Style: $visualStyle. $shotSpec. Character: $descriptor"
        val negative = "blurry, cropped head, extra limbs, distorted face, watermark, text overlay, multiple different people"
        return positive to negative
    }

    suspend fun saveManualCharacterReference(
        projectId: String,
        characterId: String,
        refType: CharacterReferenceType,
        pickedUri: Uri
    ): Result<CharacterImageEntity> = runCatching {
        val savedFile = mediaStorage.importPickedImageUri(pickedUri, prefix = "char_ref")
        val existing = characterImageDao.getImagesForCharacter(characterId)
        val isFirst = existing.isEmpty()
        val entity = CharacterImageEntity(
            projectId = projectId,
            characterId = characterId,
            referenceType = refType.id,
            localImagePath = savedFile.absolutePath,
            sourceType = "MANUAL_UPLOAD",
            providerUsed = ImageProviderType.MANUAL_UPLOAD.id,
            modelUsed = "photo-picker",
            isPrimary = isFirst
        )
        characterImageDao.insertCharacterImage(entity)
        if (isFirst) {
            characterDao.updatePrimaryReferenceUri(characterId, savedFile.absolutePath)
        }
        entity
    }

    suspend fun setPrimaryCharacterImage(characterId: String, image: CharacterImageEntity) {
        characterImageDao.setPrimaryCharacterImage(characterId, image.id)
        characterDao.updatePrimaryReferenceUri(characterId, image.localImagePath)
    }

    suspend fun deleteCharacterImage(imageId: String) {
        characterImageDao.deleteCharacterImageById(imageId)
    }

    suspend fun saveManualSceneImage(
        projectId: String,
        sceneId: String,
        aspectRatio: ImageAspectRatio,
        pickedUri: Uri,
        replaceExistingId: String? = null
    ): Result<SceneImageEntity> = runCatching {
        val savedFile = mediaStorage.importPickedImageUri(pickedUri, prefix = "scene_upload")
        if (!replaceExistingId.isNullOrBlank()) {
            sceneImageDao.deleteSceneImageById(replaceExistingId)
        }
        val entity = SceneImageEntity(
            projectId = projectId,
            sceneId = sceneId,
            localImagePath = savedFile.absolutePath,
            aspectRatio = aspectRatio.label,
            sourceType = "MANUAL_UPLOAD",
            providerUsed = ImageProviderType.MANUAL_UPLOAD.id,
            modelUsed = "photo-picker",
            isSelectedCandidate = true,
            isApproved = false
        )
        sceneImageDao.insertSceneImage(entity)
        sceneImageDao.selectCandidateImage(sceneId, entity.id)
        entity
    }

    suspend fun selectSceneImageCandidate(sceneId: String, imageId: String) {
        sceneImageDao.selectCandidateImage(sceneId, imageId)
    }

    suspend fun toggleApproveSceneImage(sceneId: String, image: SceneImageEntity) {
        if (image.isApproved) {
            sceneImageDao.clearSceneImageApproval(sceneId)
        } else {
            sceneImageDao.approveSceneImage(sceneId, image.id)
        }
    }

    suspend fun deleteSceneImage(imageId: String) {
        sceneImageDao.deleteSceneImageById(imageId)
    }

    suspend fun insertImageJob(job: ImageGenerationJobEntity) {
        imageJobDao.insertJob(job)
    }

    suspend fun markJobCancelled(jobId: String) {
        imageJobDao.updateJobStatus(jobId, "CANCELLED", 0, "Cancelled by user")
    }

    suspend fun getJobById(jobId: String): ImageGenerationJobEntity? = imageJobDao.getJobById(jobId)

    // --- Part 2 & Multi-TTS: 5 API-Key-Free Myanmar TTS Engines & Audio Studio ---

    suspend fun inspectNaraTtsSchema(): GradioSchemaInfo {
        val settings = imageProviderSettings.first()
        val hfToken = keyStore.getApiKey(AiProviderType.HUGGING_FACE)
        return naraTtsProvider.inspectLiveSchema(settings.naraSpaceHost, hfToken)
    }

    suspend fun inspectAllTtsEngines(): List<TtsEngineHealthStatus> {
        val settings = imageProviderSettings.first()
        return ttsOrchestrator.inspectAllEngines(settings.naraSpaceHost)
    }

    suspend fun testSingleTtsEngine(
        engine: TtsEngineType,
        text: String,
        voiceId: String
    ): Result<TtsGenerationResult> {
        val settings = imageProviderSettings.first()
        val policy = keyStore.getPolicySnapshot()
        val hfToken = keyStore.getApiKey(AiProviderType.HUGGING_FACE)
        val raw = ttsOrchestrator.synthesizeSingleEngine(
            engine = engine,
            text = text,
            voiceId = voiceId,
            naraSpaceHost = settings.naraSpaceHost,
            commercialUseMode = policy.commercialUseMode,
            hfToken = hfToken
        ).getOrElse { return Result.failure(it) }
        val processed = audioPipeline.processSeparately(raw.localAudioPath).getOrNull()
        return Result.success(raw.copy(processedAudioPath = processed?.processedPath))
    }

    suspend fun runVoiceComparisonBenchmark(
        projectId: String,
        testSentence: String
    ): List<VoiceComparisonEntryEntity> {
        val settings = imageProviderSettings.first()
        val entries = ttsOrchestrator.runComparisonAcrossAllEngines(
            projectId = projectId,
            testSentence = testSentence,
            naraSpaceHost = settings.naraSpaceHost
        )
        voiceComparisonDao.clearComparisonsForProject(projectId)
        voiceComparisonDao.insertComparisons(entries)
        return entries
    }

    suspend fun updateVoiceComparisonRating(entry: VoiceComparisonEntryEntity) {
        voiceComparisonDao.updateComparison(entry)
    }

    suspend fun downloadLocalTtsModelWeights(engine: TtsEngineType): Result<String> {
        val hfToken = keyStore.getApiKey(AiProviderType.HUGGING_FACE)
        return localTtsProviders.downloadAndCacheModelWeights(engine, hfToken)
    }

    suspend fun processAudioSeparately(sourcePath: String): Result<ProcessedAudioReport> =
        audioPipeline.processSeparately(sourcePath)

    suspend fun generateMyanmarSceneVoice(
        projectId: String,
        sceneId: String,
        narrationText: String,
        voiceId: String,
        preferredEngine: TtsEngineType? = null
    ): Result<TtsSceneGenerationOutcome> {
        val settings = imageProviderSettings.first()
        val ttsResult = ttsOrchestrator.synthesizeWithSmartFallback(
            text = narrationText,
            preferredEngine = preferredEngine,
            voiceId = voiceId,
            naraSpaceHost = settings.naraSpaceHost,
            allowBackupFallback = true
        ).getOrElse { return Result.failure(it) }

        val existing = sceneAudioDao.getLatestAudioForScene(sceneId)
        val entity = (existing ?: SceneAudioEntity(
            projectId = projectId,
            sceneId = sceneId,
            narrationText = narrationText,
            voiceId = ttsResult.voiceUsed,
            localAudioPath = ttsResult.localAudioPath,
            processedAudioPath = ttsResult.processedAudioPath,
            actualDurationMs = ttsResult.actualDurationMs
        )).copy(
            narrationText = narrationText,
            voiceId = ttsResult.voiceUsed,
            providerUsed = ttsResult.engineUsed.id,
            endpointUsed = ttsResult.endpointUsed,
            localAudioPath = ttsResult.localAudioPath,
            processedAudioPath = ttsResult.processedAudioPath,
            actualDurationMs = ttsResult.actualDurationMs,
            isApproved = false,
            updatedAt = System.currentTimeMillis()
        )
        sceneAudioDao.insertOrReplaceAudio(entity)
        synchronizeProjectAudio(projectId)
        val saved = sceneAudioDao.getLatestAudioForScene(sceneId) ?: entity
        val fallbackNotice = ttsResult.fallbackFromEngine?.let { from ->
            "${from.shortName} failed -> automatically switched to free backup ${ttsResult.engineUsed.shortName}."
        }
        return Result.success(TtsSceneGenerationOutcome(audio = saved, fallbackNotice = fallbackNotice))
    }

    suspend fun uploadManualSceneAudio(
        projectId: String,
        sceneId: String,
        narrationText: String,
        pickedUri: Uri
    ): Result<SceneAudioEntity> = runCatching {
        val (file, durationMs) = mediaStorage.importPickedAudioUri(pickedUri, prefix = "manual_narration")
        val processed = audioPipeline.processSeparately(file.absolutePath).getOrNull()
        val existing = sceneAudioDao.getLatestAudioForScene(sceneId)
        val entity = (existing ?: SceneAudioEntity(
            projectId = projectId,
            sceneId = sceneId,
            narrationText = narrationText,
            voiceId = "User Recording",
            localAudioPath = file.absolutePath,
            processedAudioPath = processed?.processedPath,
            actualDurationMs = durationMs
        )).copy(
            narrationText = narrationText,
            voiceId = "User Recording",
            providerUsed = "MANUAL_UPLOAD",
            endpointUsed = "local-audio-picker",
            localAudioPath = file.absolutePath,
            processedAudioPath = processed?.processedPath,
            actualDurationMs = durationMs,
            isApproved = false,
            updatedAt = System.currentTimeMillis()
        )
        sceneAudioDao.insertOrReplaceAudio(entity)
        synchronizeProjectAudio(projectId)
        sceneAudioDao.getLatestAudioForScene(sceneId) ?: entity
    }

    suspend fun toggleApproveSceneAudio(audio: SceneAudioEntity) {
        sceneAudioDao.setAudioApproved(audio.id, !audio.isApproved)
    }

    suspend fun deleteSceneAudio(projectId: String, audioId: String) {
        sceneAudioDao.deleteAudioById(audioId)
        synchronizeProjectAudio(projectId)
    }

    suspend fun addBuiltInBgmTrack(projectId: String, preset: StudioBuiltInAudioPreset) {
        val (file, durationMs) = mediaStorage.ensureBuiltInPresetFile(preset)
        audioTrackDao.insertTrack(
            AudioTrackEntity(
                projectId = projectId,
                trackType = AudioTrackType.BACKGROUND_MUSIC.id,
                title = preset.title,
                sourceType = "STUDIO_ROYALTY_FREE",
                localAudioPath = file.absolutePath,
                actualDurationMs = durationMs,
                volume = 0.24f,
                fadeInMs = 1000L,
                fadeOutMs = 1500L,
                isEnabled = true
            )
        )
    }

    suspend fun uploadUserBgmTrack(projectId: String, title: String, pickedUri: Uri): Result<AudioTrackEntity> =
        runCatching {
            val (file, durationMs) = mediaStorage.importPickedAudioUri(pickedUri, prefix = "bgm_upload")
            val entity = AudioTrackEntity(
                projectId = projectId,
                trackType = AudioTrackType.BACKGROUND_MUSIC.id,
                title = title.ifBlank { "Custom Background Music" },
                sourceType = "USER_UPLOAD",
                localAudioPath = file.absolutePath,
                actualDurationMs = durationMs,
                volume = 0.24f,
                fadeInMs = 1000L,
                fadeOutMs = 1500L,
                isEnabled = true
            )
            audioTrackDao.insertTrack(entity)
            entity
        }

    suspend fun updateAudioTrack(track: AudioTrackEntity) {
        audioTrackDao.updateTrack(track.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteAudioTrack(trackId: String) {
        audioTrackDao.deleteTrackById(trackId)
    }

    suspend fun addBuiltInSfxToScene(
        projectId: String,
        sceneId: String,
        preset: StudioBuiltInAudioPreset,
        offsetInSceneMs: Long = 0L
    ) {
        val (file, durationMs) = mediaStorage.ensureBuiltInPresetFile(preset)
        sceneSfxDao.insertSfx(
            SceneSoundEffectEntity(
                projectId = projectId,
                sceneId = sceneId,
                title = preset.title,
                sourceType = "STUDIO_ROYALTY_FREE",
                localAudioPath = file.absolutePath,
                actualDurationMs = durationMs,
                offsetInSceneMs = offsetInSceneMs,
                volume = 0.65f
            )
        )
    }

    suspend fun uploadUserSfxToScene(
        projectId: String,
        sceneId: String,
        title: String,
        pickedUri: Uri
    ): Result<SceneSoundEffectEntity> = runCatching {
        val (file, durationMs) = mediaStorage.importPickedAudioUri(pickedUri, prefix = "sfx_upload")
        val entity = SceneSoundEffectEntity(
            projectId = projectId,
            sceneId = sceneId,
            title = title.ifBlank { "Custom SFX" },
            sourceType = "USER_UPLOAD",
            localAudioPath = file.absolutePath,
            actualDurationMs = durationMs,
            offsetInSceneMs = 0L,
            volume = 0.65f
        )
        sceneSfxDao.insertSfx(entity)
        entity
    }

    suspend fun updateSceneSfx(sfx: SceneSoundEffectEntity) {
        sceneSfxDao.updateSfx(sfx)
    }

    suspend fun deleteSceneSfx(sfxId: String) {
        sceneSfxDao.deleteSfxById(sfxId)
    }

    suspend fun synchronizeProjectAudio(projectId: String): AudioSyncResult? {
        val scenes = sceneDao.getScenesForProject(projectId)
        if (scenes.isEmpty()) return null
        val audios = sceneAudioDao.getAudiosForProject(projectId)
        val syncResult = AudioSyncEngine.synchronizeTimeline(scenes, audios)
        sceneDao.updateScenes(syncResult.updatedScenes)
        syncResult.updatedAudios.forEach { sceneAudioDao.updateAudio(it) }
        return syncResult
    }

    // --- Part 3: Video Timeline, Subtitles & Render Jobs ---

    suspend fun upsertTimelineConfig(config: SceneTimelineConfigEntity) {
        timelineConfigDao.upsertConfig(config.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun autoGenerateSubtitles(
        projectId: String,
        position: SubtitlePosition = SubtitlePosition.BOTTOM,
        fontSizeSp: Float = 22f,
        textColorHex: String = "#F5F1E8"
    ): List<SubtitleSegmentEntity> {
        val details = projectDao.getProjectWithDetails(projectId) ?: return emptyList()
        val timeline = TimelineCalculationEngine.assemble(details)
        val generated = MyanmarSubtitleEngine.generateSubtitlesFromTimeline(
            projectId = projectId,
            timeline = timeline,
            position = position,
            fontSizeSp = fontSizeSp,
            textColorHex = textColorHex
        )
        subtitleDao.deleteSubtitlesForProject(projectId)
        if (generated.isNotEmpty()) {
            subtitleDao.insertSubtitles(generated)
        }
        return generated
    }

    suspend fun upsertSubtitle(segment: SubtitleSegmentEntity) {
        subtitleDao.upsertSubtitle(segment.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSubtitle(subtitleId: String) {
        subtitleDao.deleteSubtitleById(subtitleId)
    }

    suspend fun applySubtitleStyleToAll(
        projectId: String,
        position: SubtitlePosition,
        fontSizeSp: Float,
        textColorHex: String
    ) {
        val existing = subtitleDao.getSubtitlesForProject(projectId)
        if (existing.isEmpty()) return
        val updated = existing.map {
            it.copy(
                position = position.id,
                fontSizeSp = fontSizeSp,
                textColorHex = textColorHex,
                updatedAt = System.currentTimeMillis()
            )
        }
        subtitleDao.insertSubtitles(updated)
    }

    suspend fun insertRenderJob(job: RenderJobEntity) {
        renderJobDao.insertRenderJob(job)
    }

    suspend fun markRenderCancelled(jobId: String) {
        renderJobDao.updateRenderProgress(jobId, "CANCELLED", 0, "Cancelled by user")
    }

    suspend fun updateRenderGalleryUri(jobId: String, uriString: String) {
        renderJobDao.updateGalleryUri(jobId, uriString)
    }

    suspend fun deleteRenderedVideo(job: RenderJobEntity) {
        job.outputFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        renderJobDao.deleteRenderJobById(job.id)
    }

    suspend fun recoverInterruptedJobs() {
        val staleImages = imageJobDao.getPendingJobs()
        staleImages.forEach { job ->
            if (job.status == "RUNNING") {
                imageJobDao.updateJobStatus(
                    jobId = job.id,
                    status = "FAILED",
                    progress = 0,
                    errorMessage = "Interrupted when app closed — tap Retry to resume."
                )
            }
        }
        val staleRenders = renderJobDao.getInterruptedJobs()
        staleRenders.forEach { rJob ->
            if (rJob.status == "RUNNING") {
                renderJobDao.updateRenderProgress(
                    jobId = rJob.id,
                    status = "FAILED",
                    progress = 0,
                    statusMessage = "Render interrupted — tap Retry to render again.",
                    errorMessage = "Interrupted during background shutdown."
                )
            }
        }
    }
}
