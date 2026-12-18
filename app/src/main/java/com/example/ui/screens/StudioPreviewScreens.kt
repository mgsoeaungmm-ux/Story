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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.relation.ProjectWithDetails
import com.example.ui.components.CinemaBadgeText
import com.example.ui.components.ProjectPickerBanner
import com.example.ui.components.RoadmapModuleBanner
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioModuleStrip
import com.example.ui.components.StudioStatusPill
import com.example.ui.components.StudioTopHeader
import com.example.ui.navigation.StudioModuleTab
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import java.io.File

@Composable
fun VideoEditorScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onBack: () -> Unit
) {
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
                title = projectDetails?.project?.title ?: strings.screenVideoEditor,
                subtitle = strings.screenVideoEditor,
                onBack = onBack
            )
            StudioModuleStrip(
                currentTab = StudioModuleTab.VIDEO,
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
                val scenes = projectDetails.orderedScenes
                val totalPlannedSec = scenes.sumOf { it.durationSeconds }
                val approvedImageCount = scenes.count { projectDetails.approvedImageForScene(it.id) != null }
                val approvedAudioCount = scenes.count { projectDetails.audioForScene(it.id)?.isApproved == true }
                val activeBgmCount = projectDetails.audioTracks.count { it.isEnabled }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        RoadmapModuleBanner(
                            badge = "PART 3 ROADMAP",
                            title = strings.part3VideoNoticeTitle,
                            description = strings.part3VideoNoticeDesc
                        )
                    }

                    item {
                        StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Part 3 Timeline Assembly Readiness",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    StudioStatusPill(
                                        text = "${totalPlannedSec}s",
                                        tint = if (approvedImageCount == scenes.size && approvedAudioCount == scenes.size && scenes.isNotEmpty()) {
                                            StudioSuccess
                                        } else StudioGold
                                    )
                                }
                                Text(
                                    text = "Approved Images: $approvedImageCount/${scenes.size} • Approved Voice: $approvedAudioCount/${scenes.size} • Active BGM Tracks: $activeBgmCount",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    items(scenes, key = { it.id }) { scene ->
                        // Strictly use ONLY Approved Scene Images in the Final Video Timeline
                        val approvedImg = projectDetails.approvedImageForScene(scene.id)
                        val audio = projectDetails.audioForScene(scene.id)
                        val sfxCount = projectDetails.sfxForScene(scene.id).count { it.isEnabled }

                        StudioCard(
                            highlighted = approvedImg != null && audio?.isApproved == true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (approvedImg != null) {
                                    AsyncImage(
                                        model = File(approvedImg.localImagePath),
                                        contentDescription = scene.title,
                                        modifier = Modifier
                                            .size(width = 54.dp, height = 88.dp)
                                            .clip(MaterialTheme.shapes.small),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 54.dp, height = 88.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .background(MaterialTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Image, null, tint = StudioWarning)
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    CinemaBadgeText(text = "TRACK ${scene.sceneOrder.toString().padStart(2, '0')} • ${scene.cameraAngle}")
                                    Text(
                                        text = scene.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = buildString {
                                            append(if (approvedImg != null) "Image Approved (${approvedImg.aspectRatio})" else "No Approved Image")
                                            append(" • ")
                                            append(if (audio != null) "Voice ${audio.actualDurationMs / 1000.0}s" else "No Voice")
                                            if (sfxCount > 0) append(" • $sfxCount SFX")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                StudioStatusPill(text = "${scene.durationSeconds}s")
                            }
                        }
                    }
                }
            }
        }
    }
}
