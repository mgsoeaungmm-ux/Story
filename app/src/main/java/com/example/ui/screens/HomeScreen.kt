package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.domain.model.AiProviderType
import com.example.ui.components.CinemaBadgeText
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning

@Composable
fun HomeScreen(
    strings: StudioStrings,
    projects: List<ProjectWithDetails>,
    providerConfigs: List<ProviderConfigEntity>,
    configuredProviders: Map<AiProviderType, Boolean>,
    onCreateStory: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenProjectInStoryStudio: (String) -> Unit,
    onOpenCharacterStudio: (String?) -> Unit,
    onOpenImageStudio: (String?) -> Unit,
    onOpenVoiceStudio: (String?) -> Unit,
    onOpenVideoEditor: (String?) -> Unit,
    onOpenExportStudio: (String?) -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeProjects = projects.filter { !it.project.isArchived }
    val primaryConfig = providerConfigs.firstOrNull { it.isPrimary } ?: providerConfigs.firstOrNull()
    val primaryType = primaryConfig?.let { AiProviderType.fromId(it.providerId) } ?: AiProviderType.GROQ
    val hasPrimaryKey = configuredProviders[primaryType] == true
    val latestProjectId = activeProjects.firstOrNull()?.project?.id

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("home_lazy_column"),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                HeroStudioBanner(
                    strings = strings,
                    primaryProviderName = primaryConfig?.displayName ?: primaryType.displayName,
                    hasPrimaryKey = hasPrimaryKey,
                    onCreateStory = onCreateStory,
                    onOpenSettings = onOpenSettings
                )
            }

            item {
                val totalChars = activeProjects.sumOf { it.characters.size }
                val totalScenes = activeProjects.sumOf { it.scenes.size }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricBox(
                        value = activeProjects.size.toString(),
                        label = strings.statsProjects,
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        value = totalChars.toString(),
                        label = strings.statsCharacters,
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        value = totalScenes.toString(),
                        label = strings.statsScenes,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.productionPipeline,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    val modules = listOf(
                        PipelineModuleItem(
                            title = strings.screenCreate,
                            badge = "AI",
                            icon = Icons.Filled.AutoAwesome,
                            tag = "home_tile_create",
                            onClick = onCreateStory
                        ),
                        PipelineModuleItem(
                            title = strings.screenStoryStudio,
                            badge = "PART 1",
                            icon = Icons.Filled.MovieCreation,
                            tag = "home_tile_story",
                            onClick = { onOpenProjectInStoryStudio(latestProjectId ?: "") }
                        ),
                        PipelineModuleItem(
                            title = strings.screenCharacterStudio,
                            badge = "BIBLE",
                            icon = Icons.Filled.Face,
                            tag = "home_tile_character",
                            onClick = { onOpenCharacterStudio(latestProjectId) }
                        ),
                        PipelineModuleItem(
                            title = strings.screenImageStudio,
                            badge = "AI IMG",
                            icon = Icons.Filled.Image,
                            tag = "home_tile_image",
                            onClick = { onOpenImageStudio(latestProjectId) }
                        ),
                        PipelineModuleItem(
                            title = strings.screenVoiceStudio,
                            badge = "MY TTS",
                            icon = Icons.Filled.GraphicEq,
                            tag = "home_tile_voice",
                            onClick = { onOpenVoiceStudio(latestProjectId) }
                        ),
                        PipelineModuleItem(
                            title = strings.screenVideoEditor,
                            badge = "EDITOR",
                            icon = Icons.Filled.MovieFilter,
                            tag = "home_tile_video",
                            onClick = { onOpenVideoEditor(latestProjectId) }
                        ),
                        PipelineModuleItem(
                            title = strings.screenExportStudio,
                            badge = "MP4",
                            icon = Icons.Filled.VideoFile,
                            tag = "home_tile_export",
                            onClick = { onOpenExportStudio(latestProjectId) }
                        ),
                        PipelineModuleItem(
                            title = strings.screenProjects,
                            badge = "${activeProjects.size}",
                            icon = Icons.Filled.FolderCopy,
                            tag = "home_tile_projects",
                            onClick = onOpenProjects
                        ),
                        PipelineModuleItem(
                            title = strings.screenSettings,
                            badge = if (hasPrimaryKey) "OK" else "KEY",
                            icon = Icons.Filled.Settings,
                            tag = "home_tile_settings",
                            onClick = onOpenSettings
                        )
                    )
                    modules.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { item ->
                                StudioCard(
                                    onClick = item.onClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(item.tag)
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
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = item.title,
                                                tint = StudioGold,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            StudioStatusPill(
                                                text = item.badge,
                                                tint = if (item.badge.startsWith("PART")) StudioWarning else StudioGold
                                            )
                                        }
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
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

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentProjects,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(
                        onClick = onOpenProjects,
                        modifier = Modifier.testTag("home_view_all_projects")
                    ) {
                        Text(
                            text = strings.viewAllProjects,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (activeProjects.isEmpty()) {
                item {
                    StudioEmptyState(
                        title = strings.emptyProjectsTitle,
                        description = strings.emptyProjectsDesc,
                        actionLabel = strings.startNewStory,
                        onAction = onCreateStory
                    )
                }
            } else {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(activeProjects.take(6), key = { it.project.id }) { item ->
                            StudioCard(
                                onClick = { onOpenProjectInStoryStudio(item.project.id) },
                                highlighted = item.project.status == "APPROVED",
                                modifier = Modifier
                                    .width(260.dp)
                                    .testTag("recent_project_${item.project.id}")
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
                                        StudioStatusPill(
                                            text = item.project.genre,
                                            tint = StudioGold
                                        )
                                        StudioStatusPill(
                                            text = item.project.status,
                                            tint = if (item.project.status == "APPROVED") StudioSuccess else StudioGold
                                        )
                                    }
                                    Text(
                                        text = item.project.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.currentStory?.summary?.ifBlank { item.project.storyIdea }
                                            ?: item.project.storyIdea,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.orderedScenes.size} ${strings.statsScenes} • ${item.characters.size} ${strings.statsCharacters} • ${item.project.durationSeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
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

@Composable
private fun HeroStudioBanner(
    strings: StudioStrings,
    primaryProviderName: String,
    hasPrimaryKey: Boolean,
    onCreateStory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(MaterialTheme.shapes.extraLarge)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero),
            contentDescription = strings.appTitle,
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            StudioBackground.copy(alpha = 0.45f),
                            StudioBackground.copy(alpha = 0.78f),
                            StudioBackground.copy(alpha = 0.96f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CinemaBadgeText(text = strings.heroBadge)
                StudioStatusPill(
                    text = if (hasPrimaryKey) "$primaryProviderName • ${strings.keyConfigured}"
                    else "$primaryProviderName • ${strings.keyMissing}",
                    tint = if (hasPrimaryKey) StudioSuccess else StudioError
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = strings.heroHeadline,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = strings.heroDesc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioGoldButton(
                    text = strings.startNewStory,
                    onClick = onCreateStory,
                    icon = Icons.Filled.AutoAwesome,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_create_story_btn")
                )
                if (!hasPrimaryKey) {
                    StudioOutlinedGoldButton(
                        text = strings.configureApiKeys,
                        onClick = onOpenSettings,
                        icon = Icons.Filled.Key,
                        modifier = Modifier.testTag("hero_configure_keys_btn")
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    StudioCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class PipelineModuleItem(
    val title: String,
    val badge: String,
    val icon: ImageVector,
    val tag: String,
    val onClick: () -> Unit
)
