package com.example.data.ai

import com.example.domain.model.AiProviderType
import com.example.domain.model.GeneratedCharacterDto
import com.example.domain.model.GeneratedSceneDto
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import org.json.JSONArray
import org.json.JSONObject

interface AiProvider {
    val providerType: AiProviderType
    val supportsImageConditioning: Boolean

    suspend fun generateStoryPackage(
        request: StoryGenerationRequest,
        apiKey: String,
        model: String
    ): Result<GeneratedStoryPackage>

    suspend fun regenerateScene(
        request: SceneRegenerationRequest,
        apiKey: String,
        model: String
    ): Result<GeneratedSceneDto>

    suspend fun validateApiKey(
        apiKey: String,
        model: String
    ): Result<String>
}

object StoryPromptTemplates {

    fun buildStorySystemPrompt(): String = """
        You are an award-winning Hollywood screenwriter, film director, and visual continuity supervisor.
        Always respond with a single valid JSON object only — no markdown fences, no commentary outside JSON.
        Maintain strict character identity consistency across every scene, narration, dialogue, and image prompt.
        Every imagePrompt and negativePrompt must be written in clear, descriptive English suitable for cinematic visual generation, while title, summary, completeStory, characterRelationships, narration, and dialogue must be written in the requested story language.
    """.trimIndent()

    fun buildStoryUserPrompt(request: StoryGenerationRequest): String {
        val targetScenes = when {
            request.durationSeconds <= 35 -> 4
            request.durationSeconds <= 65 -> 6
            request.durationSeconds <= 95 -> 8
            else -> 10
        }
        return """
            Create a complete cinematic film production package for the following brief:
            - Project Title Hint: ${request.projectTitle.ifBlank { "Untitled Cinematic Project" }}
            - Story Idea: ${request.storyIdea}
            - Genre: ${request.genre}
            - Story Language: ${request.language}
            - Total Duration: ${request.durationSeconds} seconds (split across ~$targetScenes scenes whose durations sum to ${request.durationSeconds} seconds)
            - Visual Style: ${request.style}
            - Narrative Tone: ${request.tone}
            - Target Audience: ${request.targetAudience}

            Return strictly a JSON object with this exact schema:
            {
              "title": "string",
              "summary": "string (2-4 sentences)",
              "completeStory": "string (rich full narrative script)",
              "characterRelationships": "string (how characters connect and conflict)",
              "characters": [
                {
                  "name": "string",
                  "role": "string",
                  "ageDescription": "string",
                  "appearance": "string",
                  "hairStyle": "string",
                  "clothing": "string",
                  "bodyFeatures": "string",
                  "personality": "string",
                  "voiceDescription": "string"
                }
              ],
              "scenes": [
                {
                  "sceneOrder": 1,
                  "title": "string",
                  "location": "string",
                  "environment": "string (English visual setting details)",
                  "mood": "string (lighting and emotional atmosphere)",
                  "cameraAngle": "string (e.g. Wide Establishing Shot, Close-Up 85mm, Low Angle Tracking)",
                  "narration": "string (in ${request.language})",
                  "dialogue": "string (formatted 'Character: line', in ${request.language})",
                  "imagePrompt": "string (detailed English cinematic frame prompt including character visual descriptors)",
                  "negativePrompt": "string (English negative prompt)",
                  "durationSeconds": 10,
                  "characterNames": ["string"]
                }
              ]
            }
        """.trimIndent()
    }

    fun buildRegenerateSceneSystemPrompt(): String = """
        You are a senior script doctor and film director.
        Regenerate ONLY the requested scene while strictly preserving story continuity, preceding/following plot flow, and exact character visual/personality identity from the Character Bible.
        Respond with a single valid JSON object only.
    """.trimIndent()

