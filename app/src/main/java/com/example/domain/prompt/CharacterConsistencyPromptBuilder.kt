package com.example.domain.prompt

import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.SceneEntity
import com.example.domain.model.AiProviderType

data class ConsistentScenePromptResult(
    val positivePrompt: String,
    val negativePrompt: String,
    val linkedCharacters: List<CharacterEntity>,
    val referenceImageUris: List<String>,
    val usesReferenceImageConditioning: Boolean,
    val providerNote: String
)

object CharacterConsistencyPromptBuilder {

    fun buildCharacterIdentityDescriptor(character: CharacterEntity): String {
        val parts = listOfNotNull(
            character.name.takeIf { it.isNotBlank() },
            character.ageDescription.takeIf { it.isNotBlank() },
            character.appearance.takeIf { it.isNotBlank() },
            character.hairStyle.takeIf { it.isNotBlank() }?.let { "hair: $it" },
            character.clothing.takeIf { it.isNotBlank() }?.let { "wearing $it" },
            character.bodyFeatures.takeIf { it.isNotBlank() }?.let { "features: $it" }
        )
        return parts.joinToString(", ")
    }

    fun buildForScene(
        scene: SceneEntity,
        allCharacters: List<CharacterEntity>,
        visualStyle: String,
        activeProvider: AiProviderType
    ): ConsistentScenePromptResult {
        val linkedIds = scene.characterIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val matchedCharacters = if (linkedIds.isNotEmpty()) {
            allCharacters.filter { it.id in linkedIds }
        } else {
            // Fallback match by character name appearing in narration, dialogue, or imagePrompt
            val haystack = "${scene.narration} ${scene.dialogue} ${scene.imagePrompt}".lowercase()
            allCharacters.filter { it.name.isNotBlank() && haystack.contains(it.name.lowercase()) }
        }

        val characterBlock = if (matchedCharacters.isNotEmpty()) {
            matchedCharacters.joinToString(" | ") { buildCharacterIdentityDescriptor(it) }
        } else {
            ""
        }

        val positiveSegments = buildList {
            if (visualStyle.isNotBlank()) add("Style: $visualStyle")
            if (scene.cameraAngle.isNotBlank()) add("Shot: ${scene.cameraAngle}")
            if (characterBlock.isNotBlank()) add("Characters: $characterBlock")
            if (scene.environment.isNotBlank()) add("Environment: ${scene.environment}")
            if (scene.mood.isNotBlank()) add("Mood & Lighting: ${scene.mood}")
            if (scene.imagePrompt.isNotBlank()) add(scene.imagePrompt)
        }

        val baseNegative = scene.negativePrompt.ifBlank {
            "blurry, distorted anatomy, extra limbs, inconsistent face, watermark, text overlay, low resolution"
        }

        val referenceUris = matchedCharacters.mapNotNull { it.referenceImageUri?.takeIf(String::isNotBlank) }
        val usesImageConditioning = activeProvider.supportsImageConditioning && referenceUris.isNotEmpty()

        val note = when {
            usesImageConditioning ->
                "Reference Image Conditioning active (${referenceUris.size} reference image(s) attached for ${activeProvider.displayName})."
            referenceUris.isNotEmpty() && !activeProvider.supportsImageConditioning ->
                "Active provider (${activeProvider.displayName}) is text-only and does not support Reference Image Conditioning; visual consistency relies on text descriptors only and is not 100% guaranteed."
            else ->
                "Text-only character consistency descriptors applied. Text prompts alone cannot guarantee 100% identical character appearance across frames."
        }

        return ConsistentScenePromptResult(
            positivePrompt = positiveSegments.joinToString(". "),
            negativePrompt = baseNegative,
            linkedCharacters = matchedCharacters,
            referenceImageUris = referenceUris,
            usesReferenceImageConditioning = usesImageConditioning,
            providerNote = note
        )
    }
}
