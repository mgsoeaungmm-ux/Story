package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.AiStoryStudioApp
import com.example.domain.model.TtsEngineType

class TtsGenerationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AiStoryStudioApp ?: return Result.failure()
        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure()
        val sceneId = inputData.getString(KEY_SCENE_ID) ?: return Result.failure()
        val narrationText = inputData.getString(KEY_NARRATION_TEXT) ?: return Result.failure()
        val voiceId = inputData.getString(KEY_VOICE_ID) ?: "shoon"
        val engineId = inputData.getString(KEY_ENGINE_ID)
        val engine = engineId?.let { TtsEngineType.fromId(it) }

        val result = app.container.repository.generateMyanmarSceneVoice(
            projectId = projectId,
            sceneId = sceneId,
            narrationText = narrationText,
            voiceId = voiceId,
            preferredEngine = engine
        )

        return result.fold(
            onSuccess = { outcome ->
                Result.success(
                    workDataOf(
                        KEY_SCENE_ID to sceneId,
                        KEY_DURATION_MS to outcome.audio.actualDurationMs,
                        KEY_ENGINE_USED to outcome.audio.providerUsed,
                        KEY_FALLBACK_NOTICE to outcome.fallbackNotice
                    )
                )
            },
            onFailure = { err ->
                Result.failure(workDataOf(KEY_ERROR to (err.message ?: "Myanmar TTS failed.")))
            }
        )
    }

    companion object {
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_SCENE_ID = "scene_id"
        const val KEY_NARRATION_TEXT = "narration_text"
        const val KEY_VOICE_ID = "voice_id"
        const val KEY_ENGINE_ID = "engine_id"
        const val KEY_DURATION_MS = "duration_ms"
        const val KEY_ENGINE_USED = "engine_used"
        const val KEY_FALLBACK_NOTICE = "fallback_notice"
        const val KEY_ERROR = "error"

        fun buildInput(
            projectId: String,
            sceneId: String,
            narrationText: String,
            voiceId: String,
            engineId: String? = null
        ): Data = workDataOf(
            KEY_PROJECT_ID to projectId,
            KEY_SCENE_ID to sceneId,
            KEY_NARRATION_TEXT to narrationText,
            KEY_VOICE_ID to voiceId,
            KEY_ENGINE_ID to engineId
        )
    }
}
