package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ai.NaraMiniTtsProvider
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.MixerPlaybackState
import com.example.data.media.StudioBuiltInAudioPreset
import com.example.domain.model.GradioSchemaInfo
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
import java.util.Locale

@Composable
fun VoiceAudioStudioScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    naraSchemaInfo: GradioSchemaInfo?,
    isCheckingSchema: Boolean,
    ttsGeneratingSceneId: String?,
    playbackState: MixerPlaybackState,
    builtInBgmPresets: List<StudioBuiltInAudioPreset>,
    builtInSfxPresets: List<StudioBuiltInAudioPreset>,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onInspectNaraSchema: () -> Unit,
    onGenerateMyanmarVoice: (String, String, String, String) -> Unit,
    onUploadManualSceneAudio: (String, String, String, Uri) -> Unit,
    onUpdateSceneNarrationText: (SceneEntity) -> Unit,
    onToggleApproveAudio: (SceneAudioEntity) -> Unit,
    onDeleteSceneAudio: (String, String) -> Unit,
    onAddBuiltInBgm: (String, StudioBuiltInAudioPreset) -> Unit,
    onUploadUserBgm: (String, String, Uri) -> Unit,
    onUpdateAudioTrack: (AudioTrackEntity) -> Unit,
    onDeleteAudioTrack: (String) -> Unit,
    onAddBuiltInSfx: (String, String, StudioBuiltInAudioPreset, Long) -> Unit,
    onUploadUserSfx: (String, String, String, Uri) -> Unit,
    onUpdateSceneSfx: (SceneSoundEffectEntity) -> Unit,
    onDeleteSceneSfx: (String) -> Unit,
    onSynchronizeAudio: (String) -> Unit,
    onPlaySingleClip: (String, String, String, Float, Long, Long, Long, Long) -> Unit,
    onPlayMixedScene: (SceneEntity, SceneAudioEntity?, AudioTrackEntity?, List<SceneSoundEffectEntity>) -> Unit,
    onStopPlayback: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedVoice by remember(naraSchemaInfo) {
        mutableStateOf(
            naraSchemaInfo?.availableVoices?.firstOrNull()
                ?: NaraMiniTtsProvider.DEFAULT_NARA_VOICES.first()
        )
    }

    var uploadAudioTarget by remember { mutableStateOf<String?>(null) } // "NAR:<sceneId>" | "BGM" | "SFX:<sceneId>"
    var uploadNarrationText by remember { mutableStateOf("") }
    var sfxDialogScene by remember { mutableStateOf<SceneEntity?>(null) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = uploadAudioTarget
        if (uri != null && target != null && projectDetails != null) {
            when {
                target.startsWith("NAR:") -> {
                    val sceneId = target.removePrefix("NAR:")
                    onUploadManualSceneAudio(projectDetails.project.id, sceneId, uploadNarrationText, uri)
                }
                target == "BGM" -> {
                    onUploadUserBgm(projectDetails.project.id, "Custom Background Music", uri)
                }
                target.startsWith("SFX:") -> {
                    val sceneId = target.removePrefix("SFX:")
                    onUploadUserSfx(projectDetails.project.id, sceneId, "Custom SFX", uri)
                }
            }
        }
        uploadAudioTarget = null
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
                title = projectDetails?.project?.title ?: strings.screenVoiceStudio,
                subtitle = "Nara Mini V1 Myanmar TTS & Audio Studio",
                onBack = onBack
            )
            StudioModuleStrip(
                currentTab = StudioModuleTab.VOICE,
                strings = strings,
                onSelectModule = onNavigateModule
            )

            if (playbackState.isPlaying || !playbackState.error.isNullOrBlank()) {
                PlaybackBar(playbackState = playbackState, onStop = onStopPlayback)
            }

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
                        text = { Text("Myanmar TTS") },
                        modifier = Modifier.testTag("voice_tab_tts")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Audio Mixer") },
                        modifier = Modifier.testTag("voice_tab_mixer")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Timeline Sync") },
                        modifier = Modifier.testTag("voice_tab_sync")
                    )
                }

                when (selectedTab) {
                    0 -> MyanmarTtsTab(
                        projectDetails = projectDetails,
                        naraSchemaInfo = naraSchemaInfo,
                        isCheckingSchema = isCheckingSchema,
                        selectedVoice = selectedVoice,
                        ttsGeneratingSceneId = ttsGeneratingSceneId,
                        onSelectVoice = { selectedVoice = it },
                        onInspectSchema = onInspectNaraSchema,
                        onSaveNarrationText = onUpdateSceneNarrationText,
                        onGenerateVoice = { scene, text ->
                            onGenerateMyanmarVoice(projectDetails.project.id, scene.id, text, selectedVoice)
                        },
                        onUploadAudio = { scene, text ->
                            uploadAudioTarget = "NAR:${scene.id}"
                            uploadNarrationText = text
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onPlayAudio = { audio ->
                            onPlaySingleClip(
                                audio.id,
                                "Narration (${audio.voiceId})",
                                audio.localAudioPath,
                                audio.volume,
                                0L,
                                audio.actualDurationMs,
                                0L,
                                0L
                            )
                        },
                        onToggleApprove = onToggleApproveAudio,
                        onDeleteAudio = { audio ->
                            onDeleteSceneAudio(projectDetails.project.id, audio.id)
                        }
                    )

                    1 -> AudioMixerTab(
                        projectDetails = projectDetails,
                        builtInBgmPresets = builtInBgmPresets,
                        onAddBuiltInBgm = { preset ->
                            onAddBuiltInBgm(projectDetails.project.id, preset)
                        },
                        onUploadUserBgm = {
                            uploadAudioTarget = "BGM"
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onUpdateTrack = onUpdateAudioTrack,
                        onDeleteTrack = onDeleteAudioTrack,
                        onPlayTrack = { track ->
                            onPlaySingleClip(
                                track.id,
                                track.title,
                                track.localAudioPath,
                                track.volume,
                                track.trimStartMs,
                                track.trimEndMs,
                                track.fadeInMs,
                                track.fadeOutMs
                            )
                        },
                        onOpenAddSfxDialog = { scene -> sfxDialogScene = scene },
                        onUpdateSfx = onUpdateSceneSfx,
                        onDeleteSfx = onDeleteSceneSfx,
                        onPlaySfx = { sfx ->
                            onPlaySingleClip(
                                sfx.id,
                                sfx.title,
                                sfx.localAudioPath,
                                sfx.volume,
                                sfx.trimStartMs,
                                sfx.trimEndMs,
                                sfx.fadeInMs,
                                sfx.fadeOutMs
                            )
                        },
                        onPlayMixedScene = onPlayMixedScene
                    )

                    2 -> AudioSyncTab(
                        projectDetails = projectDetails,
                        onSynchronize = { onSynchronizeAudio(projectDetails.project.id) },
                        onPlayMixedScene = onPlayMixedScene
                    )
                }
            }
        }
    }

    sfxDialogScene?.let { scene ->
        AddSfxDialog(
            scene = scene,
            presets = builtInSfxPresets,
            onDismiss = { sfxDialogScene = null },
            onSelectPreset = { preset, offsetMs ->
                projectDetails?.let {
                    onAddBuiltInSfx(it.project.id, scene.id, preset, offsetMs)
                }
                sfxDialogScene = null
            },
            onUploadCustomSfx = {
                uploadAudioTarget = "SFX:${scene.id}"
                sfxDialogScene = null
                audioPickerLauncher.launch(arrayOf("audio/*"))
            }
        )
    }
}

