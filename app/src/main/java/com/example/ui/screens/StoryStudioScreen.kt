package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.StoryEntity
import com.example.data.local.relation.ProjectWithDetails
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

@Composable
fun StoryStudioScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    regeneratingSceneId: String?,
    isAiTaskRunning: Boolean = false,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onUpdateStory: (StoryEntity) -> Unit,
    onSaveSnapshot: (String) -> Unit,
    onRestoreVersion: (String, String) -> Unit,
    onImproveStory: (String, String) -> Unit = { _, _ -> },
    onUpdateScene: (SceneEntity) -> Unit,
    onToggleApproveScene: (SceneEntity) -> Unit,
    onAddScene: (String, String?) -> Unit,
    onDeleteScene: (SceneEntity) -> Unit,
    onMoveScene: (String, String, Boolean) -> Unit,
    onRegenerateScene: (String, String, String) -> Unit,
    onEnhanceDialogue: (String, String) -> Unit = { _, _ -> },
    onGenerateAiImagePrompt: (String, String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingStory by remember { mutableStateOf<StoryEntity?>(null) }
    var editingScene by remember { mutableStateOf<SceneEntity?>(null) }
    var regenTargetScene by remember { mutableStateOf<SceneEntity?>(null) }
    var showImproveDialog by remember { mutableStateOf(false) }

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
                title = projectDetails?.project?.title ?: strings.screenStoryStudio,
                subtitle = strings.screenStoryStudio,
                onBack = onBack,
                trailingAction = if (projectDetails?.currentStory != null) {
                    {
                        IconButton(
                            onClick = { onSaveSnapshot(projectDetails.project.id) },
                            modifier = Modifier.testTag("story_save_snapshot_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BookmarkAdded,
                                contentDescription = strings.saveSnapshotBtn,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else null
            )

            StudioModuleStrip(
                currentTab = StudioModuleTab.STORY,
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
                        text = { Text(strings.storyOverviewTab) },
                        modifier = Modifier.testTag("story_tab_overview")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${strings.scenesTab} (${projectDetails.orderedScenes.size})") },
                        modifier = Modifier.testTag("story_tab_scenes")
                    )
                }

                if (selectedTab == 0) {
                    StoryOverviewTabContent(
                        strings = strings,
                        details = projectDetails,
                        isAiTaskRunning = isAiTaskRunning,
                        onEditStory = { editingStory = it },
                        onImproveStoryClick = { showImproveDialog = true },
                        onRestoreVersion = { storyId ->
                            onRestoreVersion(projectDetails.project.id, storyId)
                        },
                        onCreateWithAi = onCreateStory
                    )
                } else {
                    ScenesEditorTabContent(
                        strings = strings,
                        details = projectDetails,
                        regeneratingSceneId = regeneratingSceneId,
                        onAddScene = {
                            onAddScene(projectDetails.project.id, projectDetails.currentStory?.id)
                        },
                        onEditScene = { editingScene = it },
                        onToggleApprove = onToggleApproveScene,
                        onMoveScene = { sceneId, up ->
                            onMoveScene(projectDetails.project.id, sceneId, up)
                        },
                        onDeleteScene = onDeleteScene,
                        onRequestRegen = { regenTargetScene = it },
                        onEnhanceDialogue = { sc -> onEnhanceDialogue(projectDetails.project.id, sc.id) },
                        onGenerateImagePrompt = { sc -> onGenerateAiImagePrompt(projectDetails.project.id, sc.id) }
                    )
                }
            }
        }
    }

    editingStory?.let { story ->
        EditStoryDialog(
            story = story,
            strings = strings,
            onDismiss = { editingStory = null },
            onSave = { updated ->
                onUpdateStory(updated)
                editingStory = null
            }
        )
    }

    editingScene?.let { scene ->
        EditSceneDialog(
            scene = scene,
            strings = strings,
            onDismiss = { editingScene = null },
            onSave = { updated ->
                onUpdateScene(updated)
                editingScene = null
            }
        )
    }

    regenTargetScene?.let { scene ->
        var notes by remember(scene.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { regenTargetScene = null },
            title = { Text("${strings.regenerateScene} • #${scene.sceneOrder}") },
            text = {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Director Notes (Optional)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    projectDetails?.let {
                        onRegenerateScene(it.project.id, scene.id, notes)
                    }
                    regenTargetScene = null
                }) {
                    Text(strings.regenerateScene, color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { regenTargetScene = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
    if (showImproveDialog && projectDetails != null) {
        var improveNotes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImproveDialog = false },
            title = { Text(strings.improveStoryAiBtn) },
            text = {
                OutlinedTextField(
                    value = improveNotes,
                    onValueChange = { improveNotes = it },
                    label = { Text("Improvement Focus (Optional: pacing, emotion, twist...)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onImproveStory(projectDetails.project.id, improveNotes)
                    showImproveDialog = false
                }) {
                    Text(strings.improveStoryAiBtn, color = StudioGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImproveDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun StoryOverviewTabContent(
    strings: StudioStrings,
    details: ProjectWithDetails,
    isAiTaskRunning: Boolean,
    onEditStory: (StoryEntity) -> Unit,
    onImproveStoryClick: () -> Unit,
    onRestoreVersion: (String) -> Unit,
    onCreateWithAi: () -> Unit
) {
    val story = details.currentStory
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (story == null) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = details.project.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = details.project.storyIdea.ifBlank { strings.emptyProjectsDesc },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StudioGoldButton(
                            text = strings.generateWithAi,
                            onClick = onCreateWithAi,
                            icon = Icons.Filled.AutoAwesome,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            item {
                StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioStatusPill(text = "v${story.version} • ${story.providerUsed}")
                            IconButton(
                                onClick = { onEditStory(story) },
                                modifier = Modifier.testTag("edit_story_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit Story",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = story.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.storySummaryLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = story.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StudioOutlinedGoldButton(
                            text = if (isAiTaskRunning) "Improving Story..." else strings.improveStoryAiBtn,
                            enabled = !isAiTaskRunning,
                            icon = Icons.Filled.AutoAwesome,
                            onClick = onImproveStoryClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("improve_story_ai_btn")
                        )
                    }
                }
            }

            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.completeStoryLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = story.completeStory,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.relationshipsLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = story.characterRelationships.ifBlank { "-" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (details.stories.size > 1) {
                item {
                    StudioCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.History, null, tint = StudioGold)
                                Text(
                                    text = strings.versionHistoryLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StudioGold
                                )
                            }
                            details.stories.sortedByDescending { it.version }.forEach { rev ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "v${rev.version} — ${rev.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${rev.providerUsed} • ${rev.modelUsed}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (rev.isCurrent) {
                                        StudioStatusPill(text = "CURRENT", tint = StudioSuccess)
                                    } else {
                                        TextButton(onClick = { onRestoreVersion(rev.id) }) {
                                            Text(strings.restoreVersionBtn, color = StudioGold)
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
}

@Composable
private fun ScenesEditorTabContent(
    strings: StudioStrings,
    details: ProjectWithDetails,
    regeneratingSceneId: String?,
    onAddScene: () -> Unit,
    onEditScene: (SceneEntity) -> Unit,
    onToggleApprove: (SceneEntity) -> Unit,
    onMoveScene: (String, Boolean) -> Unit,
    onDeleteScene: (SceneEntity) -> Unit,
    onRequestRegen: (SceneEntity) -> Unit,
    onEnhanceDialogue: (SceneEntity) -> Unit,
    onGenerateImagePrompt: (SceneEntity) -> Unit
) {
    val scenes = details.orderedScenes
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioOutlinedGoldButton(
                text = strings.addScene,
                onClick = onAddScene,
                icon = Icons.Filled.Add,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_scene_btn")
            )
        }

        itemsIndexed(scenes, key = { _, s -> s.id }) { index, scene ->
            val isRegenerating = regeneratingSceneId == scene.id
            StudioCard(
                highlighted = scene.isApproved,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scene_card_${scene.sceneOrder}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CinemaBadgeText(text = "SCENE ${scene.sceneOrder.toString().padStart(2, '0')}")
                            StudioStatusPill(text = "${scene.durationSeconds}s")
                            StudioStatusPill(
                                text = if (scene.isApproved) strings.approvedBadge else strings.draftBadge,
                                tint = if (scene.isApproved) StudioSuccess else StudioWarning
                            )
                        }
                        IconButton(
                            onClick = { onToggleApprove(scene) },
                            modifier = Modifier.testTag("approve_scene_${scene.sceneOrder}")
                        ) {
                            Icon(
                                imageVector = if (scene.isApproved) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                contentDescription = strings.approveScene,
                                tint = if (scene.isApproved) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = scene.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "${strings.cameraAngle}: ${scene.cameraAngle} • ${strings.moodLabel}: ${scene.mood}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (scene.narration.isNotBlank()) {
                        Text(
                            text = "${strings.sceneNarration}: ${scene.narration}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (scene.dialogue.isNotBlank()) {
                        Text(
                            text = "${strings.sceneDialogue}:\n${scene.dialogue}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (scene.imagePrompt.isNotBlank()) {
                        Text(
                            text = "${strings.imagePromptLabel}: ${scene.imagePrompt}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isRegenerating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = StudioGold)
                            Text(
                                text = strings.generatingStoryTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioGold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row {
                            IconButton(
                                onClick = { onMoveScene(scene.id, true) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = strings.moveUp)
                            }
                            IconButton(
                                onClick = { onMoveScene(scene.id, false) },
                                enabled = index < scenes.lastIndex
                            ) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = strings.moveDown)
                            }
                            IconButton(
                                onClick = { onEditScene(scene) },
                                modifier = Modifier.testTag("edit_scene_${scene.sceneOrder}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = strings.editScene, tint = StudioGold)
                            }
                            IconButton(
                                onClick = { onRequestRegen(scene) },
                                enabled = !isRegenerating,
                                modifier = Modifier.testTag("regen_scene_${scene.sceneOrder}")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = strings.regenerateScene, tint = StudioGold)
                            }
                        }
                        IconButton(
                            onClick = { onDeleteScene(scene) },
                            modifier = Modifier.testTag("delete_scene_${scene.sceneOrder}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.delete, tint = StudioError)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { onEnhanceDialogue(scene) },
                            enabled = !isRegenerating,
                            modifier = Modifier.testTag("enhance_dialogue_${scene.sceneOrder}")
                        ) {
                            Text(strings.enhanceDialogueAiBtn, color = StudioGold)
                        }
                        TextButton(
                            onClick = { onGenerateImagePrompt(scene) },
                            enabled = !isRegenerating,
                            modifier = Modifier.testTag("ai_image_prompt_${scene.sceneOrder}")
                        ) {
                            Text(strings.generateImagePromptAiBtn, color = StudioGold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditStoryDialog(
    story: StoryEntity,
    strings: StudioStrings,
    onDismiss: () -> Unit,
    onSave: (StoryEntity) -> Unit
) {
    var title by remember(story.id) { mutableStateOf(story.title) }
    var summary by remember(story.id) { mutableStateOf(story.summary) }
    var completeStory by remember(story.id) { mutableStateOf(story.completeStory) }
    var relationships by remember(story.id) { mutableStateOf(story.characterRelationships) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.screenStoryStudio) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.projectTitleLabel) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text(strings.storySummaryLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = completeStory,
                    onValueChange = { completeStory = it },
                    label = { Text(strings.completeStoryLabel) },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relationships,
                    onValueChange = { relationships = it },
                    label = { Text(strings.relationshipsLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    story.copy(
                        title = title,
                        summary = summary,
                        completeStory = completeStory,
                        characterRelationships = relationships
                    )
                )
            }) {
                Text(strings.save, color = StudioGold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun EditSceneDialog(
    scene: SceneEntity,
    strings: StudioStrings,
    onDismiss: () -> Unit,
    onSave: (SceneEntity) -> Unit
) {
    var title by remember(scene.id) { mutableStateOf(scene.title) }
    var narration by remember(scene.id) { mutableStateOf(scene.narration) }
    var dialogue by remember(scene.id) { mutableStateOf(scene.dialogue) }
    var cameraAngle by remember(scene.id) { mutableStateOf(scene.cameraAngle) }
    var environment by remember(scene.id) { mutableStateOf(scene.environment) }
    var mood by remember(scene.id) { mutableStateOf(scene.mood) }
    var imagePrompt by remember(scene.id) { mutableStateOf(scene.imagePrompt) }
    var negativePrompt by remember(scene.id) { mutableStateOf(scene.negativePrompt) }
    var durationText by remember(scene.id) { mutableStateOf(scene.durationSeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.editScene} • #${scene.sceneOrder}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.projectTitleLabel) })
                OutlinedTextField(value = narration, onValueChange = { narration = it }, label = { Text(strings.sceneNarration) }, minLines = 2)
                OutlinedTextField(value = dialogue, onValueChange = { dialogue = it }, label = { Text(strings.sceneDialogue) }, minLines = 2)
                OutlinedTextField(value = cameraAngle, onValueChange = { cameraAngle = it }, label = { Text(strings.cameraAngle) })
                OutlinedTextField(value = environment, onValueChange = { environment = it }, label = { Text(strings.environmentLabel) })
                OutlinedTextField(value = mood, onValueChange = { mood = it }, label = { Text(strings.moodLabel) })
                OutlinedTextField(value = imagePrompt, onValueChange = { imagePrompt = it }, label = { Text(strings.imagePromptLabel) }, minLines = 2)
                OutlinedTextField(value = negativePrompt, onValueChange = { negativePrompt = it }, label = { Text(strings.negativePromptLabel) })
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text(strings.durationLabel) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    scene.copy(
                        title = title,
                        narration = narration,
                        dialogue = dialogue,
                        cameraAngle = cameraAngle,
                        environment = environment,
                        mood = mood,
                        imagePrompt = imagePrompt,
                        negativePrompt = negativePrompt,
                        durationSeconds = durationText.toIntOrNull()?.coerceIn(3, 300) ?: scene.durationSeconds
                    )
                )
            }) {
                Text(strings.save, color = StudioGold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
