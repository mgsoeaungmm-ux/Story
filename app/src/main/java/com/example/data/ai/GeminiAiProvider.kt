package com.example.data.ai

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.domain.model.AiProviderType
import com.example.domain.model.GeneratedSceneDto
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GeminiAiProvider(
    private val context: Context,
    private val service: GeminiApiService
) : AiProvider {

    override val providerType: AiProviderType = AiProviderType.GEMINI
    override val supportsImageConditioning: Boolean = true

    override suspend fun generateStoryPackage(
        request: StoryGenerationRequest,
        apiKey: String,
        model: String
    ): Result<GeneratedStoryPackage> = withContext(Dispatchers.IO) {
        runCatching {
            val response = service.generateContent(
                model = model,
                apiKey = apiKey.trim(),
                request = GeminiGenerateRequest(
                    systemInstruction = GeminiContent(
                        role = "user",
                        parts = listOf(GeminiPart(text = StoryPromptTemplates.buildStorySystemPrompt()))
                    ),
                    contents = listOf(
                        GeminiContent(
                            role = "user",
                            parts = listOf(GeminiPart(text = StoryPromptTemplates.buildStoryUserPrompt(request)))
                        )
                    ),
                    generationConfig = GeminiGenerationConfig(
                        temperature = 0.75,
                        responseMimeType = "application/json"
                    )
                )
            )
            val text = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.mapNotNull { it.text }
                ?.joinToString("\n")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini returned an empty response.")

            StoryJsonParser.parseStoryPackage(
                rawText = text,
                providerType = AiProviderType.GEMINI,
                modelUsed = model,
                fallbackTitle = request.projectTitle
            )
        }.recoverCatching { throwable ->
            throw mapReadableError("Google Gemini API", throwable)
        }
    }

    override suspend fun regenerateScene(
        request: SceneRegenerationRequest,
        apiKey: String,
        model: String
    ): Result<GeneratedSceneDto> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = mutableListOf<GeminiPart>()
            parts.add(GeminiPart(text = StoryPromptTemplates.buildRegenerateSceneUserPrompt(request)))

            // Reference Image Conditioning is ONLY attached because Gemini supports multimodal conditioning
            if (supportsImageConditioning) {
                request.characters.forEach { character ->
                    val uriStr = character.referenceImageUri ?: return@forEach
                    readImageAsInlinePart(uriStr)?.let { inlinePart ->
                        parts.add(GeminiPart(text = "Reference visual identity for character ${character.name}:"))
                        parts.add(inlinePart)
                    }
                }
            }

            val response = service.generateContent(
                model = model,
                apiKey = apiKey.trim(),
                request = GeminiGenerateRequest(
                    systemInstruction = GeminiContent(
                        role = "user",
                        parts = listOf(GeminiPart(text = StoryPromptTemplates.buildRegenerateSceneSystemPrompt()))
                    ),
                    contents = listOf(GeminiContent(role = "user", parts = parts)),
                    generationConfig = GeminiGenerationConfig(
                        temperature = 0.7,
                        responseMimeType = "application/json"
                    )
                )
            )
            val text = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.mapNotNull { it.text }
                ?.joinToString("\n")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Gemini returned an empty scene response.")

            StoryJsonParser.parseSingleScene(text, request.targetSceneOrder)
        }.recoverCatching { throwable ->
            throw mapReadableError("Google Gemini API", throwable)
        }
    }

    override suspend fun validateApiKey(apiKey: String, model: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val response = service.generateContent(
                    model = model,
                    apiKey = apiKey.trim(),
                    request = GeminiGenerateRequest(
                        contents = listOf(
                            GeminiContent(
                                role = "user",
                                parts = listOf(GeminiPart(text = """{"ping":"ok"}"""))
                            )
                        ),
                        generationConfig = GeminiGenerationConfig(
                            temperature = 0.0,
                            responseMimeType = "application/json"
                        )
                    )
                )
                if (response.candidates.isEmpty()) {
                    throw IllegalStateException("No response candidates from Gemini.")
                }
                "Connected to Gemini ($model)"
            }.recoverCatching { throwable ->
                throw mapReadableError("Google Gemini API", throwable)
            }
        }

    private fun readImageAsInlinePart(uriString: String): GeminiPart? {
        return runCatching {
            val uri = Uri.parse(uriString)
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes()
            } ?: return null
            if (bytes.size > 4 * 1024 * 1024) return null
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            GeminiPart(inlineData = GeminiInlineData(mimeType = mime, data = encoded))
        }.getOrNull()
    }
}
