package com.example.ai.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.voltLabAiDataStore by preferencesDataStore(name = "voltlab_ai_settings")

/**
 * Persists non-secret AI settings (selected provider, model IDs, endpoints, parameters,
 * permissions). API keys are NEVER stored here — see [com.example.ai.security.AiKeyVault].
 */
class AiPreferencesRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  private object Keys {
    val AI_SETTINGS_JSON = stringPreferencesKey("ai_settings_json")
    val AI_SETTINGS_CORRUPT_BACKUP_JSON = stringPreferencesKey("ai_settings_corrupt_backup_json")
  }

  val aiSettings: Flow<AiSettings> =
    context.voltLabAiDataStore.data.map { prefs ->
      val raw = prefs[Keys.AI_SETTINGS_JSON]
      if (raw.isNullOrBlank()) AiSettings().normalized()
      else runCatching { normalizeLegacySettings(json.decodeFromString<AiSettings>(raw)).normalized() }
        .getOrDefault(AiSettings().normalized())
    }

  private fun normalizeLegacySettings(settings: AiSettings): AiSettings {
    if (settings.providerConfigs.isEmpty()) return settings
    var changed = false
    val updated =
      settings.providerConfigs.mapValues { (providerId, cfg) ->
        val migratedId = migrateRetiredModelId(providerId, cfg.selectedModelId)
        val cleanedDiscovered =
          cfg.discoveredModels.filterNot { isRetiredOrNonChatId(providerId, it.id) }
        if (migratedId != cfg.selectedModelId || cleanedDiscovered.size != cfg.discoveredModels.size) {
          changed = true
          cfg.copy(selectedModelId = migratedId, discoveredModels = cleanedDiscovered)
        } else {
          cfg
        }
      }
    return if (changed) settings.copy(providerConfigs = updated) else settings
  }

  private fun migrateRetiredModelId(providerId: AiProviderId, modelId: String): String {
    val trimmed = modelId.trim()
    val retiredForProvider =
      when (providerId) {
        AiProviderId.GEMINI -> setOf("gemini-2.0-flash", "gemini-1.5-flash", "gemini-1.5-pro")
        AiProviderId.OPENAI -> setOf("gpt-4", "gpt-4-turbo", "gpt-4o", "gpt-3.5-turbo")
        AiProviderId.ANTHROPIC -> setOf("claude-3-5-sonnet-latest", "claude-3-7-sonnet-latest", "claude-sonnet-4-5")
        AiProviderId.XAI -> setOf("grok-2", "grok-3")
        AiProviderId.MINIMAX -> setOf("MiniMax-M2.5", "MiniMax-Text-01")
        AiProviderId.MISTRAL -> setOf("mistral-large-2411")
        AiProviderId.ALIBABA_CLOUD -> setOf("qwen-turbo")
        AiProviderId.OPENROUTER, AiProviderId.CUSTOM -> emptySet()
      }
    return if (trimmed in retiredForProvider) {
      com.example.ai.model.AiProviderCatalog.find(providerId).defaultModelId
    } else {
      modelId
    }
  }

  private fun isRetiredOrNonChatId(providerId: AiProviderId, modelId: String): Boolean {
    if (providerId == AiProviderId.CUSTOM) return false
    val lower = modelId.trim().lowercase(java.util.Locale.ROOT)
    return lower.contains("embedding") ||
      lower.contains("embed") ||
      lower.contains("whisper") ||
      lower.contains("tts") ||
      lower.contains("realtime") ||
      lower.contains("dall-e") ||
      lower.contains("imagen") ||
      lower.contains("veo") ||
      lower.contains("voxtral") ||
      lower.contains("mistral-ocr") ||
      lower.contains("minimax-m2.5") ||
      lower == "gpt-4"
  }

  suspend fun updateSettings(transform: (AiSettings) -> AiSettings) {
    context.voltLabAiDataStore.edit { prefs ->
      val raw = prefs[Keys.AI_SETTINGS_JSON]
      val decoded =
        raw
          ?.takeIf { it.isNotBlank() }
          ?.let { runCatching { normalizeLegacySettings(json.decodeFromString<AiSettings>(it)) }.getOrNull() }
      if (!raw.isNullOrBlank() && decoded == null) {
        prefs[Keys.AI_SETTINGS_CORRUPT_BACKUP_JSON] = raw
      }
      val next = transform((decoded ?: AiSettings()).normalized()).normalized()
      prefs[Keys.AI_SETTINGS_JSON] = json.encodeToString(next)
    }
  }

  suspend fun updateProviderConfig(
    providerId: AiProviderId,
    transform: (AiProviderConfig) -> AiProviderConfig,
  ) {
    updateSettings { current ->
      val existing = current.configFor(providerId)
      val updated = transform(existing)
      current.copy(
        providerConfigs = current.providerConfigs + (providerId to updated),
      )
    }
  }

  suspend fun selectActiveProvider(providerId: AiProviderId) {
    updateSettings { it.copy(activeProvider = providerId) }
  }
}
