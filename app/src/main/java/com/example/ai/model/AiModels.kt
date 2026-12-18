package com.example.ai.model

import com.example.model.CustomLabDifficulty
import com.example.model.KnowledgeLevel
import kotlinx.serialization.Serializable
import java.util.Locale

data class AiTutorContext(
  val labId: String,
  val labTitle: String,
  val topicPrompt: String,
  val difficulty: CustomLabDifficulty,
  val knowledgeLevel: KnowledgeLevel,
  val symptomSummary: String,
  val expectedBehavior: String,
  val studySummary: String = "",
  val ruleSummaries: List<String> = emptyList(),
  val hints: List<String> = emptyList(),
  val isSolved: Boolean = false,
)

@Serializable
enum class AiProviderId {
  GEMINI,
  OPENAI,
  ANTHROPIC,
  XAI,
  OPENROUTER,
  MINIMAX,
  MISTRAL,
  ALIBABA_CLOUD,
  CUSTOM,
}

enum class AiApiFamily {
  GEMINI,
  ANTHROPIC,
  OPENAI_COMPATIBLE,
}

@Serializable
enum class AiPermissionMode {
  EXPLAIN,
  ASSIST,
  BUILD,
}

@Serializable
enum class AiResponseStyle {
  CONCISE,
  BALANCED,
  TEACHING,
}

@Serializable
enum class CustomAuthScheme {
  BEARER_AUTHORIZATION,
  RAW_AUTHORIZATION,
  X_API_KEY,
  CUSTOM_HEADER,
}

@Serializable
enum class OpenAiTokenParamMode {
  AUTO,
  MAX_TOKENS,
  MAX_COMPLETION_TOKENS,
}

@Serializable
data class AiEndpointPreset(
  val id: String,
  val labelKey: String,
  val baseUrl: String,
)

@Serializable
data class AiModelOption(
  val id: String,
  val displayName: String,
  val supportsTools: Boolean = true,
  val supportsTemperature: Boolean = true,
  val isReasoningModel: Boolean = false,
  val supportsVision: Boolean = false,
)

data class AiProviderDescriptor(
  val id: AiProviderId,
  val displayName: String,
  val apiFamily: AiApiFamily,
  val defaultBaseUrl: String,
  val defaultModelId: String,
  val keyPlaceholder: String,
  val supportsModelDiscovery: Boolean,
  val endpointPresets: List<AiEndpointPreset> = emptyList(),
  val curatedModels: List<AiModelOption>,
)

@Serializable
data class AiProviderConfig(
  val selectedModelId: String = "",
  val baseUrlOverride: String = "",
  val endpointPresetId: String = "",
  val discoveredModels: List<AiModelOption> = emptyList(),
  val lastModelRefreshMillis: Long = 0L,
  val customAuthScheme: CustomAuthScheme = CustomAuthScheme.BEARER_AUTHORIZATION,
  val customAuthHeaderName: String = "Authorization",
  val customChatPath: String = "/chat/completions",
  val customSupportsTools: Boolean = true,
  val customSupportsStreaming: Boolean = true,
  val customTokenParamMode: OpenAiTokenParamMode = OpenAiTokenParamMode.AUTO,
)

@Serializable
data class AiSettings(
  val activeProvider: AiProviderId = AiProviderId.GEMINI,
  val providerConfigs: Map<AiProviderId, AiProviderConfig> = emptyMap(),
  val permissionMode: AiPermissionMode = AiPermissionMode.ASSIST,
  val responseStyle: AiResponseStyle = AiResponseStyle.BALANCED,
  val streamingEnabled: Boolean = true,
  val toolCallingEnabled: Boolean = true,
  val maxToolSteps: Int = 8,
  val temperature: Float = 0.3f,
  val maxOutputTokens: Int = 2048,
  val requestTimeoutSec: Int = 45,
  val includeCircuitContextAutomatically: Boolean = true,
  val includeSimulationValuesInContext: Boolean = true,
  val confirmDestructiveInBuildMode: Boolean = true,
) {
  fun configFor(providerId: AiProviderId): AiProviderConfig {
    val descriptor = AiProviderCatalog.find(providerId)
    val stored = providerConfigs[providerId]
    return stored ?: AiProviderConfig(
      selectedModelId = descriptor.defaultModelId,
      baseUrlOverride = if (providerId == AiProviderId.CUSTOM) "" else descriptor.defaultBaseUrl,
      endpointPresetId = descriptor.endpointPresets.firstOrNull()?.id.orEmpty(),
    )
  }

  fun resolvedModelId(providerId: AiProviderId = activeProvider): String {
    val cfg = configFor(providerId)
    return cfg.selectedModelId.trim().ifBlank { AiProviderCatalog.find(providerId).defaultModelId }
  }

  fun resolvedBaseUrl(providerId: AiProviderId = activeProvider): String {
    val descriptor = AiProviderCatalog.find(providerId)
    val cfg = configFor(providerId)
    val presetUrl = descriptor.endpointPresets.firstOrNull { it.id == cfg.endpointPresetId }?.baseUrl
    val raw =
      when {
        cfg.baseUrlOverride.isNotBlank() -> cfg.baseUrlOverride.trim()
        !presetUrl.isNullOrBlank() -> presetUrl
        else -> descriptor.defaultBaseUrl
      }
    return raw.trimEnd('/')
  }

  fun normalized(): AiSettings {
    val safeTemp = if (temperature.isFinite()) temperature.coerceIn(0f, 2f) else 0.3f
    return copy(
      maxToolSteps = maxToolSteps.coerceIn(1, 20),
      temperature = safeTemp,
      maxOutputTokens = maxOutputTokens.coerceIn(16, 16384),
      requestTimeoutSec = requestTimeoutSec.coerceIn(10, 180),
    )
  }

  fun resolvedModelOption(providerId: AiProviderId = activeProvider): AiModelOption? {
    val id = resolvedModelId(providerId)
    val cfg = configFor(providerId)
    return cfg.discoveredModels.firstOrNull { it.id.equals(id, ignoreCase = true) }
      ?: AiProviderCatalog.find(providerId).curatedModels.firstOrNull { it.id.equals(id, ignoreCase = true) }
  }
}