    fun buildRegenerateSceneUserPrompt(request: SceneRegenerationRequest): String {
        val characterBible = request.characters.joinToString("\n") { c ->
            "- ${c.name}: age=${c.ageDescription}; appearance=${c.appearance}; hair=${c.hairStyle}; clothing=${c.clothing}; body=${c.bodyFeatures}; personality=${c.personality}; voice=${c.voiceDescription}"
        }
        return """
            Regenerate Scene ${request.targetSceneOrder} of ${request.totalScenes} for "${request.storyTitle}".
            - Story Language: ${request.language}
            - Genre: ${request.genre} | Visual Style: ${request.style} | Tone: ${request.tone}
            - Story Summary: ${request.storySummary}
            - Complete Story Context: ${request.completeStory.take(2500)}
            - Previous Scene Context: ${request.previousSceneSummary ?: "None (this is the opening scene)"}
            - Next Scene Context: ${request.nextSceneSummary ?: "None (this is the closing scene)"}
            - Current Scene Title: ${request.currentSceneTitle}
            - Target Scene Duration: ${request.currentSceneDuration} seconds
            - Director Notes: ${request.directorNotes.ifBlank { "Enhance dramatic pacing, visual clarity, and continuity." }}

            Master Character Bible (MUST remain 100% consistent in behavior and visual description):
            $characterBible

            Return strictly a JSON object:
            {
              "sceneOrder": ${request.targetSceneOrder},
              "title": "string",
              "location": "string",
              "environment": "string",
              "mood": "string",
              "cameraAngle": "string",
              "narration": "string (in ${request.language})",
              "dialogue": "string (in ${request.language})",
              "imagePrompt": "string (detailed English cinematic frame prompt)",
              "negativePrompt": "string (English negative prompt)",
              "durationSeconds": ${request.currentSceneDuration},
              "characterNames": ["string"]
            }
        """.trimIndent()
    }
}

object StoryJsonParser {

    fun extractJsonObject(rawText: String): JSONObject {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) {
            throw IllegalStateException("AI response did not contain a valid JSON object.")
        }
        return JSONObject(cleaned.substring(start, end + 1))
    }

    fun parseStoryPackage(
        rawText: String,
        providerType: AiProviderType,
        modelUsed: String,
        fallbackTitle: String
    ): GeneratedStoryPackage {
        val json = extractJsonObject(rawText)
        val charactersArray = json.optJSONArray("characters") ?: JSONArray()
        val characters = (0 until charactersArray.length()).mapNotNull { i ->
            val obj = charactersArray.optJSONObject(i) ?: return@mapNotNull null
            GeneratedCharacterDto(
                name = obj.optString("name", "Character ${i + 1}").trim(),
                role = obj.optString("role", "Supporting").trim(),
                ageDescription = obj.optString("ageDescription", "").trim(),
                appearance = obj.optString("appearance", "").trim(),
                hairStyle = obj.optString("hairStyle", "").trim(),
                clothing = obj.optString("clothing", "").trim(),
                bodyFeatures = obj.optString("bodyFeatures", "").trim(),
                personality = obj.optString("personality", "").trim(),
                voiceDescription = obj.optString("voiceDescription", "").trim()
            )
        }

        val scenesArray = json.optJSONArray("scenes") ?: JSONArray()
        val scenes = (0 until scenesArray.length()).mapNotNull { i ->
            val obj = scenesArray.optJSONObject(i) ?: return@mapNotNull null
            parseSceneObject(obj, defaultOrder = i + 1)
        }

        return GeneratedStoryPackage(
            title = json.optString("title", fallbackTitle).ifBlank { fallbackTitle },
            summary = json.optString("summary", "").trim(),
            completeStory = json.optString("completeStory", "").trim(),
            characterRelationships = json.optString("characterRelationships", "").trim(),
            characters = characters,
            scenes = scenes,
            providerUsed = providerType,
            modelUsed = modelUsed
        )
    }

    fun parseSingleScene(rawText: String, defaultOrder: Int): GeneratedSceneDto {
        val json = extractJsonObject(rawText)
        return parseSceneObject(json, defaultOrder)
    }

    private fun parseSceneObject(obj: JSONObject, defaultOrder: Int): GeneratedSceneDto {
        val charNamesArray = obj.optJSONArray("characterNames") ?: JSONArray()
        val names = (0 until charNamesArray.length()).mapNotNull { idx ->
            charNamesArray.optString(idx)?.takeIf { it.isNotBlank() }
        }
        return GeneratedSceneDto(
            sceneOrder = obj.optInt("sceneOrder", defaultOrder).coerceAtLeast(1),
            title = obj.optString("title", "Scene $defaultOrder").trim(),
            location = obj.optString("location", "").trim(),
            environment = obj.optString("environment", "").trim(),
            mood = obj.optString("mood", "").trim(),
            cameraAngle = obj.optString("cameraAngle", "Medium Cinematic Shot").trim(),
            narration = obj.optString("narration", "").trim(),
            dialogue = obj.optString("dialogue", "").trim(),
            imagePrompt = obj.optString("imagePrompt", "").trim(),
            negativePrompt = obj.optString(
                "negativePrompt",
                "blurry, deformed anatomy, inconsistent character face, watermark, text"
            ).trim(),
            durationSeconds = obj.optInt("durationSeconds", 10).coerceIn(3, 180),
            characterNames = names
        )
    }
}
