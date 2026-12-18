package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.entity.RenderJobEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.DeviceCapabilityInspector
import com.example.data.media.DeviceCapabilityReport
import com.example.data.media.ExportMediaManager
import com.example.data.media.ExportResolutionPreset
import com.example.domain.timeline.TimelineCalculationEngine
import com.example.ui.components.CinemaBadgeText
import com.example.ui.components.ProjectPickerBanner
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioModuleStrip
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.components.StudioTopHeader
import com.example.ui.navigation.StudioModuleTab
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import java.io.File

@Composable
fun ExportStudioScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    deviceCapabilities: DeviceCapabilityReport,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onStartRender: (ProjectWithDetails, ExportResolutionPreset) -> Unit,
    onCancelRender: (RenderJobEntity) -> Unit,
    onRetryRender: (ProjectWithDetails, RenderJobEntity) -> Unit,
    onSaveToGallery: (RenderJobEntity) -> Unit,
    onExportToSafUri: (RenderJobEntity, Uri) -> Unit,
    onDeleteRenderedVideo: (RenderJobEntity) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedResolution by remember { mutableStateOf(ExportResolutionPreset.HD_720P) }
    var playingJob by remember { mutableStateOf<RenderJobEntity?>(null) }
    var pendingSafJob by remember { mutableStateOf<RenderJobEntity?>(null) }

    val safCreateDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        val job = pendingSafJob
        if (uri != null && job != null) {
            onExportToSafUri(job, uri)
        }
        pendingSafJob = null
    }

    val timeline = remember(projectDetails) {
        projectDetails?.let { TimelineCalculationEngine.assemble(it) }
    }
    val hasActiveRender = projectDetails?.orderedRenderJobs?.any {
        it.status == "QUEUED" || it.status == "RUNNING"
    } == true

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
        ) {
            StudioTopHeader(
                title = projectDetails?.project?.title ?: strings.screenExportStudio,
                subtitle = strings.screenExportStudio,
                onBack = onBack
            )

            StudioModuleStrip(
                currentTab = StudioModuleTab.EXPORT,
                strings = strings,
                onSelectModule = onNavigateModule
            )

            if (projectDetails == null || timeline == null) {
                ProjectPickerBanner(
                    projects = allProjects,
                    strings = strings,
                    onSelectProject = onSelectProject,
                    onCreateNew = onCreateStory
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Export Readiness & Timeline Summary
                    item {
                        StudioCard(highlighted = timeline.isReadyForExport, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Export Timeline Summary",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    StudioStatusPill(
                                        text = "${timeline.totalDurationMs / 1000.0}s",
                                        tint = if (timeline.isReadyForExport) StudioSuccess else StudioWarning
                                    )
                                }
                                Text(
                                    text = "Scenes: ${timeline.segments.size} • Subtitles: ${timeline.subtitles.size} • BGM: ${timeline.bgmTracks.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioGold
                                )
                                Text(
                                    text = "Spec: 9:16 • 30 FPS • H.264 (yuv420p) • AAC 48 kHz • MP4",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!timeline.isReadyForExport) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.Warning, contentDescription = null, tint = StudioWarning)
                                        Text(
                                            text = "Approve scene images in Image Studio for scene(s): ${timeline.missingApprovedImageSceneOrders.joinToString(", ")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = StudioWarning
                                        )
                                    }
                                    StudioOutlinedGoldButton(
                                        text = strings.screenImageStudio,
                                        onClick = { onNavigateModule(StudioModuleTab.IMAGE) }
                                    )
                                }
                            }
                        }
                    }

                    // 2. Device Capability & FFmpeg License Inspection
                    item {
                        StudioCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.HighQuality, contentDescription = null, tint = StudioGold)
                                    Text(
                                        text = strings.deviceCapabilitiesTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "RAM: ${deviceCapabilities.totalRamMb} MB (${deviceCapabilities.availableRamMb} MB free) • Storage Free: ${deviceCapabilities.freeStorageMb} MB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = deviceCapabilities.ffmpegCompatibilityNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "License: ${deviceCapabilities.ffmpegLicenseNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "1080×1920 Check: ${deviceCapabilities.reason1080p}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (deviceCapabilities.is1080pAllowed) StudioSuccess else StudioWarning
                                )
                            }
                        }
                    }

                    // 3. Resolution Picker & Start Render CTA
                    item {
                        StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CinemaBadgeText(text = "EXPORT CONFIGURATION")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExportResolutionPreset.entries.forEach { preset ->
                                        val allowed = preset == ExportResolutionPreset.HD_720P || deviceCapabilities.is1080pAllowed
                                        FilterChip(
                                            selected = selectedResolution == preset,
                                            enabled = allowed,
                                            onClick = { selectedResolution = preset },
                                            label = {
                                                Text(
                                                    text = if (preset == ExportResolutionPreset.HD_720P) "720 × 1280 (Default)" else "1080 × 1920 (FHD)",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = StudioGold
                                            )
                                        )
                                    }
                                }

                                val hasSpace = DeviceCapabilityInspector.hasEnoughStorageForRender(
                                    context,
                                    timeline.totalDurationMs,
                                    selectedResolution
                                )
                                if (!hasSpace) {
                                    Text(
                                        text = "Low device storage! Free space before starting MP4 render.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioError
                                    )
                                }

                                StudioGoldButton(
                                    text = strings.startRenderBtn,
                                    icon = Icons.Filled.MovieCreation,
                                    enabled = timeline.isReadyForExport && !hasActiveRender && hasSpace,
                                    onClick = { onStartRender(projectDetails, selectedResolution) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("start_video_render_btn")
                                )
                            }
                        }
                    }

                    // 4. Render History & Post-Render Actions
                    item {
                        Text(
                            text = "${strings.renderHistoryTitle} (${projectDetails.orderedRenderJobs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    items(projectDetails.orderedRenderJobs, key = { it.id }) { job ->
                        RenderJobHistoryCard(
                            job = job,
                            strings = strings,
                            onCancel = { onCancelRender(job) },
                            onRetry = { onRetryRender(projectDetails, job) },
                            onPlay = { playingJob = job },
                            onSaveToGallery = { onSaveToGallery(job) },
                            onSaveToDevice = {
                                pendingSafJob = job
                                safCreateDocLauncher.launch("${job.title.replace(" ", "_")}_${job.resolutionLabel}.mp4")
                            },
                            onShare = {
                                val file = job.outputFilePath?.let(::File)
                                if (file != null && file.exists()) {
                                    val shareIntent = ExportMediaManager.createShareVideoIntent(
                                        context = context,
                                        sourceFile = file,
                                        title = job.title
                                    )
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareVideoBtn))
                                }
                            },
                            onDelete = { onDeleteRenderedVideo(job) }
                        )
                    }
                }
            }
        }
    }

    playingJob?.let { job ->
        val filePath = job.outputFilePath
        if (!filePath.isNullOrBlank() && File(filePath).exists()) {
            AlertDialog(
                onDismissRequest = { playingJob = null },
                title = { Text(job.title) },
                text = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(9f / 16f)
                            .background(androidx.compose.ui.graphics.Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoPath(filePath)
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { playingJob = null }) {
                        Text("Close", color = StudioGold)
                    }
                }
            )
        }
    }
}