object AiProviderCatalog {
  val all: List<AiProviderDescriptor> =
    listOf(
      AiProviderDescriptor(
        id = AiProviderId.GEMINI,
        displayName = "Gemini",
        apiFamily = AiApiFamily.GEMINI,
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModelId = "gemini-3.8-flash",
        keyPlaceholder = "AIza...",
        supportsModelDiscovery = true,
        curatedModels =
          listOf(
            AiModelOption("gemini-3.8-flash", "Gemini 3.8 Flash", supportsTools = true, supportsVision = true),
            AiModelOption("gemini-3.6-flash", "Gemini 3.6 Flash", supportsTools = true, supportsVision = true),
            AiModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", supportsTools = true, supportsVision = true),
            AiModelOption("gemini-3-flash-preview", "Gemini 3 Flash Preview", supportsTools = true, supportsVision = true),
            AiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash", supportsTools = true, supportsVision = true),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.OPENAI,
        displayName = "OpenAI",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModelId = "gpt-5.4-mini",
        keyPlaceholder = "sk-...",
        supportsModelDiscovery = true,
        curatedModels =
          listOf(
            AiModelOption("gpt-5.4-mini", "GPT-5.4 Mini", supportsTools = true, supportsTemperature = false, isReasoningModel = true, supportsVision = true),
            AiModelOption("gpt-5.4", "GPT-5.4", supportsTools = true, supportsTemperature = false, isReasoningModel = true, supportsVision = true),
            AiModelOption("gpt-5-mini", "GPT-5 Mini", supportsTools = true, supportsTemperature = false, isReasoningModel = true, supportsVision = true),
            AiModelOption("gpt-4.1-mini", "GPT-4.1 Mini", supportsTools = true, supportsVision = true),
            AiModelOption("o4-mini", "o4-mini", supportsTools = true, supportsTemperature = false, isReasoningModel = true, supportsVision = true),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.ANTHROPIC,
        displayName = "Anthropic",
        apiFamily = AiApiFamily.ANTHROPIC,
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModelId = "claude-sonnet-5-5",
        keyPlaceholder = "sk-ant-...",
        supportsModelDiscovery = true,
        curatedModels =
          listOf(
            AiModelOption("claude-sonnet-5-5", "Claude Sonnet 5.5", supportsTools = true, supportsVision = true),
            AiModelOption("claude-opus-5-5", "Claude Opus 5.5", supportsTools = true, supportsVision = true),
            AiModelOption("claude-haiku-5-5", "Claude Haiku 5.5", supportsTools = true, supportsVision = true),
            AiModelOption("claude-fable-5-2", "Claude Fable 5.2", supportsTools = true, supportsVision = true),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.XAI,
        displayName = "xAI",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.x.ai/v1",
        defaultModelId = "grok-4.7",
        keyPlaceholder = "xai-...",
        supportsModelDiscovery = true,
        endpointPresets =
          listOf(
            AiEndpointPreset("global", "ai_region_global", "https://api.x.ai/v1"),
            AiEndpointPreset("us", "ai_region_us", "https://us.api.x.ai/v1"),
          ),
        curatedModels =
          listOf(
            AiModelOption("grok-4.7", "Grok 4.7", supportsTools = true, supportsVision = true),
            AiModelOption("grok-4.3", "Grok 4.3", supportsTools = true, supportsVision = true),
            AiModelOption("grok-4.1-fast", "Grok 4.1 Fast", supportsTools = true, supportsVision = true),
            AiModelOption("grok-4", "Grok 4", supportsTools = true, supportsVision = true),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.OPENROUTER,
        displayName = "OpenRouter",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModelId = "openrouter/auto",
        keyPlaceholder = "sk-or-...",
        supportsModelDiscovery = true,
        curatedModels =
          listOf(
            AiModelOption("openrouter/auto", "OpenRouter Auto", supportsTools = true, supportsVision = true),
            AiModelOption("anthropic/claude-sonnet-5.5", "Anthropic: Claude Sonnet 5.5", supportsTools = true, supportsVision = true),
            AiModelOption("google/gemini-3.8-flash", "Google: Gemini 3.8 Flash", supportsTools = true, supportsVision = true),
            AiModelOption("openai/gpt-5.4-mini", "OpenAI: GPT-5.4 Mini", supportsTools = true, supportsTemperature = false, isReasoningModel = true, supportsVision = true),
            AiModelOption("deepseek/deepseek-chat-v3-0324", "DeepSeek V3", supportsTools = true, supportsVision = false),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.MINIMAX,
        displayName = "MiniMax",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.minimax.io/v1",
        defaultModelId = "MiniMax-M3.1-Flash",
        keyPlaceholder = "eyJ...",
        supportsModelDiscovery = false,
        endpointPresets =
          listOf(
            AiEndpointPreset("global", "ai_region_global", "https://api.minimax.io/v1"),
            AiEndpointPreset("cn", "ai_region_china", "https://api.minimaxi.com/v1"),
          ),
        curatedModels =
          listOf(
            AiModelOption("MiniMax-M3.1-Flash", "MiniMax-M3.1-Flash", supportsTools = true, supportsVision = false),
            AiModelOption("MiniMax-M4", "MiniMax-M4", supportsTools = true, supportsVision = false),
            AiModelOption("MiniMax-M3", "MiniMax-M3", supportsTools = true, supportsVision = false),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.MISTRAL,
        displayName = "Mistral",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://api.mistral.ai/v1",
        defaultModelId = "mistral-small-latest",
        keyPlaceholder = "...",
        supportsModelDiscovery = true,
        curatedModels =
          listOf(
            AiModelOption("mistral-small-latest", "Mistral Small Latest", supportsTools = true, supportsVision = true),
            AiModelOption("mistral-large-latest", "Mistral Large Latest", supportsTools = true, supportsVision = true),
            AiModelOption("mistral-large-4", "Mistral Large 4", supportsTools = true, supportsVision = true),
            AiModelOption("codestral-latest", "Codestral Latest", supportsTools = true, supportsVision = false),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.ALIBABA_CLOUD,
        displayName = "Alibaba Cloud",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        defaultModelId = "qwen3.7-plus",
        keyPlaceholder = "sk-...",
        supportsModelDiscovery = true,
        endpointPresets =
          listOf(
            AiEndpointPreset("intl", "ai_region_intl_sg", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1"),
            AiEndpointPreset("us", "ai_region_us", "https://dashscope-us.aliyuncs.com/compatible-mode/v1"),
            AiEndpointPreset("cn", "ai_region_china", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
          ),
        curatedModels =
          listOf(
            AiModelOption("qwen3.7-plus", "Qwen 3.7 Plus", supportsTools = true, supportsVision = true),
            AiModelOption("qwen4-max", "Qwen 4 Max", supportsTools = true, supportsVision = true),
            AiModelOption("qwen-plus", "Qwen Plus", supportsTools = true, supportsVision = false),
            AiModelOption("qwen-max", "Qwen Max", supportsTools = true, supportsVision = false),
          ),
      ),
      AiProviderDescriptor(
        id = AiProviderId.CUSTOM,
        displayName = "Custom OpenAI-Compatible",
        apiFamily = AiApiFamily.OPENAI_COMPATIBLE,
        defaultBaseUrl = "",
        defaultModelId = "",
        keyPlaceholder = "Optional or sk-...",
        supportsModelDiscovery = true,
        curatedModels = emptyList(),
      ),
    )

  private val byId = all.associateBy { it.id }

  fun find(id: AiProviderId): AiProviderDescriptor = byId.getValue(id)

  fun isReasoningModelId(modelId: String): Boolean {
    val m = modelId.trim().lowercase(Locale.ROOT)
    return m.startsWith("o1") ||
      m.startsWith("o3") ||
      m.startsWith("o4") ||
      m.contains("/o1") ||
      m.contains("/o3") ||
      m.contains("/o4") ||
      m.startsWith("gpt-5") ||
      m.contains("/gpt-5") ||
      m.contains("deepseek-reasoner") ||
      m.contains("deepseek-r1")
  }
}
