package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.AiOrchestrator
import com.example.data.ai.CloudflareAiProvider
import com.example.data.ai.CloudflareApiService
import com.example.data.ai.CohereAiProvider
import com.example.data.ai.CohereApiService
import com.example.data.ai.EdgeTtsProvider
import com.example.data.ai.GoogleGttsProvider
import com.example.data.ai.GroqAiProvider
import com.example.data.ai.GroqApiService
import com.example.data.ai.LocalMyanmarTtsProviders
import com.example.data.ai.MyanmarTtsOrchestrator
import com.example.data.ai.NaraMiniTtsProvider
import com.example.data.local.StudioDatabase
import com.example.data.media.AudioProcessingPipeline
import com.example.data.media.MediaStorageManager
import com.example.data.security.EncryptedApiKeyStore
import com.example.data.security.KeystoreCryptoManager
import com.example.domain.model.AiProviderType
import com.example.domain.model.CharacterIdentitySpec
import com.example.domain.model.ProviderUsageSnapshot
import com.example.domain.model.SceneRegenerationRequest
import com.example.domain.model.StoryGenerationRequest
import com.example.domain.model.TtsEngineType
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProviderAndMultiTtsExpansionTest {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    // Simple deterministic reversible obfuscation ONLY for JVM Robolectric tests where AndroidKeyStore does not exist
    private class JvmTestCryptoManager : KeystoreCryptoManager("test_alias") {
        override fun encrypt(plainText: String): String =
            "test:${Base64.getEncoder().encodeToString(plainText.toByteArray(Charsets.UTF_8))}"

        override fun decrypt(payload: String): String? =
            payload.removePrefix("test:").let {
                runCatching { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }.getOrNull()
            }
    }

    // =========================================================================
    // 1. ZERO GEMINI / ZERO OPENROUTER & PROVIDER POLICY INVARIANTS
    // =========================================================================

    @Test
    fun providerEnumsAndDefaults_containZeroGeminiOrOpenRouter_andDefaultFreeOnly() = runTest {
        val ids = AiProviderType.entries.map { it.id }
        assertFalse(ids.any { it.contains("GEMINI", ignoreCase = true) })
        assertFalse(ids.any { it.contains("OPENROUTER", ignoreCase = true) })
        assertEquals(
            listOf("GROQ", "CLOUDFLARE", "COHERE_TRIAL", "HUGGING_FACE", "CUSTOM_IMAGE"),
            ids
        )

        val defaultConfigs = StudioDatabase.defaultProviderConfigs()
        assertEquals(listOf("GROQ", "CLOUDFLARE", "COHERE_TRIAL"), defaultConfigs.map { it.providerId })
        assertTrue(defaultConfigs.first { it.providerId == "GROQ" }.isPrimary)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyStore = EncryptedApiKeyStore(context, JvmTestCryptoManager())
        val policy = keyStore.getPolicySnapshot()
        assertTrue("Free-Only Mode must be ON by default", policy.freeOnlyMode)
        assertFalse("Commercial Mode must be OFF by default", policy.commercialUseMode)
        assertFalse("Cohere testing must be OFF by default", policy.cohereTestingEnabled)

        val tts = keyStore.getMultiTtsSnapshot()
        assertEquals(TtsEngineType.NARA_MINI_V1, tts.defaultEngine)
        assertEquals(TtsEngineType.EDGE_TTS, tts.backupEngine)
    }

    @org.junit.Before
    fun resetSharedDataStoreDefaults() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyStore = EncryptedApiKeyStore(context, JvmTestCryptoManager())
        keyStore.updateProviderPolicySettings(
            freeOnlyMode = true,
            commercialUseMode = false,
            cloudflareAccountId = "",
            cohereTestingEnabled = false
        )
        keyStore.updateMultiTtsSettings(
            defaultEngine = TtsEngineType.NARA_MINI_V1,
            backupEngine = TtsEngineType.EDGE_TTS,
            edgeBridgeUrl = "",
            myanmarTtsServerUrl = "http://127.0.0.1:8001",
            f5MyanmarServerUrl = "https://freococo-f5-myanmar-tts-demo.hf.space",
            f5ReferenceAudioPath = "",
            f5ReferenceTranscript = ""
        )
    }

    // =========================================================================
    // 2. GROQ, CLOUDFLARE (DYNAMIC CATALOG + HTTP 410), COHERE TRIAL (QUOTA/BLOCK)
    // =========================================================================

    @Test
    fun mockTest_cloudflareDynamicCatalog_verifiesFreeModels_andFlagsNemotron410() = runTest {
        val catalogJson = """
            {
              "success": true,
              "result": [
                {
                  "name": "@cf/zai-org/glm-4.7-flash",
                  "description": "GLM 4.7 Flash fast multilingual reasoning",
                  "properties": [
                    { "property_id": "context_window", "value": "131072" }
                  ]
                },
                {
                  "name": "@cf/google/gemma-4-26b-a4b-it",
                  "description": "Gemma 4 26B MoE instruct",
                  "properties": [
                    { "property_id": "context_window", "value": "256000" }
                  ]
                },
                {
                  "name": "@cf/nvidia/nemotron-3-120b-a12b",
                  "description": "Legacy Nemotron 120B",
                  "properties": [
                    { "property_id": "deprecated", "value": "true" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/ai/models/search") ->
                    mockJsonResponse(req, 200, catalogJson)
                url.contains("/ai/v1/chat/completions") -> {
                    val bodyStr = """{"id":"cf-1","choices":[{"index":0,"message":{"role":"assistant","content":"{\"status\":\"ok\"}"}}]}"""
                    mockJsonResponse(req, 200, bodyStr)
                }
                else -> mockJsonResponse(req, 404, """{"error":"not found"}""")
            }
        }).build()

        val cfService = Retrofit.Builder()
            .baseUrl(CloudflareAiProvider.BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CloudflareApiService::class.java)
        val cfProvider = CloudflareAiProvider(cfService)

        // Requires Account ID
        val missingAcct = cfProvider.validateApiKey("cf-token", "@cf/zai-org/glm-4.7-flash", accountId = "")
        assertTrue(missingAcct.isFailure)

        // Blocks Nemotron 3 120B (HTTP 410 deprecated/removed) cleanly before wasting calls
        val nemotronBlocked = cfProvider.completeJsonPrompt(
            systemPrompt = "sys",
            userPrompt = "usr",
            apiKey = "cf-token",
            model = "@cf/nvidia/nemotron-3-120b-a12b",
            accountId = "acct-123"
        )
        assertTrue(nemotronBlocked.isFailure)
        assertTrue(nemotronBlocked.exceptionOrNull()?.message?.contains("410") == true)

        // Dynamic catalog parsing
        val catalogResult = cfProvider.fetchDynamicCatalog("cf-token", "acct-123", freeOnlyMode = true)
        assertTrue(catalogResult.isSuccess)
        val items = catalogResult.getOrThrow()
        assertTrue(items.any { it.modelId == "@cf/zai-org/glm-4.7-flash" && it.isFreePlanAvailable })
        assertTrue(items.any { it.modelId == "@cf/google/gemma-4-26b-a4b-it" && it.isFreePlanAvailable })
        assertTrue(items.any { it.modelId == "@cf/nvidia/nemotron-3-120b-a12b" && it.isDeprecatedRemoved })

        // Valid chat completion
        val ok = cfProvider.validateApiKey("cf-token", "@cf/google/gemma-4-26b-a4b-it", accountId = "acct-123")
        assertTrue(ok.isSuccess)
    }

    @Test
    fun mockTest_aiOrchestrator_all6Tasks_groqPrimary_cloudflareFallback_andCohereCommercialBlock() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val crypto = JvmTestCryptoManager()
        val keyStore = EncryptedApiKeyStore(context, crypto)

        try {
            StudioDatabase.seedDefaultProviders(db.providerConfigDao())
            keyStore.saveApiKey(AiProviderType.GROQ, "gsk_test_groq_key")
            keyStore.saveApiKey(AiProviderType.CLOUDFLARE, "cf_test_token")
            keyStore.saveApiKey(AiProviderType.COHERE_TRIAL, "cohere_trial_token")
            keyStore.updateProviderPolicySettings(
                freeOnlyMode = true,
                commercialUseMode = false,
                cloudflareAccountId = "acct-999",
                cohereTestingEnabled = false
            )

            var groqShouldFail = false
            val calledProviders = mutableListOf<String>()

            val sharedClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val body = okio.Buffer().also { req.body?.writeTo(it) }.readUtf8()

                when {
                    url.startsWith("https://api.groq.com/") -> {
                        calledProviders.add("GROQ")
                        if (groqShouldFail) {
                            mockJsonResponse(req, 429, """{"error":"rate limit"}""")
                        } else {
                            val jsonContent = responseJsonForPrompt(body)
                            mockJsonResponse(req, 200, wrapOpenAiJson(jsonContent))
                        }
                    }
                    url.startsWith("https://api.cloudflare.com/") -> {
                        calledProviders.add("CLOUDFLARE")
                        val jsonContent = responseJsonForPrompt(body)
                        mockJsonResponse(req, 200, wrapOpenAiJson(jsonContent))
                    }
                    url.startsWith("https://api.cohere.com/") -> {
                        calledProviders.add("COHERE_TRIAL")
                        val jsonContent = responseJsonForPrompt(body)
                        val wrapped = """{"id":"ch-1","message":{"role":"assistant","content":[{"type":"text","text":${org.json.JSONObject.quote(jsonContent)}}]}}"""
                        mockJsonResponse(req, 200, wrapped)
                    }
                    else -> mockJsonResponse(req, 404, "{}")
                }
            }).build()

            val groqService = Retrofit.Builder().baseUrl("https://api.groq.com/openai/v1/").client(sharedClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi)).build().create(GroqApiService::class.java)
            val cfService = Retrofit.Builder().baseUrl(CloudflareAiProvider.BASE_URL).client(sharedClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi)).build().create(CloudflareApiService::class.java)
            val cohereService = Retrofit.Builder().baseUrl(CohereAiProvider.BASE_URL).client(sharedClient)
                .addConverterFactory(MoshiConverterFactory.create(moshi)).build().create(CohereApiService::class.java)

            val orchestrator = AiOrchestrator(
                groqProvider = GroqAiProvider(groqService),
                cloudflareProvider = CloudflareAiProvider(cfService),
                cohereProvider = CohereAiProvider(cohereService),
                providerConfigDao = db.providerConfigDao(),
                keyStore = keyStore
            )

            // Task 1: Story Generation (uses Groq Primary)
            val storyRes = orchestrator.generateStoryPackage(
                StoryGenerationRequest(
                    projectId = "p1",
                    projectTitle = "Moon Over Bagan",
                    storyIdea = "A lantern maker seeks a lost melody.",
                    genre = "Drama",
                    language = "Burmese",
                    durationSeconds = 30,
                    style = "Cinematic",
                    tone = "Warm",
                    targetAudience = "General"
                )
            )
            assertTrue(storyRes.isSuccess)
            assertEquals(AiProviderType.GROQ, storyRes.getOrThrow().providerUsed)

            // Task 2: Story Improvement (simulate Groq 429 -> automatic fallback to Cloudflare Secondary)
            groqShouldFail = true
            val improveRes = orchestrator.improveStory(
                title = "Moon Over Bagan",
                summary = "Old summary",
                completeStory = "Old script",
                language = "Burmese",
                style = "Cinematic",
                tone = "Warm"
            )
            assertTrue(improveRes.isSuccess)
            assertEquals(AiProviderType.CLOUDFLARE, improveRes.getOrThrow().providerUsed)
            groqShouldFail = false

            // Task 3: Character Creation
            val charRes = orchestrator.generateCharacterProfile(
                storyTitle = "Moon Over Bagan",
                storySummary = "Summary",
                genre = "Drama",
                language = "Burmese",
                concept = "Wise lantern artisan",
                existingNames = emptyList()
            )
            assertTrue(charRes.isSuccess)
            assertEquals("U Kyaw", charRes.getOrThrow().name)

            // Task 4: Dialogue Enhancement
            val dlgRes = orchestrator.enhanceSceneDialogue(
                storyTitle = "Moon Over Bagan",
                sceneTitle = "Pagoda Courtyard",
                narration = "Old narration",
                currentDialogue = "Hello",
                language = "Burmese",
                tone = "Emotional",
                characters = listOf(
                    CharacterIdentitySpec("c1", "U Kyaw", "60", "Kind", "Silver", "Shirt", "Tall", "Calm", "Deep", null)
                )
            )
            assertTrue(dlgRes.isSuccess)
            assertTrue(dlgRes.getOrThrow().second.contains("U Kyaw"))

            // Task 5: Scene Planning (regenerateScene)
            val sceneRes = orchestrator.regenerateScene(
                SceneRegenerationRequest(
                    storyTitle = "Moon Over Bagan",
                    storySummary = "Summary",
                    completeStory = "Story",
                    genre = "Drama",
                    style = "Cinematic",
                    tone = "Warm",
                    language = "Burmese",
                    targetSceneOrder = 1,
                    totalScenes = 4,
                    previousSceneSummary = null,
                    nextSceneSummary = "Next",
                    currentSceneTitle = "Lantern Shop",
                    currentSceneDuration = 8,
                    characters = emptyList()
                )
            )
            assertTrue(sceneRes.isSuccess)
            assertEquals("Lantern Courtyard", sceneRes.getOrThrow().title)

            // Task 6: Image Prompt Generation
            val imgPromptRes = orchestrator.generateSceneImagePrompt(
                sceneTitle = "Lantern Courtyard",
                environment = "Bagan pagoda dusk",
                mood = "Golden twilight",
                cameraAngle = "Low Angle 35mm",
                narration = "မီးအိမ်များ လင်းလက်လာသည်။",
                visualStyle = "Cinematic",
                characters = emptyList()
            )
            assertTrue(imgPromptRes.isSuccess)
            assertTrue(imgPromptRes.getOrThrow().imagePrompt.contains("lantern"))

            // Commercial Mode MUST block Cohere Trial API even when explicitly requested
            keyStore.updateProviderPolicySettings(commercialUseMode = true)
            val cohereBlocked = orchestrator.improveStory(
                title = "Moon",
                summary = "Sum",
                completeStory = "Story",
                language = "Burmese",
                style = "Cinematic",
                tone = "Warm",
                explicitProviderId = AiProviderType.COHERE_TRIAL.id
            )
            assertTrue(cohereBlocked.isFailure)
            assertTrue(cohereBlocked.exceptionOrNull()?.message?.contains("Commercial", ignoreCase = true) == true)

            // Non-commercial Testing Mode allows explicit Cohere call up to 20 RPM
            keyStore.updateProviderPolicySettings(commercialUseMode = false, cohereTestingEnabled = true)
            val cohereOk = orchestrator.improveStory(
                title = "Moon",
                summary = "Sum",
                completeStory = "Story",
                language = "Burmese",
                style = "Cinematic",
                tone = "Warm",
                explicitProviderId = AiProviderType.COHERE_TRIAL.id
            )
            assertTrue(cohereOk.isSuccess)
            assertEquals(AiProviderType.COHERE_TRIAL, cohereOk.getOrThrow().providerUsed)

            // Consume remaining 19 calls in RPM quota and assert 21st call fails at 20 RPM guard
            repeat(19) {
                assertTrue(keyStore.checkAndConsumeCohereQuota().isSuccess)
            }
            val rpmExceeded = keyStore.checkAndConsumeCohereQuota()
            assertTrue(rpmExceeded.isFailure)
            assertTrue(rpmExceeded.exceptionOrNull()?.message?.contains("20 RPM") == true)
            assertEquals(ProviderUsageSnapshot.COHERE_TRIAL_RPM_LIMIT, keyStore.getUsageSnapshot().cohereCallsThisMonth)
        } finally {
            db.close()
        }
    }

    // =========================================================================
    // 3. ALL 5 MYANMAR TTS ENGINES, SMART FALLBACK & AUDIO PROCESSING PIPELINE
    // =========================================================================

    @Test
    fun mockTest_edgeTtsSecMsGec_gttsBurmeseChunking_andLocalF5CommercialGuard() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val wavBytes = createToneWavBytes(durationMs = 1500, sampleRate = 24000)

        val mockInterceptor = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.startsWith("https://translate.google.com/translate_tts") -> {
                    if (url.contains("forceblock")) {
                        mockBytesResponse(req, 200, "<html>CAPTCHA</html>".toByteArray(), "text/html")
                    } else {
                        // Valid ID3 MP3 mock payload
                        val fakeMp3 = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0) + ByteArray(64)
                        mockBytesResponse(req, 200, fakeMp3, "audio/mpeg")
                    }
                }
                url == "http://127.0.0.1:8001/health" ->
                    mockJsonResponse(req, 200, """{"status":"ok","model":"freococo/MyanmarTTS"}""")
                url == "http://127.0.0.1:8001/tts" ->
                    mockBytesResponse(req, 200, wavBytes, "audio/wav")
                url == "http://edge-bridge.local/tts" -> {
                    val fakeMp3 = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0) + ByteArray(64)
                    mockBytesResponse(req, 200, fakeMp3, "audio/mpeg")
                }
                url.startsWith("https://huggingface.co/api/models/freococo/MyanmarTTS") ->
                    mockJsonResponse(req, 200, """{"id":"freococo/MyanmarTTS","siblings":[{"rfilename":"config.json"}]}""")
                url == "https://huggingface.co/freococo/MyanmarTTS/resolve/main/config.json" ->
                    mockJsonResponse(req, 200, """{"sample_rate":24000}""")
                else -> mockJsonResponse(req, 404, """{"error":"unreachable"}""")
            }
        }
        val client = OkHttpClient.Builder().addInterceptor(mockInterceptor).build()

        // 1. Edge TTS Sec-MS-GEC token format & 5-minute truncation check
        // (1700000010 + 11644473600) % 300 == 210; +40s stays in the exact same 300s bucket
        val edge = EdgeTtsProvider(client, mediaStorage)
        val t1 = edge.computeSecMsGec(unixSeconds = 1_700_000_010L)
        val t2 = edge.computeSecMsGec(unixSeconds = 1_700_000_050L)
        assertEquals(64, t1.length)
        assertTrue(t1.all { it in '0'..'9' || it in 'A'..'F' })
        assertEquals(t1, t2)

        // Edge via optional local bridge fails gracefully if audio metadata missing or succeeds with valid length
        // Check Google gTTS Burmese grapheme BreakIterator chunking preserves Burmese clusters cleanly
        val gtts = GoogleGttsProvider(client, mediaStorage)
        val longBurmese = List(12) { "ရန်ကုန်မြို့ဟောင်း၏ မိုးရွာသောညတွင် လျှို့ဝှက်နာရီပြင်ဆရာသည် အချိန်ကို ရပ်တန့်စေခဲ့သည်။" }.joinToString(" ")
        val chunks = gtts.chunkBurmeseTextSafely(longBurmese, maxChars = 180)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.length <= 185 })
        // Must never split before dependent vowels / virama
        assertFalse(chunks.any { it.firstOrNull()?.let { ch -> ch in '\u102B'..'\u103E' } == true })

        val captchaHealth = gtts.checkAvailability()
        assertTrue(captchaHealth.isAvailable)

        // 2. LocalMyanmarTtsProviders: MyanmarTTS + F5-Myanmar-TTS
        val nara = NaraMiniTtsProvider(client, mediaStorage)
        val local = LocalMyanmarTtsProviders(context, client, mediaStorage, nara)

        val localHealthOk = local.inspectEngineHealth(
            engine = TtsEngineType.MYANMAR_TTS_LOCAL,
            serverUrl = "http://127.0.0.1:8001",
            commercialUseMode = false
        )
        assertTrue(localHealthOk.isAvailable)

        // Unreachable local runtime must honestly fail with clear explanation (no fake offline synthesis)
        val unreachable = local.synthesizeMyanmarTtsLocal(
            text = "မင်္ဂလာပါ",
            voiceId = "myanmar-default",
            serverUrl = "http://127.0.0.1:9999"
        )
        assertTrue(unreachable.isFailure)
        assertTrue(unreachable.exceptionOrNull()?.message?.contains("local Python runtime", ignoreCase = true) == true)

        // Local MyanmarTTS synthesis works when local server returns WAV
        val localOk = local.synthesizeMyanmarTtsLocal(
            text = "မင်္ဂလာပါ",
            voiceId = "myanmar-default",
            serverUrl = "http://127.0.0.1:8001"
        )
        assertTrue(localOk.isSuccess)
        assertEquals(TtsEngineType.MYANMAR_TTS_LOCAL, localOk.getOrThrow().engineUsed)

        // F5-Myanmar-TTS strictly blocked in Commercial Mode (CC BY-NC 4.0)
        val f5HealthBlocked = local.inspectEngineHealth(
            engine = TtsEngineType.F5_MYANMAR_TTS,
            serverUrl = "http://127.0.0.1:8002",
            commercialUseMode = true
        )
        assertFalse(f5HealthBlocked.isAvailable)
        assertTrue(f5HealthBlocked.isBlockedByCommercialMode)

        val f5SynthBlocked = local.synthesizeF5MyanmarTts(
            text = "မင်္ဂလာပါ",
            voiceId = "default-burmese",
            serverUrl = "http://127.0.0.1:8002",
            commercialUseMode = true
        )
        assertTrue(f5SynthBlocked.isFailure)
        assertTrue(f5SynthBlocked.exceptionOrNull()?.message?.contains("CC BY-NC", ignoreCase = true) == true)

        // Model download caching test
        val dlRes = local.downloadAndCacheModelWeights(TtsEngineType.MYANMAR_TTS_LOCAL)
        assertTrue(dlRes.isSuccess)
        assertTrue(File(local.getModelCacheDir(TtsEngineType.MYANMAR_TTS_LOCAL), "config.json").exists())
    }

    @Test
    fun mockTest_audioProcessingPipeline_preservesOriginalAndOutputsSeparate48kHzWav() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val pipeline = AudioProcessingPipeline(mediaStorage)

        val rawWav = createToneWavBytes(durationMs = 1200, sampleRate = 24000)
        val originalFile = mediaStorage.saveAudioBytes(rawWav, "wav", prefix = "orig_test")
        val originalSnapshot = originalFile.readBytes()

        val result = pipeline.processSeparately(originalFile.absolutePath)
        assertTrue(result.isSuccess)
        val report = result.getOrThrow()

        assertEquals(originalFile.absolutePath, report.originalPath)
        assertTrue(report.processedPath != report.originalPath)
        val processedFile = File(report.processedPath)
        assertTrue(processedFile.exists())
        assertTrue(processedFile.name.endsWith("_norm48k.wav"))
        assertEquals(48_000, report.targetSampleRateHz)

        // Verify WAV header of processed file is 48,000 Hz mono 16-bit
        val hdr = ByteBuffer.wrap(processedFile.readBytes().copyOfRange(0, 44)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, hdr.getShort(22).toInt())
        assertEquals(48_000, hdr.getInt(24))
        // Verify original file is 100% untouched byte-for-byte
        assertArrayEquals(originalSnapshot, originalFile.readBytes())
    }

    @Test
    fun mockTest_smartTtsFallback_andVoiceComparisonBenchmark_neverFakeFailures() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val pipeline = AudioProcessingPipeline(mediaStorage)
        val keyStore = EncryptedApiKeyStore(context, JvmTestCryptoManager())
        val wavBytes = createToneWavBytes(durationMs = 1000, sampleRate = 24000)

        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                // Nara Mini V1 fails with 503
                url.contains("mock-nara.hf.space") ->
                    mockJsonResponse(req, 503, """{"error":"Space sleeping"}""")
                // Local MyanmarTTS succeeds as chosen free backup
                url == "http://127.0.0.1:8001/tts" ->
                    mockBytesResponse(req, 200, wavBytes, "audio/wav")
                // All other engines fail
                else -> mockJsonResponse(req, 403, """{"error":"Forbidden"}""")
            }
        }).build()

        val nara = NaraMiniTtsProvider(client, mediaStorage)
        val edge = EdgeTtsProvider(client, mediaStorage)
        val gtts = GoogleGttsProvider(client, mediaStorage)
        val local = LocalMyanmarTtsProviders(context, client, mediaStorage, nara)
        val orchestrator = MyanmarTtsOrchestrator(keyStore, nara, edge, gtts, local, pipeline)

        // Configure Nara as default, MyanmarTTS local as backup
        keyStore.updateMultiTtsSettings(
            defaultEngine = TtsEngineType.NARA_MINI_V1,
            backupEngine = TtsEngineType.MYANMAR_TTS_LOCAL,
            myanmarTtsServerUrl = "http://127.0.0.1:8001",
            f5MyanmarServerUrl = "http://127.0.0.1:8002"
        )
        keyStore.updateProviderPolicySettings(commercialUseMode = false)

        val fallbackRes = orchestrator.synthesizeWithSmartFallback(
            text = "မင်္ဂလာပါ",
            preferredEngine = TtsEngineType.NARA_MINI_V1,
            voiceId = "shoon",
            naraSpaceHost = "https://mock-nara.hf.space",
            allowBackupFallback = true
        )
        assertTrue(fallbackRes.isSuccess)
        val ttsOut = fallbackRes.getOrThrow()
        assertEquals(TtsEngineType.NARA_MINI_V1, ttsOut.fallbackFromEngine)
        assertEquals(TtsEngineType.MYANMAR_TTS_LOCAL, ttsOut.engineUsed)
        assertNotNull(ttsOut.processedAudioPath)
        assertTrue(File(ttsOut.processedAudioPath!!).exists())

        // Side-by-side comparison across all 5 engines flags 1 success and 4 honest failures
        val comparison = orchestrator.runComparisonAcrossAllEngines(
            projectId = "p-comp",
            testSentence = "ရန်ကုန်မြို့ရဲ့ မနက်ခင်း",
            naraSpaceHost = "https://mock-nara.hf.space"
        )
        assertEquals(5, comparison.size)
        val okEntries = comparison.filter { it.isSuccess }
        val failedEntries = comparison.filter { !it.isSuccess }
        assertEquals(1, okEntries.size)
        assertEquals(TtsEngineType.MYANMAR_TTS_LOCAL.id, okEntries.first().engineId)
        assertEquals(4, failedEntries.size)
        assertTrue(failedEntries.all { !it.errorDetails.isNullOrBlank() })

        // Smart fallback MUST reject Commercial-blocked backup (F5-Myanmar-TTS)
        keyStore.updateMultiTtsSettings(backupEngine = TtsEngineType.F5_MYANMAR_TTS)
        keyStore.updateProviderPolicySettings(commercialUseMode = true)
        val commercialBlockedFallback = orchestrator.synthesizeWithSmartFallback(
            text = "မင်္ဂလာပါ",
            preferredEngine = TtsEngineType.NARA_MINI_V1,
            voiceId = "shoon",
            naraSpaceHost = "https://mock-nara.hf.space",
            allowBackupFallback = true
        )
        assertTrue(commercialBlockedFallback.isFailure)
        assertTrue(commercialBlockedFallback.exceptionOrNull()?.message?.contains("Commercial Mode") == true)
    }

    // =========================================================================
    // 4. ROOM DATABASE MIGRATION v3 -> v4 VERIFICATION
    // =========================================================================

    @Test
    fun integrationTest_roomMigration_v3ToV4_cleansLegacyProviders_andPreservesAudio() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("migration_v3_v4_test.db")
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL, `genre` TEXT NOT NULL, `language` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `style` TEXT NOT NULL, `tone` TEXT NOT NULL, `targetAudience` TEXT NOT NULL, `storyIdea` TEXT NOT NULL, `status` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `stories` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `version` INTEGER NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `completeStory` TEXT NOT NULL, `characterRelationships` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `modelUsed` TEXT NOT NULL, `isCurrent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stories_projectId` ON `stories` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `characters` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `ageDescription` TEXT NOT NULL, `appearance` TEXT NOT NULL, `hairStyle` TEXT NOT NULL, `clothing` TEXT NOT NULL, `bodyFeatures` TEXT NOT NULL, `personality` TEXT NOT NULL, `voiceDescription` TEXT NOT NULL, `referenceImageUri` TEXT, `visualPromptSeed` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_characters_projectId` ON `characters` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scenes` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `storyId` TEXT, `sceneOrder` INTEGER NOT NULL, `title` TEXT NOT NULL, `location` TEXT NOT NULL, `environment` TEXT NOT NULL, `mood` TEXT NOT NULL, `cameraAngle` TEXT NOT NULL, `narration` TEXT NOT NULL, `dialogue` TEXT NOT NULL, `imagePrompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `characterIdsCsv` TEXT NOT NULL, `isApproved` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenes_projectId` ON `scenes` (`projectId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenes_storyId` ON `scenes` (`storyId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `provider_configs` (`providerId` TEXT NOT NULL PRIMARY KEY, `displayName` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `selectedModel` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `supportsVisionConditioning` INTEGER NOT NULL, `lastValidatedAt` INTEGER, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `character_images` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `characterId` TEXT NOT NULL, `referenceType` TEXT NOT NULL, `localImagePath` TEXT NOT NULL, `prompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `modelUsed` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`characterId`) REFERENCES `characters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_character_images_characterId` ON `character_images` (`characterId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_character_images_projectId` ON `character_images` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scene_images` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `sceneId` TEXT NOT NULL, `localImagePath` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `prompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `lighting` TEXT NOT NULL, `composition` TEXT NOT NULL, `cameraAngle` TEXT NOT NULL, `mood` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `modelUsed` TEXT NOT NULL, `usedCharacterConditioning` INTEGER NOT NULL, `isSelectedCandidate` INTEGER NOT NULL, `isApproved` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_images_sceneId` ON `scene_images` (`sceneId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_images_projectId` ON `scene_images` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `image_generation_jobs` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `targetType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `targetSubType` TEXT NOT NULL, `targetTitle` TEXT NOT NULL, `prompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `workRequestId` TEXT NOT NULL, `status` TEXT NOT NULL, `progress` INTEGER NOT NULL, `errorMessage` TEXT, `resultImagePath` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_image_generation_jobs_projectId` ON `image_generation_jobs` (`projectId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_image_generation_jobs_status` ON `image_generation_jobs` (`status`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scene_audio` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `sceneId` TEXT NOT NULL, `narrationText` TEXT NOT NULL, `voiceId` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `endpointUsed` TEXT NOT NULL, `localAudioPath` TEXT NOT NULL, `actualDurationMs` INTEGER NOT NULL, `audioStartTimeMs` INTEGER NOT NULL, `audioEndTimeMs` INTEGER NOT NULL, `volume` REAL NOT NULL, `isApproved` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_audio_sceneId` ON `scene_audio` (`sceneId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_audio_projectId` ON `scene_audio` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `audio_tracks` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `trackType` TEXT NOT NULL, `title` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `localAudioPath` TEXT NOT NULL, `actualDurationMs` INTEGER NOT NULL, `startPositionMs` INTEGER NOT NULL, `trimStartMs` INTEGER NOT NULL, `trimEndMs` INTEGER NOT NULL, `volume` REAL NOT NULL, `fadeInMs` INTEGER NOT NULL, `fadeOutMs` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_tracks_projectId` ON `audio_tracks` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scene_sound_effects` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `sceneId` TEXT NOT NULL, `title` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `localAudioPath` TEXT NOT NULL, `actualDurationMs` INTEGER NOT NULL, `offsetInSceneMs` INTEGER NOT NULL, `trimStartMs` INTEGER NOT NULL, `trimEndMs` INTEGER NOT NULL, `volume` REAL NOT NULL, `fadeInMs` INTEGER NOT NULL, `fadeOutMs` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_sound_effects_sceneId` ON `scene_sound_effects` (`sceneId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_sound_effects_projectId` ON `scene_sound_effects` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scene_timeline_configs` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `sceneId` TEXT NOT NULL, `motionEffect` TEXT NOT NULL, `transitionType` TEXT NOT NULL, `transitionDurationMs` INTEGER NOT NULL, `imageScale` REAL NOT NULL, `imageOffsetX` REAL NOT NULL, `imageOffsetY` REAL NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_scene_timeline_configs_sceneId` ON `scene_timeline_configs` (`sceneId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_timeline_configs_projectId` ON `scene_timeline_configs` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `subtitle_segments` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `sceneId` TEXT NOT NULL, `text` TEXT NOT NULL, `startTimeMs` INTEGER NOT NULL, `endTimeMs` INTEGER NOT NULL, `position` TEXT NOT NULL, `fontSizeSp` REAL NOT NULL, `textColorHex` TEXT NOT NULL, `outlineColorHex` TEXT NOT NULL, `outlineWidthPx` REAL NOT NULL, `safeMarginPx` INTEGER NOT NULL, `maxLines` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`sceneId`) REFERENCES `scenes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subtitle_segments_projectId` ON `subtitle_segments` (`projectId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subtitle_segments_sceneId` ON `subtitle_segments` (`sceneId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `render_jobs` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `title` TEXT NOT NULL, `resolutionLabel` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `fps` INTEGER NOT NULL, `videoCodec` TEXT NOT NULL, `audioCodec` TEXT NOT NULL, `audioSampleRate` INTEGER NOT NULL, `engineUsed` TEXT NOT NULL, `workRequestId` TEXT NOT NULL, `status` TEXT NOT NULL, `progress` INTEGER NOT NULL, `statusMessage` TEXT NOT NULL, `outputFilePath` TEXT, `galleryUri` TEXT, `durationMs` INTEGER NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `errorMessage` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_render_jobs_projectId` ON `render_jobs` (`projectId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_render_jobs_status` ON `render_jobs` (`status`)")

                        db.execSQL("INSERT INTO projects VALUES ('p3', 'Legacy Story', 'Drama', 'Burmese', 30, 'Cinematic', 'Warm', 'General', 'Idea', 'DRAFT', 0, 1000, 1000)")
                        db.execSQL("INSERT INTO scenes VALUES ('s3', 'p3', NULL, 1, 'Scene 1', 'Street', 'Yangon', 'Warm', 'Wide', 'မင်္ဂလာပါ', '', 'Prompt', '', 6, '', 1, 1000)")
                        db.execSQL("INSERT INTO scene_audio VALUES ('sa3', 'p3', 's3', 'မင်္ဂလာပါ', 'shoon', 'NARA_MINI_V1', '/synthesize', '/tmp/raw.wav', 1800, 0, 1800, 1.0, 1, 1000, 1000)")
                        db.execSQL("INSERT INTO provider_configs VALUES ('GEMINI', 'Legacy Gemini', 'https://legacy', 'legacy', 1, 1, 1, NULL, 1000)")
                        db.execSQL("INSERT INTO provider_configs VALUES ('OPENROUTER', 'Legacy OR', 'https://or', 'or', 0, 1, 0, NULL, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, StudioDatabase::class.java, dbFile.name)
            .addMigrations(StudioDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            StudioDatabase.seedDefaultProviders(migratedDb.providerConfigDao())
            val providers = migratedDb.providerConfigDao().getAllConfigs().map { it.providerId }
            assertFalse(providers.contains("GEMINI"))
            assertFalse(providers.contains("OPENROUTER"))
            assertTrue(providers.containsAll(listOf("GROQ", "CLOUDFLARE", "COHERE_TRIAL")))

            val details = migratedDb.projectDao().getProjectWithDetails("p3")!!
            assertEquals(1, details.sceneAudios.size)
            assertEquals("/tmp/raw.wav", details.sceneAudios.first().localAudioPath)
            assertEquals(null, details.sceneAudios.first().processedAudioPath)
            assertTrue(details.voiceComparisons.isEmpty())
        } finally {
            migratedDb.close()
            if (dbFile.exists()) dbFile.delete()
        }
    }

    // =========================================================================
    // 5. LIVE ENGINE DIAGNOSTIC CHECK (NON-MOCKED)
    // =========================================================================

    @Test
    fun realProviderTest_all5MyanmarTtsEnginesDiagnosticCheck_reportsStructuredStatus() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mediaStorage = MediaStorageManager(context)
        val liveClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()

        val keyStore = EncryptedApiKeyStore(context, JvmTestCryptoManager())
        val nara = NaraMiniTtsProvider(liveClient, mediaStorage)
        val edge = EdgeTtsProvider(liveClient, mediaStorage)
        val gtts = GoogleGttsProvider(liveClient, mediaStorage)
        val local = LocalMyanmarTtsProviders(context, liveClient, mediaStorage, nara)
        val pipeline = AudioProcessingPipeline(mediaStorage)
        val orchestrator = MyanmarTtsOrchestrator(keyStore, nara, edge, gtts, local, pipeline)

        val statuses = orchestrator.inspectAllEngines(NaraMiniTtsProvider.DEFAULT_HOST)
        assertEquals(5, statuses.size)
        statuses.forEach { st ->
            println("[LIVE_TTS_CHECK] ${st.engine.id} -> available=${st.isAvailable}, label=${st.statusLabel}, diag=${st.diagnosticMessage}")
            assertTrue(st.statusLabel.isNotBlank())
            assertTrue(st.diagnosticMessage.isNotBlank())
        }
        // Without a running local Python server on 127.0.0.1:8001, MyanmarTTS local MUST report unavailable
        val localStatus = statuses.first { it.engine == TtsEngineType.MYANMAR_TTS_LOCAL }
        assertFalse(localStatus.isAvailable)
    }

    // --- Test Helpers ---

    private fun responseJsonForPrompt(reqBody: String): String = when {
        reqBody.contains("Create a complete cinematic film production package") -> """
            {
              "title": "Moon Over Bagan",
              "summary": "A warm lantern story in Bagan.",
              "completeStory": "Full script in Burmese.",
              "characterRelationships": "U Kyaw guides Daw Aye.",
              "characters": [
                {
                  "name": "U Kyaw",
                  "role": "Artisan",
                  "ageDescription": "60s",
                  "appearance": "Kind weathered face",
                  "hairStyle": "Short silver hair",
                  "clothing": "Brown cotton shirt",
                  "bodyFeatures": "Warm hands",
                  "personality": "Patient",
                  "voiceDescription": "Warm baritone"
                }
              ],
              "scenes": [
                {
                  "sceneOrder": 1,
                  "title": "Lantern Shop",
                  "location": "Bagan",
                  "environment": "Candlelit bamboo workshop",
                  "mood": "Golden warm glow",
                  "cameraAngle": "Medium Shot",
                  "narration": "ပုဂံမြို့ရဲ့ ညနေခင်းမှာ မီးအိမ်လေးတွေ လင်းလာပါတယ်။",
                  "dialogue": "U Kyaw: မီးအိမ်လေး ထွန်းလိုက်ကြစို့။",
                  "imagePrompt": "Elderly Burmese craftsman lighting paper lantern in Bagan",
                  "negativePrompt": "blurry, watermark",
                  "durationSeconds": 10,
                  "characterNames": ["U Kyaw"]
                }
              ]
            }
        """.trimIndent()
        reqBody.contains("Improve and polish this film story") -> """
            {
              "title": "Moon Over Bagan (Director's Cut)",
              "summary": "Refined golden lantern tale in Bagan.",
              "completeStory": "Polished cinematic script.",
              "improvementNotes": "Strengthened dramatic hook and golden-hour imagery."
            }
        """.trimIndent()
        reqBody.contains("Create a richly detailed Character Bible profile") -> """
            {
              "name": "U Kyaw",
              "role": "Master Artisan",
              "ageDescription": "62 years old",
              "appearance": "Warm silver-haired Burmese elder with calm eyes",
              "hairStyle": "Neatly parted silver hair",
              "clothing": "Indigo cotton jacket and traditional paso",
              "bodyFeatures": "Calloused skilled hands",
              "personality": "Gentle and resilient",
              "voiceDescription": "Steady baritone"
            }
        """.trimIndent()
        reqBody.contains("Enhance and dramatize the dialogue") -> """
            {
              "narration": "ညနေခင်းရွှေရောင်အလင်းထဲမှာ မီးအိမ်များ တောက်ပလာသည်။",
              "dialogue": "U Kyaw: ဒီမီးအိမ်လေးက ငါတို့အိပ်မက်ကို လမ်းပြလိမ့်မယ်။"
            }
        """.trimIndent()
        reqBody.contains("Craft a production-grade cinematic English image generation prompt") -> """
            {
              "imagePrompt": "Cinematic 9:16 keyframe of golden paper lantern courtyard in Bagan twilight, volumetric amber rays",
              "negativePrompt": "blurry, extra fingers, text overlay",
              "cameraAngle": "Low Angle 35mm",
              "mood": "Luminous amber dusk"
            }
        """.trimIndent()
        else -> """
            {
              "sceneOrder": 1,
              "title": "Lantern Courtyard",
              "location": "Old Bagan",
              "environment": "Stone courtyard strung with amber lanterns",
              "mood": "Warm twilight glow",
              "cameraAngle": "Wide 24mm",
              "narration": "မီးအိမ်များ တစ်လုံးပြီးတစ်လုံး လင်းလာသည်။",
              "dialogue": "",
              "imagePrompt": "Ancient pagoda courtyard glowing with hanging paper lanterns",
              "negativePrompt": "blurry",
              "durationSeconds": 8,
              "characterNames": ["U Kyaw"]
            }
        """.trimIndent()
    }

    private fun wrapOpenAiJson(innerJson: String): String =
        """{"id":"chat-1","choices":[{"index":0,"message":{"role":"assistant","content":${org.json.JSONObject.quote(innerJson)}}}]}"""

    private fun mockJsonResponse(req: okhttp3.Request, code: Int, json: String): Response =
        mockBytesResponse(req, code, json.toByteArray(Charsets.UTF_8), "application/json")

    private fun mockBytesResponse(
        req: okhttp3.Request,
        code: Int,
        bytes: ByteArray,
        contentType: String
    ): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(if (code in 200..299) "OK" else "Error")
        .header("Content-Type", contentType)
        .body(bytes.toResponseBody(contentType.toMediaType()))
        .build()

    private fun createToneWavBytes(durationMs: Int, sampleRate: Int): ByteArray {
        val sampleCount = (sampleRate * durationMs) / 1000
        val dataSize = sampleCount * 2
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
        val pcm = ByteArray(dataSize)
        val buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (i in 0 until sampleCount) {
            val v = (sin(2.0 * Math.PI * 220.0 * i / sampleRate) * 12000.0).toInt().toShort()
            buf.put(v)
        }
        return header + pcm
    }
}
