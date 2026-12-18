package com.example.domain.audio

import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import kotlin.math.ceil

data class AudioSyncResult(
    val updatedScenes: List<SceneEntity>,
    val updatedAudios: List<SceneAudioEntity>,
    val totalTimelineDurationMs: Long,
    val extendedSceneIds: Set<String>
)

object AudioSyncEngine {

    /**
     * Synchronizes scenes and narration audio start/end timestamps across the timeline.
     * If narration actualDurationMs exceeds scene duration, extends scene.durationSeconds
     * rather than speeding up narration unnaturally.
     */
    fun synchronizeTimeline(
        orderedScenes: List<SceneEntity>,
        sceneAudios: List<SceneAudioEntity>
    ): AudioSyncResult {
        val audioByScene = sceneAudios.groupBy { it.sceneId }
            .mapValues { (_, list) -> list.maxByOrNull { it.updatedAt } }

        val updatedScenes = mutableListOf<SceneEntity>()
        val updatedAudios = mutableListOf<SceneAudioEntity>()
        val extendedIds = mutableSetOf<String>()
        var cursorMs = 0L

        orderedScenes.sortedBy { it.sceneOrder }.forEach { scene ->
            val audio = audioByScene[scene.id]
            val currentSceneDurationMs = scene.durationSeconds * 1000L
            val requiredSceneDurationSec = if (audio != null && audio.actualDurationMs > currentSceneDurationMs) {
                extendedIds.add(scene.id)
                ceil(audio.actualDurationMs / 1000.0).toInt().coerceAtLeast(scene.durationSeconds)
            } else {
                scene.durationSeconds
            }

            val finalScene = if (requiredSceneDurationSec != scene.durationSeconds) {
                scene.copy(durationSeconds = requiredSceneDurationSec)
            } else {
                scene
            }
            updatedScenes.add(finalScene)

            if (audio != null) {
                val syncedAudio = audio.copy(
                    audioStartTimeMs = cursorMs,
                    audioEndTimeMs = cursorMs + audio.actualDurationMs
                )
                updatedAudios.add(syncedAudio)
            }
            cursorMs += requiredSceneDurationSec * 1000L
        }

        return AudioSyncResult(
            updatedScenes = updatedScenes,
            updatedAudios = updatedAudios,
            totalTimelineDurationMs = cursorMs,
            extendedSceneIds = extendedIds
        )
    }
}
