package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

data class StudioBuiltInAudioPreset(
    val id: String,
    val title: String,
    val isBgm: Boolean,
    val durationSec: Int
)

class MediaStorageManager(private val context: Context) {

    // Sequential mutex prevents parallel high-res bitmap decoding from exhausting device RAM
    private val imageProcessingMutex = Mutex()

    private val imagesDir: File
        get() = File(context.filesDir, "studio_images").apply { mkdirs() }

    private val audioDir: File
        get() = File(context.filesDir, "studio_audio").apply { mkdirs() }

    private val libraryAudioDir: File
        get() = File(audioDir, "royalty_free_library").apply { mkdirs() }

    val builtInBgmPresets = listOf(
        StudioBuiltInAudioPreset("bgm_cinema_pad", "Warm Cinema Pad (Original)", true, 18),
        StudioBuiltInAudioPreset("bgm_suspense_pulse", "Noir Suspense Pulse (Original)", true, 16),
        StudioBuiltInAudioPreset("bgm_gentle_keys", "Gentle Amber Harmonies (Original)", true, 18)
    )

    val builtInSfxPresets = listOf(
        StudioBuiltInAudioPreset("sfx_whoosh", "Cinematic Whoosh Transition", false, 2),
        StudioBuiltInAudioPreset("sfx_clock_tick", "Antique Clock Tick", false, 4),
        StudioBuiltInAudioPreset("sfx_rain_ambience", "Soft Night Rain Bed", false, 6),
        StudioBuiltInAudioPreset("sfx_dramatic_hit", "Dramatic Low Impact", false, 3)
    )

    suspend fun saveImageBytesSafely(
        bytes: ByteArray,
        prefix: String = "img"
    ): File = withContext(Dispatchers.IO) {
        imageProcessingMutex.withLock {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1440, 1440)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: throw IllegalStateException("Decoded image bytes were invalid.")
            try {
                val outFile = File(imagesDir, "${prefix}_${UUID.randomUUID()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
                outFile
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun importPickedImageUri(uri: Uri, prefix: String = "upload"): File =
        withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected image.")
            saveImageBytesSafely(bytes, prefix)
        }

    suspend fun saveAudioBytes(
        bytes: ByteArray,
        extension: String = "wav",
        prefix: String = "tts"
    ): File = withContext(Dispatchers.IO) {
        val cleanExt = extension.trimStart('.').ifBlank { "wav" }
        val outFile = File(audioDir, "${prefix}_${UUID.randomUUID()}.$cleanExt")
        FileOutputStream(outFile).use { it.write(bytes) }
        outFile
    }

    suspend fun importPickedAudioUri(uri: Uri, prefix: String = "user_audio"): Pair<File, Long> =
        withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val ext = when {
                mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                mime.contains("ogg") -> "ogg"
                mime.contains("m4a") || mime.contains("mp4") -> "m4a"
                else -> "wav"
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected audio file.")
            val file = saveAudioBytes(bytes, ext, prefix)
            val actualDuration = measureActualDurationMs(file.absolutePath)
            file to actualDuration
        }

    suspend fun ensureBuiltInPresetFile(preset: StudioBuiltInAudioPreset): Pair<File, Long> =
        withContext(Dispatchers.IO) {
            val target = File(libraryAudioDir, "${preset.id}.wav")
            if (!target.exists() || target.length() < 100L) {
                writeSynthesizedRoyaltyFreeWav(target, preset)
            }
            val duration = measureActualDurationMs(target.absolutePath)
            target to duration
        }

    /**
     * Measures ACTUAL audio duration from media metadata / WAV header.
     * Never estimates duration from text word count.
     */
    fun measureActualDurationMs(filePath: String): Long {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return 0L

        val retrieverResult = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                raw?.toLongOrNull() ?: 0L
            } finally {
                retriever.release()
            }
        }.getOrDefault(0L)

        if (retrieverResult > 0L) return retrieverResult
        val wavDuration = parseWavDurationMs(file)
        if (wavDuration > 0L) return wavDuration
        return estimateMp3DurationMs(file)
    }

