package com.example.data.media

import com.example.data.local.entity.SceneMotionEffect
import com.example.data.local.entity.SceneTransitionType
import com.example.domain.timeline.AssembledTimeline
import java.io.File
import java.util.Locale

data class SubtitlePngCue(
    val pngFile: File,
    val startTimeMs: Long,
    val endTimeMs: Long
)

data class FfmpegRenderPlan(
    val arguments: List<String>,
    val outputFile: File,
    val estimatedDurationMs: Long
)

object FfmpegCommandBuilder {

    fun buildArguments(
        timeline: AssembledTimeline,
        subtitlePngCues: List<SubtitlePngCue>,
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int = 30,
        videoEncoder: String = "h264_mediacodec",
        bitrateBps: Int = 4_000_000
    ): FfmpegRenderPlan {
        val args = mutableListOf("-y")
        val validSegments = timeline.segments.filter {
            it.approvedImage != null && File(it.approvedImage.localImagePath).exists()
        }
        require(validSegments.isNotEmpty()) { "No approved scene images available to render." }

        // 1. Add Video Image Inputs
        validSegments.forEach { seg ->
            val durSec = String.format(Locale.US, "%.3f", seg.durationMs / 1000.0)
            args.addAll(listOf("-loop", "1", "-t", durSec, "-i", seg.approvedImage!!.localImagePath))
        }

        // 2. Add Subtitle PNG Overlay Inputs
        val subtitleInputStartIndex = validSegments.size
        subtitlePngCues.forEach { cue ->
            args.addAll(listOf("-i", cue.pngFile.absolutePath))
        }

        // 3. Add Audio Inputs (Narrations, BGMs, SFX)
        var nextInputIndex = subtitleInputStartIndex + subtitlePngCues.size
        val audioStreamLabels = mutableListOf<String>()
        val audioFilterParts = mutableListOf<String>()

        val hasAnyNarration = validSegments.any {
            it.narration != null && File(it.narration.localAudioPath).exists()
        }

        // Narrations placed cleanly at scene start + 120ms
        validSegments.forEach { seg ->
            val nar = seg.narration
            if (nar != null && File(nar.localAudioPath).exists()) {
                val idx = nextInputIndex++
                args.addAll(listOf("-i", nar.localAudioPath))
                val delayMs = (seg.startTimeMs + 120L).coerceAtLeast(0L)
                val label = "aud_nar_$idx"
                val vol = String.format(Locale.US, "%.2f", nar.volume.coerceIn(0.1f, 2.0f))
                audioFilterParts.add(
                    "[$idx:a]aformat=sample_rates=48000:channel_layouts=stereo,volume=$vol,adelay=${delayMs}|${delayMs}[$label]"
                )
                audioStreamLabels.add("[$label]")
            }
        }

        // BGM tracks (looped to total duration, faded in/out, ducked under narration)
        val totalDurSec = (timeline.totalDurationMs / 1000.0).coerceAtLeast(1.0)
        timeline.bgmTracks.forEach { bgm ->
            val bgmFile = File(bgm.localAudioPath)
            if (bgm.isEnabled && bgmFile.exists()) {
                val idx = nextInputIndex++
                args.addAll(listOf("-stream_loop", "-1", "-i", bgmFile.absolutePath))
                val label = "aud_bgm_$idx"
                val effectiveVol = if (hasAnyNarration) (bgm.volume * 0.55f) else bgm.volume
                val volStr = String.format(Locale.US, "%.3f", effectiveVol.coerceIn(0.02f, 1.0f))
                val trimStartSec = String.format(Locale.US, "%.3f", bgm.trimStartMs / 1000.0)
                val fadeInSec = String.format(Locale.US, "%.3f", (bgm.fadeInMs / 1000.0).coerceIn(0.0, 4.0))
                val fadeOutSec = String.format(Locale.US, "%.3f", (bgm.fadeOutMs / 1000.0).coerceIn(0.0, 4.0))
                val fadeOutStart = String.format(Locale.US, "%.3f", (totalDurSec - (bgm.fadeOutMs / 1000.0)).coerceAtLeast(0.1))
                val totalDurStr = String.format(Locale.US, "%.3f", totalDurSec)
                val trimClause = if (bgm.trimStartMs > 0L) "atrim=start=$trimStartSec," else ""
                audioFilterParts.add(
                    "[$idx:a]${trimClause}asetpts=PTS-STARTPTS,atrim=duration=$totalDurStr," +
                        "aformat=sample_rates=48000:channel_layouts=stereo,volume=$volStr," +
                        "afade=t=in:st=0:d=$fadeInSec,afade=t=out:st=$fadeOutStart:d=$fadeOutSec[$label]"
                )
                audioStreamLabels.add("[$label]")
            }
        }

        // SFX tracks placed at scene.startTimeMs + sfx.offsetInSceneMs
        validSegments.forEach { seg ->
            seg.sfxList.forEach { sfx ->
                val sfxFile = File(sfx.localAudioPath)
                if (sfx.isEnabled && sfxFile.exists()) {
                    val idx = nextInputIndex++
                    args.addAll(listOf("-i", sfxFile.absolutePath))
                    val label = "aud_sfx_$idx"
                    val delayMs = (seg.startTimeMs + sfx.offsetInSceneMs).coerceAtLeast(0L)
                    val volStr = String.format(Locale.US, "%.2f", sfx.volume.coerceIn(0.05f, 1.5f))
                    audioFilterParts.add(
                        "[$idx:a]aformat=sample_rates=48000:channel_layouts=stereo,volume=$volStr,adelay=${delayMs}|${delayMs}[$label]"
                    )
                    audioStreamLabels.add("[$label]")
                }
            }
        }

        // Silent fallback audio track if project has zero audio assets so MP4 always carries 48kHz AAC
        val silentInputIdx = nextInputIndex
        args.addAll(
            listOf(
                "-f", "lavfi",
                "-t", String.format(Locale.US, "%.3f", totalDurSec),
                "-i", "anullsrc=channel_layout=stereo:sample_rate=48000"
            )
        )

        // 4. Build Filter Complex for Video Motion + Transitions
        val filterParts = mutableListOf<String>()
        val preW = (width * 1.4).toInt()
        val preH = (height * 1.4).toInt()

        validSegments.forEachIndexed { idx, seg ->
            val frames = ((seg.durationMs / 1000.0) * fps).toInt().coerceAtLeast(fps)
            val cfg = seg.timelineConfig
            val userScale = cfg.imageScale.coerceIn(1.0f, 2.5f)
            val offsetShiftX = cfg.imageOffsetX.coerceIn(-1f, 1f) * 0.25f
            val offsetShiftY = cfg.imageOffsetY.coerceIn(-1f, 1f) * 0.25f
            val motion = SceneMotionEffect.fromId(cfg.motionEffect)

            val zoomExpr = when (motion) {
                SceneMotionEffect.NONE -> String.format(Locale.US, "%.3f", userScale)
                SceneMotionEffect.ZOOM_IN, SceneMotionEffect.PUSH_IN ->
                    String.format(Locale.US, "%.3f+0.14*(on/%d)", userScale, frames)
                SceneMotionEffect.ZOOM_OUT, SceneMotionEffect.PULL_OUT ->
                    String.format(Locale.US, "%.3f-0.14*(on/%d)", userScale + 0.14f, frames)
                SceneMotionEffect.KEN_BURNS ->
                    String.format(Locale.US, "%.3f+0.12*(on/%d)", userScale, frames)
                SceneMotionEffect.PAN_LEFT, SceneMotionEffect.PAN_RIGHT ->
                    String.format(Locale.US, "%.3f", maxOf(userScale, 1.15f))
            }

            val xExpr = when (motion) {
                SceneMotionEffect.PAN_LEFT ->
                    "(iw-iw/zoom)*0.85-(iw-iw/zoom)*0.7*(on/$frames)"
                SceneMotionEffect.PAN_RIGHT ->
                    "(iw-iw/zoom)*0.15+(iw-iw/zoom)*0.7*(on/$frames)"
                SceneMotionEffect.KEN_BURNS ->
                    "(iw-iw/zoom)*0.40+(iw-iw/zoom)*0.22*(on/$frames)"
                else ->
                    String.format(Locale.US, "(iw-iw/zoom)*(0.5+%.3f)", offsetShiftX)
            }
            val yExpr = String.format(Locale.US, "(ih-ih/zoom)*(0.5+%.3f)", offsetShiftY)

            val transition = SceneTransitionType.fromId(cfg.transitionType)
            val transDurSec = String.format(Locale.US, "%.3f", (cfg.transitionDurationMs / 1000.0).coerceIn(0.2, 1.2))
            val clipDurSec = seg.durationMs / 1000.0
            val fadeOutStart = String.format(Locale.US, "%.3f", (clipDurSec - 0.35).coerceAtLeast(0.1))

            val fadeSuffix = when (transition) {
                SceneTransitionType.FADE_IN -> ",fade=t=in:st=0:d=$transDurSec"
                SceneTransitionType.FADE_OUT -> ",fade=t=out:st=$fadeOutStart:d=0.35"
                SceneTransitionType.FADE_THROUGH_BLACK ->
                    ",fade=t=in:st=0:d=0.30,fade=t=out:st=$fadeOutStart:d=0.30"
                else -> ""
            }

            filterParts.add(
                "[$idx:v]scale=${preW}:${preH}:force_original_aspect_ratio=increase," +
                    "crop=${preW}:${preH},setsar=1," +
                    "zoompan=z='$zoomExpr':x='$xExpr':y='$yExpr':d=$frames:s=${width}x${height}:fps=$fps," +
                    "format=yuv420p,setsar=1$fadeSuffix[v$idx]"
            )
        }

        // Chain transitions / concat
        var currentVideoLabel = "[v0]"
        if (validSegments.size > 1) {
            val anyOverlap = validSegments.drop(1).any { it.transitionOverlapWithPrevMs > 0L }
            if (anyOverlap) {
                var runningEndMs = validSegments[0].durationMs
                for (i in 1 until validSegments.size) {
                    val seg = validSegments[i]
                    val outLabel = "[vx$i]"
                    val overlap = seg.transitionOverlapWithPrevMs
                    if (overlap > 0L) {
                        val trans = when (SceneTransitionType.fromId(seg.timelineConfig.transitionType)) {
                            SceneTransitionType.DISSOLVE -> "dissolve"
                            else -> "fade"
                        }
                        val durSec = String.format(Locale.US, "%.3f", overlap / 1000.0)
                        val offsetSec = String.format(Locale.US, "%.3f", (runningEndMs - overlap).coerceAtLeast(0L) / 1000.0)
                        filterParts.add(
                            "$currentVideoLabel[v$i]xfade=transition=$trans:duration=$durSec:offset=$offsetSec$outLabel"
                        )
                        runningEndMs = runningEndMs - overlap + seg.durationMs
                    } else {
                        // Concatenate seamlessly when this segment uses non-overlapping transition
                        filterParts.add(
                            "$currentVideoLabel[v$i]concat=n=2:v=1:a=0$outLabel"
                        )
                        runningEndMs += seg.durationMs
                    }
                    currentVideoLabel = outLabel
                }
            } else {
                val concatInputs = validSegments.indices.joinToString("") { "[v$it]" }
                filterParts.add("${concatInputs}concat=n=${validSegments.size}:v=1:a=0[vconcat]")
                currentVideoLabel = "[vconcat]"
            }
        }

        // 5. Composite Android-shaped Myanmar Unicode Subtitle PNG Overlays
        subtitlePngCues.forEachIndexed { idx, cue ->
            val subInputIdx = subtitleInputStartIndex + idx
            val startSec = String.format(Locale.US, "%.3f", cue.startTimeMs / 1000.0)
            val endSec = String.format(Locale.US, "%.3f", cue.endTimeMs / 1000.0)
            val outLabel = "[vsub$idx]"
            filterParts.add(
                "$currentVideoLabel[$subInputIdx:v]overlay=0:0:enable='between(t,$startSec,$endSec)'$outLabel"
            )
            currentVideoLabel = outLabel
        }

        // Final format guard
        filterParts.add("${currentVideoLabel}format=yuv420p[vout]")

        // 6. Audio Mix Graph
        val finalAudioLabel: String
        if (audioStreamLabels.isNotEmpty()) {
            filterParts.addAll(audioFilterParts)
            val mixInputs = audioStreamLabels.joinToString("") + "[$silentInputIdx:a]"
            val count = audioStreamLabels.size + 1
            filterParts.add(
                "${mixInputs}amix=inputs=$count:duration=longest:dropout_transition=0:normalize=0," +
                    "atrim=duration=${String.format(Locale.US, "%.3f", totalDurSec)},aresample=48000[aout]"
            )
            finalAudioLabel = "[aout]"
        } else {
            finalAudioLabel = "[$silentInputIdx:a]"
        }

        args.addAll(listOf("-filter_complex", filterParts.joinToString(";")))
        args.addAll(listOf("-map", "[vout]", "-map", finalAudioLabel))
        args.addAll(
            listOf(
                "-c:v", videoEncoder,
                "-b:v", bitrateBps.toString(),
                "-pix_fmt", "yuv420p",
                "-r", fps.toString(),
                "-c:a", "aac",
                "-b:a", "192k",
                "-ar", "48000",
                "-ac", "2",
                "-movflags", "+faststart",
                "-shortest",
                outputFile.absolutePath
            )
        )

        return FfmpegRenderPlan(
            arguments = args,
            outputFile = outputFile,
            estimatedDurationMs = timeline.totalDurationMs
        )
    }
}
