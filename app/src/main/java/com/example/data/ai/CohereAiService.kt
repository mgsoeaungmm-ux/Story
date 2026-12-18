package com.example.data.ai

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

@JsonClass(generateAdapter = true)
data class CohereMessage(
    val role: String,
    val content: String
)

@JsonClass(generateAdapter = true)
data class CohereResponseFormat(
    val type: String = "json_object"
)

@JsonClass(generateAdapter = true)
data class CohereChatRequest(
    val model: String,
    val messages: List<CohereMessage>,
    val temperature: Double = 0.7,
    @Json(name = "max_tokens") val maxTokens: Int = 4096,
    @Json(name = "response_format") val responseFormat: CohereResponseFormat? = CohereResponseFormat()
)

@JsonClass(generateAdapter = true)
data class CohereContentPart(
    val type: String? = null,
    val text: String? = null
)

@JsonClass(generateAdapter = true)
data class CohereResponseMessage(
    val role: String? = null,
    val content: List<CohereContentPart> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CohereChatResponse(
    val id: String? = null,
    val message: CohereResponseMessage? = null
)

interface CohereApiService {
    @POST("v2/chat")
    suspend fun createChatCompletion(
        @Header("Authorization") bearerAuth: String,
        @Body request: CohereChatRequest
    ): CohereChatResponse
}
