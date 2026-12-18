package com.example.data.ai

import com.example.data.media.MediaStorageManager
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Microsoft Edge TTS (`edge-tts` protocol) client for Myanmar voices:
 * - `my-MM-NilarNeural` (Female)
 * - `my-MM-ThihaNeural` (Male)
 *
 * Uses the `Sec-MS-GEC` time-windowed SHA-256 token + WSS streaming to synthesize MP3 audio
 * without an API key, with optional self-hosted HTTP bridge support and honest error reporting
 * if Microsoft's unofficial Read-Aloud endpoint rejects requests (e.g., HTTP 403).
 */
class EdgeTtsProvider(
    private val httpClient: OkHttpClient,
    private val mediaStorage: MediaStorageManager
) {
    suspend fun checkAvailability(bridgeUrl: String = ""): TtsEngineHealthStatus =
        withContext(Dispatchers.IO) {
            val cleanBridge = bridgeUrl.trim().trimEnd('/')
            if (cleanBridge.isNotBlank()) {
                val probe = runCatching {
                    val req = Request.Builder().url("$cleanBridge/health").get().build()
                    httpClient.newCall(req).execute().use { resp -> resp.isSuccessful }
                }.getOrDefault(false)
                return@withContext TtsEngineHealthStatus(
                    engine = TtsEngineType.EDGE_TTS,
                    isAvailable = probe,
                    statusLabel = if (probe) "Bridge Online" else "Bridge Unreachable",
                    availableVoices = TtsEngineType.EDGE_TTS.defaultVoices,
                    diagnosticMessage = if (probe) {
                        "Edge TTS bridge reachable at $cleanBridge"
                    } else {
                        "Configured Edge TTS bridge ($cleanBridge) did not respond."
                    }
                )
            }

            runCatching {
                val req = Request.Builder()
                    .url(VOICES_URL)
                    .header("User-Agent", EDGE_USER_AGENT)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code} from Microsoft Edge voices endpoint.")
                    }
                    val arr = JSONArray(raw)
                    val myVoices = mutableListOf<String>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val locale = obj.optString("Locale")
                        val shortName = obj.optString("ShortName")
                        if (locale.equals("my-MM", ignoreCase = true) && shortName.isNotBlank()) {
                            myVoices.add(shortName)
                        }
                    }
                    TtsEngineHealthStatus(
                        engine = TtsEngineType.EDGE_TTS,
                        isAvailable = myVoices.isNotEmpty(),
                        statusLabel = if (myVoices.isNotEmpty()) "Online (${myVoices.size} my-MM voices)" else "No my-MM Voices",
                        availableVoices = myVoices.ifEmpty { TtsEngineType.EDGE_TTS.defaultVoices },
                        diagnosticMessage = "Verified ${myVoices.joinToString(", ")} via Edge Read-Aloud voice directory."
                    )
                }
            }.getOrElse { err ->
                TtsEngineHealthStatus(
                    engine = TtsEngineType.EDGE_TTS,
                    isAvailable = false,
                    statusLabel = "Unavailable / Blocked",
                    availableVoices = TtsEngineType.EDGE_TTS.defaultVoices,
                    diagnosticMessage = "Edge TTS check failed: ${err.message ?: "Network/403 restriction"}."
                )
            }
        }

    suspend fun synthesizeMyanmarSpeech(
        text: String,
        voiceId: String = DEFAULT_VOICE_NILAR,
        bridgeUrl: String = ""
    ): Result<TtsGenerationResult> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Narration text cannot be empty."))
        }
        val chosenVoice = if (voiceId in TtsEngineType.EDGE_TTS.defaultVoices) voiceId else DEFAULT_VOICE_NILAR
        val startMs = System.currentTimeMillis()

        val cleanBridge = bridgeUrl.trim().trimEnd('/')
        if (cleanBridge.isNotBlank()) {
            return@withContext synthesizeViaBridge(cleanText, chosenVoice, cleanBridge, startMs)
        }

        synthesizeViaWebSocket(cleanText, chosenVoice, startMs)
    }

    private suspend fun synthesizeViaBridge(
        text: String,
        voice: String,
        bridgeUrl: String,
        startMs: Long
    ): Result<TtsGenerationResult> = runCatching {
        val payload = JSONObject().apply {
            put("text", text)
            put("voice", voice)
        }.toString()
        val req = Request.Builder()
            .url("$bridgeUrl/tts")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val bytes = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Edge TTS bridge returned HTTP ${resp.code}.")
            }
            resp.body?.bytes()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Edge TTS bridge returned empty audio.")
        }
        val file = mediaStorage.saveAudioBytes(bytes, "mp3", prefix = "edge_tts")
        val duration = mediaStorage.measureActualDurationMs(file.absolutePath)
        if (duration <= 0L) {
            throw IllegalStateException("Edge TTS saved MP3 but duration could not be verified.")
        }
        TtsGenerationResult(
            localAudioPath = file.absolutePath,
            actualDurationMs = duration,
            endpointUsed = "$bridgeUrl/tts",
            voiceUsed = voice,
            engineUsed = TtsEngineType.EDGE_TTS,
            generationSpeedMs = System.currentTimeMillis() - startMs,
            licenseNote = TtsEngineType.EDGE_TTS.licenseNote
        )
    }

    private suspend fun synthesizeViaWebSocket(
        text: String,
        voice: String,
        startMs: Long
    ): Result<TtsGenerationResult> = runCatching {
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        val gec = computeSecMsGec()
        val wssUrl = "$WSS_ENDPOINT?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$gec&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION&ConnectionId=$connectionId"

        val request = Request.Builder()
            .url(wssUrl)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("Accept-Encoding", "gzip, deflate, br")
            .header("Accept-Language", "en-US,en;q=0.9,my;q=0.8")
            .header("User-Agent", EDGE_USER_AGENT)
            .build()

        val audioStream = ByteArrayOutputStream()
        val completion = CompletableDeferred<ByteArray>()

        val ws = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val timestamp = formatEdgeTimestamp()
                val configMessage = buildString {
                    append("X-Timestamp:$timestamp\r\n")
                    append("Content-Type:application/json; charset=utf-8\r\n")
                    append("Path:speech.config\r\n\r\n")
                    append("""{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}""")
                }
                webSocket.send(configMessage)

                val requestId = UUID.randomUUID().toString().replace("-", "")
                val escapedText = escapeXml(text)
                val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='my-MM'>" +
                    "<voice name='$voice'><prosody pitch='+0Hz' rate='+0%' volume='+0%'>$escapedText</prosody></voice></speak>"
                val ssmlMessage = buildString {
                    append("X-RequestId:$requestId\r\n")
                    append("Content-Type:application/ssml+xml\r\n")
                    append("X-Timestamp:${timestamp}Z\r\n")
                    append("Path:ssml\r\n\r\n")
                    append(ssml)
                }
                webSocket.send(ssmlMessage)
            }

            override fun onMessage(webSocket: WebSocket, textMsg: String) {
                if (textMsg.contains("Path:turn.end")) {
                    webSocket.close(1000, "done")
                    if (!completion.isCompleted) {
                        completion.complete(audioStream.toByteArray())
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val raw = bytes.toByteArray()
                if (raw.size < 2) return
                val headerLen = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
                val audioOffset = 2 + headerLen
                if (audioOffset in 2 until raw.size) {
                    val headerText = String(raw, 2, headerLen, Charsets.UTF_8)
                    if (headerText.contains("Path:audio")) {
                        audioStream.write(raw, audioOffset, raw.size - audioOffset)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!completion.isCompleted) {
                    val code = response?.code
                    val msg = if (code == 403) {
                        "Edge TTS rejected handshake (HTTP 403 Forbidden) — unofficial Read-Aloud token/version check failed or blocked in region."
                    } else {
                        "Edge TTS WebSocket failed${code?.let { " (HTTP $it)" } ?: ""}: ${t.message ?: "connection error"}"
                    }
                    completion.completeExceptionally(IllegalStateException(msg, t))
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!completion.isCompleted) {
                    val data = audioStream.toByteArray()
                    if (data.isNotEmpty()) {
                        completion.complete(data)
                    } else {
                        completion.completeExceptionally(
                            IllegalStateException("Edge TTS closed ($code $reason) with empty audio.")
                        )
                    }
                }
            }
        })

        val mp3Bytes = try {
            withTimeout(25_000L) { completion.await() }
        } finally {
            ws.cancel()
        }

        if (mp3Bytes.isEmpty()) {
            throw IllegalStateException("Edge TTS produced 0 audio bytes.")
        }
        val saved = mediaStorage.saveAudioBytes(mp3Bytes, "mp3", prefix = "edge_tts")
        val duration = mediaStorage.measureActualDurationMs(saved.absolutePath)
        if (duration <= 0L) {
            throw IllegalStateException("Edge TTS saved MP3 but audio duration could not be verified.")
        }

        TtsGenerationResult(
            localAudioPath = saved.absolutePath,
            actualDurationMs = duration,
            endpointUsed = "wss://speech.platform.bing.com (my-MM)",
            voiceUsed = voice,
            engineUsed = TtsEngineType.EDGE_TTS,
            generationSpeedMs = System.currentTimeMillis() - startMs,
            licenseNote = TtsEngineType.EDGE_TTS.licenseNote
        )
    }

    internal fun computeSecMsGec(unixSeconds: Long = System.currentTimeMillis() / 1000L): String {
        val winEpochOffset = 11_644_473_600L
        val ticksPerSecond = 10_000_000L
        val fiveMinuteIntervalTicks = 3_000_000_000L // 300s * 10_000_000
        val fileTimeTicks = (unixSeconds + winEpochOffset) * ticksPerSecond
        val truncatedTicks = fileTimeTicks - (fileTimeTicks % fiveMinuteIntervalTicks)
        val input = "$truncatedTicks$TRUSTED_CLIENT_TOKEN"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(Locale.US, it) }
    }

    private fun formatEdgeTimestamp(): String {
        val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    companion object {
        const val DEFAULT_VOICE_NILAR = "my-MM-NilarNeural"
        const val DEFAULT_VOICE_THIHA = "my-MM-ThihaNeural"
        const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        const val SEC_MS_GEC_VERSION = "1-130.0.2849.68"
        const val VOICES_URL =
            "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/voices/list?trustedclienttoken=$TRUSTED_CLIENT_TOKEN"
        const val WSS_ENDPOINT =
            "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
        const val EDGE_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0"
    }
}
