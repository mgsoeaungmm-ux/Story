package com.example.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AiProviderType
import com.example.domain.model.ImageProviderType
import com.example.domain.model.ProviderUsageSnapshot
import com.example.domain.model.TtsEngineType
import com.example.ui.strings.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneOffset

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

data class ProviderPolicySettings(
    val freeOnlyMode: Boolean = true,
    val commercialUseMode: Boolean = false,
    val cloudflareAccountId: String = "",
    val cohereTestingEnabled: Boolean = false
)

data class MultiTtsSettings(
    val defaultEngine: TtsEngineType = TtsEngineType.NARA_MINI_V1,
    val backupEngine: TtsEngineType = TtsEngineType.EDGE_TTS,
    val edgeBridgeUrl: String = "",
    val myanmarTtsServerUrl: String = "http://127.0.0.1:8001",
    val f5MyanmarServerUrl: String = "https://freococo-f5-myanmar-tts-demo.hf.space",
    val f5ReferenceAudioPath: String = "",
    val f5ReferenceTranscript: String = ""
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

    // Provider Policy & Cloudflare Account ID
    private val freeOnlyModeKey = booleanPreferencesKey("free_only_mode")
    private val commercialUseModeKey = booleanPreferencesKey("commercial_use_mode")
    private val cloudflareAccountIdKey = stringPreferencesKey("cloudflare_account_id")
    private val cohereTestingEnabledKey = booleanPreferencesKey("cohere_testing_enabled")

    // Usage Limit Tracking
    private val usageDayKey = stringPreferencesKey("usage_day_utc")
    private val groqCallsTodayKey = intPreferencesKey("usage_groq_today")
    private val cloudflareCallsTodayKey = intPreferencesKey("usage_cf_today")
    private val cohereMonthKey = stringPreferencesKey("usage_cohere_month")
    private val cohereCallsMonthKey = intPreferencesKey("usage_cohere_month_calls")
    private val cohereRecentTimestamps = ArrayDeque<Long>()

    // Multi-Myanmar TTS Settings
    private val defaultTtsEngineKey = stringPreferencesKey("default_tts_engine")
    private val backupTtsEngineKey = stringPreferencesKey("backup_tts_engine")
    private val edgeBridgeUrlKey = stringPreferencesKey("edge_tts_bridge_url")
    private val myanmarTtsServerUrlKey = stringPreferencesKey("myanmar_tts_server_url")
    private val f5MyanmarServerUrlKey = stringPreferencesKey("f5_myanmar_server_url")
    private val f5RefAudioPathKey = stringPreferencesKey("f5_ref_audio_path")
    private val f5RefTranscriptKey = stringPreferencesKey("f5_ref_transcript")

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

    val providerPolicySettings: Flow<ProviderPolicySettings> = context.studioPrefsDataStore.data.map { data ->
        ProviderPolicySettings(
            freeOnlyMode = data[freeOnlyModeKey] ?: true,
            commercialUseMode = data[commercialUseModeKey] ?: false,
            cloudflareAccountId = data[cloudflareAccountIdKey] ?: "",
            cohereTestingEnabled = data[cohereTestingEnabledKey] ?: false
        )
    }

    val usageSnapshot: Flow<ProviderUsageSnapshot> = context.studioPrefsDataStore.data.map { data ->
        val today = currentUtcDay()
        val month = currentUtcMonth()
        val sameDay = data[usageDayKey] == today
        val sameMonth = data[cohereMonthKey] == month
        ProviderUsageSnapshot(
            groqCallsToday = if (sameDay) (data[groqCallsTodayKey] ?: 0) else 0,
            cloudflareCallsToday = if (sameDay) (data[cloudflareCallsTodayKey] ?: 0) else 0,
            cohereCallsThisMonth = if (sameMonth) (data[cohereCallsMonthKey] ?: 0) else 0,
            cohereCallsLastMinute = countCohereRecentMinute(),
            cohereMonthKey = month,
            dayKey = today
        )
    }

    val multiTtsSettings: Flow<MultiTtsSettings> = context.studioPrefsDataStore.data.map { data ->
        MultiTtsSettings(
            defaultEngine = TtsEngineType.fromId(data[defaultTtsEngineKey] ?: TtsEngineType.NARA_MINI_V1.id),
            backupEngine = TtsEngineType.fromId(data[backupTtsEngineKey] ?: TtsEngineType.EDGE_TTS.id),
            edgeBridgeUrl = data[edgeBridgeUrlKey] ?: "",
            myanmarTtsServerUrl = data[myanmarTtsServerUrlKey] ?: "http://127.0.0.1:8001",
            f5MyanmarServerUrl = data[f5MyanmarServerUrlKey] ?: "https://freococo-f5-myanmar-tts-demo.hf.space",
            f5ReferenceAudioPath = data[f5RefAudioPathKey] ?: "",
            f5ReferenceTranscript = data[f5RefTranscriptKey] ?: ""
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

    suspend fun updateProviderPolicySettings(
        freeOnlyMode: Boolean? = null,
        commercialUseMode: Boolean? = null,
        cloudflareAccountId: String? = null,
        cohereTestingEnabled: Boolean? = null
    ) {
        context.studioPrefsDataStore.edit { data ->
            freeOnlyMode?.let { data[freeOnlyModeKey] = it }
            commercialUseMode?.let {
                data[commercialUseModeKey] = it
                if (it) {
                    // Commercial mode automatically disables Cohere Trial testing flag
                    data[cohereTestingEnabledKey] = false
                }
            }
            cloudflareAccountId?.let { data[cloudflareAccountIdKey] = it.trim() }
            cohereTestingEnabled?.let { data[cohereTestingEnabledKey] = it }
        }
    }

    suspend fun updateMultiTtsSettings(
        defaultEngine: TtsEngineType? = null,
        backupEngine: TtsEngineType? = null,
        edgeBridgeUrl: String? = null,
        myanmarTtsServerUrl: String? = null,
        f5MyanmarServerUrl: String? = null,
        f5ReferenceAudioPath: String? = null,
        f5ReferenceTranscript: String? = null
    ) {
        context.studioPrefsDataStore.edit { data ->
            defaultEngine?.let { data[defaultTtsEngineKey] = it.id }
            backupEngine?.let { data[backupTtsEngineKey] = it.id }
            edgeBridgeUrl?.let { data[edgeBridgeUrlKey] = it.trim().trimEnd('/') }
            myanmarTtsServerUrl?.let { data[myanmarTtsServerUrlKey] = it.trim().trimEnd('/') }
            f5MyanmarServerUrl?.let { data[f5MyanmarServerUrlKey] = it.trim().trimEnd('/') }
            f5ReferenceAudioPath?.let { data[f5RefAudioPathKey] = it }
            f5ReferenceTranscript?.let { data[f5RefTranscriptKey] = it }
        }
    }

    suspend fun getPolicySnapshot(): ProviderPolicySettings = providerPolicySettings.first()

    suspend fun getUsageSnapshot(): ProviderUsageSnapshot = usageSnapshot.first()

    suspend fun getMultiTtsSnapshot(): MultiTtsSettings = multiTtsSettings.first()

    suspend fun checkAndConsumeCohereQuota(nowMs: Long = System.currentTimeMillis()): Result<Unit> {
        val policy = getPolicySnapshot()
        if (policy.commercialUseMode) {
            return Result.failure(
                IllegalStateException("Cohere Trial API is blocked while Commercial Mode is enabled (Non-Commercial / Testing Only).")
            )
        }
        val snapshot = getUsageSnapshot()
        if (snapshot.cohereCallsThisMonth >= ProviderUsageSnapshot.COHERE_TRIAL_MONTHLY_LIMIT) {
            return Result.failure(
                IllegalStateException("Cohere Trial monthly limit reached (${ProviderUsageSnapshot.COHERE_TRIAL_MONTHLY_LIMIT} calls/month).")
            )
        }
        synchronized(cohereRecentTimestamps) {
            pruneCohereTimestamps(nowMs)
            if (cohereRecentTimestamps.size >= ProviderUsageSnapshot.COHERE_TRIAL_RPM_LIMIT) {
                return Result.failure(
                    IllegalStateException("Cohere Trial rate limit (${ProviderUsageSnapshot.COHERE_TRIAL_RPM_LIMIT} RPM) reached. Wait 60 seconds.")
                )
            }
            cohereRecentTimestamps.addLast(nowMs)
        }
        recordProviderCall(AiProviderType.COHERE_TRIAL)
        return Result.success(Unit)
    }

    suspend fun recordProviderCall(provider: AiProviderType) {
        val today = currentUtcDay()
        val month = currentUtcMonth()
        context.studioPrefsDataStore.edit { data ->
            val dayChanged = data[usageDayKey] != today
            if (dayChanged) {
                data[usageDayKey] = today
                data[groqCallsTodayKey] = 0
                data[cloudflareCallsTodayKey] = 0
            }
            val monthChanged = data[cohereMonthKey] != month
            if (monthChanged) {
                data[cohereMonthKey] = month
                data[cohereCallsMonthKey] = 0
            }
            when (provider) {
                AiProviderType.GROQ ->
                    data[groqCallsTodayKey] = (data[groqCallsTodayKey] ?: 0) + 1
                AiProviderType.CLOUDFLARE ->
                    data[cloudflareCallsTodayKey] = (data[cloudflareCallsTodayKey] ?: 0) + 1
                AiProviderType.COHERE_TRIAL ->
                    data[cohereCallsMonthKey] = (data[cohereCallsMonthKey] ?: 0) + 1
                else -> Unit
            }
        }
    }

    private fun countCohereRecentMinute(nowMs: Long = System.currentTimeMillis()): Int {
        synchronized(cohereRecentTimestamps) {
            pruneCohereTimestamps(nowMs)
            return cohereRecentTimestamps.size
        }
    }

    private fun pruneCohereTimestamps(nowMs: Long) {
        while (cohereRecentTimestamps.isNotEmpty() && nowMs - cohereRecentTimestamps.first() > 60_000L) {
            cohereRecentTimestamps.removeFirst()
        }
    }

    private fun currentUtcDay(): String = LocalDate.now(ZoneOffset.UTC).toString()

    private fun currentUtcMonth(): String {
        val d = LocalDate.now(ZoneOffset.UTC)
        return "${d.year}-${d.monthValue.toString().padStart(2, '0')}"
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
