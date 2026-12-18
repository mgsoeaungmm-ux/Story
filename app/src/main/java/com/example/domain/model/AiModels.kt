package com.example.domain.model

enum class AiProviderType(
    val id: String,
    val displayName: String,
    val availableModels: List<String>,
    val supportsImageConditioning: Boolean,
    val isTestingOnly: Boolean = false,
    val usagePolicyNote: String = ""
) {
    GROQ(
        id = "GROQ",
        displayName = "Groq API (Primary)",
        availableModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "mixtral-8x7b-32768",
            "qwen-qwq-32b"
        ),
        supportsImageConditioning = false,
        isTestingOnly = false,
        usagePolicyNote = "Primary Story Engine • Free tier RPM/TPD quota"
    ),
    CLOUDFLARE(
        id = "CLOUDFLARE",
        displayName = "Cloudflare Workers AI (Secondary)",
        availableModels = listOf(
            "@cf/zai-org/glm-4.7-flash",
            "@cf/google/gemma-4-26b-a4b-it"
        ),
        supportsImageConditioning = false,
        isTestingOnly = false,
        usagePolicyNote = "Free Plan: 10,000 Neurons/day (Resets 00:00 UTC) • Requires Account ID + API Token"
    ),
    COHERE_TRIAL(
        id = "COHERE_TRIAL",
        displayName = "Cohere Trial API (Testing Only)",
        availableModels = listOf(
            "command-a-03-2025",
            "command-r7b-12-2024"
        ),
        supportsImageConditioning = false,
        isTestingOnly = true,
        usagePolicyNote = "Testing Only (Non-Commercial) • Max 20 RPM & 1,000 calls/month"
    ),
    HUGGING_FACE(
        id = "HUGGING_FACE",
        displayName = "Hugging Face Token",
        availableModels = listOf(
            "black-forest-labs/FLUX.1-schnell",
            "black-forest-labs/FLUX.1-dev",
            "stabilityai/stable-diffusion-xl-base-1.0"
        ),
        supportsImageConditioning = false,
        usagePolicyNote = "Image Inference + Optional gated HF repo downloads"
    ),
    CUSTOM_IMAGE(
        id = "CUSTOM_IMAGE",
        displayName = "Custom Image Provider",
        availableModels = listOf("custom-image-model"),
        supportsImageConditioning = false,
        usagePolicyNote = "User-configured HTTP image endpoint"
    );

    val isStoryTextProvider: Boolean
        get() = this == GROQ || this == CLOUDFLARE || this == COHERE_TRIAL

    companion object {
        fun fromId(id: String): AiProviderType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GROQ
    }
}

data class CloudflareModelCatalogItem(
    val modelId: String,
    val displayName: String,
    val isFreePlanAvailable: Boolean,
    val isDeprecatedRemoved: Boolean = false,
    val statusNote: String,
    val contextWindow: String = ""
) {
    companion object {
        val OFFICIAL_BASELINE_MODELS: List<CloudflareModelCatalogItem> = listOf(
            CloudflareModelCatalogItem(
                modelId = "@cf/zai-org/glm-4.7-flash",
                displayName = "GLM-4.7-Flash",
                isFreePlanAvailable = true,
                isDeprecatedRemoved = false,
                statusNote = "Verified Free Plan Available (10,000 Neurons/day pool)",
                contextWindow = "131K"
            ),
            CloudflareModelCatalogItem(
                modelId = "@cf/google/gemma-4-26b-a4b-it",
                displayName = "Gemma 4 26B",
                isFreePlanAvailable = true,
                isDeprecatedRemoved = false,
                statusNote = "Verified Free Plan Available (MoE • 10,000 Neurons/day pool)",
                contextWindow = "256K"
            ),
            CloudflareModelCatalogItem(
                modelId = "@cf/nvidia/nemotron-3-120b-a12b",
                displayName = "NVIDIA Nemotron 3 120B",
                isFreePlanAvailable = false,
                isDeprecatedRemoved = true,
                statusNote = "DEPRECATED / REMOVED from Workers AI catalog (HTTP 410 Gone)",
                contextWindow = "Removed"
            )
        )
    }
}

data class ProviderUsageSnapshot(
    val groqCallsToday: Int = 0,
    val cloudflareCallsToday: Int = 0,
    val cohereCallsThisMonth: Int = 0,
    val cohereCallsLastMinute: Int = 0,
    val cohereMonthKey: String = "",
    val dayKey: String = ""
) {
    companion object {
        const val COHERE_TRIAL_RPM_LIMIT = 20
        const val COHERE_TRIAL_MONTHLY_LIMIT = 1000
        const val CLOUDFLARE_DAILY_NEURON_BUDGET = 10_000
    }
}

