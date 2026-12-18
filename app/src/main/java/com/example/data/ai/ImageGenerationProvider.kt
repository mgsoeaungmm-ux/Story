package com.example.data.ai

import android.util.Base64
import com.example.data.media.MediaStorageManager
import com.example.domain.model.ImageGenerationRequest
import com.example.domain.model.ImageProviderCheckResult
import com.example.domain.model.ImageProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

interface ImageGenerationProvider {
    val providerType: ImageProviderType
    val supportsReferenceConditioning: Boolean

    suspend fun checkAvailability(
        apiKey: String?,
        modelId: String,
        customEndpointUrl: String? = null
    ): ImageProviderCheckResult

    suspend fun generateImage(
        request: ImageGenerationRequest,
        apiKey: String?,
        customEndpointUrl: String? = null
    ): Result<File>
}

class HuggingFaceImageProvider(
    private val httpClient: OkHttpClient,
    private val mediaStorage: MediaStorageManager
) : ImageGenerationProvider {

    override val providerType: ImageProviderType = ImageProviderType.HUGGING_FACE
    override val supportsReferenceConditioning: Boolean = false

    override suspend fun checkAvailability(
        apiKey: String?,
        modelId: String,
        customEndpointUrl: String?
    ): ImageProviderCheckResult = withContext(Dispatchers.IO) {
        val cleanModel = modelId.trim().ifBlank { ImageProviderType.HUGGING_FACE.defaultModel }
        val modelMeta = runCatching {
            val req = Request.Builder()
                .url("https://huggingface.co/api/models/$cleanModel")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull()

        val modelExists = modelMeta != null && !modelMeta.optBoolean("disabled", false)
        val isGated = modelMeta?.optBoolean("gated", false) == true

        val token = apiKey?.trim().orEmpty()
        val authStatus: String
        val quotaNote: String
        var authOk = false

        if (token.isBlank()) {
            authStatus = "Token missing — add your HF token in Settings or use Manual Upload."
            quotaNote = "Hugging Face Inference Providers require an HF token with Inference permissions."
        } else {
            val whoami = runCatching {
                val req = Request.Builder()
                    .url("https://huggingface.co/api/whoami-v2")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    resp.code to resp.body?.string().orEmpty()
                }
            }.getOrNull()

            when (whoami?.first) {
                200 -> {
                    authOk = true
                    val json = runCatching { JSONObject(whoami.second) }.getOrNull()
                    val user = json?.optString("name", "Authenticated User") ?: "Authenticated User"
                    val isPro = json?.optBoolean("isPro", false) == true
                    authStatus = "Token valid ($user)"
                    quotaNote = if (isPro) {
                        "HF Pro account detected (monthly Inference credits available)."
                    } else {
                        "Free tier account (limited monthly HF Inference Providers credits; 402/429 falls back to Manual Upload)."
                    }
                }
                401, 403 -> {
                    authStatus = "Invalid or unauthorized HF token (${whoami.first})."
                    quotaNote = "Check token permissions (Make calls to Inference Providers)."
                }
                else -> {
                    authStatus = "Could not reach Hugging Face auth endpoint."
                    quotaNote = "Network unavailable or HF Hub unreachable."
                }
            }
        }

        ImageProviderCheckResult(
            providerId = providerType.id,
            modelId = cleanModel,
            isAvailable = modelExists && authOk,
            supportsConditioning = supportsReferenceConditioning,
            authStatus = if (isGated) "$authStatus (Gated model)" else authStatus,
            quotaOrRateNote = quotaNote
        )
    }

    override suspend fun generateImage(
        request: ImageGenerationRequest,
        apiKey: String?,
        customEndpointUrl: String?
    ): Result<File> = withContext(Dispatchers.IO) {
        val token = apiKey?.trim().orEmpty()
        if (token.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Hugging Face API token is missing. Configure it in Settings or use Manual Upload.")
            )
        }
        val cleanModel = request.modelId.trim().ifBlank { ImageProviderType.HUGGING_FACE.defaultModel }
        val url = "https://router.huggingface.co/hf-inference/models/$cleanModel"

        val fullPayload = JSONObject().apply {
            put("inputs", request.prompt)
            put("parameters", JSONObject().apply {
                if (request.negativePrompt.isNotBlank()) {
                    put("negative_prompt", request.negativePrompt)
                }
                put("width", request.aspectRatio.width)
                put("height", request.aspectRatio.height)
            })
        }

        val firstAttempt = executeHfRequest(url, token, fullPayload.toString())
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        // Some fast models (e.g. FLUX.1-schnell on certain routers) reject optional parameters with 400/422; retry with inputs only
        val errMsg = firstAttempt.exceptionOrNull()?.message.orEmpty()
        if (errMsg.contains("400") || errMsg.contains("422")) {
            val minimalPayload = JSONObject().apply { put("inputs", request.prompt) }
            return@withContext executeHfRequest(url, token, minimalPayload.toString())
        }
        firstAttempt
    }

    private suspend fun executeHfRequest(url: String, token: String, bodyJson: String): Result<File> {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "image/png, image/jpeg, application/json")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty()
                val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) {
                    val errDetail = runCatching {
                        JSONObject(String(rawBytes)).optString("error")
                    }.getOrNull().orEmpty()
                    val msg = when (resp.code) {
                        401, 403 -> "HF Authentication failed (${resp.code}). Verify Inference Providers token permission."
                        402 -> "HF Free Inference quota exhausted (402). Use Manual Upload or upgrade HF credits."
                        429 -> "HF Rate limit reached (429). Retry shortly or use Manual Upload."
                        503 -> "Model is loading on HF Inference (503). Tap Retry in a few seconds."
                        else -> "HF Image API error (${resp.code}): $errDetail"
                    }
                    throw IllegalStateException(msg)
                }
                if (!contentType.startsWith("image/") && rawBytes.isNotEmpty() && rawBytes[0] == '{'.code.toByte()) {
                    val jsonErr = runCatching { JSONObject(String(rawBytes)).optString("error") }.getOrNull()
                    throw IllegalStateException(jsonErr ?: "Unexpected JSON response instead of image bytes.")
                }
                if (rawBytes.isEmpty()) {
                    throw IllegalStateException("HF Inference returned empty image data.")
                }
                mediaStorage.saveImageBytesSafely(rawBytes, prefix = "hf")
            }
        }
    }
}

