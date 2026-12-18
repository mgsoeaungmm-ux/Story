package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneMotionEffect
import com.example.data.local.entity.SceneTimelineConfigEntity
import com.example.data.local.entity.SceneTransitionType
import com.example.data.local.entity.SubtitlePosition
import com.example.data.local.entity.SubtitleSegmentEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.MixerPlaybackState
import com.example.domain.subtitle.MyanmarSubtitleEngine
import com.example.domain.timeline.AssembledTimeline
import com.example.domain.timeline.TimelineCalculationEngine
import com.example.domain.timeline.TimelineSceneSegment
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
fun VideoEditorScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    playbackState: MixerPlaybackState,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onMoveScene: (String, String, Boolean) -> Unit,
    onUpdateScene: (SceneEntity) -> Unit,
    onUpdateTimelineConfig: (SceneTimelineConfigEntity) -> Unit,
    onAutoGenerateSubtitles: (String, SubtitlePosition, Float, String) -> Unit,
    onUpsertSubtitle: (SubtitleSegmentEntity) -> Unit,
    onDeleteSubtitle: (String) -> Unit,
    onApplySubtitleStyleAll: (String, SubtitlePosition, Float, String) -> Unit,
    onPlayTimelinePreview: (AssembledTimeline, Long) -> Unit,
    onStopPlayback: () -> Unit,
    onOpenExportStudio: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var expandedSceneId by remember { mutableStateOf<String?>(null) }
    var editingSubtitle by remember { mutableStateOf<SubtitleSegmentEntity?>(null) }

    var globalSubPos by remember { mutableStateOf(SubtitlePosition.BOTTOM) }
    var globalFontSp by remember { mutableFloatStateOf(22f) }
    var globalColorHex by remember { mutableStateOf("#F5F1E8") }

    val timeline = remember(projectDetails) {
        projectDetails?.let { TimelineCalculationEngine.assemble(it) }
    }

    val isPreviewPlaying = playbackState.isPlaying &&
        projectDetails != null &&
        playbackState.activeItemId == projectDetails.project.id

    LaunchedEffect(isPreviewPlaying, playbackState.positionMs) {
        if (isPreviewPlaying) {
            playheadMs = playbackState.positionMs
        }
    }

    LaunchedEffect(timeline?.totalDurationMs) {
        val total = timeline?.totalDurationMs ?: 0L
        if (playheadMs > total) playheadMs = 0L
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
                .widthIn(max = 860.dp)
        ) {
            StudioTopHeader(
                title = projectDetails?.project?.title ?: strings.screenVideoEditor,
                subtitle = strings.screenVideoEditor,
                onBack = onBack,
                trailingAction = if (projectDetails != null) {
                    {
                        TextButton(
                            onClick = { onOpenExportStudio(projectDetails.project.id) },
                            modifier = Modifier.testTag("header_export_btn")
                        ) {
                            Icon(Icons.Filled.VideoFile, contentDescription = null, tint = StudioGold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export", color = StudioGold)
                        }
                    }
                } else null
            )

            StudioModuleStrip(
                currentTab = StudioModuleTab.VIDEO,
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
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = StudioGold
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.testTag("video_tab_timeline"),
                        text = { Text(strings.videoTimelineTab, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.testTag("video_tab_subtitles"),
                        text = { Text("${strings.videoSubtitlesTab} (${projectDetails.subtitles.size})", maxLines = 1) }
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Live 9:16 Video & Subtitle Preview Card
                    item {
                        TimelinePreviewStageCard(
                            timeline = timeline,
                            playheadMs = playheadMs,
                            isPlaying = isPreviewPlaying,
                            strings = strings,
                            onSeek = { newMs ->
                                playheadMs = newMs
                                if (isPreviewPlaying) {
                                    onPlayTimelinePreview(timeline, newMs)
                                }
                            },
                            onTogglePlay = {
                                if (isPreviewPlaying) {
                                    onStopPlayback()
                                } else {
                                    val startAt = if (playheadMs >= timeline.totalDurationMs - 200L) 0L else playheadMs
                                    onPlayTimelinePreview(timeline, startAt)
                                }
                            },
                            onOpenExport = { onOpenExportStudio(projectDetails.project.id) }
                        )
                    }

                    if (selectedTab == 0) {
                        if (!timeline.isReadyForExport) {
                            item {
                                StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StudioStatusPill(text = "APPROVAL REQUIRED", tint = StudioWarning)
                                        Text(
                                            text = "Approve scene images in Image Studio for scene(s): ${timeline.missingApprovedImageSceneOrders.joinToString(", ")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        StudioOutlinedGoldButton(
                                            text = strings.screenImageStudio,
                                            onClick = { onNavigateModule(StudioModuleTab.IMAGE) }
                                        )
                                    }
                                }
                            }
                        }

                        items(timeline.segments, key = { it.scene.id }) { segment ->
                            val isExpanded = expandedSceneId == segment.scene.id
                            TimelineSegmentEditorCard(
                                segment = segment,
                                isFirst = segment.scene.id == timeline.segments.firstOrNull()?.scene?.id,
                                isLast = segment.scene.id == timeline.segments.lastOrNull()?.scene?.id,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedSceneId = if (isExpanded) null else segment.scene.id
                                },
                                onSeekHere = { playheadMs = segment.startTimeMs + 50L },
                                onMoveUp = { onMoveScene(projectDetails.project.id, segment.scene.id, true) },
                                onMoveDown = { onMoveScene(projectDetails.project.id, segment.scene.id, false) },
                                onChangeDurationSec = { newSec ->
                                    onUpdateScene(segment.scene.copy(durationSeconds = newSec.coerceIn(2, 60)))
                                },
                                onUpdateConfig = onUpdateTimelineConfig
                            )
                        }
                    } else {
                        // Subtitles Tab
                        item {
                            SubtitleControlsCard(
                                strings = strings,
                                position = globalSubPos,
                                fontSizeSp = globalFontSp,
                                colorHex = globalColorHex,
                                onPositionChange = { globalSubPos = it },
                                onFontSizeChange = { globalFontSp = it },
                                onColorChange = { globalColorHex = it },
                                onAutoGenerate = {
                                    onAutoGenerateSubtitles(
                                        projectDetails.project.id,
                                        globalSubPos,
                                        globalFontSp,
                                        globalColorHex
                                    )
                                },
                                onApplyStyleAll = {
                                    onApplySubtitleStyleAll(
                                        projectDetails.project.id,
                                        globalSubPos,
                                        globalFontSp,
                                        globalColorHex
                                    )
                                }
                            )
                        }

                        if (projectDetails.orderedSubtitles.isEmpty()) {
                            item {
                                StudioCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "No Myanmar Subtitles Yet",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Tap '${strings.autoGenerateSubtitles}' to generate grapheme-safe 2-line Myanmar subtitles synced with scene narrations.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(projectDetails.orderedSubtitles, key = { it.id }) { sub ->
                                SubtitleSegmentCard(
                                    segment = sub,
                                    onJumpTo = { playheadMs = sub.startTimeMs + 20L },
                                    onToggleEnabled = { onUpsertSubtitle(sub.copy(isEnabled = !sub.isEnabled)) },
                                    onEdit = { editingSubtitle = sub },
                                    onDelete = { onDeleteSubtitle(sub.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingSubtitle?.let { sub ->
        EditSubtitleDialog(
            segment = sub,
            strings = strings,
            onDismiss = { editingSubtitle = null },
            onSave = { updated ->
                onUpsertSubtitle(updated)
                editingSubtitle = null
            }
        )
    }
}

@Composable
private fun TimelinePreviewStageCard(
    timeline: AssembledTimeline,
    playheadMs: Long,
    isPlaying: Boolean,
    strings: StudioStrings,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onOpenExport: () -> Unit
) {
    val context = LocalContext.current
    val activeSegment = remember(timeline, playheadMs) {
        TimelineCalculationEngine.findActiveSegmentAt(timeline, playheadMs)
    }
    val activeSubtitle = remember(timeline, playheadMs) {
        TimelineCalculationEngine.findActiveSubtitleAt(timeline, playheadMs)
    }
    val totalMs = timeline.totalDurationMs.coerceAtLeast(1000L)

    StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CinemaBadgeText(text = "9:16 PREVIEW • ${formatMmSs(playheadMs)} / ${formatMmSs(totalMs)}")
                StudioStatusPill(
                    text = if (timeline.isReadyForExport) "EXPORT READY" else "NEEDS IMAGES",
                    tint = if (timeline.isReadyForExport) StudioSuccess else StudioWarning
                )
            }

            // 9:16 Video Preview Canvas
            Surface(
                modifier = Modifier
                    .width(208.dp)
                    .aspectRatio(9f / 16f),
                shape = MaterialTheme.shapes.medium,
                color = Color.Black,
                border = BorderStroke(1.dp, StudioGold.copy(alpha = 0.6f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(MaterialTheme.shapes.medium)
                ) {
                    val seg = activeSegment
                    if (seg?.approvedImage != null && File(seg.approvedImage.localImagePath).exists()) {
                        val localElapsed = (playheadMs - seg.startTimeMs).coerceIn(0L, seg.durationMs)
                        val progress = (localElapsed.toFloat() / seg.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val cfg = seg.timelineConfig
                        val motion = SceneMotionEffect.fromId(cfg.motionEffect)
                        val transition = SceneTransitionType.fromId(cfg.transitionType)

                        val motionScale = when (motion) {
                            SceneMotionEffect.NONE -> 1.0f
                            SceneMotionEffect.ZOOM_IN -> 1.0f + 0.14f * progress
                            SceneMotionEffect.ZOOM_OUT -> 1.14f - 0.14f * progress
                            SceneMotionEffect.PUSH_IN -> 1.0f + 0.18f * progress
                            SceneMotionEffect.PULL_OUT -> 1.18f - 0.18f * progress
                            SceneMotionEffect.PAN_LEFT,
                            SceneMotionEffect.PAN_RIGHT -> 1.12f
                            SceneMotionEffect.KEN_BURNS -> 1.02f + 0.16f * progress
                        } * cfg.imageScale.coerceIn(0.8f, 2.0f)

                        val motionPanX = when (motion) {
                            SceneMotionEffect.PAN_LEFT -> (0.06f - 0.12f * progress)
                            SceneMotionEffect.PAN_RIGHT -> (-0.06f + 0.12f * progress)
                            SceneMotionEffect.KEN_BURNS -> (-0.03f + 0.06f * progress)
                            else -> 0f
                        }

                        val transDur = cfg.transitionDurationMs.coerceIn(150L, 1500L).toFloat()
                        val fadeInAlpha = when (transition) {
                            SceneTransitionType.CROSSFADE,
                            SceneTransitionType.DISSOLVE,
                            SceneTransitionType.FADE_IN,
                            SceneTransitionType.FADE_THROUGH_BLACK -> (localElapsed.toFloat() / transDur).coerceIn(0f, 1f)
                            else -> 1f
                        }
                        val fadeOutAlpha = if (transition == SceneTransitionType.FADE_OUT || transition == SceneTransitionType.FADE_THROUGH_BLACK) {
                            val rem = (seg.durationMs - localElapsed).coerceAtLeast(0L)
                            (rem.toFloat() / transDur).coerceIn(0f, 1f)
                        } else 1f
                        val effectiveAlpha = minOf(fadeInAlpha, fadeOutAlpha)

                        AsyncImage(
                            model = File(seg.approvedImage.localImagePath),
                            contentDescription = seg.scene.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = motionScale
                                    scaleY = motionScale
                                    translationX = (cfg.imageOffsetX + motionPanX) * size.width
                                    translationY = cfg.imageOffsetY * size.height
                                    alpha = effectiveAlpha
                                }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, tint = StudioWarning)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = seg?.let { "Scene ${it.scene.sceneOrder}: No Approved Image" } ?: "No Scenes",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioWarning
                            )
                        }
                    }

                    // Exact HarfBuzz / StaticLayout Myanmar Unicode Subtitle Overlay (No big black box!)
                    if (activeSubtitle != null) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawIntoCanvas { canvas ->
                                MyanmarSubtitleEngine.drawSubtitleOnCanvas(
                                    context = context,
                                    canvas = canvas.nativeCanvas,
                                    segment = activeSubtitle,
                                    videoWidth = size.width.toInt().coerceAtLeast(100),
                                    videoHeight = size.height.toInt().coerceAtLeast(100)
                                )
                            }
                        }
                    }
                }
            }

            // Timeline Scrubber
            Slider(
                value = playheadMs.toFloat().coerceIn(0f, totalMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..totalMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = StudioGold,
                    activeTrackColor = StudioGold
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeline_scrubber")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioOutlinedGoldButton(
                    text = if (isPlaying) "Stop" else "Preview",
                    icon = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("video_preview_play_btn")
                )
                StudioGoldButton(
                    text = strings.exportMp4Now,
                    icon = Icons.Filled.VideoFile,
                    onClick = onOpenExport,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("video_go_export_btn")
                )
            }
        }
    }
}

@Composable
private fun TimelineSegmentEditorCard(
    segment: TimelineSceneSegment,
    isFirst: Boolean,
    isLast: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSeekHere: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onChangeDurationSec: (Int) -> Unit,
    onUpdateConfig: (SceneTimelineConfigEntity) -> Unit
) {
    val cfg = segment.timelineConfig
    val motion = SceneMotionEffect.fromId(cfg.motionEffect)
    val transition = SceneTransitionType.fromId(cfg.transitionType)

    StudioCard(
        highlighted = isExpanded,
        onClick = {
            onSeekHere()
            onToggleExpand()
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("timeline_scene_card_${segment.scene.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (segment.approvedImage != null) {
                    AsyncImage(
                        model = File(segment.approvedImage.localImagePath),
                        contentDescription = segment.scene.title,
                        modifier = Modifier
                            .size(width = 48.dp, height = 76.dp)
                            .clip(MaterialTheme.shapes.small),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 76.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = StudioError)
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    CinemaBadgeText(
                        text = "SCENE ${segment.scene.sceneOrder.toString().padStart(2, '0')} • ${formatMmSs(segment.startTimeMs)}-${formatMmSs(segment.endTimeMs)}"
                    )
                    Text(
                        text = segment.scene.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${motion.labelEn} • ${transition.labelEn} • ${(segment.durationMs / 1000.0)}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioGold
                    )
                }

                Row {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = !isFirst,
                        modifier = Modifier.testTag("timeline_up_${segment.scene.id}")
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up")
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = !isLast,
                        modifier = Modifier.testTag("timeline_down_${segment.scene.id}")
                    ) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down")
                    }
                }
            }

            if (isExpanded) {
                // Duration Stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Scene Duration (${segment.scene.durationSeconds}s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onChangeDurationSec(segment.scene.durationSeconds - 1) },
                            modifier = Modifier.testTag("dur_minus_${segment.scene.id}")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease duration")
                        }
                        Text(
                            text = "${segment.scene.durationSeconds}s",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StudioGold
                        )
                        IconButton(
                            onClick = { onChangeDurationSec(segment.scene.durationSeconds + 1) },
                            modifier = Modifier.testTag("dur_plus_${segment.scene.id}")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase duration")
                        }
                    }
                }

                // Motion Effect Selector
                Text(
                    text = "Camera Motion",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SceneMotionEffect.entries) { effect ->
                        FilterChip(
                            selected = cfg.motionEffect == effect.id,
                            onClick = { onUpdateConfig(cfg.copy(motionEffect = effect.id)) },
                            label = { Text(effect.labelEn, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = StudioGold
                            )
                        )
                    }
                }

                // Transition Type Selector
                Text(
                    text = "Transition (${cfg.transitionDurationMs} ms)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SceneTransitionType.entries) { trans ->
                        FilterChip(
                            selected = cfg.transitionType == trans.id,
                            onClick = { onUpdateConfig(cfg.copy(transitionType = trans.id)) },
                            label = { Text(trans.labelEn, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = StudioGold
                            )
                        )
                    }
                }

                // Image Scale & Position Framing
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Scale: ${"%.2f".format(cfg.imageScale)}x  |  Pos: (${"%.2f".format(cfg.imageOffsetX)}, ${"%.2f".format(cfg.imageOffsetY)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            onUpdateConfig(cfg.copy(imageScale = 1.0f, imageOffsetX = 0f, imageOffsetY = 0f))
                        }
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset framing", tint = StudioGold)
                    }
                }
                Slider(
                    value = cfg.imageScale,
                    onValueChange = { onUpdateConfig(cfg.copy(imageScale = it)) },
                    valueRange = 1.0f..1.8f,
                    colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Slider(
                        value = cfg.imageOffsetX,
                        onValueChange = { onUpdateConfig(cfg.copy(imageOffsetX = it)) },
                        valueRange = -0.35f..0.35f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
                    )
                    Slider(
                        value = cfg.imageOffsetY,
                        onValueChange = { onUpdateConfig(cfg.copy(imageOffsetY = it)) },
                        valueRange = -0.35f..0.35f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtitleControlsCard(
    strings: StudioStrings,
    position: SubtitlePosition,
    fontSizeSp: Float,
    colorHex: String,
    onPositionChange: (SubtitlePosition) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onColorChange: (String) -> Unit,
    onAutoGenerate: () -> Unit,
    onApplyStyleAll: () -> Unit
) {
    StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Subtitles, contentDescription = null, tint = StudioGold)
                Text(
                    text = "Myanmar Unicode Subtitle Engine",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Uses Android HarfBuzz/StaticLayout shaping -> transparent PNG overlay (Safe margins, Max 2 lines, Black Outline, No black box).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            StudioGoldButton(
                text = strings.autoGenerateSubtitles,
                icon = Icons.Filled.AutoAwesome,
                onClick = onAutoGenerate,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_generate_subtitles_btn")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitlePosition.entries.forEach { pos ->
                    FilterChip(
                        selected = position == pos,
                        onClick = { onPositionChange(pos) },
                        label = { Text(pos.labelEn, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("#F5F1E8" to "Ivory", "#D4AF65" to "Gold", "#FFFFFF" to "White").forEach { (hex, label) ->
                    FilterChip(
                        selected = colorHex == hex,
                        onClick = { onColorChange(hex) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Text(
                text = "Subtitle Size: ${fontSizeSp.toInt()} sp",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = fontSizeSp,
                onValueChange = onFontSizeChange,
                valueRange = 16f..32f,
                colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
            )

            StudioOutlinedGoldButton(
                text = "Apply Style to All Subtitles",
                onClick = onApplyStyleAll,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SubtitleSegmentCard(
    segment: SubtitleSegmentEntity,
    onJumpTo: () -> Unit,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    StudioCard(onClick = onJumpTo, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CinemaBadgeText(
                    text = "${formatMmSs(segment.startTimeMs)} -> ${formatMmSs(segment.endTimeMs)} • ${segment.position}"
                )
                Text(
                    text = segment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = segment.isEnabled,
                onCheckedChange = { onToggleEnabled() }
            )
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit subtitle", tint = StudioGold)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete subtitle", tint = StudioError)
            }
        }
    }
}

@Composable
private fun EditSubtitleDialog(
    segment: SubtitleSegmentEntity,
    strings: StudioStrings,
    onDismiss: () -> Unit,
    onSave: (SubtitleSegmentEntity) -> Unit
) {
    var text by remember { mutableStateOf(segment.text) }
    var startMsStr by remember { mutableStateOf(segment.startTimeMs.toString()) }
    var endMsStr by remember { mutableStateOf(segment.endTimeMs.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Myanmar Subtitle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Subtitle Text (Max 2 Lines)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startMsStr,
                        onValueChange = { startMsStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Start (ms)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endMsStr,
                        onValueChange = { endMsStr = it.filter { c -> c.isDigit() } },
                        label = { Text("End (ms)") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val s = startMsStr.toLongOrNull() ?: segment.startTimeMs
                    val e = (endMsStr.toLongOrNull() ?: segment.endTimeMs).coerceAtLeast(s + 300L)
                    onSave(
                        segment.copy(
                            text = MyanmarSubtitleEngine.formatMaxTwoLines(text),
                            startTimeMs = s,
                            endTimeMs = e,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            ) {
                Text(strings.save, color = StudioGold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

internal fun formatMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}
