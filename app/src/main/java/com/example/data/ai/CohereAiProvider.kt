package com.example.data.ai

import com.example.domain.model.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cohere Trial API — Optional Testing Only.
 * Strictly blocked when Commercial Mode is enabled, and rate-guarded in AiOrchestrator
 * (20 RPM, 1,000 calls/month max).
 */
class CohereAiProvider(
    private val service: CohereApiService
) : AiProvider {

    override val providerType: AiProviderType = AiProviderType.COHERE_TRIAL
    override val supportsImageConditioning: Boolean = false

    override suspend fun completeJsonPrompt(
        systemPrompt: String,
        userPrompt: String,
        apiKey: String,
        model: String,
        maxTokens: Int,
        temperature: Double,
        accountId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val response = service.createChatCompletion(
                bearerAuth = "Bearer ${apiKey.trim()}",
                request = CohereChatRequest(
                    model = model,
                    messages = listOf(
                        CohereMessage(role = "system", content = systemPrompt),
                        CohereMessage(role = "user", content = userPrompt)
                    ),
                    temperature = temperature,
                    maxTokens = maxTokens,
                    responseFormat = CohereResponseFormat("json_object")
                )
            )
            val content = response.message?.content
                ?.mapNotNull { it.text }
                ?.joinToString("\n")
                ?.trim()
            if (content.isNullOrBlank()) {
                throw IllegalStateException("Cohere Trial API returned an empty response.")
            }
            content
        }.recoverCatching { throwable ->
            throw mapReadableError("Cohere Trial API", throwable)
        }
    }

    override suspend fun validateApiKey(
        apiKey: String,
        model: String,
        accountId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val response = service.createChatCompletion(
                bearerAuth = "Bearer ${apiKey.trim()}",
                request = CohereChatRequest(
                    model = model,
                    messages = listOf(
                        CohereMessage(
                            role = "user",
                            content = """Respond strictly with JSON {"status":"ok"}"""
                        )
                    ),
                    temperature = 0.0,
                    maxTokens = 32,
                    responseFormat = CohereResponseFormat("json_object")
                )
            )
            val txt = response.message?.content?.firstOrNull()?.text
            if (txt.isNullOrBlank()) {
                throw IllegalStateException("No text returned by Cohere Trial API.")
            }
            "Connected to Cohere Trial ($model) • Testing Only (20 RPM / 1,000 mo)"
        }.recoverCatching { throwable ->
            throw mapReadableError("Cohere Trial API", throwable)
        }
    }

    companion object {
        const val BASE_URL = "https://api.cohere.com/"
    }
}
