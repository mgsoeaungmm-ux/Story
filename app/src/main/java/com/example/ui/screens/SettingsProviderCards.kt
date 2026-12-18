package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.example.domain.model.ProviderUsageSnapshot
import com.example.domain.model.TtsEngineType
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioGoldButton
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import com.example.ui.viewmodel.KeyValidationStatus

@Composable
fun ProviderPolicyAndUsageCard(
    strings: StudioStrings,
    policy: ProviderPolicySettings,
    usage: ProviderUsageSnapshot,
    onUpdatePolicy: (Boolean?, Boolean?, String?, Boolean?) -> Unit
) {
    StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.usageMonitorTitle,
                style = MaterialTheme.typography.titleMedium,
                color = StudioGold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(strings.freeOnlyModeTitle, style = MaterialTheme.typography.titleSmall)
                    Text(
                        strings.freeOnlyModeDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = policy.freeOnlyMode,
                    onCheckedChange = { onUpdatePolicy(it, null, null, null) },
                    modifier = Modifier.testTag("switch_free_only_mode")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(strings.commercialModeTitle, style = MaterialTheme.typography.titleSmall)
                    Text(
                        strings.commercialModeDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = policy.commercialUseMode,
                    onCheckedChange = { onUpdatePolicy(null, it, null, null) },
                    modifier = Modifier.testTag("switch_commercial_mode")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioStatusPill(
                    text = "Groq Today: ${usage.groqCallsToday}",
                    tint = StudioGold
                )
                StudioStatusPill(
                    text = "CF Today: ${usage.cloudflareCallsToday} • 10k Neurons/d",
                    tint = StudioSuccess
                )
                StudioStatusPill(
                    text = "Cohere: ${usage.cohereCallsThisMonth}/1000 mo • ${usage.cohereCallsLastMinute}/20 RPM",
                    tint = if (policy.commercialUseMode) StudioError else StudioWarning
                )
            }
        }
    }
}

@Composable
fun StoryProviderVaultCard(
    strings: StudioStrings,
    providerType: AiProviderType,
    config: ProviderConfigEntity,
    policy: ProviderPolicySettings,
    cloudflareCatalog: List<CloudflareModelCatalogItem>,
    isRefreshingCatalog: Boolean,
    catalogNote: String?,
    hasStoredKey: Boolean,
    maskedPreview: String?,
    validationStatus: KeyValidationStatus?,
    onSetPrimary: () -> Unit,
    onUpdateModel: (String) -> Unit,
    onSaveKey: (String) -> Boolean,
    onDeleteKey: () -> Unit,
    onTestConnection: (String?, String) -> Unit,
    onUpdatePolicy: (Boolean?, Boolean?, String?, Boolean?) -> Unit,
    onRefreshCloudflareCatalog: () -> Unit
) {
    var keyInput by remember(providerType) { mutableStateOf("") }
    var showKeyText by remember(providerType) { mutableStateOf(false) }
    var cfAccountInput by remember(policy.cloudflareAccountId) {
        mutableStateOf(policy.cloudflareAccountId)
    }

    val isCohereBlocked = providerType == AiProviderType.COHERE_TRIAL && policy.commercialUseMode

    StudioCard(
        highlighted = config.isPrimary && !isCohereBlocked,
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
                        text = providerType.usagePolicyNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioStatusPill(
                    text = when {
                        isCohereBlocked -> "Blocked (Commercial)"
                        config.isPrimary -> strings.primaryProviderBadge
                        providerType.isTestingOnly -> "Testing Only"
                        else -> strings.secondaryProviderBadge
                    },
                    tint = when {
                        isCohereBlocked -> StudioError
                        config.isPrimary -> StudioGold
                        else -> StudioWarning
                    }
                )
            }

            if (providerType == AiProviderType.COHERE_TRIAL) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = StudioWarning, modifier = Modifier.size(18.dp))
                    Text(
                        text = if (isCohereBlocked) {
                            strings.cohereBlockedCommercial
                        } else {
                            "Testing Only — Do NOT use Cohere Trial API for production or commercial projects (20 RPM / 1,000 calls/month cap)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCohereBlocked) StudioError else StudioWarning
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.cohereTestingToggleLabel,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = policy.cohereTestingEnabled && !policy.commercialUseMode,
                        enabled = !policy.commercialUseMode,
                        onCheckedChange = { onUpdatePolicy(null, null, null, it) },
                        modifier = Modifier.testTag("switch_cohere_testing")
                    )
                }
            }

            if (!config.isPrimary && !providerType.isTestingOnly) {
                StudioOutlinedGoldButton(
                    text = strings.setAsPrimary,
                    onClick = onSetPrimary,
                    modifier = Modifier.testTag("set_primary_${providerType.id.lowercase()}")
                )
            }

            if (providerType == AiProviderType.CLOUDFLARE) {
                OutlinedTextField(
                    value = cfAccountInput,
                    onValueChange = { cfAccountInput = it },
                    label = { Text(strings.cloudflareAccountIdLabel) },
                    placeholder = { Text("32-char Cloudflare Account ID") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloudflare_account_id_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioOutlinedGoldButton(
                        text = "Save Account ID",
                        enabled = cfAccountInput.isNotBlank(),
                        onClick = { onUpdatePolicy(null, null, cfAccountInput, null) },
                        modifier = Modifier.weight(1f).testTag("save_cf_account_btn")
                    )
                    StudioOutlinedGoldButton(
                        text = if (isRefreshingCatalog) "Checking..." else strings.refreshFreeModelsBtn,
                        enabled = !isRefreshingCatalog,
                        icon = Icons.Filled.Refresh,
                        onClick = {
                            if (cfAccountInput.isNotBlank()) {
                                onUpdatePolicy(null, null, cfAccountInput, null)
                            }
                            onRefreshCloudflareCatalog()
                        },
                        modifier = Modifier.weight(1f).testTag("refresh_cf_models_btn")
                    )
                }
                if (!catalogNote.isNullOrBlank()) {
                    Text(
                        text = catalogNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioGold
                    )
                }
                Text(
                    text = "Dynamic Workers AI Models (Free Plan Check)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cloudflareCatalog.forEach { item ->
                        val canSelect = !item.isDeprecatedRemoved && (!policy.freeOnlyMode || item.isFreePlanAvailable)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = config.selectedModel == item.modelId,
                                enabled = canSelect,
                                onClick = { onUpdateModel(item.modelId) },
                                label = {
                                    Text(
                                        if (item.isDeprecatedRemoved) {
                                            "${item.displayName} (Deprecated / Removed)"
                                        } else {
                                            item.displayName
                                        }
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                            Text(
                                text = if (item.isDeprecatedRemoved) "HTTP 410" else if (item.isFreePlanAvailable) "Free Plan" else "Paid",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    item.isDeprecatedRemoved -> StudioError
                                    item.isFreePlanAvailable -> StudioSuccess
                                    else -> StudioWarning
                                }
                            )
                        }
                    }
                }
            } else {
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
                        if (onSaveKey(keyInput)) keyInput = ""
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_key_btn_${providerType.id.lowercase()}")
                )
                StudioOutlinedGoldButton(
                    text = strings.testConnection,
                    enabled = (keyInput.isNotBlank() || hasStoredKey) &&
                        validationStatus?.isTesting != true && !isCohereBlocked,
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
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StudioSuccess, modifier = Modifier.size(16.dp))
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

