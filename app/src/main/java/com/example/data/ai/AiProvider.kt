package com.example.data.ai

import com.example.domain.model.AiProviderType
import com.example.domain.model.CharacterIdentitySpec
import com.example.domain.model.GeneratedCharacterDto
import com.example.domain.model.GeneratedSceneDto
import com.example.domain.model.GeneratedStoryPackage
import com.example.domain.model.SceneImagePromptResult
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import com.example.domain.model.StoryImprovementResult
import org.json.JSONArray
import org.json.JSONObject

interface AiProvider {
    val providerType: AiProviderType
    val supportsImageConditioning: Boolean

    suspend fun completeJsonPrompt(
        systemPrompt: String,
        userPrompt: String,
        apiKey: String,
        model: String,
        maxTokens: Int = 4096,
        temperature: Double = 0.7,
        accountId: String? = null
    ): Result<String>

    suspend fun generateStoryPackage(
        request: StoryGenerationRequest,
        apiKey: String,
        model: String,
        accountId: String? = null
    ): Result<GeneratedStoryPackage> {
        return completeJsonPrompt(
            systemPrompt = StoryPromptTemplates.buildStorySystemPrompt(),
            userPrompt = StoryPromptTemplates.buildStoryUserPrompt(request),
            apiKey = apiKey,
            model = model,
            maxTokens = 6000,
            temperature = 0.75,
            accountId = accountId
        ).mapCatching { content ->
            StoryJsonParser.parseStoryPackage(
                rawText = content,
                providerType = providerType,
                modelUsed = model,
                fallbackTitle = request.projectTitle
            )
        }
    }

    suspend fun regenerateScene(
        request: SceneRegenerationRequest,
        apiKey: String,
        model: String,
        accountId: String? = null
    ): Result<GeneratedSceneDto> {
        return completeJsonPrompt(
            systemPrompt = StoryPromptTemplates.buildRegenerateSceneSystemPrompt(),
            userPrompt = StoryPromptTemplates.buildRegenerateSceneUserPrompt(request),
            apiKey = apiKey,
            model = model,
            maxTokens = 2048,
            temperature = 0.7,
            accountId = accountId
        ).mapCatching { content ->
            StoryJsonParser.parseSingleScene(content, request.targetSceneOrder)
        }
    }

