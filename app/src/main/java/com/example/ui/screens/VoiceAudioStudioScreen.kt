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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.VoiceComparisonEntryEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.MixerPlaybackState
import com.example.data.media.StudioBuiltInAudioPreset
import com.example.data.security.MultiTtsSettings
import com.example.data.security.ProviderPolicySettings
import com.example.domain.model.GradioSchemaInfo
import com.example.domain.model.TtsEngineHealthStatus
import com.example.domain.model.TtsEngineType
import com.example.domain.model.TtsGenerationResult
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
fun VoiceAudioStudioScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    policySettings: ProviderPolicySettings,
    multiTtsSettings: MultiTtsSettings,
    naraSchemaInfo: GradioSchemaInfo?,
    ttsEngineStatuses: List<TtsEngineHealthStatus>,
    isCheckingEngines: Boolean,
    isComparingVoices: Boolean,
    downloadingModelEngine: TtsEngineType?,
    ttsTestResult: Pair<TtsEngineType, Result<TtsGenerationResult>>?,
    ttsGeneratingSceneId: String?,
    playbackState: MixerPlaybackState,
    builtInBgmPresets: List<StudioBuiltInAudioPreset>,
    builtInSfxPresets: List<StudioBuiltInAudioPreset>,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onInspectAllEngines: () -> Unit,
    onUpdateMultiTtsSettings: (
        TtsEngineType?,
        TtsEngineType?,
        String?,
        String?,
        String?,
        String?,
        String?
    ) -> Unit,
    onImportF5ReferenceAudio: (Uri) -> Unit,
    onDownloadLocalModelWeights: (TtsEngineType) -> Unit,
    onTestSingleTtsEngine: (TtsEngineType, String, String) -> Unit,
    onRunVoiceComparison: (String, String) -> Unit,
    onUpdateComparisonRating: (VoiceComparisonEntryEntity) -> Unit,
    onGenerateMyanmarVoice: (String, String, String, String, TtsEngineType?) -> Unit,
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
    var activeEngine by remember(multiTtsSettings.defaultEngine) {
        mutableStateOf(multiTtsSettings.defaultEngine)
    }
    var selectedVoice by remember(activeEngine, naraSchemaInfo) {
        val dynamicNara = if (activeEngine == TtsEngineType.NARA_MINI_V1) {
            naraSchemaInfo?.availableVoices?.firstOrNull()
        } else null
        mutableStateOf(dynamicNara ?: activeEngine.defaultVoices.first())
    }

    var uploadAudioTarget by remember { mutableStateOf<String?>(null) } // "NAR:<sceneId>" | "BGM" | "SFX:<sceneId>" | "F5REF"
    var uploadNarrationText by remember { mutableStateOf("") }
    var sfxDialogScene by remember { mutableStateOf<SceneEntity?>(null) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = uploadAudioTarget
        if (uri != null && target != null) {
            when {
                target == "F5REF" -> onImportF5ReferenceAudio(uri)
                projectDetails != null && target.startsWith("NAR:") -> {
                    val sceneId = target.removePrefix("NAR:")
                    onUploadManualSceneAudio(projectDetails.project.id, sceneId, uploadNarrationText, uri)
                }
                projectDetails != null && target == "BGM" -> {
                    onUploadUserBgm(projectDetails.project.id, "Custom Background Music", uri)
                }
                projectDetails != null && target.startsWith("SFX:") -> {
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
                subtitle = "5-Engine Myanmar TTS • Comparison & Audio Mixer",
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
                        text = { Text(strings.compareVoicesTab) },
                        modifier = Modifier.testTag("voice_tab_compare")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Mixer") },
                        modifier = Modifier.testTag("voice_tab_mixer")
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("Sync") },
                        modifier = Modifier.testTag("voice_tab_sync")
                    )
                }

                when (selectedTab) {
                    0 -> MyanmarMultiTtsTab(
                        projectDetails = projectDetails,
                        policySettings = policySettings,
                        multiTtsSettings = multiTtsSettings,
                        naraSchemaInfo = naraSchemaInfo,
                        engineStatuses = ttsEngineStatuses,
                        isCheckingEngines = isCheckingEngines,
                        downloadingModelEngine = downloadingModelEngine,
                        ttsTestResult = ttsTestResult,
                        activeEngine = activeEngine,
                        selectedVoice = selectedVoice,
                        ttsGeneratingSceneId = ttsGeneratingSceneId,
                        onSelectEngine = { engine ->
                            activeEngine = engine
                            selectedVoice = engine.defaultVoices.first()
                        },
                        onSelectVoice = { selectedVoice = it },
                        onInspectAllEngines = onInspectAllEngines,
                        onSetDefaultEngine = { engine ->
                            onUpdateMultiTtsSettings(engine, null, null, null, null, null, null)
                        },
                        onSetBackupEngine = { engine ->
                            onUpdateMultiTtsSettings(null, engine, null, null, null, null, null)
                        },
                        onPickF5RefAudio = {
                            uploadAudioTarget = "F5REF"
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onUpdateF5Transcript = { transcript ->
                            onUpdateMultiTtsSettings(null, null, null, null, null, null, transcript)
                        },
                        onDownloadWeights = onDownloadLocalModelWeights,
                        onTestEngine = { engine, text, voice ->
                            onTestSingleTtsEngine(engine, text, voice)
                        },
                        onSaveNarrationText = onUpdateSceneNarrationText,
                        onGenerateVoice = { scene, text ->
                            onGenerateMyanmarVoice(
                                projectDetails.project.id,
                                scene.id,
                                text,
                                selectedVoice,
                                activeEngine
                            )
                        },
                        onUploadAudio = { scene, text ->
                            uploadAudioTarget = "NAR:${scene.id}"
                            uploadNarrationText = text
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        },
                        onPlayPath = { id, label, path, vol, dur ->
                            onPlaySingleClip(id, label, path, vol, 0L, dur, 0L, 0L)
                        },
                        onToggleApprove = onToggleApproveAudio,
                        onDeleteAudio = { audio ->
                            onDeleteSceneAudio(projectDetails.project.id, audio.id)
                        }
                    )

                    1 -> VoiceComparisonStudioTab(
                        strings = strings,
                        projectDetails = projectDetails,
                        isComparingVoices = isComparingVoices,
                        onRunComparison = { sentence ->
                            onRunVoiceComparison(projectDetails.project.id, sentence)
                        },
                        onUpdateRating = onUpdateComparisonRating,
                        onPlayAudio = { id, label, path ->
                            onPlaySingleClip(id, label, path, 1f, 0L, 0L, 0L, 0L)
                        }
                    )

                    2 -> AudioMixerTab(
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

                    3 -> AudioSyncTab(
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
                            text = "${formatAudioSec(playbackState.positionMs)} / ${formatAudioSec(playbackState.durationMs)}",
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
                        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = StudioGold
                )
            }
        }
    }
}

