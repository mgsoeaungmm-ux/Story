package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.security.ProviderPolicySettings
import com.example.domain.model.AiProviderType
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.components.StudioTopHeader
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.viewmodel.GenerationUiState

@Composable
fun CreateStoryScreen(
    strings: StudioStrings,
    existingProjectId: String?,
    providerConfigs: List<ProviderConfigEntity>,
    configuredProviders: Map<AiProviderType, Boolean>,
    policySettings: ProviderPolicySettings = ProviderPolicySettings(),
    generationState: GenerationUiState,
    onGenerateStory: (
        projectId: String?,
        title: String,
        idea: String,
        genre: String,
        language: String,
        durationSeconds: Int,
        style: String,
        tone: String,
        audience: String,
        explicitProviderId: String?
    ) -> Unit,
    onStoryGenerated: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    var projectTitle by remember { mutableStateOf("") }
    var storyIdea by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("Drama") }
    var selectedStoryLang by remember { mutableStateOf("မြန်မာ (Burmese)") }
    var selectedDurationPreset by remember { mutableIntStateOf(60) }
    var isCustomDuration by remember { mutableStateOf(false) }
    var customDurationText by remember { mutableStateOf("150") }
    var selectedStyle by remember { mutableStateOf("Cinematic Realistic") }
    var selectedTone by remember { mutableStateOf("Emotional") }
    var selectedAudience by remember { mutableStateOf("General") }
    var selectedProviderId by remember { mutableStateOf<String?>(null) }

    val genres = listOf("Drama", "Sci-Fi", "Mystery", "Romance", "Fantasy", "Horror", "Historical", "Action")
    val storyLanguages = listOf("မြန်မာ (Burmese)", "English", "Bilingual (MY + EN)")
    val durations = listOf(30, 60, 90, 120)
    val styles = listOf("Cinematic Realistic", "Film Noir", "3D Stylized", "Anime Cinema", "Warm Vintage")
    val tones = listOf("Emotional", "Epic", "Suspenseful", "Inspiring", "Dark & Moody")
    val audiences = listOf("General", "Young Adult", "Family", "Film Festival")

    LaunchedEffect(generationState) {
        if (generationState is GenerationUiState.Success) {
            onStoryGenerated(generationState.projectId)
        }
    }

    val storyConfigs = remember(providerConfigs) {
        providerConfigs.filter { AiProviderType.fromId(it.providerId).isStoryTextProvider }
    }
    val hasAnyKey = configuredProviders[AiProviderType.GROQ] == true ||
        (configuredProviders[AiProviderType.CLOUDFLARE] == true && policySettings.cloudflareAccountId.isNotBlank()) ||
        (configuredProviders[AiProviderType.COHERE_TRIAL] == true && !policySettings.commercialUseMode)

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
                title = strings.screenCreate,
                subtitle = strings.studioSubtitle,
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!hasAnyKey) {
                    StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.apiKeyRequiredBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            StudioOutlinedGoldButton(
                                text = strings.configureApiKeys,
                                onClick = onOpenSettings,
                                icon = Icons.Filled.Key,
                                modifier = Modifier.testTag("create_story_open_settings_btn")
                            )
                        }
                    }
                }

                if (generationState is GenerationUiState.Error) {
                    StudioCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioStatusPill(text = "ERROR", tint = StudioError)
                            Text(
                                text = generationState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StudioError
                            )
                            if (generationState.missingKey) {
                                StudioOutlinedGoldButton(
                                    text = strings.configureApiKeys,
                                    onClick = onOpenSettings,
                                    icon = Icons.Filled.Key
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = projectTitle,
                    onValueChange = { projectTitle = it },
                    label = { Text(strings.projectTitleLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_story_title_input")
                )

                OutlinedTextField(
                    value = storyIdea,
                    onValueChange = { storyIdea = it },
                    label = { Text(strings.storyIdeaLabel) },
                    placeholder = { Text(strings.storyIdeaHint) },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_story_idea_input")
                )

                ChipSelectorSection(
                    title = strings.genreLabel,
                    options = genres,
                    selected = selectedGenre,
                    onSelect = { selectedGenre = it }
                )

                ChipSelectorSection(
                    title = strings.storyLanguageLabel,
                    options = storyLanguages,
                    selected = selectedStoryLang,
                    onSelect = { selectedStoryLang = it }
                )

                // Duration Selector (30, 60, 90, 120, Custom)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.durationLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        durations.forEach { sec ->
                            val selected = !isCustomDuration && selectedDurationPreset == sec
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    isCustomDuration = false
                                    selectedDurationPreset = sec
                                },
                                label = { Text("$sec ${strings.secondsUnit}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                        FilterChip(
                            selected = isCustomDuration,
                            onClick = { isCustomDuration = true },
                            label = { Text("Custom") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                    AnimatedVisibility(visible = isCustomDuration) {
                        OutlinedTextField(
                            value = customDurationText,
                            onValueChange = { input ->
                                customDurationText = input.filter { it.isDigit() }.take(4)
                            },
                            label = { Text(strings.customDurationLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                ChipSelectorSection(
                    title = strings.styleLabel,
                    options = styles,
                    selected = selectedStyle,
                    onSelect = { selectedStyle = it }
                )

                ChipSelectorSection(
                    title = strings.toneLabel,
                    options = tones,
                    selected = selectedTone,
                    onSelect = { selectedTone = it }
                )

                ChipSelectorSection(
                    title = strings.audienceLabel,
                    options = audiences,
                    selected = selectedAudience,
                    onSelect = { selectedAudience = it }
                )

                // Provider Selection
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.activeProviderLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedProviderId == null,
                            onClick = { selectedProviderId = null },
                            label = { Text("Auto (${storyConfigs.firstOrNull { it.isPrimary }?.displayName ?: "Groq Primary"})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        storyConfigs.forEach { cfg ->
                            val type = AiProviderType.fromId(cfg.providerId)
                            val blockedByCommercial = type == AiProviderType.COHERE_TRIAL && policySettings.commercialUseMode
                            val ready = when (type) {
                                AiProviderType.CLOUDFLARE -> configuredProviders[type] == true && policySettings.cloudflareAccountId.isNotBlank()
                                AiProviderType.COHERE_TRIAL -> configuredProviders[type] == true && !blockedByCommercial
                                else -> configuredProviders[type] == true
                            }
                            val statusTag = when {
                                blockedByCommercial -> "Blocked: Commercial"
                                ready -> "Ready"
                                type == AiProviderType.CLOUDFLARE && configuredProviders[type] == true -> "Needs Account ID"
                                else -> "No Key"
                            }
                            FilterChip(
                                selected = selectedProviderId == cfg.providerId,
                                enabled = !blockedByCommercial,
                                onClick = { selectedProviderId = cfg.providerId },
                                label = { Text("${type.displayName} ($statusTag)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                if (generationState is GenerationUiState.Generating) {
                    StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(color = StudioGold)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.generatingStoryTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StudioGold
                                )
                                Text(
                                    text = strings.generatingStoryDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StudioStatusPill(text = "${generationState.progress}%", tint = StudioSuccess)
                        }
                    }
                }

                val finalDuration = if (isCustomDuration) {
                    customDurationText.toIntOrNull()?.coerceIn(15, 1800) ?: 60
                } else {
                    selectedDurationPreset
                }

                StudioGoldButton(
                    text = strings.generateWithAi,
                    enabled = storyIdea.isNotBlank() && generationState !is GenerationUiState.Generating,
                    icon = Icons.Filled.AutoAwesome,
                    onClick = {
                        onGenerateStory(
                            existingProjectId,
                            projectTitle,
                            storyIdea,
                            selectedGenre,
                            selectedStoryLang,
                            finalDuration,
                            selectedStyle,
                            selectedTone,
                            selectedAudience,
                            selectedProviderId
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_story_submit_btn")
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ChipSelectorSection(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { opt ->
                FilterChip(
                    selected = opt == selected,
                    onClick = { onSelect(opt) },
                    label = { Text(opt) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }
}
