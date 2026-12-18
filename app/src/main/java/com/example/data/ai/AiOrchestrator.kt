package com.example.data.ai

import com.example.data.local.dao.ProviderConfigDao
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.security.EncryptedApiKeyStore
import com.example.domain.model.AiProviderType
import com.example.domain.model.GeneratedSceneDto
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest

class AiOrchestrator(
    private val groqProvider: GroqAiProvider,
    private val geminiProvider: GeminiAiProvider,
    private val providerConfigDao: ProviderConfigDao,
    private val keyStore: EncryptedApiKeyStore
) {
    private fun getProviderInstance(type: AiProviderType): AiProvider = when (type) {
        AiProviderType.GROQ -> groqProvider
        AiProviderType.GEMINI -> geminiProvider
        AiProviderType.HUGGING_FACE,
        AiProviderType.CUSTOM_IMAGE -> throw IllegalArgumentException(
            "${type.displayName} is an image/TTS token provider and cannot be used for story text generation."
        )
    }

    suspend fun resolvePreferredProvider(
        explicitProviderId: String? = null
    ): Triple<AiProvider, ProviderConfigEntity, String> {
        val configs = providerConfigDao.getAllConfigs()
        val ordered = if (!explicitProviderId.isNullOrBlank()) {
            val chosen = configs.firstOrNull { it.providerId == explicitProviderId }
            val others = configs.filter { it.providerId != explicitProviderId }
            listOfNotNull(chosen) + others
        } else {
            configs.sortedByDescending { it.isPrimary }
        }

        for (config in ordered) {
            if (!config.isEnabled) continue
            val type = AiProviderType.fromId(config.providerId)
            if (type != AiProviderType.GROQ && type != AiProviderType.GEMINI) continue
            val key = keyStore.getApiKey(type)
            if (!key.isNullOrBlank()) {
                return Triple(getProviderInstance(type), config, key)
            }
        }
        throw IllegalStateException("NO_API_KEY_CONFIGURED")
    }

    suspend fun generateStoryPackage(
        request: StoryGenerationRequest,
        explicitProviderId: String? = null
    ): Result<GeneratedStoryPackage> {
        return runCatching {
            val (primaryProvider, primaryConfig, primaryKey) =
                resolvePreferredProvider(explicitProviderId)
            val firstAttempt = primaryProvider.generateStoryPackage(
                request = request,
                apiKey = primaryKey,
                model = primaryConfig.selectedModel
            )
            if (firstAttempt.isSuccess || !explicitProviderId.isNullOrBlank()) {
                return firstAttempt
            }

            // Secondary provider fallback if configured
            val fallbackConfig = providerConfigDao.getAllConfigs()
                .firstOrNull { it.providerId != primaryConfig.providerId && it.isEnabled }
            if (fallbackConfig != null) {
                val fallbackType = AiProviderType.fromId(fallbackConfig.providerId)
                val fallbackKey = keyStore.getApiKey(fallbackType)
                if (!fallbackKey.isNullOrBlank()) {
                    val secondAttempt = getProviderInstance(fallbackType).generateStoryPackage(
                        request = request,
                        apiKey = fallbackKey,
                        model = fallbackConfig.selectedModel
                    )
                    if (secondAttempt.isSuccess) return secondAttempt
                }
            }
            return firstAttempt
        }
    }

    suspend fun regenerateScene(
        request: SceneRegenerationRequest,
        explicitProviderId: String? = null
    ): Result<GeneratedSceneDto> {
        return runCatching {
            val (provider, config, key) = resolvePreferredProvider(explicitProviderId)
            provider.regenerateScene(request, key, config.selectedModel).getOrThrow()
        }
    }

    suspend fun validateKey(
        providerType: AiProviderType,
        apiKey: String,
        model: String
    ): Result<String> {
        val result = getProviderInstance(providerType).validateApiKey(apiKey, model)
        if (result.isSuccess) {
            providerConfigDao.markValidated(providerType.id)
        }
        return result
    }
}
