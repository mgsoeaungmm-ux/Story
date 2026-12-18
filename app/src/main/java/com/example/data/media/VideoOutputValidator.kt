package com.example.data.media

import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import com.arthenica.ffmpegkit.FFprobeKit
import java.io.File

data class Mp4ValidationResult(
    val isPlayable: Boolean,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hasVideoTrack: Boolean,
    val hasAudioTrack: Boolean,
    val fileSizeBytes: Long,
    val diagnostic: String
)

object VideoOutputValidator {

    fun validatePlayableMp4(file: File): Mp4ValidationResult {
        if (!file.exists() || file.length() < 1024L) {
            return Mp4ValidationResult(
                isPlayable = false,
                durationMs = 0L,
                width = 0,
                height = 0,
                hasVideoTrack = false,
                hasAudioTrack = false,
                fileSizeBytes = file.length(),
                diagnostic = "Rendered MP4 file missing or empty."
            )
        }

        var hasVideo = false
        var hasAudio = false
        var width = 0
        var height = 0
        var durationMs = 0L

        runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/")) {
                        hasVideo = true
                        if (format.containsKey(android.media.MediaFormat.KEY_WIDTH)) {
                            width = format.getInteger(android.media.MediaFormat.KEY_WIDTH)
                        }
                        if (format.containsKey(android.media.MediaFormat.KEY_HEIGHT)) {
                            height = format.getInteger(android.media.MediaFormat.KEY_HEIGHT)
                        }
                    } else if (mime.startsWith("audio/")) {
                        hasAudio = true
                    }
                }
            } finally {
                extractor.release()
            }
        }

        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                if (width <= 0) {
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                }
                if (height <= 0) {
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                }
            } finally {
                retriever.release()
            }
        }

        // Secondary FFprobe verification when native FFmpegKit library is available
        if (!hasVideo || durationMs <= 0L) {
            runCatching {
                val info = FFprobeKit.getMediaInformation(file.absolutePath)?.mediaInformation
                if (info != null) {
                    val durSec = info.duration?.toDoubleOrNull() ?: 0.0
                    if (durSec > 0.0) durationMs = (durSec * 1000.0).toLong()
                    info.streams?.forEach { st ->
                        if (st.type == "video") {
                            hasVideo = true
                            width = (st.width?.toInt() ?: width)
                            height = (st.height?.toInt() ?: height)
                        } else if (st.type == "audio") {
                            hasAudio = true
                        }
                    }
                }
            }
        }

        val playable = hasVideo && durationMs > 0L && file.length() > 1024L
        val msg = if (playable) {
            "Verified playable MP4 (${width}x${height}, ${durationMs / 1000.0}s, audio=$hasAudio)"
        } else {
            "Output MP4 verification failed (hasVideo=$hasVideo, durationMs=$durationMs, size=${file.length()})"
        }
        return Mp4ValidationResult(
            isPlayable = playable,
            durationMs = durationMs,
            width = width,
            height = height,
            hasVideoTrack = hasVideo,
            hasAudioTrack = hasAudio,
            fileSizeBytes = file.length(),
            diagnostic = msg
        )
    }
}
