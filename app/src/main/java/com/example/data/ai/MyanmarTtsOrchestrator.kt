package com.example.data.ai

import com.example.data.local.entity.VoiceComparisonEntryEntity
import com.example.data.media.AudioProcessingPipeline
import com.example.data.security.EncryptedApiKeyStore
import com.example.domain.model.AiProviderType
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Coordinates all 5 API-key-free Myanmar TTS engines:
 * 1. Nara Mini V1 (default)
 * 2. Microsoft Edge TTS
 * 3. Google Translate TTS (gTTS)
 * 4. freococo/MyanmarTTS (Local Python Runtime)
 * 5. freococo/F5-Myanmar-TTS (Voice Clone, CC BY-NC 4.0)
 *
 * Implements Smart Fallback: Default -> User-Configured Backup Engine ONLY.
 * NEVER switches to paid APIs. Preserves original generated audio and optionally saves
 * a separately normalized 48kHz WAV via AudioProcessingPipeline.
 */
class MyanmarTtsOrchestrator(
    private val keyStore: EncryptedApiKeyStore,
    private val naraProvider: NaraMiniTtsProvider,
    private val edgeProvider: EdgeTtsProvider,
    private val gttsProvider: GoogleGttsProvider,
    private val localProviders: LocalMyanmarTtsProviders,
    private val audioPipeline: AudioProcessingPipeline
) {
    suspend fun inspectAllEngines(naraSpaceHost: String): List<TtsEngineHealthStatus> = coroutineScope {
        val policy = keyStore.getPolicySnapshot()
        val ttsSettings = keyStore.getMultiTtsSnapshot()
        val hfToken = keyStore.getApiKey(AiProviderType.HUGGING_FACE)

        val jobs = listOf(
            async {
                val schema = naraProvider.inspectLiveSchema(naraSpaceHost, hfToken)
                TtsEngineHealthStatus(
                    engine = TtsEngineType.NARA_MINI_V1,
                    isAvailable = schema.isReachable,
                    statusLabel = if (schema.isReachable) "Online (${schema.endpointName})" else "Offline / Error",
                    availableVoices = schema.availableVoices,
                    diagnosticMessage = schema.diagnosticMessage,
                    hardwareNote = "Gradio Space (${schema.hostUrl})"
                )
            },
            async {
                edgeProvider.checkAvailability(ttsSettings.edgeBridgeUrl)
            },
            async {
                gttsProvider.checkAvailability()
            },
            async {
                localProviders.inspectEngineHealth(
                    engine = TtsEngineType.MYANMAR_TTS_LOCAL,
                    serverUrl = ttsSettings.myanmarTtsServerUrl,
                    commercialUseMode = policy.commercialUseMode,
                    hfToken = hfToken
                )
            },
            async {
                localProviders.inspectEngineHealth(
                    engine = TtsEngineType.F5_MYANMAR_TTS,
                    serverUrl = ttsSettings.f5MyanmarServerUrl,
                    commercialUseMode = policy.commercialUseMode,
                    hfToken = hfToken
                )
            }
        )
        jobs.awaitAll()
    }

    suspend fun synthesizeWithSmartFallback(
        text: String,
        preferredEngine: TtsEngineType?,
        voiceId: String,
        naraSpaceHost: String,
        allowBackupFallback: Boolean = true
    ): Result<TtsGenerationResult> {
        val ttsSettings = keyStore.getMultiTtsSnapshot()
        val policy = keyStore.getPolicySnapshot()
        val hfToken = keyStore.getApiKey(AiProviderType.HUGGING_FACE)

        val primaryEngine = preferredEngine ?: ttsSettings.defaultEngine
        val primaryResult = synthesizeSingleEngine(
            engine = primaryEngine,
            text = text,
            voiceId = voiceId,
            naraSpaceHost = naraSpaceHost,
            commercialUseMode = policy.commercialUseMode,
            hfToken = hfToken
        )

        if (primaryResult.isSuccess) {
            return postProcessPreservingOriginal(primaryResult.getOrThrow(), fallbackFrom = null)
        }

        val primaryErr = primaryResult.exceptionOrNull()
        val backupEngine = ttsSettings.backupEngine

        if (!allowBackupFallback || backupEngine == primaryEngine) {
            return Result.failure(primaryErr ?: IllegalStateException("${primaryEngine.shortName} failed."))
        }

        // Commercial guard: never fall back to F5-Myanmar-TTS (CC BY-NC 4.0) if Commercial Mode is ON
        if (backupEngine == TtsEngineType.F5_MYANMAR_TTS && policy.commercialUseMode) {
            return Result.failure(
                IllegalStateException(
                    "${primaryEngine.shortName} failed (${primaryErr?.message}). Backup F5-Myanmar-TTS skipped because Commercial Mode is active (CC BY-NC 4.0)."
                )
            )
        }

        val backupVoice = backupEngine.defaultVoices.first()
        val backupResult = synthesizeSingleEngine(
            engine = backupEngine,
            text = text,
            voiceId = backupVoice,
            naraSpaceHost = naraSpaceHost,
            commercialUseMode = policy.commercialUseMode,
            hfToken = hfToken
        )

        return if (backupResult.isSuccess) {
            postProcessPreservingOriginal(backupResult.getOrThrow(), fallbackFrom = primaryEngine)
        } else {
            val backupErr = backupResult.exceptionOrNull()?.message
            Result.failure(
                IllegalStateException(
                    "Default ${primaryEngine.shortName} failed (${primaryErr?.message}) AND Backup ${backupEngine.shortName} failed ($backupErr). No paid API fallback used."
                )
            )
        }
    }

    suspend fun synthesizeSingleEngine(
        engine: TtsEngineType,
        text: String,
        voiceId: String,
        naraSpaceHost: String,
        commercialUseMode: Boolean,
        hfToken: String?
    ): Result<TtsGenerationResult> {
        val ttsSettings = keyStore.getMultiTtsSnapshot()
        val chosenVoice = voiceId.ifBlank { engine.defaultVoices.first() }
        val startMs = System.currentTimeMillis()

        val raw = when (engine) {
            TtsEngineType.NARA_MINI_V1 -> naraProvider.synthesizeMyanmarSpeech(
                text = text,
                voiceId = chosenVoice,
                hostUrl = naraSpaceHost,
                hfToken = hfToken
            ).map {
                it.copy(
                    engineUsed = TtsEngineType.NARA_MINI_V1,
                    generationSpeedMs = System.currentTimeMillis() - startMs,
                    licenseNote = engine.licenseNote
                )
            }
            TtsEngineType.EDGE_TTS -> edgeProvider.synthesizeMyanmarSpeech(
                text = text,
                voiceId = chosenVoice,
                bridgeUrl = ttsSettings.edgeBridgeUrl
            )
            TtsEngineType.GOOGLE_GTTS -> gttsProvider.synthesizeMyanmarSpeech(
                text = text,
                voiceId = chosenVoice
            )
            TtsEngineType.MYANMAR_TTS_LOCAL -> localProviders.synthesizeMyanmarTtsLocal(
                text = text,
                voiceId = chosenVoice,
                serverUrl = ttsSettings.myanmarTtsServerUrl
            )
            TtsEngineType.F5_MYANMAR_TTS -> localProviders.synthesizeF5MyanmarTts(
                text = text,
                voiceId = chosenVoice,
                serverUrl = ttsSettings.f5MyanmarServerUrl,
                commercialUseMode = commercialUseMode,
                referenceAudioPath = ttsSettings.f5ReferenceAudioPath,
                referenceTranscript = ttsSettings.f5ReferenceTranscript,
                hfToken = hfToken
            )
        }
        return raw
    }

    suspend fun runComparisonAcrossAllEngines(
        projectId: String,
        testSentence: String,
        naraSpaceHost: String
    ): List<VoiceComparisonEntryEntity> = coroutineScope {
        val policy = keyStore.getPolicySnapshot()
        val hfToken = keyStore.getApiKey(AiProviderType.HUGGING_FACE)

        val tasks = TtsEngineType.entries.map { engine ->
            async {
                val startMs = System.currentTimeMillis()
                val res = synthesizeSingleEngine(
                    engine = engine,
                    text = testSentence,
                    voiceId = engine.defaultVoices.first(),
                    naraSpaceHost = naraSpaceHost,
                    commercialUseMode = policy.commercialUseMode,
                    hfToken = hfToken
                )
                val speedMs = System.currentTimeMillis() - startMs
                res.fold(
                    onSuccess = { tts ->
                        val processed = audioPipeline.processSeparately(tts.localAudioPath).getOrNull()
                        VoiceComparisonEntryEntity(
                            projectId = projectId,
                            engineId = engine.id,
                            engineName = engine.shortName,
                            voiceId = tts.voiceUsed,
                            testSentence = testSentence,
                            localAudioPath = tts.localAudioPath,
                            processedAudioPath = processed?.processedPath,
                            actualDurationMs = tts.actualDurationMs,
                            generationSpeedMs = speedMs,
                            networkDependency = engine.networkDependencyNote,
                            memoryUsageNote = engine.memoryUsageNote,
                            reliabilityNote = "Verified live synthesis (${tts.endpointUsed})",
                            isSuccess = true,
                            errorDetails = null
                        )
                    },
                    onFailure = { err ->
                        VoiceComparisonEntryEntity(
                            projectId = projectId,
                            engineId = engine.id,
                            engineName = engine.shortName,
                            voiceId = engine.defaultVoices.first(),
                            testSentence = testSentence,
                            localAudioPath = null,
                            processedAudioPath = null,
                            actualDurationMs = 0L,
                            generationSpeedMs = speedMs,
                            networkDependency = engine.networkDependencyNote,
                            memoryUsageNote = engine.memoryUsageNote,
                            reliabilityNote = "Failed — not available",
                            isSuccess = false,
                            errorDetails = err.message ?: "Synthesis failed."
                        )
                    }
                )
            }
        }
        tasks.awaitAll()
    }

    private suspend fun postProcessPreservingOriginal(
        raw: TtsGenerationResult,
        fallbackFrom: TtsEngineType?
    ): Result<TtsGenerationResult> {
        val processed = audioPipeline.processSeparately(raw.localAudioPath).getOrNull()
        return Result.success(
            raw.copy(
                processedAudioPath = processed?.processedPath,
                fallbackFromEngine = fallbackFrom
            )
        )
    }

    private class AbortFlowCollect : RuntimeException()
}
