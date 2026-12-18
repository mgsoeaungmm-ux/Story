package com.example.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AiProviderType
import com.example.domain.model.ImageProviderType
import com.example.ui.strings.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

private val Context.studioPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ai_story_studio_prefs"
)

data class ImageProviderSettings(
    val activeProvider: ImageProviderType = ImageProviderType.HUGGING_FACE,
    val hfModelId: String = "black-forest-labs/FLUX.1-schnell",
    val customEndpointUrl: String = "",
    val customModelId: String = "",
    val naraSpaceHost: String = "https://hugging-apps-nara-mini-v1-tts.hf.space"
)

class EncryptedApiKeyStore(
    private val context: Context,
    private val cryptoManager: KeystoreCryptoManager
) {
    private val prefs = context.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
    private val uiLanguageKey = stringPreferencesKey("ui_language")
    private val activeImageProviderKey = stringPreferencesKey("active_image_provider")
    private val hfImageModelKey = stringPreferencesKey("hf_image_model")
    private val customImageUrlKey = stringPreferencesKey("custom_image_url")
    private val customImageModelKey = stringPreferencesKey("custom_image_model")
    private val naraSpaceHostKey = stringPreferencesKey("nara_space_host")

    private val _configuredProviders = MutableStateFlow(computeConfiguredMap())
    val configuredProviders: StateFlow<Map<AiProviderType, Boolean>> =
        _configuredProviders.asStateFlow()

    val uiLanguage: Flow<AppLanguage> = context.studioPrefsDataStore.data.map { data ->
        AppLanguage.fromCode(data[uiLanguageKey] ?: AppLanguage.MY.code)
    }

    val imageProviderSettings: Flow<ImageProviderSettings> = context.studioPrefsDataStore.data.map { data ->
        ImageProviderSettings(
            activeProvider = ImageProviderType.fromId(
                data[activeImageProviderKey] ?: ImageProviderType.HUGGING_FACE.id
            ),
            hfModelId = data[hfImageModelKey] ?: "black-forest-labs/FLUX.1-schnell",
            customEndpointUrl = data[customImageUrlKey] ?: "",
            customModelId = data[customImageModelKey] ?: "",
            naraSpaceHost = data[naraSpaceHostKey] ?: "https://hugging-apps-nara-mini-v1-tts.hf.space"
        )
    }

    suspend fun setUiLanguage(language: AppLanguage) {
        context.studioPrefsDataStore.edit { data ->
            data[uiLanguageKey] = language.code
        }
    }

    suspend fun updateImageProviderSettings(
        activeProvider: ImageProviderType? = null,
        hfModelId: String? = null,
        customEndpointUrl: String? = null,
        customModelId: String? = null,
        naraSpaceHost: String? = null
    ) {
        context.studioPrefsDataStore.edit { data ->
            activeProvider?.let { data[activeImageProviderKey] = it.id }
            hfModelId?.let { data[hfImageModelKey] = it.trim() }
            customEndpointUrl?.let { data[customImageUrlKey] = it.trim() }
            customModelId?.let { data[customImageModelKey] = it.trim() }
            naraSpaceHost?.let { data[naraSpaceHostKey] = it.trim().trimEnd('/') }
        }
    }

    fun saveApiKey(provider: AiProviderType, rawKey: String): Boolean {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return false
        val encrypted = cryptoManager.encrypt(trimmed) ?: return false
        prefs.edit().putString(keyPrefName(provider), encrypted).apply()
        _configuredProviders.value = computeConfiguredMap()
        return true
    }

    fun getApiKey(provider: AiProviderType): String? {
        val encrypted = prefs.getString(keyPrefName(provider), null) ?: return null
        return cryptoManager.decrypt(encrypted)?.takeIf { it.isNotBlank() }
    }

    fun deleteApiKey(provider: AiProviderType) {
        prefs.edit().remove(keyPrefName(provider)).apply()
        _configuredProviders.value = computeConfiguredMap()
    }

    fun hasApiKey(provider: AiProviderType): Boolean = !getApiKey(provider).isNullOrBlank()

    fun getMaskedKeyPreview(provider: AiProviderType): String? {
        val raw = getApiKey(provider) ?: return null
        return when {
            raw.length <= 8 -> "••••••••"
            else -> "${raw.take(4)}••••••••${raw.takeLast(4)}"
        }
    }

    private fun computeConfiguredMap(): Map<AiProviderType, Boolean> =
        AiProviderType.entries.associateWith { hasApiKey(it) }

    private fun keyPrefName(provider: AiProviderType): String = "enc_key_${provider.id}"

    companion object {
        private const val PREFS_FILE_NAME = "studio_encrypted_key_vault"
    }
}
