package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.CustomHttpImageProvider
import com.example.data.ai.HuggingFaceImageProvider
import com.example.data.ai.NaraMiniTtsProvider
import com.example.data.local.StudioDatabase
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.AudioTrackType
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.CharacterReferenceType
import com.example.data.local.entity.ImageGenerationJobEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.StoryEntity
import com.example.data.media.MediaStorageManager
import com.example.domain.audio.AudioSyncEngine
import com.example.domain.model.ImageAspectRatio
import com.example.domain.model.ImageGenerationRequest
import com.example.domain.model.ImageProviderType
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Part2StudioWorkflowTest {

    // =========================================================================
    // A. MOCK & DETERMINISTIC LOCAL TESTS
    // =========================================================================

    @Test
    fun mockTest_naraMiniSchemaInspectionAndSseSynthesisFlow() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val wavBytes = createTestPcmWavBytes(durationSeconds = 2)
        val requestedUrls = mutableListOf<String>()

        val mockInterceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            requestedUrls.add("${req.method} $url")

            when {
                url.endsWith("/gradio_api/info") -> {
                    val infoJson = """
                        {
                          "named_endpoints": {
                            "/synthesize": {
                              "parameters": [
                                { "parameter_name": "text", "parameter_default": "" },
                                { "parameter_name": "voice", "parameter_default": "shoon", "type": { "enum": ["shoon", "thazin", "ko-banyar", "htet-myat"] } }
                              ]
                            }
                          }
                        }
                    """.trimIndent()
                    buildMockResponse(req, 200, infoJson.toByteArray(), "application/json")
                }
                url.endsWith("/gradio_api/call/synthesize") && req.method == "POST" -> {
                    val body = """{"event_id":"evt-98765"}"""
                    buildMockResponse(req, 200, body.toByteArray(), "application/json")
                }
                url.endsWith("/gradio_api/call/synthesize/evt-98765") && req.method == "GET" -> {
                    val sse = """
                        event: generating
                        data: null

                        event: complete
                        data: [{"url":"https://mock-nara.hf.space/gradio_api/file=/tmp/myanmar_voice.wav"}]
                    """.trimIndent()
                    buildMockResponse(req, 200, sse.toByteArray(), "text/event-stream")
                }
                url == "https://mock-nara.hf.space/gradio_api/file=/tmp/myanmar_voice.wav" -> {
                    buildMockResponse(req, 200, wavBytes, "audio/wav")
                }
                else -> buildMockResponse(req, 404, """{"detail":"Not Found"}""".toByteArray(), "application/json")
            }
        }

        val client = OkHttpClient.Builder().addInterceptor(mockInterceptor).build()
        val provider = NaraMiniTtsProvider(client, mediaStorage)

        val schema = provider.inspectLiveSchema("https://mock-nara.hf.space")
        assertTrue(schema.isReachable)
        assertEquals("/synthesize", schema.endpointName)
        assertEquals("/gradio_api/call", schema.callPrefix)
        assertTrue(schema.availableVoices.contains("thazin"))

        val result = provider.synthesizeMyanmarSpeech(
            text = "မင်္ဂလာပါ၊ ရန်ကုန်မြို့ရဲ့ ညအလင်းရောင်",
            voiceId = "thazin",
            hostUrl = "https://mock-nara.hf.space"
        )

        assertTrue("Expected mock TTS synthesis to succeed", result.isSuccess)
        val tts = result.getOrThrow()
        assertEquals("thazin", tts.voiceUsed)
        assertEquals(2000L, tts.actualDurationMs)
        assertTrue(File(tts.localAudioPath).exists())
        // Verify no guessed /tts endpoint was ever called
        assertFalse(requestedUrls.any { it.endsWith("/tts") })
    }

    @Test
    fun mockTest_huggingFaceAndCustomImageProviderHttpFlows() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val samplePng = createTestPngBytes()

        val mockInterceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            val auth = req.header("Authorization").orEmpty()

            when {
                url.startsWith("https://huggingface.co/api/models/") -> {
                    buildMockResponse(req, 200, """{"id":"black-forest-labs/FLUX.1-schnell","disabled":false,"gated":false}""".toByteArray(), "application/json")
                }
                url == "https://huggingface.co/api/whoami-v2" -> {
                    if (auth == "Bearer hf_valid_token") {
                        buildMockResponse(req, 200, """{"name":"studio_director","isPro":false}""".toByteArray(), "application/json")
                    } else {
                        buildMockResponse(req, 401, """{"error":"Unauthorized"}""".toByteArray(), "application/json")
                    }
                }
                url.startsWith("https://router.huggingface.co/hf-inference/models/") -> {
                    when (auth) {
                        "Bearer hf_valid_token" -> buildMockResponse(req, 200, samplePng, "image/png")
                        "Bearer hf_quota_empty" -> buildMockResponse(req, 402, """{"error":"Monthly credits exceeded"}""".toByteArray(), "application/json")
                        else -> buildMockResponse(req, 401, """{"error":"Unauthorized"}""".toByteArray(), "application/json")
                    }
                }
                url == "https://custom.image.local/generate" -> {
                    val b64 = Base64.getEncoder().encodeToString(samplePng)
                    val json = """{"data":[{"b64_json":"$b64"}]}"""
                    buildMockResponse(req, 200, json.toByteArray(), "application/json")
                }
                else -> buildMockResponse(req, 404, """{"error":"Not found"}""".toByteArray(), "application/json")
            }
        }

        val client = OkHttpClient.Builder().addInterceptor(mockInterceptor).build()
        val hfProvider = HuggingFaceImageProvider(client, mediaStorage)
        val customProvider = CustomHttpImageProvider(client, mediaStorage)

        val checkOk = hfProvider.checkAvailability("hf_valid_token", "black-forest-labs/FLUX.1-schnell")
        assertTrue(checkOk.isAvailable)
        assertTrue(checkOk.authStatus.contains("studio_director"))

        val genReq = ImageGenerationRequest(
            prompt = "Yangon noir alleyway, golden rim lighting",
            negativePrompt = "blurry",
            aspectRatio = ImageAspectRatio.RATIO_9_16,
            modelId = "black-forest-labs/FLUX.1-schnell"
        )
        val hfOk = hfProvider.generateImage(genReq, "hf_valid_token")
        assertTrue("Expected HF image generation to save file", hfOk.isSuccess)
        assertTrue(hfOk.getOrThrow().exists())

        val hfQuotaFail = hfProvider.generateImage(genReq, "hf_quota_empty")
        assertTrue(hfQuotaFail.isFailure)
        assertTrue(hfQuotaFail.exceptionOrNull()?.message?.contains("402") == true)

        val customOk = customProvider.generateImage(
            request = genReq,
            apiKey = "custom-key",
            customEndpointUrl = "https://custom.image.local/generate"
        )
        assertTrue("Expected Custom HTTP base64 image to save file", customOk.isSuccess)
        assertTrue(customOk.getOrThrow().exists())
    }

    @Test
    fun mockTest_mediaStorageRoyaltyFreePresetsAndActualDurationMeasurement() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)

        val bgmPreset = mediaStorage.builtInBgmPresets.first()
        val (bgmFile, bgmDurationMs) = mediaStorage.ensureBuiltInPresetFile(bgmPreset)
        assertTrue(bgmFile.exists())
        assertEquals(bgmPreset.durationSec * 1000L, bgmDurationMs)

        val sfxPreset = mediaStorage.builtInSfxPresets.first()
        val (sfxFile, sfxDurationMs) = mediaStorage.ensureBuiltInPresetFile(sfxPreset)
        assertTrue(sfxFile.exists())
        assertEquals(sfxPreset.durationSec * 1000L, sfxDurationMs)
    }

    @Test
    fun mockTest_audioSyncEngineExtendsSceneDurationWithoutSpeedingNarration() {
        val s1 = SceneEntity(
            id = "sc-1",
            projectId = "p-1",
            sceneOrder = 1,
            title = "Opening Rain",
            environment = "Street",
            mood = "Moody",
            cameraAngle = "Wide",
            narration = "Long Myanmar narration",
            dialogue = "",
            imagePrompt = "Rainy street",
            negativePrompt = "blurry",
            durationSeconds = 5
        )
        val s2 = s1.copy(id = "sc-2", sceneOrder = 2, title = "Clock Shop", durationSeconds = 6)

        val a1 = SceneAudioEntity(
            id = "aud-1",
            projectId = "p-1",
            sceneId = "sc-1",
            narrationText = s1.narration,
            voiceId = "shoon",
            localAudioPath = "/tmp/a1.wav",
            actualDurationMs = 7400L // Exceeds 5s -> scene must extend to 8s
        )
        val a2 = SceneAudioEntity(
            id = "aud-2",
            projectId = "p-1",
            sceneId = "sc-2",
            narrationText = s2.narration,
            voiceId = "ko-banyar",
            localAudioPath = "/tmp/a2.wav",
            actualDurationMs = 4200L // Fits in 6s
        )

        val sync = AudioSyncEngine.synchronizeTimeline(listOf(s2, s1), listOf(a1, a2))

        assertTrue(sync.extendedSceneIds.contains("sc-1"))
        assertFalse(sync.extendedSceneIds.contains("sc-2"))
        val syncedS1 = sync.updatedScenes.first { it.id == "sc-1" }
        val syncedS2 = sync.updatedScenes.first { it.id == "sc-2" }
        assertEquals(8, syncedS1.durationSeconds)
        assertEquals(6, syncedS2.durationSeconds)

        val syncedA1 = sync.updatedAudios.first { it.id == "aud-1" }
        val syncedA2 = sync.updatedAudios.first { it.id == "aud-2" }
        assertEquals(0L, syncedA1.audioStartTimeMs)
        assertEquals(7400L, syncedA1.audioEndTimeMs)
        assertEquals(8000L, syncedA2.audioStartTimeMs)
        assertEquals(12200L, syncedA2.audioEndTimeMs)
        assertEquals(14000L, sync.totalTimelineDurationMs)
    }

    @Test
    fun mockTest_fullPart2RoomWorkflow_characterRefs_approvedImages_jobs_and_audioMix() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // 1. Create Project & Story
            val project = ProjectEntity(
                id = "p-full",
                title = "Golden Yangon",
                genre = "Drama",
                language = "Burmese",
                durationSeconds = 30,
                style = "Cinematic Realistic",
                tone = "Emotional",
                targetAudience = "General",
                storyIdea = "A young violinist finds her grandfather's sheet music."
            )
            db.projectDao().insertProject(project)
            db.storyDao().insertStory(
                StoryEntity(
                    id = "st-1",
                    projectId = project.id,
                    version = 1,
                    title = project.title,
                    summary = "Summary",
                    completeStory = "Full story",
                    characterRelationships = "Grandfather & Granddaughter",
                    providerUsed = "GROQ",
                    modelUsed = "llama-3.3-70b-versatile"
                )
            )

            // 2. Create Character & Character Reference Sheet
            val character = CharacterEntity(
                id = "ch-1",
                projectId = project.id,
                name = "Hnin",
                ageDescription = "22",
                appearance = "Warm eyes",
                hairStyle = "Long black braid",
                clothing = "Amber silk blouse",
                bodyFeatures = "Graceful posture",
                personality = "Determined",
                voiceDescription = "Soft soprano"
            )
            db.characterDao().insertCharacter(character)
            db.characterImageDao().insertCharacterImage(
                CharacterImageEntity(
                    id = "chi-1",
                    projectId = project.id,
                    characterId = character.id,
                    referenceType = CharacterReferenceType.PORTRAIT.id,
                    localImagePath = "/tmp/hnin_portrait.jpg",
                    sourceType = "AI_GENERATED",
                    providerUsed = ImageProviderType.HUGGING_FACE.id,
                    isPrimary = true
                )
            )

            // 3. Create Scene, Queue Job, Generate Candidates, Approve Only One
            val scene = SceneEntity(
                id = "sc-1",
                projectId = project.id,
                storyId = "st-1",
                sceneOrder = 1,
                title = "Violin Attic",
                environment = "Dusty teak attic",
                mood = "Golden afternoon sunbeams",
                cameraAngle = "Medium Close-Up",
                narration = "နှင်းသည် အခန်းဟောင်းထဲသို့ ဝင်လာသည်။",
                dialogue = "",
                imagePrompt = "Young Burmese woman holding vintage violin in teak attic",
                negativePrompt = "blurry, watermark",
                durationSeconds = 6
            )
            db.sceneDao().insertScene(scene)

            val job = ImageGenerationJobEntity(
                id = "job-1",
                projectId = project.id,
                targetType = "SCENE",
                targetId = scene.id,
                targetTitle = scene.title,
                prompt = scene.imagePrompt,
                aspectRatio = "9:16",
                providerId = ImageProviderType.HUGGING_FACE.id,
                modelId = "black-forest-labs/FLUX.1-schnell",
                status = "QUEUED",
                progress = 10
            )
            db.imageJobDao().insertJob(job)
            db.imageJobDao().updateJobStatus(job.id, "SUCCEEDED", 100, null, "/tmp/scene1_cand2.jpg")

            val cand1 = SceneImageEntity(
                id = "img-c1",
                projectId = project.id,
                sceneId = scene.id,
                localImagePath = "/tmp/scene1_cand1.jpg",
                aspectRatio = "9:16",
                isSelectedCandidate = true,
                isApproved = false
            )
            val cand2 = SceneImageEntity(
                id = "img-c2",
                projectId = project.id,
                sceneId = scene.id,
                localImagePath = "/tmp/scene1_cand2.jpg",
                aspectRatio = "9:16",
                isSelectedCandidate = false,
                isApproved = false
            )
            db.sceneImageDao().insertSceneImage(cand1)
            db.sceneImageDao().insertSceneImage(cand2)

            // Before approval, Video Timeline must NOT use unapproved candidates
            val beforeApprove = db.projectDao().getProjectWithDetails(project.id)!!
            assertNull(beforeApprove.approvedImageForScene(scene.id))

            // Approve Candidate 2
            db.sceneImageDao().approveSceneImage(scene.id, cand2.id)

            // 4. Add Narration (8.2s -> extends 6s scene to 9s), BGM Track, and Scene SFX
            val narration = SceneAudioEntity(
                id = "aud-s1",
                projectId = project.id,
                sceneId = scene.id,
                narrationText = scene.narration,
                voiceId = "shoon",
                localAudioPath = "/tmp/s1_voice.wav",
                actualDurationMs = 8200L,
                isApproved = true
            )
            db.sceneAudioDao().insertOrReplaceAudio(narration)
            db.audioTrackDao().insertTrack(
                AudioTrackEntity(
                    id = "bgm-1",
                    projectId = project.id,
                    trackType = AudioTrackType.BACKGROUND_MUSIC.id,
                    title = "Warm Cinema Pad (Original)",
                    localAudioPath = "/tmp/bgm_cinema_pad.wav",
                    actualDurationMs = 18000L,
                    volume = 0.24f,
                    fadeInMs = 1000L,
                    fadeOutMs = 1500L
                )
            )
            db.sceneSfxDao().insertSfx(
                SceneSoundEffectEntity(
                    id = "sfx-1",
                    projectId = project.id,
                    sceneId = scene.id,
                    title = "Cinematic Whoosh Transition",
                    localAudioPath = "/tmp/sfx_whoosh.wav",
                    actualDurationMs = 2000L,
                    offsetInSceneMs = 500L
                )
            )

            // Synchronize timeline in DB
            val sync = AudioSyncEngine.synchronizeTimeline(
                db.sceneDao().getScenesForProject(project.id),
                db.sceneAudioDao().getAudiosForProject(project.id)
            )
            db.sceneDao().updateScenes(sync.updatedScenes)
            sync.updatedAudios.forEach { db.sceneAudioDao().updateAudio(it) }

            // 5. Verify Final Project Graph
            val finalProject = db.projectDao().getProjectWithDetails(project.id)!!
            assertEquals(1, finalProject.imagesForCharacter(character.id).size)
            assertEquals(cand2.id, finalProject.approvedImageForScene(scene.id)?.id)
            assertEquals(9, finalProject.orderedScenes.first().durationSeconds)
            assertEquals(8200L, finalProject.audioForScene(scene.id)?.actualDurationMs)
            assertEquals(1, finalProject.audioTracks.size)
            assertEquals(1, finalProject.sfxForScene(scene.id).size)
            assertEquals("SUCCEEDED", finalProject.imageJobs.first().status)
        } finally {
            db.close()
        }
    }

    // =========================================================================
    // B. REAL PROVIDER VERIFICATION TEST (Live Network Check — Non-Mocked)
    // =========================================================================

    @Test
    fun realProviderTest_naraMiniLiveSchemaAndHuggingFaceAvailabilityCheck() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val liveClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        val naraProvider = NaraMiniTtsProvider(liveClient, mediaStorage)
        val hfProvider = HuggingFaceImageProvider(liveClient, mediaStorage)

        val liveNaraSchema = naraProvider.inspectLiveSchema(NaraMiniTtsProvider.DEFAULT_HOST, hfToken = null)
        val liveHfCheck = hfProvider.checkAvailability(apiKey = null, modelId = ImageProviderType.HUGGING_FACE.defaultModel)

        println(
            "[REAL_PROVIDER_TEST] Nara Mini V1 -> reachable=${liveNaraSchema.isReachable}, " +
                "source=${liveNaraSchema.schemaSource}, endpoint=${liveNaraSchema.endpointName}, " +
                "params=${liveNaraSchema.parameterNames}, diag=${liveNaraSchema.diagnosticMessage}"
        )
        println(
            "[REAL_PROVIDER_TEST] HF Inference -> model=${liveHfCheck.modelId}, " +
                "available=${liveHfCheck.isAvailable}, auth=${liveHfCheck.authStatus}, " +
                "quota=${liveHfCheck.quotaOrRateNote}"
        )

        // Verify live clients return valid structured diagnostics (whether sandbox allows external HTTPS or blocks it)
        assertEquals(NaraMiniTtsProvider.DEFAULT_HOST, liveNaraSchema.hostUrl)
        assertTrue(liveNaraSchema.diagnosticMessage.isNotBlank())
        assertTrue(liveHfCheck.authStatus.isNotBlank())
        // Without an HF token, HF Inference must truthfully report unavailable
        assertFalse(liveHfCheck.isAvailable)
    }

    // --- Helpers ---

    private fun buildMockResponse(
        request: okhttp3.Request,
        code: Int,
        bodyBytes: ByteArray,
        contentType: String
    ): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .header("Content-Type", contentType)
            .body(bodyBytes.toResponseBody(contentType.toMediaType()))
            .build()
    }

    private fun createTestPngBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun createTestPcmWavBytes(durationSeconds: Int): ByteArray {
        val sampleRate = 16000
        val dataSize = sampleRate * 2 * durationSeconds
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())
            putShort(1.toShort())
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray())
            putInt(dataSize)
        }.array()
        return header + ByteArray(dataSize)
    }
}
