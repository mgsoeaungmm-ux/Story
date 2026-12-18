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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.domain.model.AiProviderType
import com.example.domain.model.GradioSchemaInfo
import com.example.domain.model.ImageProviderType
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
    naraSchemaInfo: GradioSchemaInfo?,
    isCheckingNaraSchema: Boolean,
    getMaskedKeyPreview: (AiProviderType) -> String?,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetPrimaryProvider: (AiProviderType) -> Unit,
    onUpdateModel: (AiProviderType, String) -> Unit,
    onSaveApiKey: (AiProviderType, String) -> Boolean,
    onDeleteApiKey: (AiProviderType) -> Unit,
    onTestConnection: (AiProviderType, String?, String) -> Unit,
    onUpdateImageProviderSettings: (
        ImageProviderType?,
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
                    Text(
                        text = strings.providerPriorityTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                val orderedConfigs = if (providerConfigs.isNotEmpty()) {
                    providerConfigs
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
                            providerId = AiProviderType.GEMINI.id,
                            displayName = AiProviderType.GEMINI.displayName,
                            baseUrl = "https://generativelanguage.googleapis.com/",
                            selectedModel = AiProviderType.GEMINI.availableModels.first(),
                            isPrimary = false,
                            supportsVisionConditioning = true
                        )
                    )
                }

                orderedConfigs.forEach { config ->
                    val providerType = AiProviderType.fromId(config.providerId)
                    item(key = config.providerId) {
                        ProviderKeyVaultCard(
                            strings = strings,
                            providerType = providerType,
                            config = config,
                            hasStoredKey = configuredProviders[providerType] == true,
                            maskedPreview = getMaskedKeyPreview(providerType),
                            validationStatus = keyValidationMap[providerType],
                            onSetPrimary = { onSetPrimaryProvider(providerType) },
                            onUpdateModel = { model -> onUpdateModel(providerType, model) },
                            onSaveKey = { key -> onSaveApiKey(providerType, key) },
                            onDeleteKey = { onDeleteApiKey(providerType) },
                            onTestConnection = { candidate, model ->
                                onTestConnection(providerType, candidate, model)
                            }
                        )
                    }
                }

                // Part 2: Image Generation Providers & Hugging Face Token
                item {
                    Text(
                        text = "Image & Myanmar TTS Providers (Part 2)",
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

                // Part 2: Nara Mini V1 TTS Space Host & Schema Check
                item {
                    NaraTtsSettingsCard(
                        settings = imageProviderSettings,
                        naraSchemaInfo = naraSchemaInfo,
                        isChecking = isCheckingNaraSchema,
                        onSaveHost = { host ->
                            onUpdateImageProviderSettings(null, null, null, null, host)
                        },
                        onInspectSchema = onInspectNaraSchema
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

@Composable
private fun NaraTtsSettingsCard(
    settings: ImageProviderSettings,
    naraSchemaInfo: GradioSchemaInfo?,
    isChecking: Boolean,
    onSaveHost: (String) -> Unit,
    onInspectSchema: () -> Unit
) {
    var hostInput by remember(settings.naraSpaceHost) { mutableStateOf(settings.naraSpaceHost) }
    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.RecordVoiceOver, null, tint = StudioGold)
                Text(
                    text = "Nara Mini V1 — Myanmar TTS Space",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            OutlinedTextField(
                value = hostInput,
                onValueChange = { hostInput = it },
                label = { Text("Space Host URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioOutlinedGoldButton(
                    text = "Save Host",
                    onClick = { onSaveHost(hostInput) },
                    modifier = Modifier.weight(1f)
                )
                StudioGoldButton(
                    text = if (isChecking) "Checking..." else "Check Schema",
                    enabled = !isChecking,
                    onClick = {
                        onSaveHost(hostInput)
                        onInspectSchema()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (naraSchemaInfo != null) {
                StudioStatusPill(
                    text = if (naraSchemaInfo.isReachable) "Endpoint: ${naraSchemaInfo.endpointName}" else "Unavailable",
                    tint = if (naraSchemaInfo.isReachable) StudioSuccess else StudioError
                )
                Text(
                    text = naraSchemaInfo.diagnosticMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ProviderKeyVaultCard(
    strings: StudioStrings,
    providerType: AiProviderType,
    config: ProviderConfigEntity,
    hasStoredKey: Boolean,
    maskedPreview: String?,
    validationStatus: KeyValidationStatus?,
    onSetPrimary: () -> Unit,
    onUpdateModel: (String) -> Unit,
    onSaveKey: (String) -> Boolean,
    onDeleteKey: () -> Unit,
    onTestConnection: (String?, String) -> Unit
) {
    var keyInput by remember(providerType) { mutableStateOf("") }
    var showKeyText by remember(providerType) { mutableStateOf(false) }

    StudioCard(
        highlighted = config.isPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("provider_card_${providerType.id.lowercase()}")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = providerType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (providerType.supportsImageConditioning) {
                            "Supports Text + Reference Image Conditioning"
                        } else {
                            "Fast Text Story Engine (No Image Conditioning)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioStatusPill(
                    text = if (config.isPrimary) strings.primaryProviderBadge else strings.secondaryProviderBadge,
                    tint = if (config.isPrimary) StudioGold else StudioWarning
                )
            }

            if (!config.isPrimary) {
                StudioOutlinedGoldButton(
                    text = strings.setAsPrimary,
                    onClick = onSetPrimary,
                    modifier = Modifier.testTag("set_primary_${providerType.id.lowercase()}")
                )
            }

            Text(
                text = strings.modelLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                providerType.availableModels.forEach { model ->
                    FilterChip(
                        selected = config.selectedModel == model,
                        onClick = { onUpdateModel(model) },
                        label = { Text(model) },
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
                    text = if (hasStoredKey) strings.keyConfigured else strings.keyMissing,
                    tint = if (hasStoredKey) StudioSuccess else StudioError
                )
                if (hasStoredKey && !maskedPreview.isNullOrBlank()) {
                    Text(
                        text = "${strings.keyStoredMasked}: $maskedPreview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text(strings.apiKeyLabel) },
                placeholder = { Text(strings.enterApiKeyHint) },
                leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, tint = StudioGold) },
                trailingIcon = {
                    IconButton(onClick = { showKeyText = !showKeyText }) {
                        Icon(
                            imageVector = if (showKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                },
                visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_key_input_${providerType.id.lowercase()}")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioGoldButton(
                    text = strings.saveKey,
                    enabled = keyInput.isNotBlank(),
                    onClick = {
                        if (onSaveKey(keyInput)) {
                            keyInput = ""
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_key_btn_${providerType.id.lowercase()}")
                )
                StudioOutlinedGoldButton(
                    text = strings.testConnection,
                    enabled = (keyInput.isNotBlank() || hasStoredKey) && validationStatus?.isTesting != true,
                    onClick = {
                        onTestConnection(keyInput.takeIf { it.isNotBlank() }, config.selectedModel)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_key_btn_${providerType.id.lowercase()}")
                )
                if (hasStoredKey) {
                    IconButton(
                        onClick = onDeleteKey,
                        modifier = Modifier.testTag("delete_key_btn_${providerType.id.lowercase()}")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = strings.deleteKey, tint = StudioError)
                    }
                }
            }

            if (validationStatus != null) {
                if (validationStatus.isTesting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = StudioGold)
                        Text("Testing connection...", style = MaterialTheme.typography.bodySmall, color = StudioGold)
                    }
                } else if (!validationStatus.message.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (validationStatus.isSuccess) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = StudioSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = validationStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (validationStatus.isSuccess) StudioSuccess else StudioError
                        )
                    }
                }
            }
        }
    }
}
