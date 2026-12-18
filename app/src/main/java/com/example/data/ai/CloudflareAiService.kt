package com.example.data.ai

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class CloudflareChatMessage(
    val role: String,
    val content: String
)

@JsonClass(generateAdapter = true)
data class CloudflareChatRequest(
    val model: String,
    val messages: List<CloudflareChatMessage>,
    val temperature: Double = 0.7,
    @Json(name = "max_tokens") val maxTokens: Int = 4096
)

@JsonClass(generateAdapter = true)
data class CloudflareChoice(
    val index: Int = 0,
    val message: CloudflareChatMessage
)

@JsonClass(generateAdapter = true)
data class CloudflareChatResponse(
    val id: String? = null,
    val choices: List<CloudflareChoice> = emptyList()
)

interface CloudflareApiService {
    @POST("accounts/{accountId}/ai/v1/chat/completions")
    suspend fun createChatCompletion(
        @Path("accountId") accountId: String,
        @Header("Authorization") bearerAuth: String,
        @Body request: CloudflareChatRequest
    ): CloudflareChatResponse

    @GET("accounts/{accountId}/ai/models/search")
    suspend fun searchModels(
        @Path("accountId") accountId: String,
        @Header("Authorization") bearerAuth: String,
        @Query("task") task: String = "Text Generation",
        @Query("per_page") perPage: Int = 50
    ): okhttp3.ResponseBody
}
