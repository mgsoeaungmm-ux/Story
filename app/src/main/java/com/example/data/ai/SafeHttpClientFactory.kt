package com.example.data.ai

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

object SafeHttpClientFactory {

    fun create(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            // Never log headers or full request bodies carrying API keys
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("x-goog-api-key")
        }
        val headerSanitizer = Interceptor { chain ->
            chain.proceed(chain.request())
        }
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(headerSanitizer)
            .addInterceptor(logging)
            .build()
    }
}