@Composable
fun MultiTtsSettingsCard(
    strings: StudioStrings,
    policy: ProviderPolicySettings,
    imageSettings: ImageProviderSettings,
    ttsSettings: MultiTtsSettings,
    naraSchemaInfo: GradioSchemaInfo?,
    isCheckingSchema: Boolean,
    onSaveNaraHost: (String) -> Unit,
    onInspectNaraSchema: () -> Unit,
    onUpdateMultiTtsSettings: (
        TtsEngineType?,
        TtsEngineType?,
        String?,
        String?,
        String?,
        String?,
        String?
    ) -> Unit
) {
    var naraHostInput by remember(imageSettings.naraSpaceHost) { mutableStateOf(imageSettings.naraSpaceHost) }
    var edgeBridgeInput by remember(ttsSettings.edgeBridgeUrl) { mutableStateOf(ttsSettings.edgeBridgeUrl) }
    var myanmarLocalUrlInput by remember(ttsSettings.myanmarTtsServerUrl) { mutableStateOf(ttsSettings.myanmarTtsServerUrl) }
    var f5UrlInput by remember(ttsSettings.f5MyanmarServerUrl) { mutableStateOf(ttsSettings.f5MyanmarServerUrl) }

    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = StudioGold)
                Text(strings.multiTtsTitle, style = MaterialTheme.typography.titleMedium, color = StudioGold)
            }

            Text(strings.defaultTtsEngineLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TtsEngineType.entries.forEach { engine ->
                    val blocked = engine == TtsEngineType.F5_MYANMAR_TTS && policy.commercialUseMode
                    FilterChip(
                        selected = ttsSettings.defaultEngine == engine,
                        enabled = !blocked,
                        onClick = { onUpdateMultiTtsSettings(engine, null, null, null, null, null, null) },
                        label = { Text(if (blocked) "${engine.shortName} (NC Blocked)" else engine.shortName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Text(strings.backupTtsEngineLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TtsEngineType.entries.forEach { engine ->
                    val blocked = (engine == TtsEngineType.F5_MYANMAR_TTS && policy.commercialUseMode) ||
                        engine == ttsSettings.defaultEngine
                    FilterChip(
                        selected = ttsSettings.backupEngine == engine,
                        enabled = !blocked,
                        onClick = { onUpdateMultiTtsSettings(null, engine, null, null, null, null, null) },
                        label = { Text(engine.shortName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            OutlinedTextField(
                value = naraHostInput,
                onValueChange = { naraHostInput = it },
                label = { Text("Nara Mini V1 Space Host") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = edgeBridgeInput,
                onValueChange = { edgeBridgeInput = it },
                label = { Text("Edge TTS Optional Bridge URL (blank = Direct WSS)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = myanmarLocalUrlInput,
                onValueChange = { myanmarLocalUrlInput = it },
                label = { Text("freococo/MyanmarTTS Local Python Runtime URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = f5UrlInput,
                onValueChange = { f5UrlInput = it },
                label = { Text("F5-Myanmar-TTS Space or Local Runtime URL (CC BY-NC 4.0)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioOutlinedGoldButton(
                    text = "Save TTS URLs",
                    icon = Icons.Filled.CloudSync,
                    onClick = {
                        onSaveNaraHost(naraHostInput)
                        onUpdateMultiTtsSettings(null, null, edgeBridgeInput, myanmarLocalUrlInput, f5UrlInput, null, null)
                    },
                    modifier = Modifier.weight(1f)
                )
                StudioGoldButton(
                    text = if (isCheckingSchema) "Checking..." else "Check Nara Schema",
                    enabled = !isCheckingSchema,
                    onClick = {
                        onSaveNaraHost(naraHostInput)
                        onInspectNaraSchema()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (naraSchemaInfo != null) {
                StudioStatusPill(
                    text = if (naraSchemaInfo.isReachable) "Nara: ${naraSchemaInfo.endpointName}" else "Nara Offline",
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
