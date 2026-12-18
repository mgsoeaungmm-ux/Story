package com.example.data.ai

import com.example.data.media.MediaStorageManager
import com.example.domain.model.GradioSchemaInfo
import com.example.domain.model.TtsGenerationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Nara Mini V1 Myanmar TTS client (`YeeNyunn/nara-mini-v1`).
 * Dynamically inspects `/gradio_api/info` (and fallback `/gradio_api/openapi.json`)
 * before calling `/gradio_api/call{endpoint}` so no unverified `/tts` paths are guessed.
 */
class NaraMiniTtsProvider(
    private val httpClient: OkHttpClient,
    private val mediaStorage: MediaStorageManager
) {
    suspend fun inspectLiveSchema(
        hostUrl: String = DEFAULT_HOST,
        hfToken: String? = null
    ): GradioSchemaInfo = withContext(Dispatchers.IO) {
        val cleanHost = hostUrl.trim().trimEnd('/').ifBlank { DEFAULT_HOST }

        // 1. Primary schema check: /gradio_api/info
        val infoResp = executeGet("$cleanHost/gradio_api/info", hfToken)
        if (infoResp.isSuccess) {
            val parsed = parseGradioInfoJson(cleanHost, infoResp.getOrThrow(), "/gradio_api/call")
            if (parsed != null) return@withContext parsed
        }

        // 2. Alternative schema check: /gradio_api/openapi.json
        val openApiResp = executeGet("$cleanHost/gradio_api/openapi.json", hfToken)
        if (openApiResp.isSuccess) {
            val parsed = parseOpenApiSchema(cleanHost, openApiResp.getOrThrow())
            if (parsed != null) return@withContext parsed
        }

        // 3. Legacy Gradio /info fallback check (never assumes /tts)
        val legacyInfo = executeGet("$cleanHost/info", hfToken)
        if (legacyInfo.isSuccess) {
            val parsed = parseGradioInfoJson(cleanHost, legacyInfo.getOrThrow(), "/call")
            if (parsed != null) return@withContext parsed
        }

        val errReason = infoResp.exceptionOrNull()?.message
            ?: openApiResp.exceptionOrNull()?.message
            ?: "Space unreachable or sleeping."

        GradioSchemaInfo(
            hostUrl = cleanHost,
            isReachable = false,
            endpointName = "",
            callPrefix = "/gradio_api/call",
            parameterNames = emptyList(),
            parameterDefaults = emptyList(),
            availableVoices = DEFAULT_NARA_VOICES,
            authRequired = errReason.contains("401") || errReason.contains("403"),
            schemaSource = "unavailable",
            diagnosticMessage = "Nara Mini V1 Space schema check failed: $errReason"
        )
    }

    suspend fun synthesizeMyanmarSpeech(
        text: String,
        voiceId: String,
        hostUrl: String = DEFAULT_HOST,
        hfToken: String? = null
    ): Result<TtsGenerationResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Narration text cannot be empty."))
        }
        val cleanHost = hostUrl.trim().trimEnd('/').ifBlank { DEFAULT_HOST }
        val schema = inspectLiveSchema(cleanHost, hfToken)
        if (!schema.isReachable || schema.endpointName.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException(schema.diagnosticMessage)
            )
        }

        val cleanEndpoint = if (schema.endpointName.startsWith("/")) {
            schema.endpointName
        } else {
            "/${schema.endpointName}"
        }
        val callUrl = "$cleanHost${schema.callPrefix}$cleanEndpoint"
        val dataArray = buildSchemaAlignedDataArray(schema, cleanText, voiceId)

        val postPayload = JSONObject().apply {
            put("data", dataArray)
        }.toString()

        val postReqBuilder = Request.Builder()
            .url(callUrl)
            .post(postPayload.toRequestBody("application/json".toMediaType()))
        if (!hfToken.isNullOrBlank()) {
            postReqBuilder.header("Authorization", "Bearer ${hfToken.trim()}")
        }

        val eventId = runCatching {
            httpClient.newCall(postReqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("TTS Call rejected (${resp.code}): ${extractErrorText(body)}")
                }
                JSONObject(body).optString("event_id").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Gradio call did not return event_id.")
            }
        }.getOrElse { return@withContext Result.failure(it) }

        val sseUrl = "$callUrl/$eventId"
        val sseReqBuilder = Request.Builder().url(sseUrl).get()
        if (!hfToken.isNullOrBlank()) {
            sseReqBuilder.header("Authorization", "Bearer ${hfToken.trim()}")
        }

        val audioFileUrl = runCatching {
            httpClient.newCall(sseReqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("TTS SSE stream failed (${resp.code}).")
                }
                extractAudioUrlFromGradioSse(body, cleanHost)
            }
        }.getOrElse { return@withContext Result.failure(it) }

        val audioBytes = runCatching {
            val dlBuilder = Request.Builder().url(audioFileUrl).get()
            if (!hfToken.isNullOrBlank()) {
                dlBuilder.header("Authorization", "Bearer ${hfToken.trim()}")
            }
            httpClient.newCall(dlBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Failed to download TTS audio (${resp.code}).")
                }
                resp.body?.bytes()?.takeIf { it.isNotEmpty() }
                    ?: throw IllegalStateException("Downloaded TTS audio file was empty.")
            }
        }.getOrElse { return@withContext Result.failure(it) }

        val ext = when {
            audioFileUrl.contains(".mp3", ignoreCase = true) -> "mp3"
            audioFileUrl.contains(".ogg", ignoreCase = true) -> "ogg"
            else -> "wav"
        }
        val savedFile = mediaStorage.saveAudioBytes(audioBytes, ext, prefix = "nara_tts")
        val actualDurationMs = mediaStorage.measureActualDurationMs(savedFile.absolutePath)
        if (actualDurationMs <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("TTS file saved but audio duration could not be verified.")
            )
        }

        Result.success(
            TtsGenerationResult(
                localAudioPath = savedFile.absolutePath,
                actualDurationMs = actualDurationMs,
                endpointUsed = "$cleanEndpoint (${schema.schemaSource})",
                voiceUsed = voiceId
            )
        )
    }

    internal fun parseGradioInfoJson(
        hostUrl: String,
        rawJson: String,
        callPrefix: String
    ): GradioSchemaInfo? {
        return runCatching {
            val root = JSONObject(rawJson)
            val named = root.optJSONObject("named_endpoints") ?: return@runCatching null
            val keys = named.keys().asSequence().toList()
            if (keys.isEmpty()) return@runCatching null

            // Prefer synthesize/generate/tts/predict endpoint names
            val chosenKey = keys.firstOrNull {
                it.contains("tts", ignoreCase = true) ||
                    it.contains("synth", ignoreCase = true) ||
                    it.contains("gen", ignoreCase = true) ||
                    it.contains("speak", ignoreCase = true)
            } ?: keys.first()

            val endpointObj = named.optJSONObject(chosenKey) ?: return@runCatching null
            val params = endpointObj.optJSONArray("parameters") ?: JSONArray()
            val paramNames = mutableListOf<String>()
            val paramDefaults = mutableListOf<Any?>()
            val voices = mutableListOf<String>()

            for (i in 0 until params.length()) {
                val p = params.optJSONObject(i) ?: continue
                val pName = p.optString("parameter_name", p.optString("label", "param_$i"))
                paramNames.add(pName)
                val defVal = if (p.has("parameter_default") && !p.isNull("parameter_default")) {
                    p.get("parameter_default")
                } else {
                    null
                }
                paramDefaults.add(defVal)

                val typeObj = p.optJSONObject("type")
                val enumArr = typeObj?.optJSONArray("enum")
                    ?: p.optJSONArray("choices")
                if (enumArr != null && (pName.contains("voice", true) || pName.contains("speaker", true) || i == 1)) {
                    for (j in 0 until enumArr.length()) {
                        val v = enumArr.optString(j)
                        if (v.isNotBlank()) voices.add(v)
                    }
                }
            }

            GradioSchemaInfo(
                hostUrl = hostUrl,
                isReachable = true,
                endpointName = chosenKey,
                callPrefix = callPrefix,
                parameterNames = paramNames,
                parameterDefaults = paramDefaults,
                availableVoices = voices.ifEmpty { DEFAULT_NARA_VOICES },
                authRequired = false,
                schemaSource = "/gradio_api/info",
                diagnosticMessage = "Live schema verified: $chosenKey (${paramNames.joinToString(", ")})"
            )
        }.getOrNull()
    }

    internal fun parseOpenApiSchema(hostUrl: String, rawJson: String): GradioSchemaInfo? {
        return runCatching {
            val root = JSONObject(rawJson)
            val paths = root.optJSONObject("paths") ?: return@runCatching null
            val callPaths = paths.keys().asSequence()
                .filter { it.contains("/call/") && !it.contains("{") }
                .toList()
            val chosenPath = callPaths.firstOrNull() ?: return@runCatching null
            val endpointName = "/" + chosenPath.substringAfter("/call/").trimStart('/')
            val prefix = if (chosenPath.startsWith("/gradio_api")) "/gradio_api/call" else "/call"

            GradioSchemaInfo(
                hostUrl = hostUrl,
                isReachable = true,
                endpointName = endpointName,
                callPrefix = prefix,
                parameterNames = listOf("text", "voice"),
                parameterDefaults = listOf("", DEFAULT_NARA_VOICES.first()),
                availableVoices = DEFAULT_NARA_VOICES,
                authRequired = false,
                schemaSource = "/gradio_api/openapi.json",
                diagnosticMessage = "OpenAPI schema verified: $chosenPath"
            )
        }.getOrNull()
    }

    internal fun buildSchemaAlignedDataArray(
        schema: GradioSchemaInfo,
        text: String,
        voiceId: String
    ): JSONArray {
        val arr = JSONArray()
        if (schema.parameterNames.isEmpty()) {
            arr.put(text)
            arr.put(voiceId)
            return arr
        }
        var textAssigned = false
        var voiceAssigned = false
        schema.parameterNames.forEachIndexed { idx, name ->
            val defaultVal = schema.parameterDefaults.getOrNull(idx)
            when {
                !textAssigned && (name.contains("text", true) || name.contains("input", true) || idx == 0) -> {
                    arr.put(text)
                    textAssigned = true
                }
                !voiceAssigned && (name.contains("voice", true) || name.contains("speaker", true) || idx == 1) -> {
                    arr.put(voiceId)
                    voiceAssigned = true
                }
                defaultVal != null -> arr.put(defaultVal)
                else -> arr.put(JSONObject.NULL)
            }
        }
        return arr
    }

    internal fun extractAudioUrlFromGradioSse(sseBody: String, hostUrl: String): String {
        val lines = sseBody.lines()
        var currentEvent = ""
        var lastError = ""
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("event:")) {
                currentEvent = trimmed.removePrefix("event:").trim()
            } else if (trimmed.startsWith("data:")) {
                val jsonPayload = trimmed.removePrefix("data:").trim()
                if (currentEvent == "error") {
                    lastError = jsonPayload
                } else if (currentEvent == "complete" || jsonPayload.startsWith("[")) {
                    val url = parseGradioOutputArrayForUrl(jsonPayload, hostUrl)
                    if (url != null) return url
                }
            }
        }
        if (lastError.isNotBlank()) {
            throw IllegalStateException("Nara Mini V1 returned error: $lastError")
        }
        throw IllegalStateException("Gradio SSE stream completed without an audio file output.")
    }

    private fun parseGradioOutputArrayForUrl(jsonPayload: String, hostUrl: String): String? {
        return runCatching {
            val arr = JSONArray(jsonPayload)
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                if (item is JSONObject) {
                    val directUrl = item.optString("url")
                    if (directUrl.startsWith("http")) return@runCatching directUrl
                    val path = item.optString("path")
                    if (path.isNotBlank()) {
                        return@runCatching "$hostUrl/gradio_api/file=$path"
                    }
                } else if (item is String && (item.startsWith("http") || item.endsWith(".wav") || item.endsWith(".mp3"))) {
                    return@runCatching if (item.startsWith("http")) item else "$hostUrl/gradio_api/file=$item"
                }
            }
            null
        }.getOrNull()
    }

    private fun executeGet(url: String, hfToken: String?): Result<String> {
        return runCatching {
            val reqBuilder = Request.Builder().url(url).get()
            if (!hfToken.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${hfToken.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} from $url")
                }
                body
            }
        }
    }

    private fun extractErrorText(raw: String): String {
        return runCatching {
            JSONObject(raw).optString("detail", raw.take(160))
        }.getOrDefault(raw.take(160))
    }

    companion object {
        const val DEFAULT_HOST = "https://hugging-apps-nara-mini-v1-tts.hf.space"
        val DEFAULT_NARA_VOICES = listOf("shoon", "thazin", "ko-banyar", "htet-myat")
    }
}