enum class TtsEngineType(
    val id: String,
    val displayName: String,
    val shortName: String,
    val requiresApiKey: Boolean,
    val defaultVoices: List<String>,
    val burmeseSupportNote: String,
    val executionModeNote: String,
    val licenseNote: String,
    val isNonCommercialOnly: Boolean,
    val estimatedModelSizeMb: Int,
    val memoryUsageNote: String,
    val networkDependencyNote: String
) {
    NARA_MINI_V1(
        id = "NARA_MINI_V1",
        displayName = "Nara Mini V1 (Default)",
        shortName = "Nara Mini V1",
        requiresApiKey = false,
        defaultVoices = listOf("shoon", "thazin", "ko-banyar", "htet-myat"),
        burmeseSupportNote = "Native Myanmar Speech (my)",
        executionModeNote = "Online Hugging Face Gradio Space (No API Key)",
        licenseNote = "Public Space Demo",
        isNonCommercialOnly = false,
        estimatedModelSizeMb = 0,
        memoryUsageNote = "Cloud Inference (~15 MB app RAM)",
        networkDependencyNote = "Online Required (Gradio SSE)"
    ),
    EDGE_TTS(
        id = "EDGE_TTS",
        displayName = "Microsoft Edge TTS",
        shortName = "Edge TTS",
        requiresApiKey = false,
        defaultVoices = listOf("my-MM-NilarNeural", "my-MM-ThihaNeural"),
        burmeseSupportNote = "my-MM Neural Voices (Nilar Female, Thiha Male)",
        executionModeNote = "Unofficial WebSocket Read-Aloud Protocol (No API Key)",
        licenseNote = "Microsoft Read-Aloud (Unofficial Client)",
        isNonCommercialOnly = false,
        estimatedModelSizeMb = 0,
        memoryUsageNote = "Cloud Streaming (~10 MB app RAM)",
        networkDependencyNote = "Online Required (WSS / Optional Local Bridge)"
    ),
    GOOGLE_GTTS(
        id = "GOOGLE_GTTS",
        displayName = "Google Translate TTS (gTTS)",
        shortName = "Google gTTS",
        requiresApiKey = false,
        defaultVoices = listOf("my-standard"),
        burmeseSupportNote = "Burmese Unicode chunked synthesis (tl=my)",
        executionModeNote = "Unofficial Translate TTS endpoint (No API Key)",
        licenseNote = "Unofficial Public Endpoint",
        isNonCommercialOnly = false,
        estimatedModelSizeMb = 0,
        memoryUsageNote = "Cloud MP3 Chunks (~8 MB app RAM)",
        networkDependencyNote = "Online Required (May hit 403/429 limits)"
    ),
    MYANMAR_TTS_LOCAL(
        id = "MYANMAR_TTS_LOCAL",
        displayName = "freococo/MyanmarTTS (Local Runtime)",
        shortName = "MyanmarTTS",
        requiresApiKey = false,
        defaultVoices = listOf("myanmar-default", "female-warm", "male-narrator"),
        burmeseSupportNote = "Dedicated Myanmar StableTTS + Vocos",
        executionModeNote = "Offline ONLY with running Local Python/LAN Server (pip install myanmartts)",
        licenseNote = "CC0-1.0 Public Domain",
        isNonCommercialOnly = false,
        estimatedModelSizeMb = 63,
        memoryUsageNote = "~63 MB fp16 weights • ~350 MB runtime RAM on host",
        networkDependencyNote = "Local/LAN Runtime URL Required (No bundled Python in APK)"
    ),
    F5_MYANMAR_TTS(
        id = "F5_MYANMAR_TTS",
        displayName = "freococo/F5-Myanmar-TTS (Voice Clone)",
        shortName = "F5-Myanmar-TTS",
        requiresApiKey = false,
        defaultVoices = listOf("default-burmese", "zero-shot-reference"),
        burmeseSupportNote = "Myanmar Flow-Matching + 3-6s Voice Reference Cloning",
        executionModeNote = "Gradio Space Demo OR Self-Hosted Python Server (f5-myanmar-tts)",
        licenseNote = "CC BY-NC 4.0 (Non-Commercial Only)",
        isNonCommercialOnly = true,
        estimatedModelSizeMb = 674,
        memoryUsageNote = "~674 MB FP16 checkpoint • >=2.5 GB host RAM recommended",
        networkDependencyNote = "Online Space OR Local/LAN Runtime URL Required"
    );

    companion object {
        fun fromId(id: String): TtsEngineType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NARA_MINI_V1
    }
}

data class TtsEngineHealthStatus(
    val engine: TtsEngineType,
    val isAvailable: Boolean,
    val isBlockedByCommercialMode: Boolean = false,
    val statusLabel: String,
    val availableVoices: List<String> = engine.defaultVoices,
    val diagnosticMessage: String,
    val modelCachedBytes: Long = 0L,
    val hardwareNote: String = ""
)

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

data class StoryImprovementResult(
    val title: String,
    val summary: String,
    val completeStory: String,
    val improvementNotes: String,
    val providerUsed: AiProviderType,
    val modelUsed: String
)

data class SceneImagePromptResult(
    val imagePrompt: String,
    val negativePrompt: String,
    val cameraAngle: String,
    val mood: String,
    val providerUsed: AiProviderType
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
    val processedAudioPath: String? = null,
    val actualDurationMs: Long,
    val endpointUsed: String,
    val voiceUsed: String,
    val engineUsed: TtsEngineType = TtsEngineType.NARA_MINI_V1,
    val fallbackFromEngine: TtsEngineType? = null,
    val generationSpeedMs: Long = 0L,
    val licenseNote: String = ""
)
