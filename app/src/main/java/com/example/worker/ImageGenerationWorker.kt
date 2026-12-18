package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.AiStoryStudioApp
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.domain.model.AiProviderType
import com.example.domain.model.ImageAspectRatio
import com.example.domain.model.ImageGenerationRequest
import com.example.domain.model.ImageProviderType
import kotlinx.coroutines.flow.first
import java.util.UUID

class ImageGenerationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AiStoryStudioApp ?: return Result.failure()
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val db = app.container.database
        val jobDao = db.imageJobDao()
        val job = jobDao.getJobById(jobId) ?: return Result.failure()

        if (isStopped || job.status == "CANCELLED") {
            jobDao.updateJobStatus(jobId, "CANCELLED", 0, "Cancelled by user")
            return Result.failure()
        }

        jobDao.updateJobStatus(jobId, "RUNNING", 25, null, null)
        setProgress(workDataOf(KEY_PROGRESS to 25))

        val settings = app.container.encryptedApiKeyStore.imageProviderSettings.first()
        val providerType = ImageProviderType.fromId(job.providerId)
        val provider = app.container.getImageProvider(providerType)
            ?: run {
                val msg = "Image provider ${providerType.displayName} requires Manual Upload."
                jobDao.updateJobStatus(jobId, "FAILED", 0, msg, null)
                return Result.failure(workDataOf(KEY_ERROR to msg))
            }

        val apiKey = when (providerType) {
            ImageProviderType.HUGGING_FACE -> app.container.encryptedApiKeyStore.getApiKey(AiProviderType.HUGGING_FACE)
            ImageProviderType.CUSTOM_HTTP -> app.container.encryptedApiKeyStore.getApiKey(AiProviderType.CUSTOM_IMAGE)
            ImageProviderType.MANUAL_UPLOAD -> null
        }

        val request = ImageGenerationRequest(
            prompt = job.prompt,
            negativePrompt = job.negativePrompt,
            aspectRatio = ImageAspectRatio.fromLabel(job.aspectRatio),
            modelId = job.modelId
        )

        val result = provider.generateImage(
            request = request,
            apiKey = apiKey,
            customEndpointUrl = settings.customEndpointUrl
        )

        if (isStopped) {
            jobDao.updateJobStatus(jobId, "CANCELLED", 0, "Cancelled by user")
            return Result.failure()
        }

        return result.fold(
            onSuccess = { savedFile ->
                if (job.targetType == TARGET_CHARACTER) {
                    val existing = db.characterImageDao().getImagesForCharacter(job.targetId)
                    val isFirst = existing.isEmpty()
                    val charImage = CharacterImageEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = job.projectId,
                        characterId = job.targetId,
                        referenceType = job.targetSubType.ifBlank { "PORTRAIT" },
                        localImagePath = savedFile.absolutePath,
                        prompt = job.prompt,
                        negativePrompt = job.negativePrompt,
                        sourceType = "AI_GENERATED",
                        providerUsed = providerType.id,
                        modelUsed = job.modelId,
                        isPrimary = isFirst
                    )
                    db.characterImageDao().insertCharacterImage(charImage)
                    if (isFirst) {
                        db.characterDao().updatePrimaryReferenceUri(job.targetId, savedFile.absolutePath)
                    }
                } else {
                    val existing = db.sceneImageDao().getImagesForScene(job.targetId)
                    val hasApproved = existing.any { it.isApproved }
                    val sceneImg = SceneImageEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = job.projectId,
                        sceneId = job.targetId,
                        localImagePath = savedFile.absolutePath,
                        aspectRatio = job.aspectRatio,
                        prompt = job.prompt,
                        negativePrompt = job.negativePrompt,
                        sourceType = "AI_GENERATED",
                        providerUsed = providerType.id,
                        modelUsed = job.modelId,
                        usedCharacterConditioning = provider.supportsReferenceConditioning,
                        isSelectedCandidate = true,
                        isApproved = false
                    )
                    if (!hasApproved) {
                        db.sceneImageDao().selectCandidateImage(job.targetId, sceneImg.id)
                    }
                    db.sceneImageDao().insertSceneImage(sceneImg)
                    db.sceneImageDao().selectCandidateImage(job.targetId, sceneImg.id)
                }

                jobDao.updateJobStatus(
                    jobId = jobId,
                    status = "SUCCEEDED",
                    progress = 100,
                    errorMessage = null,
                    resultPath = savedFile.absolutePath
                )
                Result.success(workDataOf(KEY_JOB_ID to jobId))
            },
            onFailure = { err ->
                val msg = err.message ?: "Image generation failed."
                jobDao.updateJobStatus(jobId, "FAILED", 0, msg, null)
                Result.failure(workDataOf(KEY_ERROR to msg))
            }
        )
    }

    companion object {
        const val UNIQUE_QUEUE_NAME = "studio_sequential_image_queue"
        const val KEY_JOB_ID = "job_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val TARGET_SCENE = "SCENE"
        const val TARGET_CHARACTER = "CHARACTER"

        fun inputForJob(jobId: String): Data = workDataOf(KEY_JOB_ID to jobId)
    }
}