@Composable
private fun PlaybackBar(
    playbackState: MixerPlaybackState,
    onStop: () -> Unit
) {
    StudioCard(
        highlighted = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playbackState.error ?: playbackState.activeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (playbackState.error != null) StudioError else StudioGold
                    )
                    if (playbackState.durationMs > 0L) {
                        Text(
                            text = "${formatSec(playbackState.positionMs)} / ${formatSec(playbackState.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onStop, modifier = Modifier.testTag("stop_audio_playback_btn")) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop Audio", tint = StudioError)
                }
            }
            if (playbackState.isPlaying && playbackState.durationMs > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = {
                        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = StudioGold
                )
            }
        }
    }
}

@Composable
private fun MyanmarTtsTab(
    projectDetails: ProjectWithDetails,
    naraSchemaInfo: GradioSchemaInfo?,
    isCheckingSchema: Boolean,
    selectedVoice: String,
    ttsGeneratingSceneId: String?,
    onSelectVoice: (String) -> Unit,
    onInspectSchema: () -> Unit,
    onSaveNarrationText: (SceneEntity) -> Unit,
    onGenerateVoice: (SceneEntity, String) -> Unit,
    onUploadAudio: (SceneEntity, String) -> Unit,
    onPlayAudio: (SceneAudioEntity) -> Unit,
    onToggleApprove: (SceneAudioEntity) -> Unit,
    onDeleteAudio: (SceneAudioEntity) -> Unit
) {
    val voices = naraSchemaInfo?.availableVoices ?: NaraMiniTtsProvider.DEFAULT_NARA_VOICES

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nara Mini V1 — Myanmar TTS",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioGold
                            )
                            Text(
                                text = "YeeNyunn/nara-mini-v1 • Gradio API Schema Verified",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (naraSchemaInfo != null) {
                            StudioStatusPill(
                                text = if (naraSchemaInfo.isReachable) "Online" else "Offline/Error",
                                tint = if (naraSchemaInfo.isReachable) StudioSuccess else StudioError
                            )
                        }
                    }

                    StudioOutlinedGoldButton(
                        text = if (isCheckingSchema) "Inspecting /gradio_api/info..." else "Verify Live TTS Schema",
                        enabled = !isCheckingSchema,
                        onClick = onInspectSchema,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verify_nara_schema_btn")
                    )

                    if (naraSchemaInfo != null) {
                        Text(
                            text = naraSchemaInfo.diagnosticMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (naraSchemaInfo.isReachable) StudioSuccess else StudioError
                        )
                    }

                    Text(
                        text = "Voice Preset",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioGold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        voices.forEach { voice ->
                            FilterChip(
                                selected = voice == selectedVoice,
                                onClick = { onSelectVoice(voice) },
                                label = { Text(voice) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }
            }
        }

        items(projectDetails.orderedScenes, key = { it.id }) { scene ->
            val audio = projectDetails.audioForScene(scene.id)
            val isGenerating = ttsGeneratingSceneId == scene.id
            var editableText by remember(scene.id, scene.narration) { mutableStateOf(scene.narration) }

            StudioCard(
                highlighted = audio?.isApproved == true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tts_scene_card_${scene.sceneOrder}")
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
                        CinemaBadgeText(text = "SCENE ${scene.sceneOrder.toString().padStart(2, '0')} • ${scene.title}")
                        StudioStatusPill(text = "Scene ${scene.durationSeconds}s")
                    }

                    OutlinedTextField(
                        value = editableText,
                        onValueChange = { editableText = it },
                        label = { Text("Myanmar Narration Text") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("narration_input_${scene.sceneOrder}")
                    )

                    if (editableText != scene.narration) {
                        TextButton(
                            onClick = { onSaveNarrationText(scene.copy(narration = editableText)) }
                        ) {
                            Text("Save Narration Text", color = StudioGold)
                        }
                    }

                    if (isGenerating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = StudioGold)
                            Text("Synthesizing via Nara Mini V1...", style = MaterialTheme.typography.bodySmall, color = StudioGold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioGoldButton(
                            text = if (audio == null) "Generate Voice" else "Regenerate",
                            icon = Icons.Filled.RecordVoiceOver,
                            enabled = editableText.isNotBlank() && !isGenerating,
                            onClick = {
                                if (editableText != scene.narration) {
                                    onSaveNarrationText(scene.copy(narration = editableText))
                                }
                                onGenerateVoice(scene, editableText)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gen_tts_scene_${scene.sceneOrder}")
                        )
                        StudioOutlinedGoldButton(
                            text = "Upload Audio",
                            icon = Icons.Filled.Upload,
                            onClick = { onUploadAudio(scene, editableText) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (audio != null) {
                        StudioCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Actual Duration: ${formatSec(audio.actualDurationMs)} (${audio.voiceId})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioSuccess
                                    )
                                    StudioStatusPill(
                                        text = if (audio.isApproved) "Approved" else "Draft",
                                        tint = if (audio.isApproved) StudioSuccess else StudioWarning
                                    )
                                }
                                Text(
                                    text = "Timeline: ${formatSec(audio.audioStartTimeMs)} → ${formatSec(audio.audioEndTimeMs)} • ${audio.providerUsed}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = { onPlayAudio(audio) }) {
                                        Icon(Icons.Filled.PlayArrow, null, tint = StudioGold)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Preview Audio", color = StudioGold)
                                    }
                                    Row {
                                        IconButton(onClick = { onToggleApprove(audio) }) {
                                            Icon(
                                                imageVector = if (audio.isApproved) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                                contentDescription = "Approve Audio",
                                                tint = if (audio.isApproved) StudioSuccess else StudioGold
                                            )
                                        }
                                        IconButton(onClick = { onDeleteAudio(audio) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete Audio", tint = StudioError)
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
private fun AudioMixerTab(
    projectDetails: ProjectWithDetails,
    builtInBgmPresets: List<StudioBuiltInAudioPreset>,
    onAddBuiltInBgm: (StudioBuiltInAudioPreset) -> Unit,
    onUploadUserBgm: () -> Unit,
    onUpdateTrack: (AudioTrackEntity) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onPlayTrack: (AudioTrackEntity) -> Unit,
    onOpenAddSfxDialog: (SceneEntity) -> Unit,
    onUpdateSfx: (SceneSoundEffectEntity) -> Unit,
    onDeleteSfx: (String) -> Unit,
    onPlaySfx: (SceneSoundEffectEntity) -> Unit,
    onPlayMixedScene: (SceneEntity, SceneAudioEntity?, AudioTrackEntity?, List<SceneSoundEffectEntity>) -> Unit
) {
    val activeBgm = projectDetails.audioTracks.firstOrNull { it.isEnabled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Background Music Track Section
        item {
            StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = StudioGold)
                        Text(
                            text = "Background Music Track (Auto-Ducked under Narration)",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioGold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        builtInBgmPresets.forEach { preset ->
                            StudioOutlinedGoldButton(
                                text = "+ ${preset.title.substringBefore(" (")}",
                                onClick = { onAddBuiltInBgm(preset) }
                            )
                        }
                    }
                    StudioGoldButton(
                        text = "Upload User BGM (Audio File)",
                        icon = Icons.Filled.Upload,
                        onClick = onUploadUserBgm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_user_bgm_btn")
                    )
                }
            }
        }

        items(projectDetails.audioTracks, key = { it.id }) { track ->
            BgmTrackEditorCard(
                track = track,
                onPlay = { onPlayTrack(track) },
                onUpdate = onUpdateTrack,
                onDelete = { onDeleteTrack(track.id) }
            )
        }

        // Scene Sound Effects & Mixed Preview Section
        item {
            Text(
                text = "Scene SFX & Multi-Track Mix Preview",
                style = MaterialTheme.typography.titleMedium,
                color = StudioGold
            )
        }

        items(projectDetails.orderedScenes, key = { it.id }) { scene ->
            val narration = projectDetails.audioForScene(scene.id)
            val sfxList = projectDetails.sfxForScene(scene.id)
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            CinemaBadgeText(text = "SCENE ${scene.sceneOrder.toString().padStart(2, '0')} • ${scene.durationSeconds}s")
                            Text(scene.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        StudioOutlinedGoldButton(
                            text = "Play Mix",
                            icon = Icons.Filled.GraphicEq,
                            onClick = { onPlayMixedScene(scene, narration, activeBgm, sfxList) }
                        )
                    }

                    sfxList.forEach { sfx ->
                        SfxRowCard(
                            sfx = sfx,
                            onPlay = { onPlaySfx(sfx) },
                            onUpdate = onUpdateSfx,
                            onDelete = { onDeleteSfx(sfx.id) }
                        )
                    }

                    TextButton(onClick = { onOpenAddSfxDialog(scene) }) {
                        Icon(Icons.Filled.Add, null, tint = StudioGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Scene Sound Effect", color = StudioGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BgmTrackEditorCard(
    track: AudioTrackEntity,
    onPlay: () -> Unit,
    onUpdate: (AudioTrackEntity) -> Unit,
    onDelete: () -> Unit
) {
    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "${track.sourceType} • ${formatSec(track.actualDurationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = track.isEnabled,
                    onCheckedChange = { onUpdate(track.copy(isEnabled = it)) }
                )
            }

            Text(
                text = "Volume: ${(track.volume * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = StudioGold
            )
            Slider(
                value = track.volume,
                onValueChange = { onUpdate(track.copy(volume = it)) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fade In: ${track.fadeInMs}ms", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = track.fadeInMs.toFloat(),
                        onValueChange = { onUpdate(track.copy(fadeInMs = it.toLong())) },
                        valueRange = 0f..4000f,
                        colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fade Out: ${track.fadeOutMs}ms", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = track.fadeOutMs.toFloat(),
                        onValueChange = { onUpdate(track.copy(fadeOutMs = it.toLong())) },
                        valueRange = 0f..4000f,
                        colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
                    )
                }
            }

            val maxDur = track.actualDurationMs.coerceAtLeast(1000L).toFloat()
            Text(
                text = "Trim: ${formatSec(track.trimStartMs)} → ${formatSec(track.trimEndMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = track.trimStartMs.toFloat().coerceIn(0f, maxDur),
                onValueChange = { v ->
                    val newStart = v.toLong().coerceAtMost((track.trimEndMs - 500L).coerceAtLeast(0L))
                    onUpdate(track.copy(trimStartMs = newStart))
                },
                valueRange = 0f..maxDur,
                colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onPlay) {
                    Icon(Icons.Filled.PlayArrow, null, tint = StudioGold)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview Track", color = StudioGold)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete Track", tint = StudioError)
                }
            }
        }
    }
}

@Composable
private fun SfxRowCard(
    sfx: SceneSoundEffectEntity,
    onPlay: () -> Unit,
    onUpdate: (SceneSoundEffectEntity) -> Unit,
    onDelete: () -> Unit
) {
    StudioCard(highlighted = sfx.isEnabled, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(sfx.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "Offset: ${formatSec(sfx.offsetInSceneMs)} • Dur: ${formatSec(sfx.actualDurationMs)} • Vol: ${(sfx.volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPlay) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play SFX", tint = StudioGold)
                    }
                    Switch(
                        checked = sfx.isEnabled,
                        onCheckedChange = { onUpdate(sfx.copy(isEnabled = it)) }
                    )
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete SFX", tint = StudioError)
                    }
                }
            }
            Slider(
                value = sfx.volume,
                onValueChange = { onUpdate(sfx.copy(volume = it)) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
            )
        }
    }
}

