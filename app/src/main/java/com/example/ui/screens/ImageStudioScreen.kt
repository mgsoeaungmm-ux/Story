package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.entity.ImageGenerationJobEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.security.ImageProviderSettings
import com.example.domain.model.AiProviderType
import com.example.domain.model.ImageAspectRatio
import com.example.domain.model.ImageProviderCheckResult
import com.example.domain.model.ImageProviderType
import com.example.domain.prompt.CharacterConsistencyPromptBuilder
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
fun ImageStudioScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    imageProviderSettings: ImageProviderSettings,
    imageProviderCheck: ImageProviderCheckResult?,
    isCheckingProvider: Boolean,
    projectJobs: List<ImageGenerationJobEntity>,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onSelectImageProvider: (ImageProviderType) -> Unit,
    onCheckProviderAvailability: (ImageProviderType) -> Unit,
    onGenerateSceneImage: (String, SceneEntity, String, String, ImageAspectRatio) -> Unit,
    onUploadSceneImage: (String, String, ImageAspectRatio, Uri, String?) -> Unit,
    onSelectCandidate: (String, String) -> Unit,
    onToggleApproveImage: (String, SceneImageEntity) -> Unit,
    onDeleteSceneImage: (String) -> Unit,
    onCancelJob: (ImageGenerationJobEntity) -> Unit,
    onRetryJob: (ImageGenerationJobEntity) -> Unit,
    onGenerateAiImagePrompt: (String, String) -> Unit = { _, _ -> },
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedAspectRatio by remember { mutableStateOf(ImageAspectRatio.RATIO_9_16) }
    var promptEditorScene by remember { mutableStateOf<Pair<SceneEntity, String>?>(null) }
    var uploadTarget by remember { mutableStateOf<Pair<String, String?>?>(null) } // sceneId to replaceImageId
    var compareImagesTarget by remember { mutableStateOf<Pair<SceneEntity, List<SceneImageEntity>>?>(null) }
    var previewFullImage by remember { mutableStateOf<SceneImageEntity?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val target = uploadTarget
        if (uri != null && target != null && projectDetails != null) {
            onUploadSceneImage(
                projectDetails.project.id,
                target.first,
                selectedAspectRatio,
                uri,
                target.second
            )
        }
        uploadTarget = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            StudioTopHeader(
                title = projectDetails?.project?.title ?: strings.screenImageStudio,
                subtitle = "${strings.screenImageStudio} • ${selectedAspectRatio.label}",
                onBack = onBack
            )

            StudioModuleStrip(
                currentTab = StudioModuleTab.IMAGE,
                strings = strings,
                onSelectModule = onNavigateModule
            )

            if (projectDetails == null) {
                ProjectPickerBanner(
                    projects = allProjects,
                    strings = strings,
                    onSelectProject = onSelectProject,
                    onCreateNew = onCreateStory
                )
            } else {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Scene Generator (${projectDetails.orderedScenes.size})") },
                        modifier = Modifier.testTag("image_tab_scenes")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Gallery & Queue (${projectDetails.sceneImages.size})") },
                        modifier = Modifier.testTag("image_tab_gallery")
                    )
                }

                if (selectedTab == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            ImageProviderControlCard(
                                settings = imageProviderSettings,
                                checkResult = imageProviderCheck,
                                isChecking = isCheckingProvider,
                                selectedAspectRatio = selectedAspectRatio,
                                onSelectProvider = onSelectImageProvider,
                                onCheckProvider = { onCheckProviderAvailability(imageProviderSettings.activeProvider) },
                                onSelectAspectRatio = { selectedAspectRatio = it }
                            )
                        }

                        if (projectJobs.any { it.status == "QUEUED" || it.status == "RUNNING" || it.status == "FAILED" }) {
                            item {
                                JobQueueCard(
                                    jobs = projectJobs.take(5),
                                    onCancel = onCancelJob,
                                    onRetry = onRetryJob
                                )
                            }
                        }

                        items(projectDetails.orderedScenes, key = { it.id }) { scene ->
                            val builtPrompt = remember(scene, projectDetails.characters, imageProviderSettings.activeProvider) {
                                CharacterConsistencyPromptBuilder.buildForScene(
                                    scene = scene,
                                    allCharacters = projectDetails.characters,
                                    visualStyle = projectDetails.project.style,
                                    activeProvider = AiProviderType.HUGGING_FACE
                                )
                            }
                            val candidates = projectDetails.imagesForScene(scene.id)

                            SceneImageProductionCard(
                                scene = scene,
                                positivePrompt = builtPrompt.positivePrompt,
                                negativePrompt = builtPrompt.negativePrompt,
                                candidates = candidates,
                                activeProvider = imageProviderSettings.activeProvider,
                                aspectRatio = selectedAspectRatio,
                                strings = strings,
                                onGenerate = {
                                    onGenerateSceneImage(
                                        projectDetails.project.id,
                                        scene,
                                        builtPrompt.positivePrompt,
                                        builtPrompt.negativePrompt,
                                        selectedAspectRatio
                                    )
                                },
                                onCustomGenerate = {
                                    promptEditorScene = scene to builtPrompt.positivePrompt
                                },
                                onAiRefinePrompt = {
                                    onGenerateAiImagePrompt(projectDetails.project.id, scene.id)
                                },
                                onUpload = {
                                    uploadTarget = scene.id to null
                                    imagePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onReplaceSelected = { img ->
                                    uploadTarget = scene.id to img.id
                                    imagePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onSelectCandidate = { img -> onSelectCandidate(scene.id, img.id) },
                                onToggleApprove = { img -> onToggleApproveImage(scene.id, img) },
                                onDeleteCandidate = { img -> onDeleteSceneImage(img.id) },
                                onCompare = {
                                    if (candidates.size >= 2) {
                                        compareImagesTarget = scene to candidates
                                    }
                                },
                                onPreviewImage = { previewFullImage = it },
                                onCopyPrompt = {
                                    clipboard.setText(
                                        AnnotatedString("POSITIVE:\n${builtPrompt.positivePrompt}\n\nNEGATIVE:\n${builtPrompt.negativePrompt}")
                                    )
                                    onShowMessage(strings.copiedToast)
                                }
                            )
                        }
                    }
                } else {
                    GalleryAndQueueTab(
                        images = projectDetails.sceneImages,
                        jobs = projectJobs,
                        onCancelJob = onCancelJob,
                        onRetryJob = onRetryJob,
                        onPreviewImage = { previewFullImage = it }
                    )
                }
            }
        }
    }

    promptEditorScene?.let { (scene, defaultPrompt) ->
        var editedPrompt by remember(scene.id) { mutableStateOf(defaultPrompt) }
        var editedNegative by remember(scene.id) { mutableStateOf(scene.negativePrompt) }
        AlertDialog(
            onDismissRequest = { promptEditorScene = null },
            title = { Text("Customize Prompt • Scene ${scene.sceneOrder}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = editedPrompt,
                        onValueChange = { editedPrompt = it },
                        label = { Text(strings.imagePromptLabel) },
                        minLines = 4
                    )
                    OutlinedTextField(
                        value = editedNegative,
                        onValueChange = { editedNegative = it },
                        label = { Text(strings.negativePromptLabel) },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    projectDetails?.let {
                        onGenerateSceneImage(it.project.id, scene, editedPrompt, editedNegative, selectedAspectRatio)
                    }
                    promptEditorScene = null
                }) {
                    Text("Queue Generate", color = StudioGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { promptEditorScene = null }) { Text(strings.cancel) }
            }
        )
    }

    compareImagesTarget?.let { (scene, candidates) ->
        AlertDialog(
            onDismissRequest = { compareImagesTarget = null },
            title = { Text("Compare Candidates • Scene ${scene.sceneOrder}") },
            text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    candidates.forEachIndexed { idx, img ->
                        Column(
                            modifier = Modifier.width(160.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AsyncImage(
                                model = File(img.localImagePath),
                                contentDescription = "Candidate ${idx + 1}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(9f / 16f)
                                    .clip(MaterialTheme.shapes.small),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = "#${idx + 1} • ${img.sourceType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioGold
                            )
                            StudioOutlinedGoldButton(
                                text = if (img.isApproved) "Approved" else "Approve",
                                onClick = {
                                    onToggleApproveImage(scene.id, img)
                                    compareImagesTarget = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { compareImagesTarget = null }) {
                    Text("Done", color = StudioGold)
                }
            }
        )
    }

    previewFullImage?.let { img ->
        AlertDialog(
            onDismissRequest = { previewFullImage = null },
            title = { Text("${img.aspectRatio} • ${img.sourceType}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(
                        model = File(img.localImagePath),
                        contentDescription = "Scene Preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Fit
                    )
                    Text(
                        text = "Provider: ${img.providerUsed} (${img.modelUsed})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewFullImage = null }) {
                    Text("Close", color = StudioGold)
                }
            }
        )
    }
}

@Composable
private fun ImageProviderControlCard(
    settings: ImageProviderSettings,
    checkResult: ImageProviderCheckResult?,
    isChecking: Boolean,
    selectedAspectRatio: ImageAspectRatio,
    onSelectProvider: (ImageProviderType) -> Unit,
    onCheckProvider: () -> Unit,
    onSelectAspectRatio: (ImageAspectRatio) -> Unit
) {
    StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Image Provider & Aspect Ratio",
                style = MaterialTheme.typography.titleSmall,
                color = StudioGold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageProviderType.entries.forEach { type ->
                    FilterChip(
                        selected = settings.activeProvider == type,
                        onClick = { onSelectProvider(type) },
                        label = { Text(type.displayName) },
                        modifier = Modifier.testTag("img_provider_${type.id.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ImageAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = selectedAspectRatio == ratio,
                            onClick = { onSelectAspectRatio(ratio) },
                            label = { Text(ratio.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }

            StudioOutlinedGoldButton(
                text = if (isChecking) "Checking Availability..." else "Check Model & Quota",
                enabled = !isChecking,
                onClick = onCheckProvider,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_image_provider_btn")
            )

            if (checkResult != null) {
                StudioStatusPill(
                    text = if (checkResult.isAvailable) "Available: ${checkResult.modelId}" else "Unavailable / Needs Upload",
                    tint = if (checkResult.isAvailable) StudioSuccess else StudioWarning
                )
                Text(
                    text = "${checkResult.authStatus}\n${checkResult.quotaOrRateNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun JobQueueCard(
    jobs: List<ImageGenerationJobEntity>,
    onCancel: (ImageGenerationJobEntity) -> Unit,
    onRetry: (ImageGenerationJobEntity) -> Unit
) {
    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Sequential Image Queue (Low-RAM Safe)",
                style = MaterialTheme.typography.titleSmall,
                color = StudioGold
            )
            jobs.forEach { job ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = job.targetTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = job.errorMessage ?: "${job.status} • ${job.providerId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (job.status == "FAILED") StudioError else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    when (job.status) {
                        "QUEUED", "RUNNING" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = StudioGold)
                                IconButton(onClick = { onCancel(job) }) {
                                    Icon(Icons.Filled.Cancel, contentDescription = "Cancel Job", tint = StudioError)
                                }
                            }
                        }
                        "FAILED", "CANCELLED" -> {
                            IconButton(onClick = { onRetry(job) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Retry Job", tint = StudioGold)
                            }
                        }
                        else -> {
                            StudioStatusPill(text = job.status, tint = StudioSuccess)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SceneImageProductionCard(
    scene: SceneEntity,
    positivePrompt: String,
    negativePrompt: String,
    candidates: List<SceneImageEntity>,
    activeProvider: ImageProviderType,
    aspectRatio: ImageAspectRatio,
    strings: StudioStrings,
    onGenerate: () -> Unit,
    onCustomGenerate: () -> Unit,
    onAiRefinePrompt: () -> Unit,
    onUpload: () -> Unit,
    onReplaceSelected: (SceneImageEntity) -> Unit,
    onSelectCandidate: (SceneImageEntity) -> Unit,
    onToggleApprove: (SceneImageEntity) -> Unit,
    onDeleteCandidate: (SceneImageEntity) -> Unit,
    onCompare: () -> Unit,
    onPreviewImage: (SceneImageEntity) -> Unit,
    onCopyPrompt: () -> Unit
) {
    val approved = candidates.firstOrNull { it.isApproved }
    val selected = approved ?: candidates.firstOrNull { it.isSelectedCandidate } ?: candidates.firstOrNull()

    StudioCard(
        highlighted = approved != null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("image_scene_card_${scene.sceneOrder}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    CinemaBadgeText(text = "SCENE ${scene.sceneOrder.toString().padStart(2, '0')} • ${aspectRatio.label}")
                    Text(
                        text = scene.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StudioStatusPill(
                    text = if (approved != null) "Timeline Approved" else "Needs Approval",
                    tint = if (approved != null) StudioSuccess else StudioWarning
                )
            }

            if (selected != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onPreviewImage(selected) }
                ) {
                    AsyncImage(
                        model = File(selected.localImagePath),
                        contentDescription = scene.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${scene.cameraAngle} • ${scene.mood}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onAiRefinePrompt) {
                    Text(strings.generateImagePromptAiBtn, color = StudioGold)
                }
                IconButton(onClick = onCopyPrompt) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyPrompt, tint = StudioGold)
                }
            }

            Text(
                text = positivePrompt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3
            )
            Text(
                text = "${strings.negativePromptLabel}: $negativePrompt",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeProvider != ImageProviderType.MANUAL_UPLOAD) {
                    StudioGoldButton(
                        text = if (candidates.isEmpty()) "Generate" else "Regenerate",
                        icon = Icons.Filled.AutoAwesome,
                        onClick = onGenerate,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gen_scene_img_${scene.sceneOrder}")
                    )
                }
                StudioOutlinedGoldButton(
                    text = "Upload",
                    icon = Icons.Filled.Upload,
                    onClick = onUpload,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upload_scene_img_${scene.sceneOrder}")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeProvider != ImageProviderType.MANUAL_UPLOAD) {
                    TextButton(onClick = onCustomGenerate) {
                        Text("Edit Prompt", color = StudioGold)
                    }
                }
                if (candidates.size >= 2) {
                    TextButton(onClick = onCompare) {
                        Icon(Icons.Filled.Compare, null, tint = StudioGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Compare (${candidates.size})", color = StudioGold)
                    }
                }
                if (selected != null) {
                    TextButton(onClick = { onReplaceSelected(selected) }) {
                        Icon(Icons.Filled.SwapHoriz, null, tint = StudioGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Replace", color = StudioGold)
                    }
                    TextButton(onClick = { onToggleApprove(selected) }) {
                        Icon(
                            Icons.Filled.Verified,
                            null,
                            tint = if (selected.isApproved) StudioSuccess else StudioGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (selected.isApproved) "Approved" else "Approve",
                            color = if (selected.isApproved) StudioSuccess else StudioGold
                        )
                    }
                }
            }

            if (candidates.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(candidates, key = { it.id }) { img ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(
                                width = if (img.isApproved) 2.dp else if (img.isSelectedCandidate) 1.5.dp else 0.75.dp,
                                color = if (img.isApproved) StudioSuccess else if (img.isSelectedCandidate) StudioGold else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .width(84.dp)
                                .clickable { onSelectCandidate(img) }
                        ) {
                            Column(modifier = Modifier.padding(4.dp)) {
                                AsyncImage(
                                    model = File(img.localImagePath),
                                    contentDescription = "Candidate",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .clip(MaterialTheme.shapes.extraSmall),
                                    contentScale = ContentScale.Crop
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(onClick = { onToggleApprove(img) }) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Approve",
                                            tint = if (img.isApproved) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCandidate(img) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete",
                                            tint = StudioError,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryAndQueueTab(
    images: List<SceneImageEntity>,
    jobs: List<ImageGenerationJobEntity>,
    onCancelJob: (ImageGenerationJobEntity) -> Unit,
    onRetryJob: (ImageGenerationJobEntity) -> Unit,
    onPreviewImage: (SceneImageEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (jobs.isNotEmpty()) {
            item {
                JobQueueCard(jobs = jobs, onCancel = onCancelJob, onRetry = onRetryJob)
            }
        }
        items(images.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { img ->
                    StudioCard(
                        highlighted = img.isApproved,
                        onClick = { onPreviewImage(img) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            AsyncImage(
                                model = File(img.localImagePath),
                                contentDescription = img.prompt,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(9f / 16f)
                                    .clip(MaterialTheme.shapes.small),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            StudioStatusPill(
                                text = if (img.isApproved) "APPROVED" else img.aspectRatio,
                                tint = if (img.isApproved) StudioSuccess else StudioGold
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