@Composable
private fun RenderJobHistoryCard(
    job: RenderJobEntity,
    strings: StudioStrings,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit,
    onSaveToGallery: () -> Unit,
    onSaveToDevice: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val fileExists = job.outputFilePath?.let { File(it).exists() && File(it).length() > 0L } == true
    val statusColor = when (job.status) {
        "SUCCEEDED" -> StudioSuccess
        "FAILED" -> StudioError
        "CANCELLED" -> StudioWarning
        else -> StudioGold
    }

    StudioCard(
        highlighted = job.status == "SUCCEEDED" || job.status == "RUNNING",
        modifier = Modifier
            .fillMaxWidth()
            .testTag("render_job_card_${job.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CinemaBadgeText(text = "${job.resolutionLabel} • ${job.fps}FPS • ${job.engineUsed}")
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StudioStatusPill(text = job.status, tint = statusColor)
            }

            if (job.status == "QUEUED" || job.status == "RUNNING") {
                LinearProgressIndicator(
                    progress = { (job.progress / 100f).coerceIn(0f, 1f) },
                    color = StudioGold,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${job.progress}% • ${job.statusMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StudioOutlinedGoldButton(
                    text = strings.cancelRenderBtn,
                    icon = Icons.Filled.Cancel,
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_render_${job.id}")
                )
            } else if (job.status == "SUCCEEDED" && fileExists) {
                val mb = "%.2f".format(job.fileSizeBytes / (1024.0 * 1024.0))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StudioSuccess)
                    Text(
                        text = "${job.durationMs / 1000.0}s • $mb MB • ${job.statusMessage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioSuccess
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioGoldButton(
                        text = strings.playRenderedMp4,
                        icon = Icons.Filled.PlayArrow,
                        onClick = onPlay,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("play_render_${job.id}")
                    )
                    StudioOutlinedGoldButton(
                        text = strings.shareVideoBtn,
                        icon = Icons.Filled.Share,
                        onClick = onShare,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_render_${job.id}")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioOutlinedGoldButton(
                        text = strings.saveToGalleryBtn,
                        icon = Icons.Filled.PhotoLibrary,
                        onClick = onSaveToGallery,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gallery_render_${job.id}")
                    )
                    StudioOutlinedGoldButton(
                        text = strings.saveToDeviceBtn,
                        icon = Icons.Filled.FolderOpen,
                        onClick = onSaveToDevice,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saf_render_${job.id}")
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_render_${job.id}")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete rendered video", tint = StudioError)
                    }
                }
            } else {
                Text(
                    text = job.errorMessage ?: job.statusMessage.ifBlank { "Render unavailable or deleted." },
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioError
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioOutlinedGoldButton(
                        text = "Retry",
                        icon = Icons.Filled.Refresh,
                        onClick = onRetry,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete job", tint = StudioError)
                    }
                }
            }
        }
    }
}