    suspend fun validateApiKey(
        apiKey: String,
        model: String,
        accountId: String? = null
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

    fun buildImproveStoryUserPrompt(
        title: String,
        summary: String,
        completeStory: String,
        language: String,
        style: String,
        tone: String,
        notes: String
    ): String = """
        Improve and polish this film story and script for dramatic depth, emotional clarity, and cinematic pacing in $language.
        - Title: $title
        - Style: $style | Tone: $tone
        - Current Summary: $summary
        - Current Complete Story: ${completeStory.take(3500)}
        - Director Improvement Focus: ${notes.ifBlank { "Strengthen hooks, vivid visual imagery, and emotional arc." }}

        Return strictly a JSON object:
        {
          "title": "string",
          "summary": "string",
          "completeStory": "string",
          "improvementNotes": "string (1 sentence summary of improvements)"
        }
    """.trimIndent()

    fun buildCreateCharacterUserPrompt(
        storyTitle: String,
        storySummary: String,
        genre: String,
        language: String,
        concept: String,
        existingNames: List<String>
    ): String = """
        Create a richly detailed Character Bible profile for "$storyTitle" ($genre, language: $language).
        - Story Summary: ${storySummary.take(1200)}
        - Existing Characters (avoid duplicating names): ${existingNames.joinToString(", ").ifBlank { "None" }}
        - Character Concept Brief: ${concept.ifBlank { "Create a compelling character who deepens the story's conflict." }}

        Return strictly a JSON object:
        {
          "name": "string",
          "role": "string",
          "ageDescription": "string",
          "appearance": "string (distinct English visual traits for image generation)",
          "hairStyle": "string (English)",
          "clothing": "string (English)",
          "bodyFeatures": "string (English)",
          "personality": "string",
          "voiceDescription": "string"
        }
    """.trimIndent()

    fun buildEnhanceDialogueUserPrompt(
        storyTitle: String,
        sceneTitle: String,
        narration: String,
        currentDialogue: String,
        language: String,
        tone: String,
        characters: List<CharacterIdentitySpec>,
        directorNotes: String
    ): String = """
        Enhance and dramatize the dialogue & narration rhythm for Scene "$sceneTitle" in "$storyTitle".
        - Language: $language | Tone: $tone
        - Narration: $narration
        - Current Dialogue: $currentDialogue
        - Cast: ${characters.joinToString("; ") { "${it.name} (${it.personality}, voice=${it.voiceDescription})" }}
        - Notes: ${directorNotes.ifBlank { "Natural spoken rhythm suitable for Myanmar/English voice acting." }}

        Return strictly a JSON object:
        {
          "narration": "string (in $language)",
          "dialogue": "string (formatted 'Character: line', in $language)"
        }
    """.trimIndent()

    fun buildImagePromptUserPrompt(
        sceneTitle: String,
        environment: String,
        mood: String,
        cameraAngle: String,
        narration: String,
        visualStyle: String,
        characters: List<CharacterIdentitySpec>,
        notes: String
    ): String = """
        Craft a production-grade cinematic English image generation prompt + negative prompt for a 9:16 keyframe.
        - Visual Style: $visualStyle
        - Scene: $sceneTitle
        - Environment: $environment
        - Mood/Lighting: $mood
        - Camera Angle: $cameraAngle
        - Action/Narration: $narration
        - Characters in frame: ${characters.joinToString(" | ") { "${it.name}: ${it.ageDescription}, ${it.appearance}, hair=${it.hairStyle}, wearing ${it.clothing}" }}
        - Extra Direction: ${notes.ifBlank { "Photorealistic film still, 35mm anamorphic lens bokeh, dramatic gold rim lighting." }}

        Return strictly a JSON object:
        {
          "imagePrompt": "string (detailed English cinematic visual prompt)",
          "negativePrompt": "string (English negative prompt)",
          "cameraAngle": "string",
          "mood": "string"
        }
    """.trimIndent()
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
            parseCharacterObject(obj, i + 1)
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

    fun parseSingleCharacter(rawText: String): GeneratedCharacterDto {
        val json = extractJsonObject(rawText)
        return parseCharacterObject(json, 1)
    }

    fun parseStoryImprovement(
        rawText: String,
        providerType: AiProviderType,
        modelUsed: String,
        fallbackTitle: String
    ): StoryImprovementResult {
        val json = extractJsonObject(rawText)
        return StoryImprovementResult(
            title = json.optString("title", fallbackTitle).ifBlank { fallbackTitle }.trim(),
            summary = json.optString("summary", "").trim(),
            completeStory = json.optString("completeStory", "").trim(),
            improvementNotes = json.optString("improvementNotes", "Story polished by ${providerType.displayName}.").trim(),
            providerUsed = providerType,
            modelUsed = modelUsed
        )
    }

    fun parseDialogueEnhancement(rawText: String): Pair<String, String> {
        val json = extractJsonObject(rawText)
        return json.optString("narration", "").trim() to json.optString("dialogue", "").trim()
    }

    fun parseImagePromptResult(
        rawText: String,
        providerType: AiProviderType,
        fallbackAngle: String,
        fallbackMood: String
    ): SceneImagePromptResult {
        val json = extractJsonObject(rawText)
        return SceneImagePromptResult(
            imagePrompt = json.optString("imagePrompt", "").trim(),
            negativePrompt = json.optString(
                "negativePrompt",
                "blurry, deformed anatomy, inconsistent face, watermark, text overlay"
            ).trim(),
            cameraAngle = json.optString("cameraAngle", fallbackAngle).ifBlank { fallbackAngle }.trim(),
            mood = json.optString("mood", fallbackMood).ifBlank { fallbackMood }.trim(),
            providerUsed = providerType
        )
    }

    fun parseSingleScene(rawText: String, defaultOrder: Int): GeneratedSceneDto {
        val json = extractJsonObject(rawText)
        return parseSceneObject(json, defaultOrder)
    }

    private fun parseCharacterObject(obj: JSONObject, index: Int): GeneratedCharacterDto =
        GeneratedCharacterDto(
            name = obj.optString("name", "Character $index").trim(),
            role = obj.optString("role", "Supporting").trim(),
            ageDescription = obj.optString("ageDescription", "").trim(),
            appearance = obj.optString("appearance", "").trim(),
            hairStyle = obj.optString("hairStyle", "").trim(),
            clothing = obj.optString("clothing", "").trim(),
            bodyFeatures = obj.optString("bodyFeatures", "").trim(),
            personality = obj.optString("personality", "").trim(),
            voiceDescription = obj.optString("voiceDescription", "").trim()
        )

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
