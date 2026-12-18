package com.example.domain.model

enum class AiProviderType(
    val id: String,
    val displayName: String,
    val availableModels: List<String>,
    val supportsImageConditioning: Boolean
) {
    GROQ(
        id = "GROQ",
        displayName = "Groq API",
        availableModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "mixtral-8x7b-32768"
        ),
        supportsImageConditioning = false
    ),
    GEMINI(
        id = "GEMINI",
        displayName = "Google Gemini API",
        availableModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        ),
        supportsImageConditioning = true
    ),
    HUGGING_FACE(
        id = "HUGGING_FACE",
        displayName = "Hugging Face Token",
        availableModels = listOf(
            "black-forest-labs/FLUX.1-schnell",
            "black-forest-labs/FLUX.1-dev",
            "stabilityai/stable-diffusion-xl-base-1.0"
        ),
        supportsImageConditioning = false
    ),
    CUSTOM_IMAGE(
        id = "CUSTOM_IMAGE",
        displayName = "Custom Image Provider",
        availableModels = listOf("custom-image-model"),
        supportsImageConditioning = false
    );

    companion object {
        fun fromId(id: String): AiProviderType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GROQ
    }
}

enum class ImageProviderType(
    val id: String,
    val displayName: String,
    val defaultModel: String,
    val supportsReferenceConditioning: Boolean
) {
    HUGGING_FACE(
        id = "HUGGING_FACE",
        displayName = "Hugging Face Inference",
        defaultModel = "black-forest-labs/FLUX.1-schnell",
        supportsReferenceConditioning = false
    ),
    CUSTOM_HTTP(
        id = "CUSTOM_HTTP",
        displayName = "Custom Image API",
        defaultModel = "custom-model",
        supportsReferenceConditioning = false
    ),
    MANUAL_UPLOAD(
        id = "MANUAL_UPLOAD",
        displayName = "Manual Upload",
        defaultModel = "local-upload",
        supportsReferenceConditioning = true
    );

    companion object {
        fun fromId(id: String): ImageProviderType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: HUGGING_FACE
    }
}

enum class ImageAspectRatio(
    val label: String,
    val width: Int,
    val height: Int
) {
    RATIO_9_16("9:16", 576, 1024),
    RATIO_16_9("16:9", 1024, 576),
    RATIO_3_4("3:4", 768, 1024),
    RATIO_1_1("1:1", 1024, 1024);

    companion object {
        fun fromLabel(label: String): ImageAspectRatio =
            entries.firstOrNull { it.label == label } ?: RATIO_9_16
    }
}

enum class ProjectSortOption {
    UPDATED_DESC,
    CREATED_DESC,
    TITLE_ASC,
    DURATION_DESC
}

data class StoryGenerationRequest(
    val projectId: String,
    val projectTitle: String,
    val storyIdea: String,
    val genre: String,
    val language: String,
    val durationSeconds: Int,
    val style: String,
    val tone: String,
    val targetAudience: String
)

data class GeneratedCharacterDto(
    val name: String,
    val role: String,
    val ageDescription: String,
    val appearance: String,
    val hairStyle: String,
    val clothing: String,
    val bodyFeatures: String,
    val personality: String,
    val voiceDescription: String
)

data class GeneratedSceneDto(
    val sceneOrder: Int,
    val title: String,
    val location: String,
    val environment: String,
    val mood: String,
    val cameraAngle: String,
    val narration: String,
    val dialogue: String,
    val imagePrompt: String,
    val negativePrompt: String,
    val durationSeconds: Int,
    val characterNames: List<String>
)

data class GeneratedStoryPackage(
    val title: String,
    val summary: String,
    val completeStory: String,
    val characterRelationships: String,
    val characters: List<GeneratedCharacterDto>,
    val scenes: List<GeneratedSceneDto>,
    val providerUsed: AiProviderType,
    val modelUsed: String
)

data class SceneRegenerationRequest(
    val storyTitle: String,
    val storySummary: String,
    val completeStory: String,
    val genre: String,
    val style: String,
    val tone: String,
    val language: String,
    val targetSceneOrder: Int,
    val totalScenes: Int,
    val previousSceneSummary: String?,
    val nextSceneSummary: String?,
    val currentSceneTitle: String,
    val currentSceneDuration: Int,
    val characters: List<CharacterIdentitySpec>,
    val directorNotes: String = ""
)

data class CharacterIdentitySpec(
    val id: String,
    val name: String,
    val ageDescription: String,
    val appearance: String,
    val hairStyle: String,
    val clothing: String,
    val bodyFeatures: String,
    val personality: String,
    val voiceDescription: String,
    val referenceImageUri: String?
)

data class ImageGenerationRequest(
    val prompt: String,
    val negativePrompt: String,
    val aspectRatio: ImageAspectRatio,
    val modelId: String,
    val referenceImagePaths: List<String> = emptyList()
)

data class ImageProviderCheckResult(
    val providerId: String,
    val modelId: String,
    val isAvailable: Boolean,
    val supportsConditioning: Boolean,
    val authStatus: String,
    val quotaOrRateNote: String
)

data class GradioSchemaInfo(
    val hostUrl: String,
    val isReachable: Boolean,
    val endpointName: String,
    val callPrefix: String,
    val parameterNames: List<String>,
    val parameterDefaults: List<Any?>,
    val availableVoices: List<String>,
    val authRequired: Boolean,
    val schemaSource: String,
    val diagnosticMessage: String
)

data class TtsGenerationResult(
    val localAudioPath: String,
    val actualDurationMs: Long,
    val endpointUsed: String,
    val voiceUsed: String
)
