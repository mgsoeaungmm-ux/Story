package com.example.di

import android.content.Context
import com.example.data.ai.AiOrchestrator
import com.example.data.ai.CloudflareAiProvider
import com.example.data.ai.CloudflareApiService
import com.example.data.ai.CohereAiProvider
import com.example.data.ai.CohereApiService
import com.example.data.ai.CustomHttpImageProvider
import com.example.data.ai.EdgeTtsProvider
import com.example.data.ai.GoogleGttsProvider
import com.example.data.ai.GroqAiProvider
import com.example.data.ai.GroqApiService
import com.example.data.ai.HuggingFaceImageProvider
import com.example.data.ai.ImageGenerationProvider
import com.example.data.ai.LocalMyanmarTtsProviders
import com.example.data.ai.MyanmarTtsOrchestrator
import com.example.data.ai.NaraMiniTtsProvider
import com.example.data.ai.SafeHttpClientFactory
import com.example.data.local.StudioDatabase
import com.example.data.media.AudioProcessingPipeline
import com.example.data.media.MediaStorageManager
import com.example.data.media.StudioAudioMixerPlayer
import com.example.data.media.VideoRenderingEngine
import com.example.data.repository.StudioRepository
import com.example.data.security.EncryptedApiKeyStore
import com.example.data.security.KeystoreCryptoManager
import com.example.domain.model.ImageProviderType
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: StudioDatabase by lazy {
        StudioDatabase.create(appContext)
    }

    val cryptoManager: KeystoreCryptoManager by lazy {
        KeystoreCryptoManager()
    }

    val encryptedApiKeyStore: EncryptedApiKeyStore by lazy {
        EncryptedApiKeyStore(appContext, cryptoManager)
    }

    val mediaStorageManager: MediaStorageManager by lazy {
        MediaStorageManager(appContext)
    }

    val audioProcessingPipeline: AudioProcessingPipeline by lazy {
        AudioProcessingPipeline(mediaStorageManager)
    }

    val audioMixerPlayer: StudioAudioMixerPlayer by lazy {
        StudioAudioMixerPlayer()
    }

    val videoRenderingEngine: VideoRenderingEngine by lazy {
        VideoRenderingEngine(appContext)
    }

    private val okHttpClient by lazy { SafeHttpClientFactory.create() }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val groqApiService: GroqApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.groq.com/openai/v1/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GroqApiService::class.java)
    }

    private val cloudflareApiService: CloudflareApiService by lazy {
        Retrofit.Builder()
            .baseUrl(CloudflareAiProvider.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CloudflareApiService::class.java)
    }

    private val cohereApiService: CohereApiService by lazy {
        Retrofit.Builder()
            .baseUrl(CohereAiProvider.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CohereApiService::class.java)
    }

    private val groqProvider by lazy { GroqAiProvider(groqApiService) }
    private val cloudflareProvider by lazy { CloudflareAiProvider(cloudflareApiService) }
    private val cohereProvider by lazy { CohereAiProvider(cohereApiService) }

    val huggingFaceImageProvider by lazy {
        HuggingFaceImageProvider(okHttpClient, mediaStorageManager)
    }

    val customHttpImageProvider by lazy {
        CustomHttpImageProvider(okHttpClient, mediaStorageManager)
    }

    val naraMiniTtsProvider by lazy {
        NaraMiniTtsProvider(okHttpClient, mediaStorageManager)
    }

    val edgeTtsProvider by lazy {
        EdgeTtsProvider(okHttpClient, mediaStorageManager)
    }

    val googleGttsProvider by lazy {
        GoogleGttsProvider(okHttpClient, mediaStorageManager)
    }

    val localMyanmarTtsProviders by lazy {
        LocalMyanmarTtsProviders(
            context = appContext,
            httpClient = okHttpClient,
            mediaStorage = mediaStorageManager,
            naraTtsProvider = naraMiniTtsProvider
        )
    }

    val myanmarTtsOrchestrator by lazy {
        MyanmarTtsOrchestrator(
            keyStore = encryptedApiKeyStore,
            naraProvider = naraMiniTtsProvider,
            edgeProvider = edgeTtsProvider,
            gttsProvider = googleGttsProvider,
            localProviders = localMyanmarTtsProviders,
            audioPipeline = audioProcessingPipeline
        )
    }

    fun getImageProvider(type: ImageProviderType): ImageGenerationProvider? = when (type) {
        ImageProviderType.HUGGING_FACE -> huggingFaceImageProvider
        ImageProviderType.CUSTOM_HTTP -> customHttpImageProvider
        ImageProviderType.MANUAL_UPLOAD -> null
    }

    val aiOrchestrator: AiOrchestrator by lazy {
        AiOrchestrator(
            groqProvider = groqProvider,
            cloudflareProvider = cloudflareProvider,
            cohereProvider = cohereProvider,
            providerConfigDao = database.providerConfigDao(),
            keyStore = encryptedApiKeyStore
        )
    }

    val repository: StudioRepository by lazy {
        StudioRepository(
            database = database,
            keyStore = encryptedApiKeyStore,
            aiOrchestrator = aiOrchestrator,
            mediaStorage = mediaStorageManager,
            hfImageProvider = huggingFaceImageProvider,
            customImageProvider = customHttpImageProvider,
            naraTtsProvider = naraMiniTtsProvider,
            ttsOrchestrator = myanmarTtsOrchestrator,
            localTtsProviders = localMyanmarTtsProviders,
            audioPipeline = audioProcessingPipeline
        )
    }
}
