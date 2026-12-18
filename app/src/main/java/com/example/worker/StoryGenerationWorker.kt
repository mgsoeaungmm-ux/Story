package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.AiStoryStudioApp
import com.example.domain.model.StoryGenerationRequest

class StoryGenerationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AiStoryStudioApp
            ?: return Result.failure(workDataOf(KEY_ERROR to "Application context unavailable."))

        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure()
        val projectTitle = inputData.getString(KEY_TITLE).orEmpty()
        val storyIdea = inputData.getString(KEY_IDEA).orEmpty()
        val genre = inputData.getString(KEY_GENRE) ?: "Drama"
        val language = inputData.getString(KEY_LANGUAGE) ?: "Burmese"
        val duration = inputData.getInt(KEY_DURATION, 60)
        val style = inputData.getString(KEY_STYLE) ?: "Cinematic Realistic"
        val tone = inputData.getString(KEY_TONE) ?: "Emotional"
        val audience = inputData.getString(KEY_AUDIENCE) ?: "General"
        val providerId = inputData.getString(KEY_PROVIDER_ID)

        setProgress(workDataOf(KEY_PROGRESS to 25))

        val request = StoryGenerationRequest(
            projectId = projectId,
            projectTitle = projectTitle,
            storyIdea = storyIdea,
            genre = genre,
            language = language,
            durationSeconds = duration,
            style = style,
            tone = tone,
            targetAudience = audience
        )

        val outcome = app.container.repository.generateAndPersistStory(request, providerId)
        return outcome.fold(
            onSuccess = { savedProjectId ->
                Result.success(workDataOf(KEY_PROJECT_ID to savedProjectId))
            },
            onFailure = { error ->
                Result.failure(workDataOf(KEY_ERROR to (error.message ?: "Story generation failed.")))
            }
        )
    }

    companion object {
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_TITLE = "title"
        const val KEY_IDEA = "idea"
        const val KEY_GENRE = "genre"
        const val KEY_LANGUAGE = "language"
        const val KEY_DURATION = "duration"
        const val KEY_STYLE = "style"
        const val KEY_TONE = "tone"
        const val KEY_AUDIENCE = "audience"
        const val KEY_PROVIDER_ID = "provider_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"

        fun buildInputData(
            request: StoryGenerationRequest,
            explicitProviderId: String?
        ): Data = workDataOf(
            KEY_PROJECT_ID to request.projectId,
            KEY_TITLE to request.projectTitle,
            KEY_IDEA to request.storyIdea,
            KEY_GENRE to request.genre,
            KEY_LANGUAGE to request.language,
            KEY_DURATION to request.durationSeconds,
            KEY_STYLE to request.style,
            KEY_TONE to request.tone,
            KEY_AUDIENCE to request.targetAudience,
            KEY_PROVIDER_ID to explicitProviderId
        )
    }
}
