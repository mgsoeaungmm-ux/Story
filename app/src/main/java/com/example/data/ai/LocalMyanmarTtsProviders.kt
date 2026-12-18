package com.example.data.ai

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import com.example.data.media.MediaStorageManager
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Provides clean Android integration for:
 * 1. `freococo/MyanmarTTS` (~63 MB fp16, CC0-1.0)
 * 2. `freococo/F5-Myanmar-TTS` (~674 MB fp16, CC BY-NC 4.0, zero-shot voice cloning)
 *
 * IMPORTANT: No Python/PyTorch runtime is bundled into the Android APK.
 * - Offline execution ONLY works when the user runs a local or LAN Python runtime (`myanmartts` / `f5-myanmar-tts`).
 * - F5-Myanmar-TTS also supports the public Gradio Demo Space (`freococo/F5-Myanmar-TTS-Demo`) without an API key,
 *   while strictly enforcing CC BY-NC 4.0 Non-Commercial blocking when Commercial Mode is ON.
 */
class LocalMyanmarTtsProviders(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val mediaStorage: MediaStorageManager,
    private val naraTtsProvider: NaraMiniTtsProvider
) {
    private val modelsBaseDir: File
        get() = File(context.filesDir, "tts_models").apply { mkdirs() }

    fun getModelCacheDir(engine: TtsEngineType): File =
        File(modelsBaseDir, engine.id.lowercase()).apply { mkdirs() }

    fun getCachedModelBytes(engine: TtsEngineType): Long {
        val dir = getModelCacheDir(engine)
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun inspectDeviceHardwareSummary(): Pair<Long, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        } else 0L

        val stat = StatFs(context.filesDir.absolutePath)
        val freeStorageMb = stat.availableBytes / (1024L * 1024L)
        return totalRamMb to freeStorageMb
    }

    suspend fun inspectEngineHealth(
        engine: TtsEngineType,
        serverUrl: String,
        commercialUseMode: Boolean,
        hfToken: String? = null
    ): TtsEngineHealthStatus = withContext(Dispatchers.IO) {
        require(engine == TtsEngineType.MYANMAR_TTS_LOCAL || engine == TtsEngineType.F5_MYANMAR_TTS)
        val (ramMb, freeStorageMb) = inspectDeviceHardwareSummary()
        val cachedBytes = getCachedModelBytes(engine)
        val hwNote = "RAM: ${ramMb}MB • Free Storage: ${freeStorageMb}MB • Cached Weights: ${cachedBytes / (1024 * 1024)}MB / ~${engine.estimatedModelSizeMb}MB"

        if (engine == TtsEngineType.F5_MYANMAR_TTS && commercialUseMode) {
            return@withContext TtsEngineHealthStatus(
                engine = engine,
                isAvailable = false,
                isBlockedByCommercialMode = true,
                statusLabel = "Blocked (CC BY-NC 4.0)",
                availableVoices = engine.defaultVoices,
                diagnosticMessage = "Disabled in Commercial Mode: freococo/F5-Myanmar-TTS (~674 MB) is licensed under CC BY-NC 4.0 (Non-Commercial Only).",
                modelCachedBytes = cachedBytes,
                hardwareNote = hwNote
            )
        }

        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext TtsEngineHealthStatus(
                engine = engine,
                isAvailable = false,
                statusLabel = "Runtime URL Missing",
                availableVoices = engine.defaultVoices,
                diagnosticMessage = "No local runtime or Gradio host URL configured. Offline inference requires a running local Python runtime.",
                modelCachedBytes = cachedBytes,
                hardwareNote = hwNote
            )
        }

        // Check Gradio Space or Local FastAPI server health
        if (cleanUrl.contains(".hf.space", ignoreCase = true) || cleanUrl.contains("gradio", ignoreCase = true)) {
            val schema = naraTtsProvider.inspectLiveSchema(cleanUrl, hfToken)
            return@withContext TtsEngineHealthStatus(
                engine = engine,
                isAvailable = schema.isReachable,
                statusLabel = if (schema.isReachable) "Online Space Ready" else "Space Offline",
                availableVoices = engine.defaultVoices,
                diagnosticMessage = if (schema.isReachable) {
                    "Verified ${engine.shortName} Gradio API (${schema.endpointName}). License: ${engine.licenseNote}"
                } else {
                    schema.diagnosticMessage
                },
                modelCachedBytes = cachedBytes,
                hardwareNote = hwNote
            )
        }

        val localProbe = probeLocalHttpRuntime(cleanUrl)
        if (localProbe.isSuccess) {
            TtsEngineHealthStatus(
                engine = engine,
                isAvailable = true,
                statusLabel = "Local Runtime Connected",
                availableVoices = engine.defaultVoices,
                diagnosticMessage = localProbe.getOrThrow(),
                modelCachedBytes = cachedBytes,
                hardwareNote = hwNote
            )
        } else {
            val extraStorageWarn = if (engine == TtsEngineType.F5_MYANMAR_TTS && freeStorageMb in 1..899) {
                " Low storage for ~674 MB checkpoint."
            } else ""
            TtsEngineHealthStatus(
                engine = engine,
                isAvailable = false,
                statusLabel = "Local Runtime Not Running",
                availableVoices = engine.defaultVoices,
                diagnosticMessage = "Local Python runtime unavailable at $cleanUrl (${localProbe.exceptionOrNull()?.message}). " +
                    "APK does not bundle Python/PyTorch; run companion server on device/LAN or configure valid URL.$extraStorageWarn",
                modelCachedBytes = cachedBytes,
                hardwareNote = hwNote
            )
        }
    }

    /**
     * Checks Hugging Face repo metadata and downloads weights into `filesDir/tts_models/<engine>/`
     * with storage safety checks (~63 MB for MyanmarTTS, ~674 MB for F5-Myanmar-TTS).
     */
    suspend fun downloadAndCacheModelWeights(
        engine: TtsEngineType,
        hfToken: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val repoId = when (engine) {
            TtsEngineType.MYANMAR_TTS_LOCAL -> "freococo/MyanmarTTS"
            TtsEngineType.F5_MYANMAR_TTS -> "freococo/F5-Myanmar-TTS"
            else -> return@withContext Result.failure(IllegalArgumentException("Model download applies only to MyanmarTTS / F5-Myanmar-TTS."))
        }
        val (_, freeStorageMb) = inspectDeviceHardwareSummary()
        val requiredMb = engine.estimatedModelSizeMb + 150
        if (freeStorageMb in 1 until requiredMb.toLong()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Insufficient device storage for $repoId: requires ~${engine.estimatedModelSizeMb} MB + 150 MB headroom (${freeStorageMb} MB available)."
                )
            )
        }

        runCatching {
            val apiUrl = "https://huggingface.co/api/models/$repoId"
            val metaReq = Request.Builder().url(apiUrl).get().apply {
                if (!hfToken.isNullOrBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
            }.build()
            val siblings = httpClient.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Hugging Face model metadata HTTP ${resp.code} for $repoId.")
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                root.optJSONArray("siblings") ?: JSONArray()
            }

            val candidateFiles = mutableListOf<String>()
            for (i in 0 until siblings.length()) {
                val rfilename = siblings.optJSONObject(i)?.optString("rfilename").orEmpty()
                if (rfilename.endsWith(".json") || rfilename.endsWith(".txt") ||
                    rfilename.endsWith(".pt") || rfilename.endsWith(".safetensors") ||
                    rfilename.endsWith(".pth")
                ) {
                    candidateFiles.add(rfilename)
                }
            }
            if (candidateFiles.isEmpty()) {
                throw IllegalStateException("No downloadable weight/config files listed in $repoId.")
            }

            val cacheDir = getModelCacheDir(engine)
            // Download config/vocab/weight files up to safety cap; large .safetensors/.pt stream cleanly
            val targetFiles = candidateFiles.sortedBy {
                if (it.endsWith(".json") || it.endsWith(".txt")) 0 else 1
            }.take(4)

            var totalBytes = 0L
            for (fileName in targetFiles) {
                val dlUrl = "https://huggingface.co/$repoId/resolve/main/$fileName"
                val dlReq = Request.Builder().url(dlUrl).get().apply {
                    if (!hfToken.isNullOrBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }.build()
                httpClient.newCall(dlReq).execute().use { dlResp ->
                    if (!dlResp.isSuccessful) {
                        throw IllegalStateException("Failed downloading $fileName (HTTP ${dlResp.code}).")
                    }
                    val outFile = File(cacheDir, fileName.replace("/", "_"))
                    dlResp.body?.byteStream()?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                output.write(buf, 0, read)
                                totalBytes += read
                            }
                        }
                    }
                }
            }
            "Cached ${targetFiles.size} file(s) (${totalBytes / (1024 * 1024)} MB) for $repoId. Note: Local Python runtime is still needed for offline inference."
        }
    }

    suspend fun synthesizeMyanmarTtsLocal(
        text: String,
        voiceId: String,
        serverUrl: String
    ): Result<TtsGenerationResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Narration text cannot be empty."))
        }
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("freococo/MyanmarTTS local runtime URL is empty. Offline TTS requires a running local Python runtime (pip install myanmartts).")
            )
        }
        val startMs = System.currentTimeMillis()
        synthesizeViaLocalHttpRuntime(
            engine = TtsEngineType.MYANMAR_TTS_LOCAL,
            text = cleanText,
            voiceId = voiceId,
            serverUrl = cleanUrl,
            refAudioPath = null,
            refTranscript = null,
            startMs = startMs
        )
    }

    suspend fun synthesizeF5MyanmarTts(
        text: String,
        voiceId: String,
        serverUrl: String,
        commercialUseMode: Boolean,
        referenceAudioPath: String? = null,
        referenceTranscript: String? = null,
        hfToken: String? = null
    ): Result<TtsGenerationResult> = withContext(Dispatchers.IO) {
        if (commercialUseMode) {
            return@withContext Result.failure(
                IllegalStateException("F5-Myanmar-TTS is blocked in Commercial Mode (License: CC BY-NC 4.0 Non-Commercial Only).")
            )
        }
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Narration text cannot be empty."))
        }
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("F5-Myanmar-TTS host URL is empty. Configure Gradio Space or local f5-myanmar-tts runtime.")
            )
        }

        val startMs = System.currentTimeMillis()
        if (cleanUrl.contains(".hf.space", ignoreCase = true) || cleanUrl.contains("gradio", ignoreCase = true)) {
            return@withContext synthesizeF5ViaGradioSpace(
                text = cleanText,
                voiceId = voiceId,
                spaceUrl = cleanUrl,
                refTranscript = referenceTranscript,
                hfToken = hfToken,
                startMs = startMs
            )
        }

        synthesizeViaLocalHttpRuntime(
            engine = TtsEngineType.F5_MYANMAR_TTS,
            text = cleanText,
            voiceId = voiceId,
            serverUrl = cleanUrl,
            refAudioPath = referenceAudioPath,
            refTranscript = referenceTranscript,
            startMs = startMs
        )
    }

    private suspend fun synthesizeF5ViaGradioSpace(
        text: String,
        voiceId: String,
        spaceUrl: String,
        refTranscript: String?,
        hfToken: String?,
        startMs: Long
    ): Result<TtsGenerationResult> {
        val schema = naraTtsProvider.inspectLiveSchema(spaceUrl, hfToken)
        if (!schema.isReachable || schema.endpointName.isBlank()) {
            return Result.failure(
                IllegalStateException("F5-Myanmar-TTS Space unreachable: ${schema.diagnosticMessage}")
            )
        }
        val cleanEndpoint = if (schema.endpointName.startsWith("/")) schema.endpointName else "/${schema.endpointName}"
        val callUrl = "$spaceUrl${schema.callPrefix}$cleanEndpoint"

        val arr = JSONArray()
        if (schema.parameterNames.isEmpty()) {
            arr.put(text)
        } else {
            var textPlaced = false
            schema.parameterNames.forEachIndexed { idx, pName ->
                val defVal = schema.parameterDefaults.getOrNull(idx)
                when {
                    !textPlaced && (pName.contains("gen_text", true) || pName.contains("text", true) || idx == 0) -> {
                        arr.put(text)
                        textPlaced = true
                    }
                    pName.contains("ref_text", true) && !refTranscript.isNullOrBlank() -> {
                        arr.put(refTranscript)
                    }
                    defVal != null -> arr.put(defVal)
                    else -> arr.put(JSONObject.NULL)
                }
            }
        }

        return runCatching {
            val postPayload = JSONObject().put("data", arr).toString()
            val postReq = Request.Builder()
                .url(callUrl)
                .post(postPayload.toRequestBody("application/json".toMediaType()))
                .apply {
                    if (!hfToken.isNullOrBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
                }
                .build()
            val eventId = httpClient.newCall(postReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("F5 Space HTTP ${resp.code}: ${body.take(140)}")
                JSONObject(body).optString("event_id").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("F5 Space returned no event_id.")
            }

            val sseReq = Request.Builder().url("$callUrl/$eventId").get().apply {
                if (!hfToken.isNullOrBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
            }.build()
            val audioFileUrl = httpClient.newCall(sseReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("F5 SSE failed (${resp.code}).")
                naraTtsProvider.extractAudioUrlFromGradioSse(body, spaceUrl)
            }

            val dlReq = Request.Builder().url(audioFileUrl).get().apply {
                if (!hfToken.isNullOrBlank()) header("Authorization", "Bearer ${hfToken.trim()}")
            }.build()
            val audioBytes = httpClient.newCall(dlReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("F5 audio download failed (${resp.code}).")
                resp.body?.bytes()?.takeIf { it.isNotEmpty() }
                    ?: throw IllegalStateException("F5 audio response was empty.")
            }

            val ext = if (audioFileUrl.contains(".mp3", true)) "mp3" else "wav"
            val saved = mediaStorage.saveAudioBytes(audioBytes, ext, prefix = "f5_myanmar")
            val duration = mediaStorage.measureActualDurationMs(saved.absolutePath)
            if (duration <= 0L) throw IllegalStateException("F5 audio saved but duration could not be verified.")

            TtsGenerationResult(
                localAudioPath = saved.absolutePath,
                actualDurationMs = duration,
                endpointUsed = "$cleanEndpoint (${schema.schemaSource})",
                voiceUsed = voiceId,
                engineUsed = TtsEngineType.F5_MYANMAR_TTS,
                generationSpeedMs = System.currentTimeMillis() - startMs,
                licenseNote = TtsEngineType.F5_MYANMAR_TTS.licenseNote
            )
        }
    }

    private suspend fun synthesizeViaLocalHttpRuntime(
        engine: TtsEngineType,
        text: String,
        voiceId: String,
        serverUrl: String,
        refAudioPath: String?,
        refTranscript: String?,
        startMs: Long
    ): Result<TtsGenerationResult> = runCatching {
        val refFile = refAudioPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
        val endpoint = "$serverUrl/tts"

        val request = if (refFile != null && engine == TtsEngineType.F5_MYANMAR_TTS) {
            val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("text", text)
                .addFormDataPart("voice", voiceId)
                .addFormDataPart("ref_text", refTranscript.orEmpty())
                .addFormDataPart(
                    "ref_audio",
                    refFile.name,
                    refFile.asRequestBody("audio/wav".toMediaType())
                )
                .build()
            Request.Builder().url(endpoint).post(multipart).build()
        } else {
            val json = JSONObject().apply {
                put("text", text)
                put("voice", voiceId)
                if (!refTranscript.isNullOrBlank()) put("ref_text", refTranscript)
            }.toString()
            Request.Builder().url(endpoint)
                .post(json.toRequestBody("application/json".toMediaType()))
                .build()
        }

        val audioBytes = httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                throw IllegalStateException("${engine.shortName} local server returned HTTP ${resp.code} at $endpoint.")
            }
            if (body.isEmpty()) {
                throw IllegalStateException("${engine.shortName} local server returned empty audio.")
            }
            body
        }

        val prefix = if (engine == TtsEngineType.F5_MYANMAR_TTS) "f5_local" else "myanmartts_local"
        val saved = mediaStorage.saveAudioBytes(audioBytes, "wav", prefix = prefix)
        val duration = mediaStorage.measureActualDurationMs(saved.absolutePath)
        if (duration <= 0L) {
            throw IllegalStateException("${engine.shortName} output audio duration could not be verified.")
        }

        TtsGenerationResult(
            localAudioPath = saved.absolutePath,
            actualDurationMs = duration,
            endpointUsed = endpoint,
            voiceUsed = voiceId,
            engineUsed = engine,
            generationSpeedMs = System.currentTimeMillis() - startMs,
            licenseNote = engine.licenseNote
        )
    }.recoverCatching { err ->
        throw IllegalStateException(
            "${engine.shortName} unavailable: ${err.message}. Note: Offline execution only works when your local Python runtime (${if (engine == TtsEngineType.F5_MYANMAR_TTS) "f5-myanmar-tts" else "myanmartts"}) is actively running at $serverUrl."
        )
    }

    private fun probeLocalHttpRuntime(serverUrl: String): Result<String> = runCatching {
        val candidates = listOf("$serverUrl/health", "$serverUrl/docs", serverUrl)
        var lastError: Throwable? = null
        for (url in candidates) {
            val attempt = runCatching {
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) return@runCatching "Local runtime alive at $url (HTTP ${resp.code})"
                    throw IllegalStateException("HTTP ${resp.code}")
                }
            }
            if (attempt.isSuccess) return attempt
            lastError = attempt.exceptionOrNull()
        }
        throw lastError ?: IllegalStateException("Connection refused")
    }
}
