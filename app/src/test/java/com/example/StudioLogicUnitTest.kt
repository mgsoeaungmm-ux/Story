package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.StoryJsonParser
import com.example.data.local.StudioDatabase
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.StoryEntity
import com.example.domain.model.AiProviderType
import com.example.domain.prompt.CharacterConsistencyPromptBuilder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioLogicUnitTest {

    @Test
    fun storyJsonParser_parsesWrappedJsonCleanly() {
        val raw = """
            ```json
            {
              "title": "The Golden Clock",
              "summary": "A clockmaker freezes time in Yangon.",
              "completeStory": "Full screenplay narrative here.",
              "characterRelationships": "Ko Min mentors Su.",
              "characters": [
                {
                  "name": "Ko Min",
                  "role": "Protagonist",
                  "ageDescription": "Mid-50s",
                  "appearance": "Weathered warm eyes",
                  "hairStyle": "Silver-streaked short hair",
                  "clothing": "Dark brown linen vest",
                  "bodyFeatures": "Slender hands",
                  "personality": "Calm and observant",
                  "voiceDescription": "Deep, steady baritone"
                }
              ],
              "scenes": [
                {
                  "sceneOrder": 1,
                  "title": "Midnight Workshop",
                  "location": "Old Yangon",
                  "environment": "Candlelit wooden clock repair table",
                  "mood": "Warm amber mystery",
                  "cameraAngle": "Close-up 50mm",
                  "narration": "Rain stopped against the window.",
                  "dialogue": "Ko Min: Time has paused.",
                  "imagePrompt": "Elderly clockmaker examining golden gears",
                  "negativePrompt": "blurry, deformed",
                  "durationSeconds": 15,
                  "characterNames": ["Ko Min"]
                }
              ]
            }
            ```
        """.trimIndent()

        val pkg = StoryJsonParser.parseStoryPackage(
            rawText = raw,
            providerType = AiProviderType.GROQ,
            modelUsed = "llama-3.3-70b-versatile",
            fallbackTitle = "Fallback"
        )

        assertEquals("The Golden Clock", pkg.title)
        assertEquals(1, pkg.characters.size)
        assertEquals("Ko Min", pkg.characters.first().name)
        assertEquals(1, pkg.scenes.size)
        assertEquals(15, pkg.scenes.first().durationSeconds)
    }

    @Test
    fun consistencyPromptBuilder_respectsProviderImageConditioningCapability() {
        val character = CharacterEntity(
            id = "c1",
            projectId = "p1",
            name = "Ko Min",
            ageDescription = "55 years old",
            appearance = "Warm weathered face",
            hairStyle = "Silver hair",
            clothing = "Brown vest",
            bodyFeatures = "Slender",
            personality = "Calm",
            voiceDescription = "Deep",
            referenceImageUri = "content://media/picker/123"
        )
        val scene = SceneEntity(
            id = "s1",
            projectId = "p1",
            sceneOrder = 1,
            title = "Workshop",
            environment = "Warm workshop",
            mood = "Dramatic gold",
            cameraAngle = "Medium Shot",
            narration = "Ko Min enters.",
            dialogue = "",
            imagePrompt = "Inspecting antique clock",
            negativePrompt = "blurry",
            durationSeconds = 12,
            characterIdsCsv = "c1"
        )

        val groqPrompt = CharacterConsistencyPromptBuilder.buildForScene(
            scene = scene,
            allCharacters = listOf(character),
            visualStyle = "Cinematic Realistic",
            activeProvider = AiProviderType.GROQ
        )
        assertFalse(groqPrompt.usesReferenceImageConditioning)
        assertTrue(groqPrompt.positivePrompt.contains("Ko Min"))

        val cloudflarePrompt = CharacterConsistencyPromptBuilder.buildForScene(
            scene = scene,
            allCharacters = listOf(character),
            visualStyle = "Cinematic Realistic",
            activeProvider = AiProviderType.CLOUDFLARE
        )
        assertFalse(cloudflarePrompt.usesReferenceImageConditioning)
        assertEquals(1, cloudflarePrompt.referenceImageUris.size)
        assertTrue(cloudflarePrompt.positivePrompt.contains("Ko Min"))
        assertTrue(AiProviderType.entries.none { it.id == "GEMINI" || it.id == "OPENROUTER" })
    }

    @Test
    fun roomDatabase_insertsAndQueriesProjectRelations() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val project = ProjectEntity(
                id = "proj-1",
                title = "Yangon Noir",
                genre = "Mystery",
                language = "Burmese",
                durationSeconds = 60,
                style = "Film Noir",
                tone = "Suspenseful",
                targetAudience = "General",
                storyIdea = "A missing reel in old cinema"
            )
            db.projectDao().insertProject(project)
            db.storyDao().insertStory(
                StoryEntity(
                    id = "story-1",
                    projectId = "proj-1",
                    version = 1,
                    title = "Yangon Noir",
                    summary = "Summary",
                    completeStory = "Complete",
                    characterRelationships = "A & B",
                    providerUsed = "GROQ",
                    modelUsed = "llama-3.3-70b-versatile"
                )
            )
            db.characterDao().insertCharacter(
                CharacterEntity(
                    id = "char-1",
                    projectId = "proj-1",
                    name = "U Ba",
                    ageDescription = "60",
                    appearance = "Kind",
                    hairStyle = "Short",
                    clothing = "Longyi",
                    bodyFeatures = "Tall",
                    personality = "Wise",
                    voiceDescription = "Warm"
                )
            )
            db.sceneDao().insertScene(
                SceneEntity(
                    id = "scene-1",
                    projectId = "proj-1",
                    storyId = "story-1",
                    sceneOrder = 1,
                    title = "Opening",
                    environment = "Old cinema hall",
                    mood = "Amber shadow",
                    cameraAngle = "Wide Shot",
                    narration = "Lights dim.",
                    dialogue = "U Ba: Roll the reel.",
                    imagePrompt = "Vintage cinema projector beam",
                    negativePrompt = "blurry",
                    durationSeconds = 12
                )
            )

            val loaded = db.projectDao().getProjectWithDetails("proj-1")
            assertNotNull(loaded)
            assertEquals("Yangon Noir", loaded?.project?.title)
            assertEquals(1, loaded?.stories?.size)
            assertEquals(1, loaded?.characters?.size)
            assertEquals(1, loaded?.orderedScenes?.size)
        } finally {
            db.close()
        }
    }
}
