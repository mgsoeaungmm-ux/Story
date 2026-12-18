package com.example.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.AiStoryStudioApp
import com.example.R
import com.example.data.media.ExportResolutionPreset
import com.example.domain.timeline.TimelineCalculationEngine
import kotlinx.coroutines.CancellationException

class VideoRenderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val app = applicationContext as AiStoryStudioApp
        val db = app.container.database
        val renderDao = db.renderJobDao()
        val renderEngine = app.container.videoRenderingEngine

        val job = renderDao.getRenderJobById(jobId) ?: return Result.failure()
        if (job.status == "CANCELLED") return Result.failure()

        setForegroundSafe(job.title, 5)
        renderDao.updateRenderProgress(jobId, "RUNNING", 5, "Preparing timeline & assets...")

        return try {
            val details = db.projectDao().getProjectWithDetails(job.projectId)
                ?: throw IllegalStateException("Project not found for render.")

            val timeline = TimelineCalculationEngine.assemble(details)
            val preset = ExportResolutionPreset.fromId(job.resolutionLabel)

            val outcome = renderEngine.renderProjectVideo(
                jobId = job.id,
                projectTitle = details.project.title,
                timeline = timeline,
                resolutionPreset = preset,
                onProgress = { pct, msg ->
                    setProgressAsync(workDataOf(KEY_PROGRESS to pct))
                    // Lightweight fire-and-forget DB status update happens safely via blocking wrapper or repository
                    kotlinx.coroutines.runBlocking {
                        renderDao.updateRenderProgress(jobId, "RUNNING", pct, msg)
                    }
                },
                isCancelled = { isStopped }
            ).getOrThrow()

            renderDao.updateRenderJob(
                job.copy(
                    status = "SUCCEEDED",
                    progress = 100,
                    statusMessage = outcome.validation.diagnostic,
                    engineUsed = outcome.engineUsed,
                    outputFilePath = outcome.outputFile.absolutePath,
                    durationMs = outcome.validation.durationMs,
                    fileSizeBytes = outcome.validation.fileSizeBytes,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(
                workDataOf(
                    KEY_JOB_ID to jobId,
                    KEY_OUTPUT_PATH to outcome.outputFile.absolutePath
                )
            )
        } catch (ce: CancellationException) {
            renderDao.updateRenderProgress(jobId, "CANCELLED", 0, "Cancelled by user")
            Result.failure()
        } catch (t: Throwable) {
            val msg = t.message ?: "Video rendering failed."
            val status = if (isStopped || msg.contains("cancelled", ignoreCase = true)) "CANCELLED" else "FAILED"
            renderDao.updateRenderProgress(jobId, status, 0, msg, msg)
            Result.failure(workDataOf(KEY_ERROR to msg))
        }
    }

    private suspend fun setForegroundSafe(title: String, progress: Int) {
        runCatching {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Video Rendering",
                    NotificationManager.IMPORTANCE_LOW
                )
                nm.createNotificationChannel(ch)
            }
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Rendering: $title")
                .setContentText("Exporting MP4 ($progress%)")
                .setOngoing(true)
                .setProgress(100, progress, false)
                .build()

            val fgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                ForegroundInfo(NOTIFICATION_ID, notification)
            }
            setForeground(fgInfo)
        }
    }

    companion object {
        const val UNIQUE_RENDER_QUEUE = "ai_story_studio_video_render_queue"
        const val KEY_JOB_ID = "render_job_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_ERROR = "error"
        private const val CHANNEL_ID = "studio_video_render"
        private const val NOTIFICATION_ID = 3042

        fun buildInput(jobId: String): Data = workDataOf(KEY_JOB_ID to jobId)
    }
}
