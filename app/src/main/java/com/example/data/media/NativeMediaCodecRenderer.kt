package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.data.local.entity.SceneMotionEffect
import com.example.data.local.entity.SceneTransitionType
import com.example.domain.subtitle.MyanmarSubtitleEngine
import com.example.domain.timeline.AssembledTimeline
import com.example.domain.timeline.TimelineCalculationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Android MediaCodec + MediaMuxer hardware fallback video renderer.
 * Used when FFmpeg JNI or FFmpeg encoder is unavailable on a specific environment/device.
 */
class NativeMediaCodecRenderer(private val context: Context) {

    suspend fun renderTimelineToMp4(
        timeline: AssembledTimeline,
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int = 30,
        bitrateBps: Int = 4_000_000,
        onProgress: (Int, String) -> Unit,
        isCancelled: () -> Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val validSegments = timeline.segments.filter {
                it.approvedImage != null && File(it.approvedImage.localImagePath).exists()
            }
            require(validSegments.isNotEmpty()) { "No approved scene images available to render." }
            outputFile.parentFile?.mkdirs()

            val totalDurationMs = timeline.totalDurationMs.coerceAtLeast(1000L)
            val totalFrames = ((totalDurationMs / 1000.0) * fps).toInt().coerceAtLeast(fps)

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val sampleRate = 48000
            val channelCount = 2
            val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            val videoCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val audioCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frameBitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val argbPixels = IntArray(width * height)

            var cachedSegId: String? = null
            var cachedBitmap: Bitmap? = null

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false

            try {
                videoCodec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                videoCodec.start()

                audioCodec.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                audioCodec.start()

                // Prepare 48kHz stereo mixed PCM buffer
                onProgress(15, "Mixing narration, BGM & SFX audio...")
                val mixedPcm = mixTimelineAudioTo48kStereoPcm(timeline, totalDurationMs, sampleRate)

                // Encode Video Frames one by one (strictly 1 scene bitmap in RAM at a time)
                val vBufInfo = MediaCodec.BufferInfo()
                val aBufInfo = MediaCodec.BufferInfo()
                val frameDurationUs = 1_000_000L / fps

                var audioSampleOffset = 0
                val samplesPerFrame = 1024 // AAC LC frame size
                val audioBytesPerFrame = samplesPerFrame * channelCount * 2

                var videoInputDone = false
                var videoOutputDone = false
                var audioInputDone = false
                var audioOutputDone = false
                var frameIndex = 0

                while (!videoOutputDone || !audioOutputDone) {
                    if (isCancelled()) {
                        throw IllegalStateException("Render cancelled by user.")
                    }

                    // 1. Feed Video Frame
                    if (!videoInputDone) {
                        val inIdx = videoCodec.dequeueInputBuffer(5000)
                        if (inIdx >= 0) {
                            if (frameIndex >= totalFrames) {
                                videoCodec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    frameIndex * frameDurationUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                videoInputDone = true
                            } else {
                                val timeMs = ((frameIndex.toDouble() / fps) * 1000.0).toLong()
                                val seg = TimelineCalculationEngine.findActiveSegmentAt(timeline, timeMs)
                                    ?: validSegments.last()

                                if (cachedSegId != seg.scene.id) {
                                    cachedBitmap?.recycle()
                                    cachedBitmap = seg.approvedImage?.localImagePath?.let { path ->
                                        decodeScaledBitmap(path, width, height)
                                    }
                                    cachedSegId = seg.scene.id
                                }

                                canvas.drawColor(Color.BLACK)
                                cachedBitmap?.let { bmp ->
                                    val localProgress = ((timeMs - seg.startTimeMs).toFloat() / seg.durationMs.coerceAtLeast(1L).toFloat())
                                        .coerceIn(0f, 1f)
                                    drawBitmapWithMotionAndTransition(
                                        canvas = canvas,
                                        bitmap = bmp,
                                        paint = paint,
                                        width = width,
                                        height = height,
                                        progress = localProgress,
                                        timeInClipMs = timeMs - seg.startTimeMs,
                                        clipDurationMs = seg.durationMs,
                                        motion = SceneMotionEffect.fromId(seg.timelineConfig.motionEffect),
                                        transition = SceneTransitionType.fromId(seg.timelineConfig.transitionType),
                                        userScale = seg.timelineConfig.imageScale,
                                        userOffsetX = seg.timelineConfig.imageOffsetX,
                                        userOffsetY = seg.timelineConfig.imageOffsetY
                                    )
                                }

                                val activeSub = TimelineCalculationEngine.findActiveSubtitleAt(timeline, timeMs)
                                if (activeSub != null) {
                                    MyanmarSubtitleEngine.drawSubtitleOnCanvas(context, canvas, activeSub, width, height)
                                }

                                val inputImg = videoCodec.getInputImage(inIdx)
                                val inputBuf = videoCodec.getInputBuffer(inIdx)
                                frameBitmap.getPixels(argbPixels, 0, width, 0, 0, width, height)

                                if (inputImg != null) {
                                    writeArgbToYuv420Image(argbPixels, width, height, inputImg)
                                    videoCodec.queueInputBuffer(
                                        inIdx,
                                        0,
                                        inputBuf?.capacity() ?: (width * height * 3 / 2),
                                        frameIndex * frameDurationUs,
                                        0
                                    )
                                } else if (inputBuf != null) {
                                    writeArgbToNv12Buffer(argbPixels, width, height, inputBuf)
                                    videoCodec.queueInputBuffer(
                                        inIdx,
                                        0,
                                        width * height * 3 / 2,
                                        frameIndex * frameDurationUs,
                                        0
                                    )
                                }
                                frameIndex++
                                val pct = 20 + ((frameIndex * 70) / totalFrames)
                                if (frameIndex % 15 == 0) {
                                    onProgress(pct.coerceIn(20, 90), "Encoding frame $frameIndex/$totalFrames...")
                                }
                            }
                        }
                    }

                    // 2. Feed Audio Chunk
                    if (!audioInputDone) {
                        val inIdx = audioCodec.dequeueInputBuffer(5000)
                        if (inIdx >= 0) {
                            val totalShortCount = mixedPcm.size
                            if (audioSampleOffset >= totalShortCount) {
                                val ptsUs = (audioSampleOffset.toLong() / channelCount) * 1_000_000L / sampleRate
                                audioCodec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audioInputDone = true
                            } else {
                                val buf = audioCodec.getInputBuffer(inIdx)
                                if (buf != null) {
                                    buf.clear()
                                    val shortsToWrite = min(samplesPerFrame * channelCount, totalShortCount - audioSampleOffset)
                                    val byteView = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                    byteView.put(mixedPcm, audioSampleOffset, shortsToWrite)
                                    val ptsUs = (audioSampleOffset.toLong() / channelCount) * 1_000_000L / sampleRate
                                    audioCodec.queueInputBuffer(inIdx, 0, shortsToWrite * 2, ptsUs, 0)
                                    audioSampleOffset += shortsToWrite
                                }
                            }
                        }
                    }

                    // 3. Drain Video Output
                    val vOutIdx = videoCodec.dequeueOutputBuffer(vBufInfo, 5000)
                    when {
                        vOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(videoCodec.outputFormat)
                            if (videoTrackIndex >= 0 && audioTrackIndex >= 0 && !muxerStarted) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        vOutIdx >= 0 -> {
                            val outBuf = videoCodec.getOutputBuffer(vOutIdx)
                            if (outBuf != null && vBufInfo.size > 0 && (vBufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                                outBuf.position(vBufInfo.offset)
                                outBuf.limit(vBufInfo.offset + vBufInfo.size)
                                muxer.writeSampleData(videoTrackIndex, outBuf, vBufInfo)
                            }
                            videoCodec.releaseOutputBuffer(vOutIdx, false)
                            if ((vBufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                videoOutputDone = true
                            }
                        }
                    }

                    // 4. Drain Audio Output
                    val aOutIdx = audioCodec.dequeueOutputBuffer(aBufInfo, 5000)
                    when {
                        aOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioTrackIndex = muxer.addTrack(audioCodec.outputFormat)
                            if (videoTrackIndex >= 0 && audioTrackIndex >= 0 && !muxerStarted) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        aOutIdx >= 0 -> {
                            val outBuf = audioCodec.getOutputBuffer(aOutIdx)
                            if (outBuf != null && aBufInfo.size > 0 && (aBufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                                outBuf.position(aBufInfo.offset)
                                outBuf.limit(aBufInfo.offset + aBufInfo.size)
                                muxer.writeSampleData(audioTrackIndex, outBuf, aBufInfo)
                            }
                            audioCodec.releaseOutputBuffer(aOutIdx, false)
                            if ((aBufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                audioOutputDone = true
                            }
                        }
                    }
                }
            } finally {
                cachedBitmap?.recycle()
                frameBitmap.recycle()
                runCatching { videoCodec.stop() }
                runCatching { videoCodec.release() }
                runCatching { audioCodec.stop() }
                runCatching { audioCodec.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }

            outputFile
        }
    }

    private fun decodeScaledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while ((bounds.outWidth / sample) > reqW * 2 && (bounds.outHeight / sample) > reqH * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun drawBitmapWithMotionAndTransition(
        canvas: Canvas,
        bitmap: Bitmap,
        paint: Paint,
        width: Int,
        height: Int,
        progress: Float,
        timeInClipMs: Long,
        clipDurationMs: Long,
        motion: SceneMotionEffect,
        transition: SceneTransitionType,
        userScale: Float,
        userOffsetX: Float,
        userOffsetY: Float
    ) {
        val baseScale = max(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height) * userScale.coerceIn(1f, 2.5f)
        val motionScale = when (motion) {
            SceneMotionEffect.NONE -> 1.0f
            SceneMotionEffect.ZOOM_IN, SceneMotionEffect.PUSH_IN -> 1.0f + 0.14f * progress
            SceneMotionEffect.ZOOM_OUT, SceneMotionEffect.PULL_OUT -> 1.14f - 0.14f * progress
            SceneMotionEffect.KEN_BURNS -> 1.0f + 0.12f * progress
            SceneMotionEffect.PAN_LEFT, SceneMotionEffect.PAN_RIGHT -> 1.14f
        }
        val totalScale = baseScale * motionScale
        val scaledW = bitmap.width * totalScale
        val scaledH = bitmap.height * totalScale

        val panFactorX = when (motion) {
            SceneMotionEffect.PAN_LEFT -> 0.25f - 0.5f * progress
            SceneMotionEffect.PAN_RIGHT -> -0.25f + 0.5f * progress
            SceneMotionEffect.KEN_BURNS -> -0.1f + 0.2f * progress
            else -> 0f
        }

        val dx = (width - scaledW) / 2f + (userOffsetX * width * 0.2f) + (panFactorX * (scaledW - width).coerceAtLeast(0f) * 0.5f)
        val dy = (height - scaledH) / 2f + (userOffsetY * height * 0.2f)

        val alpha = when (transition) {
            SceneTransitionType.FADE_IN -> min(255, ((timeInClipMs / 450f) * 255).toInt()).coerceIn(0, 255)
            SceneTransitionType.FADE_OUT -> {
                val rem = (clipDurationMs - timeInClipMs).coerceAtLeast(0L)
                min(255, ((rem / 450f) * 255).toInt()).coerceIn(0, 255)
            }
            SceneTransitionType.FADE_THROUGH_BLACK,
            SceneTransitionType.CROSSFADE,
            SceneTransitionType.DISSOLVE -> {
                val inAlpha = min(1f, timeInClipMs / 320f)
                val outAlpha = min(1f, (clipDurationMs - timeInClipMs).coerceAtLeast(0L) / 320f)
                (min(inAlpha, outAlpha) * 255f).toInt().coerceIn(0, 255)
            }
            SceneTransitionType.CUT -> 255
        }
        paint.alpha = alpha
        val matrix = Matrix().apply {
            postScale(totalScale, totalScale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private fun mixTimelineAudioTo48kStereoPcm(
        timeline: AssembledTimeline,
        totalDurationMs: Long,
        targetSampleRate: Int
    ): ShortArray {
        val totalFrames = ((totalDurationMs / 1000.0) * targetSampleRate).toInt().coerceAtLeast(targetSampleRate)
        val mixFloat = FloatArray(totalFrames * 2)

        val hasNarration = timeline.segments.any { it.narration != null && File(it.narration.localAudioPath).exists() }

        // Mix Narrations
        timeline.segments.forEach { seg ->
            val nar = seg.narration ?: return@forEach
            val file = File(nar.localAudioPath)
            if (!file.exists()) return@forEach
            val pcm = decodeAudioFileToStereo48k(file, targetSampleRate)
            val startSampleIdx = (((seg.startTimeMs + 120L) / 1000.0) * targetSampleRate).toInt() * 2
            addScaledPcm(mixFloat, pcm, startSampleIdx, nar.volume.coerceIn(0.1f, 2f))
        }

        // Mix BGM (looped with fade-in/fade-out and ducking)
        timeline.bgmTracks.forEach { bgm ->
            val file = File(bgm.localAudioPath)
            if (!bgm.isEnabled || !file.exists()) return@forEach
            val rawPcm = decodeAudioFileToStereo48k(file, targetSampleRate)
            if (rawPcm.isEmpty()) return@forEach
            val trimStartSamples = ((bgm.trimStartMs / 1000.0) * targetSampleRate).toInt() * 2
            val trimmed = if (trimStartSamples in 1 until rawPcm.size) {
                rawPcm.copyOfRange(trimStartSamples, rawPcm.size)
            } else rawPcm
            if (trimmed.isEmpty()) return@forEach

            val gain = if (hasNarration) bgm.volume * 0.55f else bgm.volume
            val fadeInFrames = ((bgm.fadeInMs / 1000.0) * targetSampleRate).toInt().coerceAtLeast(1)
            val fadeOutFrames = ((bgm.fadeOutMs / 1000.0) * targetSampleRate).toInt().coerceAtLeast(1)
            for (f in 0 until totalFrames) {
                val srcIdx = (f * 2) % trimmed.size
                val env = when {
                    f < fadeInFrames -> f.toFloat() / fadeInFrames
                    f > totalFrames - fadeOutFrames -> (totalFrames - f).coerceAtLeast(0).toFloat() / fadeOutFrames
                    else -> 1f
                }
                mixFloat[f * 2] += (trimmed[srcIdx] / 32768f) * gain * env
                mixFloat[f * 2 + 1] += (trimmed[(srcIdx + 1) % trimmed.size] / 32768f) * gain * env
            }
        }

        // Mix SFX
        timeline.segments.forEach { seg ->
            seg.sfxList.forEach { sfx ->
                val file = File(sfx.localAudioPath)
                if (!sfx.isEnabled || !file.exists()) return@forEach
                val pcm = decodeAudioFileToStereo48k(file, targetSampleRate)
                val startSampleIdx = (((seg.startTimeMs + sfx.offsetInSceneMs) / 1000.0) * targetSampleRate).toInt() * 2
                addScaledPcm(mixFloat, pcm, startSampleIdx, sfx.volume.coerceIn(0.05f, 1.5f))
            }
        }

        return ShortArray(mixFloat.size) { i ->
            (mixFloat[i].coerceIn(-0.98f, 0.98f) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun addScaledPcm(dst: FloatArray, src: ShortArray, startIdx: Int, gain: Float) {
        if (src.isEmpty() || startIdx >= dst.size) return
        val maxLen = min(src.size, dst.size - startIdx)
        for (i in 0 until maxLen) {
            dst[startIdx + i] += (src[i] / 32768f) * gain
        }
    }

    private fun decodeAudioFileToStereo48k(file: File, targetRate: Int): ShortArray {
        if (file.extension.equals("wav", ignoreCase = true)) {
            val wav = decodeWavQuick(file, targetRate)
            if (wav != null) return wav
        }
        return runCatching {
            val extractor = MediaExtractor()
            extractor.setDataSource(file.absolutePath)
            var audioIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioIdx = i
                    format = f
                    break
                }
            }
            if (audioIdx < 0 || format == null) {
                extractor.release()
                return ShortArray(0)
            }
            extractor.selectTrack(audioIdx)
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val srcCh = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val outSamples = ArrayList<Short>()
            val info = MediaCodec.BufferInfo()
            var eos = false
            while (true) {
                if (!eos) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val read = extractor.readSampleData(buf, 0)
                        if (read < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val buf = codec.getOutputBuffer(outIdx)
                    if (buf != null && info.size > 0) {
                        val sb = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (sb.hasRemaining()) outSamples.add(sb.get())
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            codec.stop()
            codec.release()
            extractor.release()
            resampleToStereo(outSamples.toShortArray(), srcRate, srcCh, targetRate)
        }.getOrDefault(ShortArray(0))
    }

    private fun decodeWavQuick(file: File, targetRate: Int): ShortArray? {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF") return null
            val hdr = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
            val channels = hdr.getShort(22).toInt().coerceIn(1, 2)
            val sampleRate = hdr.getInt(24)
            val sb = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val raw = ShortArray(sb.remaining())
            sb.get(raw)
            resampleToStereo(raw, sampleRate, channels, targetRate)
        }.getOrNull()
    }

    private fun resampleToStereo(raw: ShortArray, srcRate: Int, srcCh: Int, dstRate: Int): ShortArray {
        if (raw.isEmpty() || srcRate <= 0) return ShortArray(0)
        val srcFrames = raw.size / srcCh
        val dstFrames = ((srcFrames.toDouble() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * 2)
        for (i in 0 until dstFrames) {
            val srcPos = (i.toDouble() * srcFrames / dstFrames).toInt().coerceIn(0, srcFrames - 1)
            val l = raw[srcPos * srcCh]
            val r = if (srcCh >= 2) raw[srcPos * srcCh + 1] else l
            out[i * 2] = l
            out[i * 2 + 1] = r
        }
        return out
    }

    private fun writeArgbToYuv420Image(argb: IntArray, width: Int, height: Int, image: Image) {
        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val uvRowStride = planes[1].rowStride
        val uvPixelStride = planes[1].pixelStride

        for (y in 0 until height) {
            for (x in 0 until width) {
                val p = argb[y * width + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(y * yRowStride + x, yVal.coerceIn(0, 255).toByte())
                if (y % 2 == 0 && x % 2 == 0) {
                    val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val uvOffset = (y / 2) * uvRowStride + (x / 2) * uvPixelStride
                    uBuf.put(uvOffset, uVal.coerceIn(0, 255).toByte())
                    vBuf.put(uvOffset, vVal.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun writeArgbToNv12Buffer(argb: IntArray, width: Int, height: Int, buf: ByteBuffer) {
        buf.clear()
        val ySize = width * height
        for (i in 0 until ySize) {
            val p = argb[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
            buf.put(i, yVal.coerceIn(0, 255).toByte())
        }
        var uvPos = ySize
        for (y in 0 until height step 2) {
            for (x in 0 until width step 2) {
                val p = argb[y * width + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                buf.put(uvPos++, uVal.coerceIn(0, 255).toByte())
                buf.put(uvPos++, vVal.coerceIn(0, 255).toByte())
            }
        }
    }
}
