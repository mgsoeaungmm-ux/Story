package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.StudioBuiltInAudioPreset
import com.example.ui.components.CinemaBadgeText
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import java.util.Locale

@Composable
fun AudioMixerTab(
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
                        text = "${track.sourceType} • ${formatAudioSec(track.actualDurationMs)}",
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
                text = "Trim: ${formatAudioSec(track.trimStartMs)} → ${formatAudioSec(track.trimEndMs)}",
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
                        text = "Offset: ${formatAudioSec(sfx.offsetInSceneMs)} • Dur: ${formatAudioSec(sfx.actualDurationMs)} • Vol: ${(sfx.volume * 100).toInt()}%",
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
fun AudioSyncTab(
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
                                text = "Narration (${audio.providerUsed}): ${formatAudioSec(audio.actualDurationMs)} (${formatAudioSec(audio.audioStartTimeMs)} → ${formatAudioSec(audio.audioEndTimeMs)})",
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
fun AddSfxDialog(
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

fun formatAudioSec(ms: Long): String {
    val sec = ms / 1000.0
    return String.format(Locale.US, "%.1fs", sec)
}