@Composable
private fun MyanmarMultiTtsTab(
    projectDetails: ProjectWithDetails,
    policySettings: ProviderPolicySettings,
    multiTtsSettings: MultiTtsSettings,
    naraSchemaInfo: GradioSchemaInfo?,
    engineStatuses: List<TtsEngineHealthStatus>,
    isCheckingEngines: Boolean,
    downloadingModelEngine: TtsEngineType?,
    ttsTestResult: Pair<TtsEngineType, Result<TtsGenerationResult>>?,
    activeEngine: TtsEngineType,
    selectedVoice: String,
    ttsGeneratingSceneId: String?,
    onSelectEngine: (TtsEngineType) -> Unit,
    onSelectVoice: (String) -> Unit,
    onInspectAllEngines: () -> Unit,
    onSetDefaultEngine: (TtsEngineType) -> Unit,
    onSetBackupEngine: (TtsEngineType) -> Unit,
    onPickF5RefAudio: () -> Unit,
    onUpdateF5Transcript: (String) -> Unit,
    onDownloadWeights: (TtsEngineType) -> Unit,
    onTestEngine: (TtsEngineType, String, String) -> Unit,
    onSaveNarrationText: (SceneEntity) -> Unit,
    onGenerateVoice: (SceneEntity, String) -> Unit,
    onUploadAudio: (SceneEntity, String) -> Unit,
    onPlayPath: (String, String, String, Float, Long) -> Unit,
    onToggleApprove: (SceneAudioEntity) -> Unit,
    onDeleteAudio: (SceneAudioEntity) -> Unit
) {
    val activeStatus = engineStatuses.firstOrNull { it.engine == activeEngine }
    val voices = when {
        activeEngine == TtsEngineType.NARA_MINI_V1 && naraSchemaInfo != null ->
            naraSchemaInfo.availableVoices
        activeStatus != null -> activeStatus.availableVoices
        else -> activeEngine.defaultVoices
    }
    var quickTestText by remember {
        mutableStateOf("မင်္ဂလာပါ၊ ရုပ်ရှင်ဇာတ်လမ်း အသံစမ်းသပ်ချက် ဖြစ်ပါသည်။")
    }
    var f5TranscriptInput by remember(multiTtsSettings.f5ReferenceTranscript) {
        mutableStateOf(multiTtsSettings.f5ReferenceTranscript)
    }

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
                                text = "Myanmar TTS Engine Selector (5 Free Engines)",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioGold
                            )
                            Text(
                                text = "Default: ${multiTtsSettings.defaultEngine.shortName} -> Free Backup: ${multiTtsSettings.backupEngine.shortName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StudioOutlinedGoldButton(
                            text = if (isCheckingEngines) "Checking..." else "Check All 5",
                            enabled = !isCheckingEngines,
                            icon = Icons.Filled.Refresh,
                            onClick = onInspectAllEngines,
                            modifier = Modifier.testTag("check_all_tts_engines_btn")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TtsEngineType.entries.forEach { engine ->
                            val status = engineStatuses.firstOrNull { it.engine == engine }
                            val isBlocked = engine == TtsEngineType.F5_MYANMAR_TTS && policySettings.commercialUseMode
                            val badge = when {
                                isBlocked -> " [Blocked]"
                                status?.isAvailable == true -> " [Online]"
                                status != null -> " [Offline]"
                                else -> ""
                            }
                            FilterChip(
                                selected = activeEngine == engine,
                                onClick = { onSelectEngine(engine) },
                                label = { Text("${engine.shortName}$badge") },
                                modifier = Modifier.testTag("select_tts_engine_${engine.id.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }

                    val engineBlocked = activeEngine == TtsEngineType.F5_MYANMAR_TTS && policySettings.commercialUseMode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(activeEngine.displayName, style = MaterialTheme.typography.titleSmall)
                        StudioStatusPill(
                            text = when {
                                engineBlocked -> "Commercial Blocked"
                                activeStatus?.isAvailable == true -> activeStatus.statusLabel
                                activeStatus != null -> activeStatus.statusLabel
                                else -> "Tap Check All 5"
                            },
                            tint = when {
                                engineBlocked || activeStatus?.isAvailable == false -> StudioError
                                activeStatus?.isAvailable == true -> StudioSuccess
                                else -> StudioWarning
                            }
                        )
                    }

                    Text(
                        text = "${activeEngine.burmeseSupportNote}\n${activeEngine.executionModeNote}\nLicense: ${activeEngine.licenseNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeStatus != null) {
                        Text(
                            text = "${activeStatus.diagnosticMessage}${if (activeStatus.hardwareNote.isNotBlank()) "\n${activeStatus.hardwareNote}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activeStatus.isAvailable) StudioSuccess else StudioError
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioOutlinedGoldButton(
                            text = if (multiTtsSettings.defaultEngine == activeEngine) "Default Active" else "Set Default",
                            enabled = !engineBlocked && multiTtsSettings.defaultEngine != activeEngine,
                            onClick = { onSetDefaultEngine(activeEngine) },
                            modifier = Modifier.weight(1f)
                        )
                        StudioOutlinedGoldButton(
                            text = if (multiTtsSettings.backupEngine == activeEngine) "Backup Active" else "Set Backup",
                            enabled = !engineBlocked && multiTtsSettings.backupEngine != activeEngine,
                            onClick = { onSetBackupEngine(activeEngine) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (activeEngine == TtsEngineType.MYANMAR_TTS_LOCAL || activeEngine == TtsEngineType.F5_MYANMAR_TTS) {
                        val isDl = downloadingModelEngine == activeEngine
                        StudioOutlinedGoldButton(
                            text = if (isDl) "Downloading Weights..." else "Download HF Model Weights (~${activeEngine.estimatedModelSizeMb} MB)",
                            enabled = !isDl && downloadingModelEngine == null,
                            icon = Icons.Filled.CloudDownload,
                            onClick = { onDownloadWeights(activeEngine) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (activeEngine == TtsEngineType.F5_MYANMAR_TTS) {
                        OutlinedTextField(
                            value = f5TranscriptInput,
                            onValueChange = {
                                f5TranscriptInput = it
                                onUpdateF5Transcript(it)
                            },
                            label = { Text("F5 Reference Audio Transcript (Burmese)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        StudioOutlinedGoldButton(
                            text = if (multiTtsSettings.f5ReferenceAudioPath.isBlank()) {
                                "Pick 3-6s Voice Reference Audio"
                            } else {
                                "Ref Audio Ready (${multiTtsSettings.f5ReferenceAudioPath.substringAfterLast("/")})"
                            },
                            icon = Icons.Filled.Upload,
                            onClick = onPickF5RefAudio,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text("Voice Options", style = MaterialTheme.typography.labelMedium, color = StudioGold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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

                    OutlinedTextField(
                        value = quickTestText,
                        onValueChange = { quickTestText = it },
                        label = { Text("Single-Engine Test Sentence") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    StudioGoldButton(
                        text = if (ttsGeneratingSceneId == "test_${activeEngine.id}") "Testing ${activeEngine.shortName}..." else "Generate Test Voice",
                        enabled = quickTestText.isNotBlank() && !engineBlocked && ttsGeneratingSceneId == null,
                        onClick = { onTestEngine(activeEngine, quickTestText, selectedVoice) },
                        modifier = Modifier.fillMaxWidth().testTag("test_selected_tts_engine_btn")
                    )

                    ttsTestResult?.let { (testedEngine, res) ->
                        res.onSuccess { out ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    onPlayPath("test_orig", "${testedEngine.shortName} Original", out.localAudioPath, 1f, out.actualDurationMs)
                                }) {
                                    Icon(Icons.Filled.PlayArrow, null, tint = StudioGold)
                                    Text("Original (${formatAudioSec(out.actualDurationMs)})", color = StudioGold)
                                }
                                out.processedAudioPath?.let { normPath ->
                                    TextButton(onClick = {
                                        onPlayPath("test_norm", "${testedEngine.shortName} 48kHz Norm", normPath, 1f, out.actualDurationMs)
                                    }) {
                                        Icon(Icons.Filled.PlayArrow, null, tint = StudioSuccess)
                                        Text("48kHz Norm WAV", color = StudioSuccess)
                                    }
                                }
                            }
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
                            Text("Synthesizing via ${activeEngine.shortName} (with free backup)...", style = MaterialTheme.typography.bodySmall, color = StudioGold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioGoldButton(
                            text = if (audio == null) "Generate (${activeEngine.shortName})" else "Regenerate",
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
                                        text = "Actual: ${formatAudioSec(audio.actualDurationMs)} (${audio.voiceId})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioSuccess
                                    )
                                    StudioStatusPill(
                                        text = if (audio.isApproved) "Approved" else "Draft",
                                        tint = if (audio.isApproved) StudioSuccess else StudioWarning
                                    )
                                }
                                Text(
                                    text = "Timeline: ${formatAudioSec(audio.audioStartTimeMs)} → ${formatAudioSec(audio.audioEndTimeMs)} • ${audio.providerUsed}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row {
                                        TextButton(onClick = {
                                            onPlayPath(audio.id, "Original (${audio.voiceId})", audio.localAudioPath, audio.volume, audio.actualDurationMs)
                                        }) {
                                            Icon(Icons.Filled.PlayArrow, null, tint = StudioGold)
                                            Text("Original", color = StudioGold)
                                        }
                                        audio.processedAudioPath?.let { normPath ->
                                            TextButton(onClick = {
                                                onPlayPath("${audio.id}_norm", "48kHz Norm (${audio.voiceId})", normPath, audio.volume, audio.actualDurationMs)
                                            }) {
                                                Icon(Icons.Filled.PlayArrow, null, tint = StudioSuccess)
                                                Text("48kHz Norm", color = StudioSuccess)
                                            }
                                        }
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
