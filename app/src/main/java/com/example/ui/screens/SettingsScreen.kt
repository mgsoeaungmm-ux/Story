package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.security.ImageProviderSettings
import com.example.data.security.MultiTtsSettings
import com.example.data.security.ProviderPolicySettings
import com.example.domain.model.AiProviderType
import com.example.domain.model.CloudflareModelCatalogItem
import com.example.domain.model.GradioSchemaInfo
import com.example.domain.model.ImageProviderType
import com.example.domain.model.ProviderUsageSnapshot
import com.example.domain.model.TtsEngineType
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.components.StudioTopHeader
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import com.example.ui.viewmodel.KeyValidationStatus

@Composable
fun SettingsScreen(
    strings: StudioStrings,
    currentLanguage: AppLanguage,
    providerConfigs: List<ProviderConfigEntity>,
    configuredProviders: Map<AiProviderType, Boolean>,
    keyValidationMap: Map<AiProviderType, KeyValidationStatus>,
    imageProviderSettings: ImageProviderSettings,
    policySettings: ProviderPolicySettings,
    usageSnapshot: ProviderUsageSnapshot,
    multiTtsSettings: MultiTtsSettings,
    cloudflareCatalog: List<CloudflareModelCatalogItem>,
    isRefreshingCloudflareCatalog: Boolean,
    cloudflareCatalogNote: String?,
    naraSchemaInfo: GradioSchemaInfo?,
    isCheckingNaraSchema: Boolean,
    getMaskedKeyPreview: (AiProviderType) -> String?,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetPrimaryProvider: (AiProviderType) -> Unit,
    onUpdateModel: (AiProviderType, String) -> Unit,
    onSaveApiKey: (AiProviderType, String) -> Boolean,
    onDeleteApiKey: (AiProviderType) -> Unit,
    onTestConnection: (AiProviderType, String?, String) -> Unit,
    onUpdatePolicySettings: (Boolean?, Boolean?, String?, Boolean?) -> Unit,
    onRefreshCloudflareCatalog: () -> Unit,
    onUpdateImageProviderSettings: (
        ImageProviderType?,
        String?,
        String?,
        String?,
        String?
    ) -> Unit,
    onUpdateMultiTtsSettings: (
        TtsEngineType?,
        TtsEngineType?,
        String?,
        String?,
        String?,
        String?,
        String?
    ) -> Unit,
    onInspectNaraSchema: () -> Unit,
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
                title = strings.screenSettings,
                subtitle = strings.studioSubtitle,
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    StudioCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.languageSettingTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AppLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = lang == currentLanguage,
                                        onClick = { onSetLanguage(lang) },
                                        label = { Text(lang.label) },
                                        modifier = Modifier.testTag("lang_chip_${lang.code}"),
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

                item {
                    ProviderPolicyAndUsageCard(
                        strings = strings,
                        policy = policySettings,
                        usage = usageSnapshot,
                        onUpdatePolicy = onUpdatePolicySettings
                    )
                }

                item {
                    Text(
                        text = strings.providerPriorityTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                val orderedConfigs = if (providerConfigs.isNotEmpty()) {
                    providerConfigs.filter { AiProviderType.fromId(it.providerId).isStoryTextProvider }
                } else {
                    listOf(
                        ProviderConfigEntity(
                            providerId = AiProviderType.GROQ.id,
                            displayName = AiProviderType.GROQ.displayName,
                            baseUrl = "https://api.groq.com/openai/v1/",
                            selectedModel = AiProviderType.GROQ.availableModels.first(),
                            isPrimary = true,
                            supportsVisionConditioning = false
                        ),
                        ProviderConfigEntity(
                            providerId = AiProviderType.CLOUDFLARE.id,
                            displayName = AiProviderType.CLOUDFLARE.displayName,
                            baseUrl = "https://api.cloudflare.com/client/v4/",
                            selectedModel = AiProviderType.CLOUDFLARE.availableModels.first(),
                            isPrimary = false,
                            supportsVisionConditioning = false
                        ),
                        ProviderConfigEntity(
                            providerId = AiProviderType.COHERE_TRIAL.id,
                            displayName = AiProviderType.COHERE_TRIAL.displayName,
                            baseUrl = "https://api.cohere.com/v2/",
                            selectedModel = AiProviderType.COHERE_TRIAL.availableModels.first(),
                            isPrimary = false,
                            supportsVisionConditioning = false
                        )
                    )
                }

                orderedConfigs.forEach { config ->
                    val providerType = AiProviderType.fromId(config.providerId)
                    item(key = config.providerId) {
                        StoryProviderVaultCard(
                            strings = strings,
                            providerType = providerType,
                            config = config,
                            policy = policySettings,
                            cloudflareCatalog = cloudflareCatalog,
                            isRefreshingCatalog = isRefreshingCloudflareCatalog,
                            catalogNote = cloudflareCatalogNote,
                            hasStoredKey = configuredProviders[providerType] == true,
                            maskedPreview = getMaskedKeyPreview(providerType),
                            validationStatus = keyValidationMap[providerType],
                            onSetPrimary = { onSetPrimaryProvider(providerType) },
                            onUpdateModel = { model -> onUpdateModel(providerType, model) },
                            onSaveKey = { key -> onSaveApiKey(providerType, key) },
                            onDeleteKey = { onDeleteApiKey(providerType) },
                            onTestConnection = { candidate, model ->
                                onTestConnection(providerType, candidate, model)
                            },
                            onUpdatePolicy = onUpdatePolicySettings,
                            onRefreshCloudflareCatalog = onRefreshCloudflareCatalog
                        )
                    }
                }

                item {
                    Text(
                        text = "Image & 5-Engine Myanmar TTS Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                item {
                    ImageProvidersConfigCard(
                        strings = strings,
                        settings = imageProviderSettings,
                        hasHfToken = configuredProviders[AiProviderType.HUGGING_FACE] == true,
                        hfMasked = getMaskedKeyPreview(AiProviderType.HUGGING_FACE),
                        hfValidation = keyValidationMap[AiProviderType.HUGGING_FACE],
                        hasCustomKey = configuredProviders[AiProviderType.CUSTOM_IMAGE] == true,
                        customMasked = getMaskedKeyPreview(AiProviderType.CUSTOM_IMAGE),
                        onUpdateSettings = onUpdateImageProviderSettings,
                        onSaveApiKey = onSaveApiKey,
                        onDeleteApiKey = onDeleteApiKey,
                        onTestHfConnection = { candidate, model ->
                            onTestConnection(AiProviderType.HUGGING_FACE, candidate, model)
                        }
                    )
                }

                item {
                    MultiTtsSettingsCard(
                        strings = strings,
                        policy = policySettings,
                        imageSettings = imageProviderSettings,
                        ttsSettings = multiTtsSettings,
                        naraSchemaInfo = naraSchemaInfo,
                        isCheckingSchema = isCheckingNaraSchema,
                        onSaveNaraHost = { host ->
                            onUpdateImageProviderSettings(null, null, null, null, host)
                        },
                        onInspectNaraSchema = onInspectNaraSchema,
                        onUpdateMultiTtsSettings = onUpdateMultiTtsSettings
                    )
                }

                item {
                    StudioCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, tint = StudioGold)
                                Text(
                                    text = strings.securityNoteTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StudioGold
                                )
                            }
                            Text(
                                text = strings.securityNoteBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageProvidersConfigCard(
    strings: StudioStrings,
    settings: ImageProviderSettings,
    hasHfToken: Boolean,
    hfMasked: String?,
    hfValidation: KeyValidationStatus?,
    hasCustomKey: Boolean,
    customMasked: String?,
    onUpdateSettings: (ImageProviderType?, String?, String?, String?, String?) -> Unit,
    onSaveApiKey: (AiProviderType, String) -> Boolean,
    onDeleteApiKey: (AiProviderType) -> Unit,
    onTestHfConnection: (String?, String) -> Unit
) {
    var hfTokenInput by remember { mutableStateOf("") }
    var showHfToken by remember { mutableStateOf(false) }
    var customUrlInput by remember(settings.customEndpointUrl) { mutableStateOf(settings.customEndpointUrl) }
    var customModelInput by remember(settings.customModelId) { mutableStateOf(settings.customModelId) }
    var customKeyInput by remember { mutableStateOf("") }

    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Active Image Generation Provider",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageProviderType.entries.forEach { p ->
                    FilterChip(
                        selected = settings.activeProvider == p,
                        onClick = { onUpdateSettings(p, null, null, null, null) },
                        label = { Text(p.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Text(
                text = "Hugging Face Inference Model",
                style = MaterialTheme.typography.labelMedium,
                color = StudioGold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProviderType.HUGGING_FACE.availableModels.forEach { model ->
                    FilterChip(
                        selected = settings.hfModelId == model,
                        onClick = { onUpdateSettings(null, model, null, null, null) },
                        label = { Text(model.substringAfterLast("/")) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioStatusPill(
                    text = if (hasHfToken) "HF Token Ready" else "HF Token Missing",
                    tint = if (hasHfToken) StudioSuccess else StudioWarning
                )
                if (!hfMasked.isNullOrBlank()) {
                    Text(hfMasked, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            OutlinedTextField(
                value = hfTokenInput,
                onValueChange = { hfTokenInput = it },
                label = { Text("Hugging Face Token (hf_...)") },
                leadingIcon = { Icon(Icons.Filled.Key, null, tint = StudioGold) },
                trailingIcon = {
                    IconButton(onClick = { showHfToken = !showHfToken }) {
                        Icon(if (showHfToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null)
                    }
                },
                visualTransformation = if (showHfToken) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hf_token_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioGoldButton(
                    text = strings.saveKey,
                    enabled = hfTokenInput.isNotBlank(),
                    onClick = {
                        if (onSaveApiKey(AiProviderType.HUGGING_FACE, hfTokenInput)) {
                            hfTokenInput = ""
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                StudioOutlinedGoldButton(
                    text = strings.testConnection,
                    enabled = (hfTokenInput.isNotBlank() || hasHfToken) && hfValidation?.isTesting != true,
                    onClick = {
                        onTestHfConnection(hfTokenInput.takeIf { it.isNotBlank() }, settings.hfModelId)
                    },
                    modifier = Modifier.weight(1f)
                )
                if (hasHfToken) {
                    IconButton(onClick = { onDeleteApiKey(AiProviderType.HUGGING_FACE) }) {
                        Icon(Icons.Filled.Delete, contentDescription = strings.deleteKey, tint = StudioError)
                    }
                }
            }

            if (hfValidation != null && !hfValidation.message.isNullOrBlank()) {
                Text(
                    text = hfValidation.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hfValidation.isSuccess) StudioSuccess else StudioError
                )
            }

            Text(
                text = "Custom Image Provider (Optional)",
                style = MaterialTheme.typography.labelMedium,
                color = StudioGold
            )
            OutlinedTextField(
                value = customUrlInput,
                onValueChange = { customUrlInput = it },
                label = { Text("Custom Endpoint URL (https://...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = customModelInput,
                onValueChange = { customModelInput = it },
                label = { Text("Custom Model ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = customKeyInput,
                onValueChange = { customKeyInput = it },
                label = { Text("Custom Bearer Key (${customMasked ?: "None"})") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioOutlinedGoldButton(
                    text = "Save Custom Endpoint",
                    onClick = {
                        onUpdateSettings(null, null, customUrlInput, customModelInput, null)
                        if (customKeyInput.isNotBlank()) {
                            onSaveApiKey(AiProviderType.CUSTOM_IMAGE, customKeyInput)
                            customKeyInput = ""
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                if (hasCustomKey) {
                    IconButton(onClick = { onDeleteApiKey(AiProviderType.CUSTOM_IMAGE) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete Custom Key", tint = StudioError)
                    }
                }
            }
        }
    }
}
