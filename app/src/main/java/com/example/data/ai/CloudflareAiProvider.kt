package com.example.data.ai

import com.example.domain.model.AiProviderType
import com.example.domain.model.CloudflareModelCatalogItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Cloudflare Workers AI Secondary Story Provider.
 * - Base URL: https://api.cloudflare.com/client/v4/
 * - Free Plan: 10,000 Neurons/day shared pool (resets 00:00 UTC)
 * - Supports dynamic model search (`GET /accounts/{account_id}/ai/models/search`)
 * - Blocks or flags deprecated/removed models such as `@cf/nvidia/nemotron-3-120b-a12b` (HTTP 410).
 */
class CloudflareAiProvider(
    private val service: CloudflareApiService
) : AiProvider {

    override val providerType: AiProviderType = AiProviderType.CLOUDFLARE
    override val supportsImageConditioning: Boolean = false

    override suspend fun completeJsonPrompt(
        systemPrompt: String,
        userPrompt: String,
        apiKey: String,
        model: String,
        maxTokens: Int,
        temperature: Double,
        accountId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanAccountId = accountId?.trim().orEmpty()
        if (cleanAccountId.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Cloudflare Account ID is required in Settings.")
            )
        }
        val cleanModel = model.trim()
        if (DEPRECATED_MODELS.contains(cleanModel)) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Model $cleanModel is deprecated/removed from Cloudflare Workers AI (HTTP 410 Gone). Choose GLM-4.7-Flash or Gemma 4 26B."
                )
            )
        }

        runCatching {
            val response = service.createChatCompletion(
                accountId = cleanAccountId,
                bearerAuth = "Bearer ${apiKey.trim()}",
                request = CloudflareChatRequest(
                    model = cleanModel,
                    messages = listOf(
                        CloudflareChatMessage(role = "system", content = systemPrompt),
                        CloudflareChatMessage(role = "user", content = userPrompt)
                    ),
                    temperature = temperature,
                    maxTokens = maxTokens
                )
            )
            response.choices.firstOrNull()?.message?.content
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Cloudflare Workers AI returned an empty response.")
        }.recoverCatching { throwable ->
            throw mapReadableError("Cloudflare Workers AI", throwable)
        }
    }

    override suspend fun validateApiKey(
        apiKey: String,
        model: String,
        accountId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanAccountId = accountId?.trim().orEmpty()
        if (cleanAccountId.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Please enter your Cloudflare Account ID alongside the API Token.")
            )
        }
        if (DEPRECATED_MODELS.contains(model.trim())) {
            return@withContext Result.failure(
                IllegalStateException("Model $model is deprecated/removed (HTTP 410). Select a verified Free model.")
            )
        }
        runCatching {
            val response = service.createChatCompletion(
                accountId = cleanAccountId,
                bearerAuth = "Bearer ${apiKey.trim()}",
                request = CloudflareChatRequest(
                    model = model.trim(),
                    messages = listOf(
                        CloudflareChatMessage(
                            role = "user",
                            content = """Respond strictly with JSON {"status":"ok"}"""
                        )
                    ),
                    temperature = 0.0,
                    maxTokens = 32
                )
            )
            if (response.choices.isEmpty()) {
                throw IllegalStateException("No response choices from Cloudflare Workers AI.")
            }
            "Connected to Cloudflare Workers AI ($model) • Free pool: 10,000 Neurons/day"
        }.recoverCatching { throwable ->
            throw mapReadableError("Cloudflare Workers AI", throwable)
        }
    }

    suspend fun fetchDynamicCatalog(
        apiKey: String,
        accountId: String,
        freeOnlyMode: Boolean
    ): Result<List<CloudflareModelCatalogItem>> = withContext(Dispatchers.IO) {
        val cleanAccountId = accountId.trim()
        if (cleanAccountId.isBlank() || apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Cloudflare Account ID and API Token are needed for live catalog refresh.")
            )
        }
        runCatching {
            val raw = service.searchModels(
                accountId = cleanAccountId,
                bearerAuth = "Bearer ${apiKey.trim()}"
            ).string()
            parseCatalogJson(raw, freeOnlyMode)
        }.recoverCatching { throwable ->
            throw mapReadableError("Cloudflare Catalog", throwable)
        }
    }

    internal fun parseCatalogJson(
        rawJson: String,
        freeOnlyMode: Boolean
    ): List<CloudflareModelCatalogItem> {
        val root = JSONObject(rawJson)
        val resultArr = root.optJSONArray("result") ?: return CloudflareModelCatalogItem.OFFICIAL_BASELINE_MODELS
        val parsed = mutableListOf<CloudflareModelCatalogItem>()

        for (i in 0 until resultArr.length()) {
            val obj = resultArr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isBlank()) continue
            val desc = obj.optString("description", "")
            val props = obj.optJSONArray("properties")
            var isPaidOnly = false
            var isBeta = false
            var isDeprecated = DEPRECATED_MODELS.contains(name)
            var contextStr = ""

            if (props != null) {
                for (j in 0 until props.length()) {
                    val p = props.optJSONObject(j) ?: continue
                    val propId = p.optString("property_id")
                    val propVal = p.optString("value")
                    when (propId) {
                        "beta" -> isBeta = propVal.equals("true", ignoreCase = true)
                        "context_window" -> contextStr = propVal
                        "deprecated" -> if (propVal.equals("true", ignoreCase = true)) isDeprecated = true
                        "pricing" -> {
                            // Workers AI models with explicit paid-only markers or pricing blocks when not beta/free
                            if (propVal.contains("paid_only", ignoreCase = true)) {
                                isPaidOnly = true
                            }
                        }
                    }
                }
            }

            val isKnownVerifiedFree = VERIFIED_FREE_MODEL_IDS.contains(name) || isBeta || !isPaidOnly
            val item = CloudflareModelCatalogItem(
                modelId = name,
                displayName = name.substringAfterLast("/"),
                isFreePlanAvailable = !isDeprecated && isKnownVerifiedFree,
                isDeprecatedRemoved = isDeprecated,
                statusNote = when {
                    isDeprecated -> "DEPRECATED / REMOVED (HTTP 410)"
                    isKnownVerifiedFree -> "Free Plan Eligible (10k Neurons/day pool)"
                    else -> "Paid Plan Model (Blocked in Free-Only Mode)"
                } + if (desc.isNotBlank()) " — ${desc.take(70)}" else "",
                contextWindow = contextStr
            )
            if (!freeOnlyMode || item.isFreePlanAvailable || item.isDeprecatedRemoved) {
                parsed.add(item)
            }
        }

        // Always ensure verified baseline models + deprecated Nemotron note appear prominently at top
        val byId = parsed.associateBy { it.modelId }
        val combined = mutableListOf<CloudflareModelCatalogItem>()
        CloudflareModelCatalogItem.OFFICIAL_BASELINE_MODELS.forEach { base ->
            combined.add(byId[base.modelId] ?: base)
        }
        parsed.filter { item ->
            CloudflareModelCatalogItem.OFFICIAL_BASELINE_MODELS.none { it.modelId == item.modelId }
        }.take(25).forEach { combined.add(it) }

        return combined
    }

    companion object {
        const val BASE_URL = "https://api.cloudflare.com/client/v4/"
        val VERIFIED_FREE_MODEL_IDS = setOf(
            "@cf/zai-org/glm-4.7-flash",
            "@cf/google/gemma-4-26b-a4b-it"
        )
        val DEPRECATED_MODELS = setOf(
            "@cf/nvidia/nemotron-3-120b-a12b"
        )
    }
}
