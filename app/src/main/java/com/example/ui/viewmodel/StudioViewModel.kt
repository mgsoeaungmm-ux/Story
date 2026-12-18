package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.AiStoryStudioApp
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.CharacterReferenceType
import com.example.data.local.entity.ImageGenerationJobEntity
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
import com.example.data.media.DeviceCapabilityInspector
import com.example.data.media.DeviceCapabilityReport
import com.example.data.media.ExportMediaManager
import com.example.data.media.ExportResolutionPreset
import com.example.data.media.MixerPlaybackState
import com.example.data.media.StudioBuiltInAudioPreset
import com.example.data.security.ImageProviderSettings
import com.example.data.security.MultiTtsSettings
import com.example.data.security.ProviderPolicySettings
import com.example.domain.model.AiProviderType
import com.example.domain.model.CloudflareModelCatalogItem
import com.example.domain.model.GradioSchemaInfo
import com.example.domain.model.ImageAspectRatio
import com.example.domain.model.ImageProviderCheckResult
import com.example.domain.model.ImageProviderType
import com.example.domain.model.ProjectSortOption
import com.example.domain.model.ProviderUsageSnapshot
import com.example.domain.model.StoryGenerationRequest
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
import com.example.domain.timeline.AssembledTimeline
import com.example.domain.timeline.TimelineCalculationEngine
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.StudioStrings
import com.example.ui.strings.getStudioStrings
import com.example.worker.ImageGenerationWorker
import com.example.worker.StoryGenerationWorker
import com.example.worker.TtsGenerationWorker
import com.example.worker.VideoRenderWorker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Generating(val projectId: String, val progress: Int) : GenerationUiState
    data class Success(val projectId: String) : GenerationUiState
    data class Error(val message: String, val missingKey: Boolean = false) : GenerationUiState
}