class CustomHttpImageProvider(
    private val httpClient: OkHttpClient,
    private val mediaStorage: MediaStorageManager
) : ImageGenerationProvider {

    override val providerType: ImageProviderType = ImageProviderType.CUSTOM_HTTP
    override val supportsReferenceConditioning: Boolean = false

    override suspend fun checkAvailability(
        apiKey: String?,
        modelId: String,
        customEndpointUrl: String?
    ): ImageProviderCheckResult {
        val url = customEndpointUrl?.trim().orEmpty()
        val validUrl = url.startsWith("https://") || url.startsWith("http://")
        return ImageProviderCheckResult(
            providerId = providerType.id,
            modelId = modelId.ifBlank { "custom-model" },
            isAvailable = validUrl,
            supportsConditioning = false,
            authStatus = if (validUrl) "Endpoint configured" else "Endpoint URL required in Settings",
            quotaOrRateNote = "Custom REST provider quota depends on your configured server."
        )
    }

    override suspend fun generateImage(
        request: ImageGenerationRequest,
        apiKey: String?,
        customEndpointUrl: String?
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = customEndpointUrl?.trim().orEmpty()
            if (!url.startsWith("http")) {
                throw IllegalStateException("Custom Image Provider URL is not configured in Settings.")
            }
            val payload = JSONObject().apply {
                put("prompt", request.prompt)
                put("negative_prompt", request.negativePrompt)
                put("width", request.aspectRatio.width)
                put("height", request.aspectRatio.height)
                if (request.modelId.isNotBlank()) put("model", request.modelId)
            }
            val reqBuilder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty()
                val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Custom Image Provider error (${resp.code}).")
                }
                if (contentType.startsWith("image/")) {
                    return@use mediaStorage.saveImageBytesSafely(rawBytes, prefix = "custom")
                }
                val json = JSONObject(String(rawBytes))
                val dataArr = json.optJSONArray("data")
                val b64 = dataArr?.optJSONObject(0)?.optString("b64_json").orEmpty()
                    .ifBlank { json.optString("image_base64") }
                if (b64.isNotBlank()) {
                    val decoded = Base64.decode(b64, Base64.DEFAULT)
                    return@use mediaStorage.saveImageBytesSafely(decoded, prefix = "custom")
                }
                val imageUrl = dataArr?.optJSONObject(0)?.optString("url").orEmpty()
                    .ifBlank { json.optString("url") }
                if (imageUrl.startsWith("http")) {
                    val dlReq = Request.Builder().url(imageUrl).get().build()
                    httpClient.newCall(dlReq).execute().use { dlResp ->
                        val dlBytes = dlResp.body?.bytes()
                            ?: throw IllegalStateException("Failed to download image from URL.")
                        return@use mediaStorage.saveImageBytesSafely(dlBytes, prefix = "custom")
                    }
                }
                throw IllegalStateException("Custom provider response did not include image bytes, b64_json, or url.")
            }
        }
    }
}
