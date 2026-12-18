package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.VoiceComparisonEntryEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.domain.model.TtsEngineType
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning

@Composable
fun VoiceComparisonStudioTab(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails,
    isComparingVoices: Boolean,
    onRunComparison: (String) -> Unit,
    onUpdateRating: (VoiceComparisonEntryEntity) -> Unit,
    onPlayAudio: (String, String, String) -> Unit
) {
    val defaultSentence = remember(projectDetails.project.id) {
        projectDetails.orderedScenes.firstOrNull { it.narration.isNotBlank() }?.narration
            ?: "မင်္ဂလာပါ၊ ယနေ့ ညနေခင်း ရန်ကုန်မြို့ရဲ့ မိုးရေစက်တွေကြားမှာ ဇာတ်လမ်းသစ်တစ်ပုဒ် စတင်ပါပြီ။"
    }
    var testSentence by remember(projectDetails.project.id) { mutableStateOf(defaultSentence) }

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
                    Text(
                        text = "Voice Comparison Studio — 5 Myanmar TTS Engines",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioGold
                    )
                    Text(
                        text = "Test the same Burmese sentence across Nara Mini V1, Edge TTS, Google gTTS, freococo/MyanmarTTS, and F5-Myanmar-TTS for side-by-side A/B evaluation. Failed engines are flagged explicitly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = testSentence,
                        onValueChange = { testSentence = it },
                        label = { Text("Myanmar Test Sentence") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_compare_sentence_input")
                    )
                    StudioGoldButton(
                        text = if (isComparingVoices) "Benchmarking 5 Engines..." else strings.compareAllEnginesBtn,
                        icon = Icons.Filled.CompareArrows,
                        enabled = testSentence.isNotBlank() && !isComparingVoices,
                        onClick = { onRunComparison(testSentence) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_voice_comparison_btn")
                    )
                    if (isComparingVoices) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = StudioGold)
                            Text(
                                "Running live synthesis benchmark...",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioGold
                            )
                        }
                    }
                }
            }
        }

        if (projectDetails.voiceComparisons.isEmpty()) {
            item {
                StudioCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Tap '${strings.compareAllEnginesBtn}' above to benchmark all 5 API-key-free Myanmar TTS engines on this sentence.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(projectDetails.voiceComparisons, key = { it.id }) { entry ->
                VoiceComparisonEntryCard(
                    entry = entry,
                    onUpdateRating = onUpdateRating,
                    onPlayOriginal = { path ->
                        onPlayAudio("${entry.id}_orig", "${entry.engineName} (Original)", path)
                    },
                    onPlayProcessed = { path ->
                        onPlayAudio("${entry.id}_norm", "${entry.engineName} (48kHz Norm)", path)
                    }
                )
            }
        }
    }
}

@Composable
private fun VoiceComparisonEntryCard(
    entry: VoiceComparisonEntryEntity,
    onUpdateRating: (VoiceComparisonEntryEntity) -> Unit,
    onPlayOriginal: (String) -> Unit,
    onPlayProcessed: (String) -> Unit
) {
    val engine = TtsEngineType.fromId(entry.engineId)
    StudioCard(
        highlighted = entry.isFavorite,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_compare_card_${entry.engineId.lowercase()}")
    ) {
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
                    Text(entry.engineName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${entry.voiceId} • ${engine.licenseNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StudioStatusPill(
                        text = if (entry.isSuccess) "Verified" else "Failed",
                        tint = if (entry.isSuccess) StudioSuccess else StudioError
                    )
                    IconButton(onClick = { onUpdateRating(entry.copy(isFavorite = !entry.isFavorite)) }) {
                        Icon(
                            imageVector = if (entry.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorite Voice",
                            tint = if (entry.isFavorite) StudioGold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (entry.isSuccess) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioStatusPill(text = "Dur: ${formatAudioSec(entry.actualDurationMs)}", tint = StudioSuccess)
                    StudioStatusPill(text = "Speed: ${entry.generationSpeedMs} ms", tint = StudioGold)
                }
            }

            Text(
                text = "Network: ${entry.networkDependency}\nMemory: ${entry.memoryUsageNote}\nStatus: ${entry.reliabilityNote}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!entry.isSuccess && !entry.errorDetails.isNullOrBlank()) {
                Text(
                    text = "Error: ${entry.errorDetails}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioError
                )
            }

            if (entry.isSuccess && !entry.localAudioPath.isNullOrBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onPlayOriginal(entry.localAudioPath) }) {
                        Icon(Icons.Filled.PlayArrow, null, tint = StudioGold)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play Original", color = StudioGold)
                    }
                    if (!entry.processedAudioPath.isNullOrBlank()) {
                        TextButton(onClick = { onPlayProcessed(entry.processedAudioPath) }) {
                            Icon(Icons.Filled.PlayArrow, null, tint = StudioSuccess)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play 48kHz Norm", color = StudioSuccess)
                        }
                    }
                }

                RatingBarRow(
                    label = "Naturalness (${entry.naturalnessRating}/5)",
                    rating = entry.naturalnessRating,
                    onSelect = { onUpdateRating(entry.copy(naturalnessRating = it)) }
                )
                RatingBarRow(
                    label = "Burmese Pronunciation (${entry.pronunciationRating}/5)",
                    rating = entry.pronunciationRating,
                    onSelect = { onUpdateRating(entry.copy(pronunciationRating = it)) }
                )
            }
        }
    }
}

@Composable
private fun RatingBarRow(
    label: String,
    rating: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = StudioWarning)
        Row {
            for (star in 1..5) {
                IconButton(onClick = { onSelect(star) }) {
                    Icon(
                        imageVector = if (star <= rating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Rate $star",
                        tint = if (star <= rating) StudioGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