data class KeyValidationStatus(
    val isTesting: Boolean = false,
    val message: String? = null,
    val isSuccess: Boolean = false
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AiStoryStudioApp
    private val repository = app.container.repository
    private val mediaStorage = app.container.mediaStorageManager
    private val audioMixer = app.container.audioMixerPlayer
    private val workManager = WorkManager.getInstance(application)

    val uiLanguage: StateFlow<AppLanguage> = repository.uiLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLanguage.MY)

    val strings: StateFlow<StudioStrings> = uiLanguage
        .map { getStudioStrings(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), getStudioStrings(AppLanguage.MY))

    val allProjects: StateFlow<List<ProjectWithDetails>> = repository.allProjectsWithDetails
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providerConfigs: StateFlow<List<ProviderConfigEntity>> = repository.providerConfigs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val configuredProviders: StateFlow<Map<AiProviderType, Boolean>> = repository.configuredProviders

    val imageProviderSettings: StateFlow<ImageProviderSettings> = repository.imageProviderSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ImageProviderSettings())

    val providerPolicySettings: StateFlow<ProviderPolicySettings> = repository.providerPolicySettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProviderPolicySettings())

    val usageSnapshot: StateFlow<ProviderUsageSnapshot> = repository.usageSnapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProviderUsageSnapshot())

    val multiTtsSettings: StateFlow<MultiTtsSettings> = repository.multiTtsSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MultiTtsSettings())

    val allImageJobs: StateFlow<List<ImageGenerationJobEntity>> = repository.allImageJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allRenderJobs: StateFlow<List<RenderJobEntity>> = repository.allRenderJobs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mixerPlaybackState: StateFlow<MixerPlaybackState> = audioMixer.state

    val builtInBgmPresets: List<StudioBuiltInAudioPreset> = mediaStorage.builtInBgmPresets
    val builtInSfxPresets: List<StudioBuiltInAudioPreset> = mediaStorage.builtInSfxPresets

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(ProjectSortOption.UPDATED_DESC)
    val sortOption: StateFlow<ProjectSortOption> = _sortOption.asStateFlow()

    private val _showArchived = MutableStateFlow(false)
    val showArchived: StateFlow<Boolean> = _showArchived.asStateFlow()

    val filteredProjects: StateFlow<List<ProjectWithDetails>> = combine(
        allProjects,
        searchQuery,
        sortOption,
        showArchived
    ) { list, query, sort, archived ->
        val filtered = list.filter { item ->
            item.project.isArchived == archived &&
                (query.isBlank() ||
                    item.project.title.contains(query, ignoreCase = true) ||
                    item.project.genre.contains(query, ignoreCase = true) ||
                    item.project.storyIdea.contains(query, ignoreCase = true))
        }
        when (sort) {
            ProjectSortOption.UPDATED_DESC -> filtered.sortedByDescending { it.project.updatedAt }
            ProjectSortOption.CREATED_DESC -> filtered.sortedByDescending { it.project.createdAt }
            ProjectSortOption.TITLE_ASC -> filtered.sortedBy { it.project.title.lowercase() }
            ProjectSortOption.DURATION_DESC -> filtered.sortedByDescending { it.project.durationSeconds }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _regeneratingSceneId = MutableStateFlow<String?>(null)
    val regeneratingSceneId: StateFlow<String?> = _regeneratingSceneId.asStateFlow()

    private val _sceneActionMessage = MutableStateFlow<String?>(null)
    val sceneActionMessage: StateFlow<String?> = _sceneActionMessage.asStateFlow()

    private val _keyValidationMap = MutableStateFlow<Map<AiProviderType, KeyValidationStatus>>(emptyMap())
    val keyValidationMap: StateFlow<Map<AiProviderType, KeyValidationStatus>> = _keyValidationMap.asStateFlow()

    private val _imageProviderCheck = MutableStateFlow<ImageProviderCheckResult?>(null)
    val imageProviderCheck: StateFlow<ImageProviderCheckResult?> = _imageProviderCheck.asStateFlow()

    private val _isCheckingImageProvider = MutableStateFlow(false)
    val isCheckingImageProvider: StateFlow<Boolean> = _isCheckingImageProvider.asStateFlow()

    private val _naraSchemaInfo = MutableStateFlow<GradioSchemaInfo?>(null)
    val naraSchemaInfo: StateFlow<GradioSchemaInfo?> = _naraSchemaInfo.asStateFlow()

    private val _isCheckingNaraSchema = MutableStateFlow(false)
    val isCheckingNaraSchema: StateFlow<Boolean> = _isCheckingNaraSchema.asStateFlow()

    private val _ttsGeneratingSceneId = MutableStateFlow<String?>(null)
    val ttsGeneratingSceneId: StateFlow<String?> = _ttsGeneratingSceneId.asStateFlow()

    private val _cloudflareCatalog = MutableStateFlow(CloudflareModelCatalogItem.OFFICIAL_BASELINE_MODELS)
    val cloudflareCatalog: StateFlow<List<CloudflareModelCatalogItem>> = _cloudflareCatalog.asStateFlow()

    private val _isRefreshingCloudflareCatalog = MutableStateFlow(false)
    val isRefreshingCloudflareCatalog: StateFlow<Boolean> = _isRefreshingCloudflareCatalog.asStateFlow()

    private val _cloudflareCatalogNote = MutableStateFlow<String?>(null)
    val cloudflareCatalogNote: StateFlow<String?> = _cloudflareCatalogNote.asStateFlow()

    private val _ttsEngineStatuses = MutableStateFlow<List<TtsEngineHealthStatus>>(emptyList())
    val ttsEngineStatuses: StateFlow<List<TtsEngineHealthStatus>> = _ttsEngineStatuses.asStateFlow()

    private val _isCheckingTtsEngines = MutableStateFlow(false)
    val isCheckingTtsEngines: StateFlow<Boolean> = _isCheckingTtsEngines.asStateFlow()

    private val _isComparingVoices = MutableStateFlow(false)
    val isComparingVoices: StateFlow<Boolean> = _isComparingVoices.asStateFlow()

    private val _downloadingModelEngine = MutableStateFlow<TtsEngineType?>(null)
    val downloadingModelEngine: StateFlow<TtsEngineType?> = _downloadingModelEngine.asStateFlow()

    private val _ttsTestResult = MutableStateFlow<Pair<TtsEngineType, Result<TtsGenerationResult>>?>(null)
    val ttsTestResult: StateFlow<Pair<TtsEngineType, Result<TtsGenerationResult>>?> = _ttsTestResult.asStateFlow()

    private val _isAiTaskRunning = MutableStateFlow(false)
    val isAiTaskRunning: StateFlow<Boolean> = _isAiTaskRunning.asStateFlow()

    fun observeProject(projectId: String): Flow<ProjectWithDetails?> =
        repository.observeProjectWithDetails(projectId)

    fun observeProjectImageJobs(projectId: String): Flow<List<ImageGenerationJobEntity>> =
        repository.observeJobsForProject(projectId)

    fun observeProjectRenderJobs(projectId: String): Flow<List<RenderJobEntity>> =
        repository.observeRenderJobsForProject(projectId)

    fun inspectDeviceRenderCapabilities(): DeviceCapabilityReport =
        DeviceCapabilityInspector.inspect(app)

    fun setActiveProject(projectId: String?) {
        _activeProjectId.value = projectId
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortOption(option: ProjectSortOption) {
        _sortOption.value = option
    }

    fun setShowArchived(archived: Boolean) {
        _showArchived.value = archived
    }

    fun setUiLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.setUiLanguage(language) }
    }

    fun clearGenerationState() {
        _generationState.value = GenerationUiState.Idle
    }

    fun clearSceneActionMessage() {
        _sceneActionMessage.value = null
    }

    fun showMessage(message: String) {
        _sceneActionMessage.value = message
    }

    // --- Part 1 Actions ---

    fun createBlankProject(
        title: String,
        genre: String = "Drama",
        language: String = "မြန်မာ (Burmese)",
        durationSeconds: Int = 60,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val id = repository.createBlankProject(
                title = title,
                genre = genre,
                language = language,
                durationSeconds = durationSeconds
            )
            _activeProjectId.value = id
            onCreated(id)
        }
    }

    fun renameProject(projectId: String, newTitle: String) {
        viewModelScope.launch { repository.renameProject(projectId, newTitle) }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val newId = repository.duplicateProject(projectId)
            if (newId != null) _activeProjectId.value = newId
        }
    }

    fun archiveProject(projectId: String, archived: Boolean) {
        viewModelScope.launch { repository.setProjectArchived(projectId, archived) }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            if (_activeProjectId.value == projectId) _activeProjectId.value = null
        }
    }

    fun startStoryGeneration(
        existingProjectId: String?,
        projectTitle: String,
        storyIdea: String,
        genre: String,
        language: String,
        durationSeconds: Int,
        style: String,
        tone: String,
        targetAudience: String,
        explicitProviderId: String?
    ) {
        val policy = providerPolicySettings.value
        if (explicitProviderId == AiProviderType.COHERE_TRIAL.id && policy.commercialUseMode) {
            _generationState.value = GenerationUiState.Error(
                message = "Cohere Trial API is Testing Only (Non-Commercial) and blocked while Commercial Mode is ON.",
                missingKey = false
            )
            return
        }
        val hasCloudflareReady = configuredProviders.value[AiProviderType.CLOUDFLARE] == true &&
            policy.cloudflareAccountId.isNotBlank()
        val hasCohereReady = configuredProviders.value[AiProviderType.COHERE_TRIAL] == true &&
            !policy.commercialUseMode &&
            (policy.cohereTestingEnabled || explicitProviderId == AiProviderType.COHERE_TRIAL.id)
        val hasStoryKey = configuredProviders.value[AiProviderType.GROQ] == true ||
            hasCloudflareReady ||
            hasCohereReady
        if (!hasStoryKey) {
            _generationState.value = GenerationUiState.Error(
                message = strings.value.apiKeyRequiredBanner,
                missingKey = true
            )
            return
        }

        val targetProjectId = existingProjectId ?: UUID.randomUUID().toString()
        val request = StoryGenerationRequest(
            projectId = targetProjectId,
            projectTitle = projectTitle.ifBlank { storyIdea.take(32).trim() },
            storyIdea = storyIdea,
            genre = genre,
            language = language,
            durationSeconds = durationSeconds,
            style = style,
            tone = tone,
            targetAudience = targetAudience
        )

        _generationState.value = GenerationUiState.Generating(targetProjectId, 15)

        val workRequest = OneTimeWorkRequestBuilder<StoryGenerationWorker>()
            .setInputData(StoryGenerationWorker.buildInputData(request, explicitProviderId))
            .build()

        workManager.enqueueUniqueWork(
            "story_gen_$targetProjectId",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )

        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(workRequest.id).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.ENQUEUED,
                    WorkInfo.State.RUNNING -> {
                        val prog = info.progress.getInt(StoryGenerationWorker.KEY_PROGRESS, 40)
                        _generationState.value = GenerationUiState.Generating(targetProjectId, prog)
                    }
                    WorkInfo.State.SUCCEEDED -> {
                        val savedId = info.outputData.getString(StoryGenerationWorker.KEY_PROJECT_ID)
                            ?: targetProjectId
                        _activeProjectId.value = savedId
                        _generationState.value = GenerationUiState.Success(savedId)
                    }
                    WorkInfo.State.FAILED,
                    WorkInfo.State.CANCELLED -> {
                        val err = info.outputData.getString(StoryGenerationWorker.KEY_ERROR)
                            ?: "Story generation failed."
                        val isMissingKey = err.contains("NO_API_KEY_CONFIGURED", ignoreCase = true)
                        _generationState.value = GenerationUiState.Error(
                            message = if (isMissingKey) strings.value.apiKeyRequiredBanner else err,
                            missingKey = isMissingKey
                        )
                    }
                    WorkInfo.State.BLOCKED -> Unit
                }
            }
        }
    }

    fun updateStory(story: StoryEntity) {
        viewModelScope.launch { repository.updateStory(story) }
    }

    fun saveStorySnapshot(projectId: String) {
        viewModelScope.launch {
            repository.saveStorySnapshot(projectId)
            _sceneActionMessage.value = "Story snapshot saved."
        }
    }

    fun restoreStoryVersion(projectId: String, storyId: String) {
        viewModelScope.launch {
            repository.restoreStoryVersion(projectId, storyId)
            _sceneActionMessage.value = "Restored story revision."
        }
    }

    fun updateScene(scene: SceneEntity) {
        viewModelScope.launch { repository.updateScene(scene) }
    }

    fun toggleSceneApproved(scene: SceneEntity) {
        viewModelScope.launch { repository.toggleSceneApproved(scene) }
    }

    fun addScene(projectId: String, storyId: String?) {
        viewModelScope.launch { repository.addScene(projectId, storyId) }
    }

    fun deleteScene(scene: SceneEntity) {
        viewModelScope.launch { repository.deleteScene(scene) }
    }

    fun moveScene(projectId: String, sceneId: String, moveUp: Boolean) {
        viewModelScope.launch { repository.moveScene(projectId, sceneId, moveUp) }
    }

    fun regenerateScene(projectId: String, sceneId: String, notes: String = "") {
        viewModelScope.launch {
            _regeneratingSceneId.value = sceneId
            val result = repository.regenerateScene(projectId, sceneId, notes)
            _regeneratingSceneId.value = null
            result.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "Scene regeneration failed."
            }
            result.onSuccess {
                _sceneActionMessage.value = "Scene regenerated with character consistency."
            }
        }
    }

    fun improveProjectStory(projectId: String, notes: String = "", explicitProviderId: String? = null) {
        viewModelScope.launch {
            _isAiTaskRunning.value = true
            val result = repository.improveProjectStory(projectId, notes, explicitProviderId)
            _isAiTaskRunning.value = false
            result.onSuccess { story ->
                _sceneActionMessage.value = "Story improved & saved as Version ${story.version} (${story.modelUsed})."
            }
            result.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "Story improvement failed."
            }
        }
    }

    fun generateAiCharacter(projectId: String, concept: String, explicitProviderId: String? = null) {
        viewModelScope.launch {
            _isAiTaskRunning.value = true
            val result = repository.generateAiCharacter(projectId, concept, explicitProviderId)
            _isAiTaskRunning.value = false
            result.onSuccess { ch ->
                _sceneActionMessage.value = "AI created character: ${ch.name} (${ch.role})."
            }
            result.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "AI character creation failed."
            }
        }
    }

    fun enhanceSceneDialogue(projectId: String, sceneId: String, notes: String = "", explicitProviderId: String? = null) {
        viewModelScope.launch {
            _regeneratingSceneId.value = sceneId
            val result = repository.enhanceSceneDialogue(projectId, sceneId, notes, explicitProviderId)
            _regeneratingSceneId.value = null
            result.onSuccess { sc ->
                _sceneActionMessage.value = "Enhanced dialogue & narration for Scene ${sc.sceneOrder}."
            }
            result.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "Dialogue enhancement failed."
            }
        }
    }

    fun generateAiImagePrompt(projectId: String, sceneId: String, notes: String = "", explicitProviderId: String? = null) {
        viewModelScope.launch {
            _regeneratingSceneId.value = sceneId
            val result = repository.generateAiImagePrompt(projectId, sceneId, notes, explicitProviderId)
            _regeneratingSceneId.value = null
            result.onSuccess { sc ->
                _sceneActionMessage.value = "AI generated cinematic image prompt for Scene ${sc.sceneOrder}."
            }
            result.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "AI image prompt generation failed."
            }
        }
    }

    fun saveCharacter(character: CharacterEntity) {
        viewModelScope.launch { repository.upsertCharacter(character) }
    }

    fun deleteCharacter(characterId: String) {
        viewModelScope.launch { repository.deleteCharacter(characterId) }
    }

    // --- Part 2: Character Reference & Scene Image Actions ---

    fun updateImageProviderSettings(
        activeProvider: ImageProviderType? = null,
        hfModelId: String? = null,
        customEndpointUrl: String? = null,
        customModelId: String? = null,
        naraSpaceHost: String? = null
    ) {
        viewModelScope.launch {
            repository.updateImageProviderSettings(
                activeProvider,
                hfModelId,
                customEndpointUrl,
                customModelId,
                naraSpaceHost
            )
        }
    }

    fun checkImageProviderAvailability(providerType: ImageProviderType) {
        viewModelScope.launch {
            _isCheckingImageProvider.value = true
            _imageProviderCheck.value = repository.checkImageProviderAvailability(providerType)
            _isCheckingImageProvider.value = false
        }
    }

    fun enqueueCharacterReferenceGeneration(
        projectId: String,
        character: CharacterEntity,
        refType: CharacterReferenceType,
        visualStyle: String,
        aspectRatio: ImageAspectRatio = ImageAspectRatio.RATIO_3_4
    ) {
        val settings = imageProviderSettings.value
        if (settings.activeProvider == ImageProviderType.MANUAL_UPLOAD) {
            _sceneActionMessage.value = "Active provider is Manual Upload. Use Upload Reference Image or switch to Hugging Face / Custom in Settings."
            return
        }
        val (prompt, negPrompt) = repository.buildCharacterReferencePrompt(character, refType, visualStyle)
        val modelId = when (settings.activeProvider) {
            ImageProviderType.HUGGING_FACE -> settings.hfModelId
            ImageProviderType.CUSTOM_HTTP -> settings.customModelId
            ImageProviderType.MANUAL_UPLOAD -> "local"
        }
        enqueueSequentialImageJob(
            projectId = projectId,
            targetType = ImageGenerationWorker.TARGET_CHARACTER,
            targetId = character.id,
            targetSubType = refType.id,
            targetTitle = "${character.name} (${refType.labelEn})",
            prompt = prompt,
            negativePrompt = negPrompt,
            aspectRatio = aspectRatio,
            providerId = settings.activeProvider.id,
            modelId = modelId
        )
    }

    fun uploadManualCharacterReference(
        projectId: String,
        characterId: String,
        refType: CharacterReferenceType,
        uri: Uri
    ) {
        viewModelScope.launch {
            val res = repository.saveManualCharacterReference(projectId, characterId, refType, uri)
            res.onSuccess { _sceneActionMessage.value = "Reference image saved locally." }
            res.onFailure { _sceneActionMessage.value = it.message ?: "Failed to save reference image." }
        }
    }

    fun setPrimaryCharacterImage(characterId: String, image: CharacterImageEntity) {
        viewModelScope.launch {
            repository.setPrimaryCharacterImage(characterId, image)
            _sceneActionMessage.value = "Primary character reference updated."
        }
    }

    fun deleteCharacterImage(imageId: String) {
        viewModelScope.launch { repository.deleteCharacterImage(imageId) }
    }

    fun enqueueSceneImageGeneration(
        projectId: String,
        scene: SceneEntity,
        prompt: String,
        negativePrompt: String,
        aspectRatio: ImageAspectRatio
    ) {
        val settings = imageProviderSettings.value
        if (settings.activeProvider == ImageProviderType.MANUAL_UPLOAD) {
            _sceneActionMessage.value = "Active provider is Manual Upload. Pick an image or switch provider in Settings."
            return
        }
        val modelId = when (settings.activeProvider) {
            ImageProviderType.HUGGING_FACE -> settings.hfModelId
            ImageProviderType.CUSTOM_HTTP -> settings.customModelId
            ImageProviderType.MANUAL_UPLOAD -> "local"
        }
        enqueueSequentialImageJob(
            projectId = projectId,
            targetType = ImageGenerationWorker.TARGET_SCENE,
            targetId = scene.id,
            targetSubType = "Scene ${scene.sceneOrder}",
            targetTitle = "Scene ${scene.sceneOrder}: ${scene.title}",
            prompt = prompt,
            negativePrompt = negativePrompt,
            aspectRatio = aspectRatio,
            providerId = settings.activeProvider.id,
            modelId = modelId
        )
    }

    private fun enqueueSequentialImageJob(
        projectId: String,
        targetType: String,
        targetId: String,
        targetSubType: String,
        targetTitle: String,
        prompt: String,
        negativePrompt: String,
        aspectRatio: ImageAspectRatio,
        providerId: String,
        modelId: String
    ) {
        viewModelScope.launch {
            val jobId = UUID.randomUUID().toString()
            val workReq = OneTimeWorkRequestBuilder<ImageGenerationWorker>()
                .setInputData(ImageGenerationWorker.inputForJob(jobId))
                .build()

            val jobEntity = ImageGenerationJobEntity(
                id = jobId,
                projectId = projectId,
                targetType = targetType,
                targetId = targetId,
                targetSubType = targetSubType,
                targetTitle = targetTitle,
                prompt = prompt,
                negativePrompt = negativePrompt,
                aspectRatio = aspectRatio.label,
                providerId = providerId,
                modelId = modelId,
                workRequestId = workReq.id.toString(),
                status = "QUEUED",
                progress = 0
            )
            repository.insertImageJob(jobEntity)

            // APPEND_OR_REPLACE guarantees sequential one-at-a-time processing to protect RAM
            workManager.enqueueUniqueWork(
                ImageGenerationWorker.UNIQUE_QUEUE_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                workReq
            )
            _sceneActionMessage.value = "Queued image job: $targetTitle"
        }
    }

    fun cancelImageJob(job: ImageGenerationJobEntity) {
        viewModelScope.launch {
            runCatching {
                workManager.cancelWorkById(UUID.fromString(job.workRequestId))
            }
            repository.markJobCancelled(job.id)
            _sceneActionMessage.value = "Cancelled job: ${job.targetTitle}"
        }
    }

    fun retryImageJob(job: ImageGenerationJobEntity) {
        enqueueSequentialImageJob(
            projectId = job.projectId,
            targetType = job.targetType,
            targetId = job.targetId,
            targetSubType = job.targetSubType,
            targetTitle = job.targetTitle,
            prompt = job.prompt,
            negativePrompt = job.negativePrompt,
            aspectRatio = ImageAspectRatio.fromLabel(job.aspectRatio),
            providerId = job.providerId,
            modelId = job.modelId
        )
    }

    fun uploadManualSceneImage(
        projectId: String,
        sceneId: String,
        aspectRatio: ImageAspectRatio,
        uri: Uri,
        replaceExistingId: String? = null
    ) {
        viewModelScope.launch {
            val res = repository.saveManualSceneImage(projectId, sceneId, aspectRatio, uri, replaceExistingId)
            res.onSuccess { _sceneActionMessage.value = "Scene image uploaded." }
            res.onFailure { _sceneActionMessage.value = it.message ?: "Failed to upload scene image." }
        }
    }

    fun selectSceneImageCandidate(sceneId: String, imageId: String) {
        viewModelScope.launch { repository.selectSceneImageCandidate(sceneId, imageId) }
    }

    fun toggleApproveSceneImage(sceneId: String, image: SceneImageEntity) {
        viewModelScope.launch { repository.toggleApproveSceneImage(sceneId, image) }
    }

    fun deleteSceneImage(imageId: String) {
        viewModelScope.launch { repository.deleteSceneImage(imageId) }
    }

    // --- Part 2: Myanmar TTS & Audio Studio Actions ---

    fun inspectNaraTtsSchema() {
        viewModelScope.launch {
            _isCheckingNaraSchema.value = true
            _naraSchemaInfo.value = repository.inspectNaraTtsSchema()
            _isCheckingNaraSchema.value = false
        }
    }

    fun inspectAllTtsEngines() {
        viewModelScope.launch {
            _isCheckingTtsEngines.value = true
            _ttsEngineStatuses.value = repository.inspectAllTtsEngines()
            _isCheckingTtsEngines.value = false
        }
    }

    fun updateMultiTtsSettings(
        defaultEngine: TtsEngineType? = null,
        backupEngine: TtsEngineType? = null,
        edgeBridgeUrl: String? = null,
        myanmarTtsServerUrl: String? = null,
        f5MyanmarServerUrl: String? = null,
        f5ReferenceAudioPath: String? = null,
        f5ReferenceTranscript: String? = null
    ) {
        viewModelScope.launch {
            repository.updateMultiTtsSettings(
                defaultEngine = defaultEngine,
                backupEngine = backupEngine,
                edgeBridgeUrl = edgeBridgeUrl,
                myanmarTtsServerUrl = myanmarTtsServerUrl,
                f5MyanmarServerUrl = f5MyanmarServerUrl,
                f5ReferenceAudioPath = f5ReferenceAudioPath,
                f5ReferenceTranscript = f5ReferenceTranscript
            )
        }
    }

    fun importF5ReferenceAudio(uri: Uri) {
        viewModelScope.launch {
            val res = repository.importF5ReferenceAudio(uri)
            res.onSuccess { _sceneActionMessage.value = "F5 reference voice audio imported." }
            res.onFailure { _sceneActionMessage.value = it.message ?: "Failed to import F5 reference audio." }
        }
    }

    fun testSingleTtsEngine(engine: TtsEngineType, text: String, voiceId: String) {
        viewModelScope.launch {
            _ttsGeneratingSceneId.value = "test_${engine.id}"
            val res = repository.testSingleTtsEngine(engine, text, voiceId)
            _ttsGeneratingSceneId.value = null
            _ttsTestResult.value = engine to res
            res.onSuccess { out ->
                _sceneActionMessage.value = "${engine.shortName} generated ${out.actualDurationMs / 1000.0}s audio in ${out.generationSpeedMs}ms."
            }
            res.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "${engine.shortName} test failed."
            }
        }
    }

    fun runVoiceComparisonBenchmark(projectId: String, testSentence: String) {
        if (testSentence.isBlank()) {
            _sceneActionMessage.value = "Enter a Burmese sentence to compare across all 5 TTS engines."
            return
        }
        viewModelScope.launch {
            _isComparingVoices.value = true
            val results = repository.runVoiceComparisonBenchmark(projectId, testSentence)
            _isComparingVoices.value = false
            val succeeded = results.count { it.isSuccess }
            _sceneActionMessage.value = "Voice Comparison finished: $succeeded / ${results.size} engine(s) succeeded."
        }
    }

    fun updateVoiceComparisonRating(entry: VoiceComparisonEntryEntity) {
        viewModelScope.launch { repository.updateVoiceComparisonRating(entry) }
    }

    fun downloadLocalTtsModelWeights(engine: TtsEngineType) {
        viewModelScope.launch {
            _downloadingModelEngine.value = engine
            val res = repository.downloadLocalTtsModelWeights(engine)
            _downloadingModelEngine.value = null
            res.onSuccess { msg -> _sceneActionMessage.value = msg }
            res.onFailure { err -> _sceneActionMessage.value = err.message ?: "Model weight download failed." }
            inspectAllTtsEngines()
        }
    }

    fun generateMyanmarVoice(
        projectId: String,
        sceneId: String,
        narrationText: String,
        voiceId: String,
        preferredEngine: TtsEngineType? = null
    ) {
        if (narrationText.isBlank()) {
            _sceneActionMessage.value = "Narration text cannot be empty."
            return
        }
        _ttsGeneratingSceneId.value = sceneId
        val req = OneTimeWorkRequestBuilder<TtsGenerationWorker>()
            .setInputData(
                TtsGenerationWorker.buildInput(
                    projectId = projectId,
                    sceneId = sceneId,
                    narrationText = narrationText,
                    voiceId = voiceId,
                    engineId = preferredEngine?.id
                )
            )
            .build()

        workManager.enqueueUniqueWork(
            "tts_scene_$sceneId",
            ExistingWorkPolicy.REPLACE,
            req
        )

        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(req.id).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        _ttsGeneratingSceneId.value = null
                        val durMs = info.outputData.getLong(TtsGenerationWorker.KEY_DURATION_MS, 0L)
                        val engineUsed = info.outputData.getString(TtsGenerationWorker.KEY_ENGINE_USED)
                        val fallbackNotice = info.outputData.getString(TtsGenerationWorker.KEY_FALLBACK_NOTICE)
                        _sceneActionMessage.value = if (!fallbackNotice.isNullOrBlank()) {
                            "$fallbackNotice (${durMs / 1000.0}s)"
                        } else {
                            "Myanmar voice generated via ${engineUsed ?: "TTS"} (${durMs / 1000.0}s actual audio)."
                        }
                    }
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                        _ttsGeneratingSceneId.value = null
                        val err = info.outputData.getString(TtsGenerationWorker.KEY_ERROR)
                            ?: "Myanmar TTS generation failed."
                        _sceneActionMessage.value = err
                    }
                    else -> Unit
                }
            }
        }
    }

    fun uploadManualSceneAudio(
        projectId: String,
        sceneId: String,
        narrationText: String,
        uri: Uri
    ) {
        viewModelScope.launch {
            val res = repository.uploadManualSceneAudio(projectId, sceneId, narrationText, uri)
            res.onSuccess { audio ->
                _sceneActionMessage.value = "Audio uploaded (${audio.actualDurationMs / 1000.0}s actual duration)."
            }
            res.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "Audio upload failed."
            }
        }
    }

    fun toggleApproveSceneAudio(audio: SceneAudioEntity) {
        viewModelScope.launch { repository.toggleApproveSceneAudio(audio) }
    }

    fun deleteSceneAudio(projectId: String, audioId: String) {
        viewModelScope.launch {
            audioMixer.stop()
            repository.deleteSceneAudio(projectId, audioId)
        }
    }

    fun addBuiltInBgmTrack(projectId: String, preset: StudioBuiltInAudioPreset) {
        viewModelScope.launch {
            repository.addBuiltInBgmTrack(projectId, preset)
            _sceneActionMessage.value = "Added BGM: ${preset.title}"
        }
    }

    fun uploadUserBgmTrack(projectId: String, title: String, uri: Uri) {
        viewModelScope.launch {
            val res = repository.uploadUserBgmTrack(projectId, title, uri)
            res.onSuccess { _sceneActionMessage.value = "Uploaded BGM track." }
            res.onFailure { _sceneActionMessage.value = it.message ?: "BGM upload failed." }
        }
    }

    fun updateAudioTrack(track: AudioTrackEntity) {
        viewModelScope.launch { repository.updateAudioTrack(track) }
    }

    fun deleteAudioTrack(trackId: String) {
        viewModelScope.launch {
            audioMixer.stop()
            repository.deleteAudioTrack(trackId)
        }
    }

    fun addBuiltInSfxToScene(
        projectId: String,
        sceneId: String,
        preset: StudioBuiltInAudioPreset,
        offsetMs: Long = 0L
    ) {
        viewModelScope.launch {
            repository.addBuiltInSfxToScene(projectId, sceneId, preset, offsetMs)
            _sceneActionMessage.value = "Linked SFX: ${preset.title}"
        }
    }

    fun uploadUserSfxToScene(projectId: String, sceneId: String, title: String, uri: Uri) {
        viewModelScope.launch {
            val res = repository.uploadUserSfxToScene(projectId, sceneId, title, uri)
            res.onSuccess { _sceneActionMessage.value = "Linked custom SFX." }
            res.onFailure { _sceneActionMessage.value = it.message ?: "SFX upload failed." }
        }
    }

    fun updateSceneSfx(sfx: SceneSoundEffectEntity) {
        viewModelScope.launch { repository.updateSceneSfx(sfx) }
    }

    fun deleteSceneSfx(sfxId: String) {
        viewModelScope.launch {
            audioMixer.stop()
            repository.deleteSceneSfx(sfxId)
        }
    }

    fun synchronizeProjectAudio(projectId: String) {
        viewModelScope.launch {
            val res = repository.synchronizeProjectAudio(projectId)
            if (res != null) {
                val extendedMsg = if (res.extendedSceneIds.isNotEmpty()) {
                    " (${res.extendedSceneIds.size} scene(s) extended to fit narration)"
                } else ""
                _sceneActionMessage.value = "Timeline synced: ${res.totalTimelineDurationMs / 1000.0}s$extendedMsg"
            }
        }
    }

    fun playSingleAudioClip(
        itemId: String,
        label: String,
        filePath: String,
        volume: Float = 1.0f,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L
    ) {
        audioMixer.playSingleClip(itemId, label, filePath, volume, trimStartMs, trimEndMs, fadeInMs, fadeOutMs)
    }

    fun playMixedScene(
        scene: SceneEntity,
        narration: SceneAudioEntity?,
        bgmTrack: AudioTrackEntity?,
        sfxList: List<SceneSoundEffectEntity>
    ) {
        audioMixer.playMixedScene(
            sceneTitle = "Scene ${scene.sceneOrder}: ${scene.title}",
            sceneDurationMs = scene.durationSeconds * 1000L,
            narration = narration,
            bgmTrack = bgmTrack,
            sfxList = sfxList
        )
    }

    fun stopAudioPlayback() {
        audioMixer.stop()
    }

    // --- Settings & Keystore Vault Actions ---

    fun getMaskedKeyPreview(provider: AiProviderType): String? =
        repository.getMaskedKeyPreview(provider)

    fun saveApiKey(provider: AiProviderType, key: String): Boolean {
        val ok = repository.saveApiKey(provider, key)
        if (ok) {
            _keyValidationMap.value = _keyValidationMap.value + (
                provider to KeyValidationStatus(
                    isTesting = false,
                    message = "Encrypted & saved locally in Android Keystore.",
                    isSuccess = true
                )
            )
        }
        return ok
    }

    fun deleteApiKey(provider: AiProviderType) {
        repository.deleteApiKey(provider)
        _keyValidationMap.value = _keyValidationMap.value - provider
    }

    fun setPrimaryProvider(provider: AiProviderType) {
        viewModelScope.launch { repository.setPrimaryProvider(provider) }
    }

    fun updateProviderModel(provider: AiProviderType, model: String) {
        viewModelScope.launch { repository.updateProviderModel(provider, model) }
    }

    fun updateProviderPolicySettings(
        freeOnlyMode: Boolean? = null,
        commercialUseMode: Boolean? = null,
        cloudflareAccountId: String? = null,
        cohereTestingEnabled: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updateProviderPolicySettings(
                freeOnlyMode = freeOnlyMode,
                commercialUseMode = commercialUseMode,
                cloudflareAccountId = cloudflareAccountId,
                cohereTestingEnabled = cohereTestingEnabled
            )
            if (commercialUseMode == true) {
                val curTts = multiTtsSettings.value
                if (curTts.defaultEngine == TtsEngineType.F5_MYANMAR_TTS) {
                    repository.updateMultiTtsSettings(defaultEngine = TtsEngineType.NARA_MINI_V1)
                }
                if (curTts.backupEngine == TtsEngineType.F5_MYANMAR_TTS) {
                    repository.updateMultiTtsSettings(backupEngine = TtsEngineType.EDGE_TTS)
                }
                _sceneActionMessage.value = "Commercial Mode ON: Cohere Trial & F5-Myanmar-TTS (CC BY-NC 4.0) blocked."
            }
        }
    }

    fun refreshCloudflareCatalog() {
        viewModelScope.launch {
            _isRefreshingCloudflareCatalog.value = true
            _cloudflareCatalogNote.value = null
            val res = repository.fetchCloudflareDynamicModels()
            _isRefreshingCloudflareCatalog.value = false
            res.onSuccess { items ->
                _cloudflareCatalog.value = items
                val activeCount = items.count { !it.isDeprecatedRemoved && it.isFreePlanAvailable }
                _cloudflareCatalogNote.value = "Live catalog synced: $activeCount Free-Plan model(s) active; Nemotron 3 120B flagged Deprecated/Removed (HTTP 410)."
            }
            res.onFailure { err ->
                _cloudflareCatalogNote.value = err.message ?: "Could not fetch live catalog (showing verified baseline list)."
            }
        }
    }

    fun testProviderConnection(provider: AiProviderType, candidateKey: String?, model: String) {
        viewModelScope.launch {
            _keyValidationMap.value = _keyValidationMap.value + (
                provider to KeyValidationStatus(isTesting = true)
            )
            val result = repository.testProviderConnection(provider, candidateKey, model)
            _keyValidationMap.value = _keyValidationMap.value + (
                provider to result.fold(
                    onSuccess = { msg -> KeyValidationStatus(isTesting = false, message = msg, isSuccess = true) },
                    onFailure = { err ->
                        KeyValidationStatus(
                            isTesting = false,
                            message = err.message ?: "Connection failed.",
                            isSuccess = false
                        )
                    }
                )
            )
        }
    }

    // --- Part 3: Cinematic Video Editor, Subtitles & Export Studio ---

    fun updateTimelineConfig(config: SceneTimelineConfigEntity) {
        viewModelScope.launch { repository.upsertTimelineConfig(config) }
    }

    fun autoGenerateSubtitles(
        projectId: String,
        position: SubtitlePosition = SubtitlePosition.BOTTOM,
        fontSizeSp: Float = 22f,
        textColorHex: String = "#F5F1E8"
    ) {
        viewModelScope.launch {
            val list = repository.autoGenerateSubtitles(projectId, position, fontSizeSp, textColorHex)
            _sceneActionMessage.value = if (list.isNotEmpty()) {
                "Generated ${list.size} Myanmar subtitle cues."
            } else {
                "No narration text found in scenes for subtitles."
            }
        }
    }

    fun upsertSubtitle(segment: SubtitleSegmentEntity) {
        viewModelScope.launch { repository.upsertSubtitle(segment) }
    }

    fun deleteSubtitle(subtitleId: String) {
        viewModelScope.launch { repository.deleteSubtitle(subtitleId) }
    }

    fun applySubtitleStyleToAll(
        projectId: String,
        position: SubtitlePosition,
        fontSizeSp: Float,
        textColorHex: String
    ) {
        viewModelScope.launch {
            repository.applySubtitleStyleToAll(projectId, position, fontSizeSp, textColorHex)
            _sceneActionMessage.value = "Updated subtitle style across timeline."
        }
    }

    fun playTimelinePreview(timeline: AssembledTimeline, startAtMs: Long = 0L) {
        audioMixer.playTimelinePreview(timeline, startAtMs)
    }

    fun startVideoRender(
        projectDetails: ProjectWithDetails,
        resolutionPreset: ExportResolutionPreset
    ) {
        val timeline = TimelineCalculationEngine.assemble(projectDetails)
        if (!timeline.isReadyForExport) {
            val missing = timeline.missingApprovedImageSceneOrders.joinToString(", ")
            _sceneActionMessage.value = "Approve images for scene(s) $missing before rendering."
            return
        }
        val caps = inspectDeviceRenderCapabilities()
        if (resolutionPreset == ExportResolutionPreset.FHD_1080P && !caps.is1080pAllowed) {
            _sceneActionMessage.value = caps.reason1080p
            return
        }
        if (!DeviceCapabilityInspector.hasEnoughStorageForRender(app, timeline.totalDurationMs, resolutionPreset)) {
            _sceneActionMessage.value = "Insufficient free device storage for MP4 export."
            return
        }

        viewModelScope.launch {
            val jobId = UUID.randomUUID().toString()
            val workReq = OneTimeWorkRequestBuilder<VideoRenderWorker>()
                .setInputData(VideoRenderWorker.buildInput(jobId))
                .build()

            val entity = RenderJobEntity(
                id = jobId,
                projectId = projectDetails.project.id,
                title = projectDetails.project.title,
                resolutionLabel = resolutionPreset.id,
                width = resolutionPreset.width,
                height = resolutionPreset.height,
                fps = 30,
                videoCodec = "H.264",
                audioCodec = "AAC",
                audioSampleRate = 48000,
                engineUsed = "FFMPEG",
                workRequestId = workReq.id.toString(),
                status = "QUEUED",
                progress = 0,
                statusMessage = "Queued for background rendering..."
            )
            repository.insertRenderJob(entity)
            workManager.enqueueUniqueWork(
                VideoRenderWorker.UNIQUE_RENDER_QUEUE,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                workReq
            )
            _sceneActionMessage.value = "MP4 render started (${resolutionPreset.id})."
        }
    }

    fun cancelRenderJob(job: RenderJobEntity) {
        viewModelScope.launch {
            runCatching {
                workManager.cancelWorkById(UUID.fromString(job.workRequestId))
            }
            repository.markRenderCancelled(job.id)
            _sceneActionMessage.value = "Cancelled video render."
        }
    }

    fun retryRenderJob(projectDetails: ProjectWithDetails, job: RenderJobEntity) {
        startVideoRender(projectDetails, ExportResolutionPreset.fromId(job.resolutionLabel))
    }

    fun saveRenderedVideoToGallery(job: RenderJobEntity) {
        val path = job.outputFilePath
        if (path.isNullOrBlank()) {
            _sceneActionMessage.value = "Rendered MP4 path missing."
            return
        }
        viewModelScope.launch {
            val res = ExportMediaManager.saveMp4ToGallery(app, java.io.File(path), job.title)
            res.onSuccess { uri ->
                repository.updateRenderGalleryUri(job.id, uri.toString())
                _sceneActionMessage.value = "Saved MP4 to Gallery (Movies/AI Story Studio)."
            }
            res.onFailure { err ->
                _sceneActionMessage.value = err.message ?: "Failed to save to Gallery."
            }
        }
    }

    fun exportRenderedVideoToSafUri(job: RenderJobEntity, destUri: Uri) {
        val path = job.outputFilePath ?: return
        viewModelScope.launch {
            val res = ExportMediaManager.copyMp4ToSafUri(app, java.io.File(path), destUri)
            res.onSuccess { _sceneActionMessage.value = "Saved MP4 to selected device folder." }
            res.onFailure { _sceneActionMessage.value = it.message ?: "Failed to save to device." }
        }
    }

    fun deleteRenderedVideo(job: RenderJobEntity) {
        viewModelScope.launch {
            repository.deleteRenderedVideo(job)
            _sceneActionMessage.value = "Deleted rendered video."
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioMixer.stop()
    }
}
