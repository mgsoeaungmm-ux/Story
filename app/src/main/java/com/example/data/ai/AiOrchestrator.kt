package com.example.data.ai

import com.example.data.local.dao.ProviderConfigDao
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.security.EncryptedApiKeyStore
import com.example.domain.model.AiProviderType
import com.example.domain.model.CharacterIdentitySpec
import com.example.domain.model.CloudflareModelCatalogItem
import com.example.domain.model.GeneratedCharacterDto
import com.example.domain.model.GeneratedSceneDto
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.SceneImagePromptResult
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import com.example.domain.model.StoryImprovementResult

class AiOrchestrator(
    private val groqProvider: GroqAiProvider,
    private val cloudflareProvider: CloudflareAiProvider,
    private val cohereProvider: CohereAiProvider,
    private val providerConfigDao: ProviderConfigDao,
    private val keyStore: EncryptedApiKeyStore
) {
    private fun getProviderInstance(type: AiProviderType): AiProvider = when (type) {
        AiProviderType.GROQ -> groqProvider
        AiProviderType.CLOUDFLARE -> cloudflareProvider
        AiProviderType.COHERE_TRIAL -> cohereProvider
        AiProviderType.HUGGING_FACE,
        AiProviderType.CUSTOM_IMAGE -> throw IllegalArgumentException(
            "${type.displayName} is an image/token provider and cannot be used for story text generation."
        )
    }

    suspend fun resolveCandidateChain(
        explicitProviderId: String? = null
    ): List<Triple<AiProvider, ProviderConfigEntity, String>> {
        val configs = providerConfigDao.getAllConfigs()
        val policy = keyStore.getPolicySnapshot()

        if (explicitProviderId == AiProviderType.COHERE_TRIAL.id && policy.commercialUseMode) {
            throw IllegalStateException("Cohere Trial API is disabled in Commercial Mode (Testing Only).")
        }

        val orderedConfigs = if (!explicitProviderId.isNullOrBlank()) {
            listOfNotNull(configs.firstOrNull { it.providerId == explicitProviderId })
        } else {
            // Priority: primary -> GROQ -> CLOUDFLARE -> COHERE_TRIAL (only if testing enabled & non-commercial)
            configs.sortedWith(
                compareByDescending<ProviderConfigEntity> { it.isPrimary }
                    .thenBy { providerOrderWeight(AiProviderType.fromId(it.providerId)) }
            )
        }

        val candidates = mutableListOf<Triple<AiProvider, ProviderConfigEntity, String>>()
        for (config in orderedConfigs) {
            if (!config.isEnabled) continue
            val type = AiProviderType.fromId(config.providerId)
            if (!type.isStoryTextProvider) continue

            // Commercial mode strictly prohibits Cohere Trial API
            if (type == AiProviderType.COHERE_TRIAL && policy.commercialUseMode) {
                continue
            }
            // In auto-selection without explicit selection, Cohere Trial is optional testing only
            if (type == AiProviderType.COHERE_TRIAL &&
                explicitProviderId == null &&
                !policy.cohereTestingEnabled
            ) {
                continue
            }
            // Cloudflare requires both API token and Account ID
            if (type == AiProviderType.CLOUDFLARE && policy.cloudflareAccountId.isBlank()) {
                continue
            }
            // Free-Only Mode rejects explicitly deprecated or non-free Cloudflare models
            if (type == AiProviderType.CLOUDFLARE &&
                policy.freeOnlyMode &&
                CloudflareAiProvider.DEPRECATED_MODELS.contains(config.selectedModel)
            ) {
                continue
            }

            val key = keyStore.getApiKey(type)
            if (!key.isNullOrBlank()) {
                candidates.add(Triple(getProviderInstance(type), config, key))
            }
        }

        if (candidates.isEmpty()) {
            if (explicitProviderId == AiProviderType.COHERE_TRIAL.id && policy.commercialUseMode) {
                throw IllegalStateException("Cohere Trial API is disabled in Commercial Mode (Testing Only).")
            }
            throw IllegalStateException("NO_API_KEY_CONFIGURED")
        }
        return candidates
    }

    private fun providerOrderWeight(type: AiProviderType): Int = when (type) {
        AiProviderType.GROQ -> 0
        AiProviderType.CLOUDFLARE -> 1
        AiProviderType.COHERE_TRIAL -> 2
        else -> 9
    }

    private suspend fun <T> executeWithFallback(
        explicitProviderId: String?,
        block: suspend (AiProvider, ProviderConfigEntity, String, String?) -> Result<T>
    ): Result<T> {
        return runCatching {
            val policy = keyStore.getPolicySnapshot()
            val chain = resolveCandidateChain(explicitProviderId)
            var lastFailure: Result<T>? = null

            for ((idx, candidate) in chain.withIndex()) {
                val (provider, config, key) = candidate
                if (!explicitProviderId.isNullOrBlank() && idx > 0) break

                if (provider.providerType == AiProviderType.COHERE_TRIAL) {
                    val quotaOk = keyStore.checkAndConsumeCohereQuota()
                    if (quotaOk.isFailure) {
                        lastFailure = Result.failure(quotaOk.exceptionOrNull()!!)
                        continue
                    }
                } else {
                    keyStore.recordProviderCall(provider.providerType)
                }

                val accountId = if (provider.providerType == AiProviderType.CLOUDFLARE) {
                    policy.cloudflareAccountId
                } else null

                val attempt = block(provider, config, key, accountId)
                if (attempt.isSuccess) return attempt
                lastFailure = attempt
            }
            return lastFailure ?: Result.failure(IllegalStateException("NO_API_KEY_CONFIGURED"))
        }
    }

    suspend fun generateStoryPackage(
        request: StoryGenerationRequest,
        explicitProviderId: String? = null
    ): Result<GeneratedStoryPackage> = executeWithFallback(explicitProviderId) { provider, config, key, accountId ->
        provider.generateStoryPackage(
            request = request,
            apiKey = key,
            model = config.selectedModel,
            accountId = accountId
        )
    }

    suspend fun improveStory(
        title: String,
        summary: String,
        completeStory: String,
        language: String,
        style: String,
        tone: String,
        notes: String = "",
        explicitProviderId: String? = null
    ): Result<StoryImprovementResult> = executeWithFallback(explicitProviderId) { provider, config, key, accountId ->
        provider.completeJsonPrompt(
            systemPrompt = StoryPromptTemplates.buildStorySystemPrompt(),
            userPrompt = StoryPromptTemplates.buildImproveStoryUserPrompt(
                title = title,
                summary = summary,
                completeStory = completeStory,
                language = language,
                style = style,
                tone = tone,
                notes = notes
            ),
            apiKey = key,
            model = config.selectedModel,
            maxTokens = 4096,
            temperature = 0.72,
            accountId = accountId
        ).mapCatching { raw ->
            StoryJsonParser.parseStoryImprovement(raw, provider.providerType, config.selectedModel, title)
        }
    }

    suspend fun generateCharacterProfile(
        storyTitle: String,
        storySummary: String,
        genre: String,
        language: String,
        concept: String,
        existingNames: List<String>,
        explicitProviderId: String? = null
    ): Result<GeneratedCharacterDto> = executeWithFallback(explicitProviderId) { provider, config, key, accountId ->
        provider.completeJsonPrompt(
            systemPrompt = StoryPromptTemplates.buildStorySystemPrompt(),
            userPrompt = StoryPromptTemplates.buildCreateCharacterUserPrompt(
                storyTitle = storyTitle,
                storySummary = storySummary,
                genre = genre,
                language = language,
                concept = concept,
                existingNames = existingNames
            ),
            apiKey = key,
            model = config.selectedModel,
            maxTokens = 1500,
            temperature = 0.75,
            accountId = accountId
        ).mapCatching { raw ->
            StoryJsonParser.parseSingleCharacter(raw)
        }
    }

    suspend fun enhanceSceneDialogue(
        storyTitle: String,
        sceneTitle: String,
        narration: String,
        currentDialogue: String,
        language: String,
        tone: String,
        characters: List<CharacterIdentitySpec>,
        directorNotes: String = "",
        explicitProviderId: String? = null
    ): Result<Pair<String, String>> = executeWithFallback(explicitProviderId) { provider, config, key, accountId ->
        provider.completeJsonPrompt(
            systemPrompt = StoryPromptTemplates.buildRegenerateSceneSystemPrompt(),
            userPrompt = StoryPromptTemplates.buildEnhanceDialogueUserPrompt(
                storyTitle = storyTitle,
                sceneTitle = sceneTitle,
                narration = narration,
                currentDialogue = currentDialogue,
                language = language,
                tone = tone,
                characters = characters,
                directorNotes = directorNotes
            ),
            apiKey = key,
            model = config.selectedModel,
            maxTokens = 1500,
            temperature = 0.7,
            accountId = accountId
        ).mapCatching { raw ->
            StoryJsonParser.parseDialogueEnhancement(raw)
        }
    }

    suspend fun generateSceneImagePrompt(
        sceneTitle: String,
        environment: String,
        mood: String,
        cameraAngle: String,
        narration: String,
        visualStyle: String,
        characters: List<CharacterIdentitySpec>,
        notes: String = "",
        explicitProviderId: String? = null
    ): Result<SceneImagePromptResult> = executeWithFallback(explicitProviderId) { provider, config, key, accountId ->
        provider.completeJsonPrompt(
            systemPrompt = StoryPromptTemplates.buildStorySystemPrompt(),
            userPrompt = StoryPromptTemplates.buildImagePromptUserPrompt(
                sceneTitle = sceneTitle,
                environment = environment,
                mood = mood,
                cameraAngle = cameraAngle,
                narration = narration,
                visualStyle = visualStyle,
                characters = characters,
                notes = notes
            ),
            apiKey = key,
            model = config.selectedModel,
            maxTokens = 1024,
            temperature = 0.65,
            accountId = accountId
        ).mapCatching { raw ->
            StoryJsonParser.parseImagePromptResult(raw, provider.providerType, cameraAngle, mood)
        }
    }

    suspend fun regenerateScene(
        request: SceneRegenerationRequest,
        explicitProviderId: String? = null
    ): Result<GeneratedSceneDto> = executeWithFallback(explicitProviderId) { provider, config, key, accountId ->
        provider.regenerateScene(
            request = request,
            apiKey = key,
            model = config.selectedModel,
            accountId = accountId
        )
    }

    suspend fun validateKey(
        providerType: AiProviderType,
        apiKey: String,
        model: String
    ): Result<String> {
        val policy = keyStore.getPolicySnapshot()
        if (providerType == AiProviderType.COHERE_TRIAL && policy.commercialUseMode) {
            return Result.failure(
                IllegalStateException("Cohere Trial API is disabled while Commercial Mode is ON (Testing Only).")
            )
        }
        val accountId = if (providerType == AiProviderType.CLOUDFLARE) {
            policy.cloudflareAccountId
        } else null
        val result = getProviderInstance(providerType).validateApiKey(apiKey, model, accountId)
        if (result.isSuccess) {
            providerConfigDao.markValidated(providerType.id)
        }
        return result
    }

    suspend fun fetchCloudflareModels(): Result<List<CloudflareModelCatalogItem>> {
        val policy = keyStore.getPolicySnapshot()
        val key = keyStore.getApiKey(AiProviderType.CLOUDFLARE).orEmpty()
        return cloudflareProvider.fetchDynamicCatalog(
            apiKey = key,
            accountId = policy.cloudflareAccountId,
            freeOnlyMode = policy.freeOnlyMode
        )
    }
}