    private fun estimateMp3DurationMs(file: File): Long {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 4) return 0L
            var offset = 0
            // Skip ID3v2 header if present
            if (bytes.size > 10 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
                val size = ((bytes[6].toInt() and 0x7F) shl 21) or
                    ((bytes[7].toInt() and 0x7F) shl 14) or
                    ((bytes[8].toInt() and 0x7F) shl 7) or
                    (bytes[9].toInt() and 0x7F)
                offset = 10 + size
            }
            while (offset + 4 <= bytes.size) {
                val b0 = bytes[offset].toInt() and 0xFF
                val b1 = bytes[offset + 1].toInt() and 0xFF
                if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                    val b2 = bytes[offset + 2].toInt() and 0xFF
                    val versionBits = (b1 ushr 3) and 0x03
                    val bitrateIdx = (b2 ushr 4) and 0x0F
                    val kbps = if (versionBits == 3) { // MPEG-1 Layer 3
                        listOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)[bitrateIdx]
                    } else { // MPEG-2/2.5 Layer 3
                        listOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)[bitrateIdx]
                    }
                    if (kbps > 0) {
                        val audioBytes = (bytes.size - offset).coerceAtLeast(1)
                        return ((audioBytes.toLong() * 8L) / kbps.toLong()).coerceAtLeast(250L)
                    }
                }
                offset++
            }
            0L
        }.getOrDefault(0L)
    }

    private fun parseWavDurationMs(file: File): Long {
        return runCatching {
            if (file.length() < 44L) return 0L
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(44)
                raf.readFully(header)
                val riff = String(header, 0, 4)
                val wave = String(header, 8, 4)
                if (riff != "RIFF" || wave != "WAVE") return 0L
                val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val byteRate = buf.getInt(28)
                val dataBytes = (file.length() - 44L).coerceAtLeast(0L)
                if (byteRate <= 0) 0L else (dataBytes * 1000L) / byteRate
            }
        }.getOrDefault(0L)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun writeSynthesizedRoyaltyFreeWav(outFile: File, preset: StudioBuiltInAudioPreset) {
        val sampleRate = 22050
        val totalSamples = sampleRate * preset.durationSec
        val pcm = ByteArray(totalSamples * 2)
        val buffer = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val env = when {
                t < 0.25 -> t / 0.25
                t > preset.durationSec - 0.5 -> ((preset.durationSec - t) / 0.5).coerceAtLeast(0.0)
                else -> 1.0
            }
            val rawSample = when (preset.id) {
                "bgm_cinema_pad" -> {
                    val f1 = sin(2.0 * PI * 146.83 * t) // D3
                    val f2 = sin(2.0 * PI * 220.00 * t) * 0.6 // A3
                    val f3 = sin(2.0 * PI * 293.66 * t) * 0.35 // D4
                    (f1 + f2 + f3) * 0.22 * env
                }
                "bgm_suspense_pulse" -> {
                    val pulse = 0.5 + 0.5 * sin(2.0 * PI * 1.5 * t)
                    val bass = sin(2.0 * PI * 98.0 * t) * 0.7
                    val overtone = sin(2.0 * PI * 146.83 * t) * 0.3
                    (bass + overtone) * 0.25 * pulse * env
                }
                "bgm_gentle_keys" -> {
                    val beat = (t * 1.5) % 1.0
                    val noteDecay = exp(-beat * 3.5)
                    val noteFreq = when (((t * 1.5).toInt()) % 4) {
                        0 -> 261.63
                        1 -> 329.63
                        2 -> 392.00
                        else -> 329.63
                    }
                    sin(2.0 * PI * noteFreq * t) * 0.35 * noteDecay * env
                }
                "sfx_whoosh" -> {
                    val sweepFreq = 120.0 + 420.0 * sin(PI * (t / preset.durationSec))
                    val whooshEnv = sin(PI * (t / preset.durationSec))
                    sin(2.0 * PI * sweepFreq * t) * 0.45 * whooshEnv
                }
                "sfx_clock_tick" -> {
                    val phase = t % 0.5
                    val clickEnv = exp(-phase * 45.0)
                    sin(2.0 * PI * 1100.0 * t) * 0.55 * clickEnv
                }
                "sfx_rain_ambience" -> {
                    val pseudoNoise = sin(2.0 * PI * 412.0 * t) * sin(2.0 * PI * 973.0 * t) *
                        sin(2.0 * PI * 1621.0 * t)
                    pseudoNoise * 0.35 * env
                }
                else -> { // sfx_dramatic_hit
                    val hitEnv = exp(-t * 2.2)
                    (sin(2.0 * PI * 65.0 * t) + 0.4 * sin(2.0 * PI * 130.0 * t)) * 0.65 * hitEnv
                }
            }
            val pcm16 = (rawSample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
            buffer.putShort(pcm16)
        }

        val dataSize = pcm.size
        val header = ByteArrayOutputStream(44).apply {
            write("RIFF".toByteArray())
            write(intToLe(36 + dataSize))
            write("WAVE".toByteArray())
            write("fmt ".toByteArray())
            write(intToLe(16))
            write(shortToLe(1))
            write(shortToLe(1))
            write(intToLe(sampleRate))
            write(intToLe(sampleRate * 2))
            write(shortToLe(2))
            write(shortToLe(16))
            write("data".toByteArray())
            write(intToLe(dataSize))
        }.toByteArray()

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcm)
        }
    }

    private fun intToLe(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun shortToLe(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
}
