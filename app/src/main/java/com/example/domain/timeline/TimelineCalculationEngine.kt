package com.example.domain.timeline

import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.AudioTrackType
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.SceneTimelineConfigEntity
import com.example.data.local.entity.SceneTransitionType
import com.example.data.local.entity.SubtitleSegmentEntity
import com.example.data.local.relation.ProjectWithDetails
import kotlin.math.max
import kotlin.math.min

data class TimelineSceneSegment(
    val scene: SceneEntity,
    val approvedImage: SceneImageEntity?,
    val timelineConfig: SceneTimelineConfigEntity,
    val narration: SceneAudioEntity?,
    val sfxList: List<SceneSoundEffectEntity>,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val transitionOverlapWithPrevMs: Long
)

data class AssembledTimeline(
    val projectId: String,
    val segments: List<TimelineSceneSegment>,
    val subtitles: List<SubtitleSegmentEntity>,
    val bgmTracks: List<AudioTrackEntity>,
    val totalDurationMs: Long,
    val missingApprovedImageSceneOrders: List<Int>,
    val missingAudioSceneOrders: List<Int>
) {
    val isReadyForExport: Boolean
        get() = segments.isNotEmpty() && missingApprovedImageSceneOrders.isEmpty()
}

object TimelineCalculationEngine {

    fun assemble(details: ProjectWithDetails): AssembledTimeline {
        val orderedScenes = details.orderedScenes
        val segments = mutableListOf<TimelineSceneSegment>()
        val missingImages = mutableListOf<Int>()
        val missingAudio = mutableListOf<Int>()
        var cursorMs = 0L

        orderedScenes.forEachIndexed { index, scene ->
            val approvedImg = details.approvedImageForScene(scene.id)
            if (approvedImg == null) {
                missingImages.add(scene.sceneOrder)
            }
            val narration = details.audioForScene(scene.id)
            if (narration == null) {
                missingAudio.add(scene.sceneOrder)
            }
            val config = details.timelineConfigForScene(scene.id)
            val sfx = details.sfxForScene(scene.id).filter { it.isEnabled }

            // Never shorten scene below actual narration duration
            val baseSceneMs = max(1000L, scene.durationSeconds * 1000L)
            val actualDurationMs = if (narration != null && narration.actualDurationMs > baseSceneMs) {
                narration.actualDurationMs + 300L
            } else {
                baseSceneMs
            }

            val overlapMs = if (index == 0) {
                0L
            } else {
                val prevDur = segments.last().durationMs
                val transitionType = SceneTransitionType.fromId(config.transitionType)
                when (transitionType) {
                    SceneTransitionType.CROSSFADE,
                    SceneTransitionType.DISSOLVE -> {
                        val requested = config.transitionDurationMs.coerceIn(150L, 1500L)
                        min(requested, min(prevDur / 4L, actualDurationMs / 4L)).coerceAtLeast(0L)
                    }
                    else -> 0L
                }
            }

            val startMs = (cursorMs - overlapMs).coerceAtLeast(0L)
            val endMs = startMs + actualDurationMs
            cursorMs = endMs

            segments.add(
                TimelineSceneSegment(
                    scene = scene,
                    approvedImage = approvedImg,
                    timelineConfig = config,
                    narration = narration,
                    sfxList = sfx,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    durationMs = actualDurationMs,
                    transitionOverlapWithPrevMs = overlapMs
                )
            )
        }

        val activeBgm = details.audioTracks.filter {
            it.isEnabled && it.trackType == AudioTrackType.BACKGROUND_MUSIC.id
        }
        val activeSubtitles = details.orderedSubtitles.filter { it.isEnabled }

        return AssembledTimeline(
            projectId = details.project.id,
            segments = segments,
            subtitles = activeSubtitles,
            bgmTracks = activeBgm,
            totalDurationMs = cursorMs,
            missingApprovedImageSceneOrders = missingImages,
            missingAudioSceneOrders = missingAudio
        )
    }

    fun findActiveSegmentAt(timeline: AssembledTimeline, timeMs: Long): TimelineSceneSegment? {
        if (timeline.segments.isEmpty()) return null
        return timeline.segments.lastOrNull { timeMs >= it.startTimeMs && timeMs <= it.endTimeMs }
            ?: timeline.segments.firstOrNull { timeMs <= it.endTimeMs }
            ?: timeline.segments.last()
    }

    fun findActiveSubtitleAt(timeline: AssembledTimeline, timeMs: Long): SubtitleSegmentEntity? =
        timeline.subtitles.firstOrNull { it.isEnabled && timeMs >= it.startTimeMs && timeMs < it.endTimeMs }
}