@Composable
private fun AudioSyncTab(
    projectDetails: ProjectWithDetails,
    onSynchronize: () -> Unit,
    onPlayMixedScene: (SceneEntity, SceneAudioEntity?, AudioTrackEntity?, List<SceneSoundEffectEntity>) -> Unit
) {
    val activeBgm = projectDetails.audioTracks.firstOrNull { it.isEnabled }
    val totalSceneDurationSec = projectDetails.orderedScenes.sumOf { it.durationSeconds }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Audio Timeline Synchronization",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioGold
                    )
                    Text(
                        text = "Total Synchronized Duration: ${totalSceneDurationSec}s. If narration exceeds scene duration, scene duration automatically expands without speeding up speech.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioGoldButton(
                        text = "Synchronize Audio & Scene Timing",
                        icon = Icons.Filled.Sync,
                        onClick = onSynchronize,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_audio_timeline_btn")
                    )
                }
            }
        }

        items(projectDetails.orderedScenes, key = { it.id }) { scene ->
            val audio = projectDetails.audioForScene(scene.id)
            val sfxList = projectDetails.sfxForScene(scene.id)
            StudioCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CinemaBadgeText(text = "SCENE ${scene.sceneOrder.toString().padStart(2, '0')} • ${scene.durationSeconds}s")
                        Text(scene.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        if (audio != null) {
                            Text(
                                text = "Narration: ${formatSec(audio.actualDurationMs)} (${formatSec(audio.audioStartTimeMs)} → ${formatSec(audio.audioEndTimeMs)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioSuccess
                            )
                        } else {
                            Text(
                                text = "No narration generated yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioWarning
                            )
                        }
                        if (sfxList.isNotEmpty()) {
                            Text(
                                text = "${sfxList.size} SFX linked",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioGold
                            )
                        }
                    }
                    IconButton(onClick = { onPlayMixedScene(scene, audio, activeBgm, sfxList) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play Synced Scene", tint = StudioGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSfxDialog(
    scene: SceneEntity,
    presets: List<StudioBuiltInAudioPreset>,
    onDismiss: () -> Unit,
    onSelectPreset: (StudioBuiltInAudioPreset, Long) -> Unit,
    onUploadCustomSfx: () -> Unit
) {
    var offsetSec by remember { mutableFloatStateOf(0f) }
    val maxOffset = (scene.durationSeconds - 1).coerceAtLeast(1).toFloat()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add SFX • Scene ${scene.sceneOrder}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trigger Offset: ${String.format(Locale.US, "%.1fs", offsetSec)}")
                Slider(
                    value = offsetSec,
                    onValueChange = { offsetSec = it },
                    valueRange = 0f..maxOffset,
                    colors = SliderDefaults.colors(thumbColor = StudioGold, activeTrackColor = StudioGold)
                )
                presets.forEach { preset ->
                    StudioOutlinedGoldButton(
                        text = preset.title,
                        onClick = { onSelectPreset(preset, (offsetSec * 1000f).toLong()) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                StudioGoldButton(
                    text = "Upload Custom SFX File",
                    icon = Icons.Filled.Upload,
                    onClick = onUploadCustomSfx,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun formatSec(ms: Long): String {
    val sec = ms / 1000.0
    return String.format(Locale.US, "%.1fs", sec)
}
