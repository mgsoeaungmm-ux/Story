package com.example.data.ai

import com.example.data.media.MediaStorageManager
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.text.BreakIterator
import java.util.Locale

/**
 * Google Translate TTS (`gTTS`) client for Burmese (`tl=my`).
 * - API-key-free public endpoint
 * - Grapheme-safe chunking (<= 180 chars) to protect Myanmar syllable clusters
 * - Strict Content-Type & MP3 header validation so HTML/CAPTCHA error pages are never mistaken for audio
 */
class GoogleGttsProvider(
    private val httpClient: OkHttpClient,
    private val mediaStorage: MediaStorageManager
) {
    suspend fun checkAvailability(): TtsEngineHealthStatus = withContext(Dispatchers.IO) {
        val probeUrl = buildChunkUrl("မင်္ဂလာပါ", idx = 0, total = 1)
        runCatching {
            val req = Request.Builder()
                .url(probeUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://translate.google.com/")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val cType = resp.header("Content-Type").orEmpty()
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} from translate.google.com")
                }
                if (!isValidMp3Payload(cType, bytes)) {
                    throw IllegalStateException("Google Translate returned non-audio content ($cType) — service may be rate-limited or changed.")
                }
                TtsEngineHealthStatus(
                    engine = TtsEngineType.GOOGLE_GTTS,
                    isAvailable = true,
                    statusLabel = "Online (tl=my)",
                    availableVoices = TtsEngineType.GOOGLE_GTTS.defaultVoices,
                    diagnosticMessage = "Verified Google Translate TTS Burmese MP3 response (${bytes.size} bytes probe)."
                )
            }
        }.getOrElse { err ->
            TtsEngineHealthStatus(
                engine = TtsEngineType.GOOGLE_GTTS,
                isAvailable = false,
                statusLabel = "Unavailable / Blocked",
                availableVoices = TtsEngineType.GOOGLE_GTTS.defaultVoices,
                diagnosticMessage = "gTTS unavailable: ${err.message ?: "network or rate-limit failure"}"
            )
        }
    }

    suspend fun synthesizeMyanmarSpeech(
        text: String,
        voiceId: String = "my-standard"
    ): Result<TtsGenerationResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Narration text cannot be empty."))
        }
        val startMs = System.currentTimeMillis()
        runCatching {
            val chunks = chunkBurmeseTextSafely(cleanText, MAX_CHUNK_CHARS)
            val merged = ByteArrayOutputStream()
            chunks.forEachIndexed { idx, chunk ->
                val url = buildChunkUrl(chunk, idx, chunks.size)
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", "https://translate.google.com/")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val contentType = resp.header("Content-Type").orEmpty()
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    if (!resp.isSuccessful) {
                        val reason = when (resp.code) {
                            403 -> "HTTP 403 Forbidden (Google Translate blocked or changed TTS access)"
                            429 -> "HTTP 429 Too Many Requests (gTTS rate-limited)"
                            else -> "HTTP ${resp.code} from Google Translate TTS"
                        }
                        throw IllegalStateException(reason)
                    }
                    if (!isValidMp3Payload(contentType, bytes)) {
                        throw IllegalStateException("Google Translate returned $contentType instead of MP3 audio (possible CAPTCHA/interface block).")
                    }
                    merged.write(bytes)
                }
            }

            val allBytes = merged.toByteArray()
            if (allBytes.isEmpty()) {
                throw IllegalStateException("gTTS returned 0 audio bytes.")
            }
            val saved = mediaStorage.saveAudioBytes(allBytes, "mp3", prefix = "gtts_my")
            val duration = mediaStorage.measureActualDurationMs(saved.absolutePath)
            if (duration <= 0L) {
                throw IllegalStateException("gTTS saved MP3 but duration could not be verified.")
            }

            TtsGenerationResult(
                localAudioPath = saved.absolutePath,
                actualDurationMs = duration,
                endpointUsed = "translate.google.com/translate_tts?tl=my (${chunks.size} chunk(s))",
                voiceUsed = voiceId.ifBlank { "my-standard" },
                engineUsed = TtsEngineType.GOOGLE_GTTS,
                generationSpeedMs = System.currentTimeMillis() - startMs,
                licenseNote = TtsEngineType.GOOGLE_GTTS.licenseNote
            )
        }
    }

    internal fun chunkBurmeseTextSafely(text: String, maxChars: Int = MAX_CHUNK_CHARS): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val graphemes = mutableListOf<String>()
        val bi = BreakIterator.getCharacterInstance(Locale.forLanguageTag("my-MM"))
        bi.setText(text)
        var start = bi.first()
        var end = bi.next()
        while (end != BreakIterator.DONE) {
            graphemes.add(text.substring(start, end))
            start = end
            end = bi.next()
        }

        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (g in graphemes) {
            if (current.length + g.length > maxChars && current.isNotEmpty()) {
                val str = current.toString()
                val splitIdx = str.lastIndexOfAny(charArrayOf('။', '၊', '.', ',', ' '))
                if (splitIdx > maxChars / 2) {
                    chunks.add(str.substring(0, splitIdx + 1).trim())
                    current.clear()
                    current.append(str.substring(splitIdx + 1).trimStart())
                } else {
                    chunks.add(str.trim())
                    current.clear()
                }
            }
            current.append(g)
        }
        if (current.isNotBlank()) {
            chunks.add(current.toString().trim())
        }
        return chunks.filter { it.isNotBlank() }
    }

    internal fun buildChunkUrl(chunk: String, idx: Int, total: Int): String {
        return BASE_TTS_URL.toHttpUrl().newBuilder()
            .addQueryParameter("ie", "UTF-8")
            .addQueryParameter("q", chunk)
            .addQueryParameter("tl", "my")
            .addQueryParameter("client", "tw-ob")
            .addQueryParameter("ttsspeed", "1")
            .addQueryParameter("total", total.toString())
            .addQueryParameter("idx", idx.toString())
            .addQueryParameter("textlen", chunk.length.toString())
            .build()
            .toString()
    }

    private fun isValidMp3Payload(contentType: String, bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        if (contentType.contains("audio", ignoreCase = true) ||
            contentType.contains("mpeg", ignoreCase = true) ||
            contentType.contains("octet-stream", ignoreCase = true)
        ) {
            return true
        }
        // Check ID3 tag or MPEG frame sync (0xFF 0xE0+)
        val hasId3 = bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()
        val hasSync = (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xE0) == 0xE0
        return hasId3 || hasSync
    }

    companion object {
        const val BASE_TTS_URL = "https://translate.google.com/translate_tts"
        const val MAX_CHUNK_CHARS = 180
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    }
}
