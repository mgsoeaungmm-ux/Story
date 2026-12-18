package com.example.data.ai

import com.example.domain.model.AiProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

class GroqAiProvider(
    private val service: GroqApiService
) : AiProvider {

    override val providerType: AiProviderType = AiProviderType.GROQ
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
                request = GroqChatRequest(
                    model = model,
                    messages = listOf(
                        GroqChatMessage(role = "system", content = systemPrompt),
                        GroqChatMessage(role = "user", content = userPrompt)
                    ),
                    temperature = temperature,
                    maxTokens = maxTokens,
                    responseFormat = GroqResponseFormat("json_object")
                )
            )
            response.choices.firstOrNull()?.message?.content
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Groq returned an empty response.")
        }.recoverCatching { throwable ->
            throw mapReadableError("Groq API", throwable)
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
                request = GroqChatRequest(
                    model = model,
                    messages = listOf(
                        GroqChatMessage(
                            role = "user",
                            content = """Respond strictly with JSON {"status":"ok"}"""
                        )
                    ),
                    temperature = 0.0,
                    maxTokens = 32,
                    responseFormat = GroqResponseFormat("json_object")
                )
            )
            if (response.choices.isEmpty()) {
                throw IllegalStateException("No response choices from Groq.")
            }
            "Connected to Groq ($model)"
        }.recoverCatching { throwable ->
            throw mapReadableError("Groq API", throwable)
        }
    }
}

internal fun mapReadableError(providerName: String, error: Throwable): Exception {
    return when (error) {
        is HttpException -> {
            val code = error.code()
            val detail = when (code) {
                401, 403 -> "Authentication failed ($code). Please verify your $providerName credentials in Settings."
                410 -> "$providerName model has been deprecated or removed (HTTP 410 Gone). Switch to an active free model."
                429 -> "$providerName rate or free-quota limit exceeded (429). Please wait or switch backup provider."
                400 -> "$providerName rejected the request format (400). Check selected model."
                else -> "$providerName HTTP error ($code)."
            }
            IllegalStateException(detail)
        }
        else -> IllegalStateException(error.message ?: "$providerName request failed.")
    }
}
