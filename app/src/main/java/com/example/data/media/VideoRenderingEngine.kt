package com.example.data.media

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.domain.subtitle.MyanmarSubtitleEngine
import com.example.domain.timeline.AssembledTimeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class VideoRenderOutcome(
    val outputFile: File,
    val validation: Mp4ValidationResult,
    val engineUsed: String
)

class VideoRenderingEngine(private val context: Context) {

    private val nativeRenderer = NativeMediaCodecRenderer(context)

    val rendersDirectory: File
        get() = File(context.filesDir, "studio_renders").apply { mkdirs() }

    suspend fun renderProjectVideo(
        jobId: String,
        projectTitle: String,
        timeline: AssembledTimeline,
        resolutionPreset: ExportResolutionPreset,
        onProgress: (Int, String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<VideoRenderOutcome> = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "render_tmp_$jobId").apply { mkdirs() }
        try {
            if (!timeline.isReadyForExport) {
                val missing = timeline.missingApprovedImageSceneOrders.joinToString(", ")
                return@withContext Result.failure(
                    IllegalStateException("Approve images for scenes ($missing) before rendering.")
                )
            }
            if (!DeviceCapabilityInspector.hasEnoughStorageForRender(context, timeline.totalDurationMs, resolutionPreset)) {
                return@withContext Result.failure(
                    IllegalStateException("Insufficient storage space to render ${resolutionPreset.id} MP4.")
                )
            }

            val safeName = projectTitle
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .trim('_')
                .ifBlank { "story" }
            val outputFile = File(rendersDirectory, "${safeName}_${resolutionPreset.id}_${UUID.randomUUID().toString().take(6)}.mp4")

            // 1. Pre-render Myanmar Unicode subtitle overlays via Android StaticLayout shaping
            onProgress(8, "Rendering Myanmar Unicode subtitle overlays...")
            val subtitlePngCues = timeline.subtitles.filter { it.isEnabled && it.text.isNotBlank() }
                .mapIndexed { idx, seg ->
                    if (isCancelled()) throw IllegalStateException("Render cancelled by user.")
                    val pngFile = File(tempDir, "sub_${idx.toString().padStart(3, '0')}.png")
                    MyanmarSubtitleEngine.saveSubtitleOverlayPng(
                        context = context,
                        segment = seg,
                        videoWidth = resolutionPreset.width,
                        videoHeight = resolutionPreset.height,
                        outFile = pngFile
                    )
                    SubtitlePngCue(
                        pngFile = pngFile,
                        startTimeMs = seg.startTimeMs,
                        endTimeMs = seg.endTimeMs
                    )
                }

            // 2. Try FFmpegKit Primary Engine
            val ffmpegAttempt = tryFfmpegRender(
                timeline = timeline,
                subtitlePngCues = subtitlePngCues,
                outputFile = outputFile,
                preset = resolutionPreset,
                onProgress = onProgress,
                isCancelled = isCancelled
            )

            var engineUsed = "FFMPEG"
            if (ffmpegAttempt.isFailure) {
                if (isCancelled()) {
                    outputFile.delete()
                    return@withContext Result.failure(IllegalStateException("Render cancelled by user."))
                }
                // Fallback to pure Android MediaCodec + MediaMuxer
                outputFile.delete()
                onProgress(15, "Switching to Android Hardware MediaCodec renderer...")
                engineUsed = "MEDIACODEC_FALLBACK"
                val nativeRes = nativeRenderer.renderTimelineToMp4(
                    timeline = timeline,
                    outputFile = outputFile,
                    width = resolutionPreset.width,
                    height = resolutionPreset.height,
                    fps = 30,
                    bitrateBps = resolutionPreset.bitrateBps,
                    onProgress = onProgress,
                    isCancelled = isCancelled
                )
                nativeRes.getOrElse { err ->
                    outputFile.delete()
                    return@withContext Result.failure(err)
                }
            }

            // 3. Validate Playable MP4 before reporting success
            onProgress(95, "Verifying playable MP4 container & streams...")
            val validation = VideoOutputValidator.validatePlayableMp4(outputFile)
            if (!validation.isPlayable) {
                outputFile.delete()
                return@withContext Result.failure(
                    IllegalStateException(validation.diagnostic)
                )
            }

            onProgress(100, "MP4 render verified & complete.")
            Result.success(
                VideoRenderOutcome(
                    outputFile = outputFile,
                    validation = validation,
                    engineUsed = engineUsed
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun tryFfmpegRender(
        timeline: AssembledTimeline,
        subtitlePngCues: List<SubtitlePngCue>,
        outputFile: File,
        preset: ExportResolutionPreset,
        onProgress: (Int, String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<File> {
        return runCatching {
            val encoder = detectAvailableH264Encoder()
                ?: throw IllegalStateException("No H.264 encoder available in FFmpeg runtime.")

            val plan = FfmpegCommandBuilder.buildArguments(
                timeline = timeline,
                subtitlePngCues = subtitlePngCues,
                outputFile = outputFile,
                width = preset.width,
                height = preset.height,
                fps = 30,
                videoEncoder = encoder,
                bitrateBps = preset.bitrateBps
            )

            onProgress(18, "Rendering via FFmpeg ($encoder)...")
            val totalMs = plan.estimatedDurationMs.coerceAtLeast(1000L)
            val deferred = kotlinx.coroutines.CompletableDeferred<com.arthenica.ffmpegkit.FFmpegSession>()
            var lastReportedPct = 18

            val session = FFmpegKit.executeWithArgumentsAsync(
                plan.arguments.toTypedArray(),
                { completedSession -> deferred.complete(completedSession) },
                { /* log callback */ },
                { stats ->
                    val timeMs = stats.time
                    val pct = 18 + ((timeMs.toDouble() / totalMs.toDouble()) * 72.0).toInt().coerceIn(0, 72)
                    if (pct >= lastReportedPct + 2) {
                        lastReportedPct = pct
                        onProgress(pct, "FFmpeg encoding (${stats.videoFrameNumber} frames)...")
                    }
                }
            )

            while (!deferred.isCompleted) {
                if (isCancelled()) {
                    FFmpegKit.cancel(session.sessionId)
                    throw IllegalStateException("Render cancelled by user.")
                }
                kotlinx.coroutines.delay(200L)
            }

            val completed = deferred.await()
            val rc = completed.returnCode
            if (!ReturnCode.isSuccess(rc)) {
                throw IllegalStateException(
                    "FFmpeg exited with code ${rc?.value}: ${completed.failStackTrace ?: completed.logsAsString?.takeLast(300)}"
                )
            }
            outputFile
        }
    }

    private fun detectAvailableH264Encoder(): String? {
        return runCatching {
            val session = FFmpegKit.execute("-hide_banner -encoders")
            val logs = session.logsAsString.orEmpty()
            when {
                logs.contains("h264_mediacodec") -> "h264_mediacodec"
                logs.contains("libx264") -> "libx264"
                logs.contains("libopenh264") -> "libopenh264"
                else -> null
            }
        }.getOrNull()
    }
}
