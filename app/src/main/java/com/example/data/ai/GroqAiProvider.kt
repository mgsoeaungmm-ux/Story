package com.example.data.ai

import com.example.domain.model.AiProviderType
import com.example.domain.model.GeneratedSceneDto
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException

class GroqAiProvider(
    private val service: GroqApiService
) : AiProvider {

    override val providerType: AiProviderType = AiProviderType.GROQ
    override val supportsImageConditioning: Boolean = false

    override suspend fun generateStoryPackage(
        request: StoryGenerationRequest,
        apiKey: String,
        model: String
    ): Result<GeneratedStoryPackage> = withContext(Dispatchers.IO) {
        runCatching {
            val response = service.createChatCompletion(
                bearerAuth = "Bearer ${apiKey.trim()}",
                request = GroqChatRequest(
                    model = model,
                    messages = listOf(
                        GroqChatMessage(
                            role = "system",
                            content = StoryPromptTemplates.buildStorySystemPrompt()
                        ),
                        GroqChatMessage(
                            role = "user",
                            content = StoryPromptTemplates.buildStoryUserPrompt(request)
                        )
                    ),
                    temperature = 0.75,
                    maxTokens = 6000,
                    responseFormat = GroqResponseFormat("json_object")
                )
            )
            val content = response.choices.firstOrNull()?.message?.content
                ?: throw IllegalStateException("Groq returned an empty response.")
            StoryJsonParser.parseStoryPackage(
                rawText = content,
                providerType = AiProviderType.GROQ,
                modelUsed = model,
                fallbackTitle = request.projectTitle
            )
        }.recoverCatching { throwable ->
            throw mapReadableError("Groq API", throwable)
        }
    }

    override suspend fun regenerateScene(
        request: SceneRegenerationRequest,
        apiKey: String,
        model: String
    ): Result<GeneratedSceneDto> = withContext(Dispatchers.IO) {
        runCatching {
            val response = service.createChatCompletion(
                bearerAuth = "Bearer ${apiKey.trim()}",
                request = GroqChatRequest(
                    model = model,
                    messages = listOf(
                        GroqChatMessage(
                            role = "system",
                            content = StoryPromptTemplates.buildRegenerateSceneSystemPrompt()
                        ),
                        GroqChatMessage(
                            role = "user",
                            content = StoryPromptTemplates.buildRegenerateSceneUserPrompt(request)
                        )
                    ),
                    temperature = 0.7,
                    maxTokens = 2048,
                    responseFormat = GroqResponseFormat("json_object")
                )
            )
            val content = response.choices.firstOrNull()?.message?.content
                ?: throw IllegalStateException("Groq returned an empty scene response.")
            StoryJsonParser.parseSingleScene(content, request.targetSceneOrder)
        }.recoverCatching { throwable ->
            throw mapReadableError("Groq API", throwable)
        }
    }

    override suspend fun validateApiKey(apiKey: String, model: String): Result<String> =
        withContext(Dispatchers.IO) {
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
                401, 403 -> "Authentication failed ($code). Please verify your $providerName key in Settings."
                429 -> "$providerName rate limit exceeded (429). Please wait a moment and try again."
                400 -> "$providerName rejected the request format (400). Check selected model."
                else -> "$providerName HTTP error ($code)."
            }
            IllegalStateException(detail)
        }
        else -> IllegalStateException(error.message ?: "$providerName request failed.")
    }
}
