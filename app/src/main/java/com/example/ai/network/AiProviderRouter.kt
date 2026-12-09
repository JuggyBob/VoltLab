package com.example.ai.network

import com.example.ai.model.AiApiFamily
import com.example.ai.model.AiModelOption
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.security.AiSecretRedactor
import kotlinx.coroutines.delay

class AiProviderRouter(
  private val transport: AiHttpTransport = UrlConnectionAiHttpTransport(),
) {
  private val openAiClient = OpenAiCompatibleClient(transport)
  private val geminiClient = GeminiClient(transport)
  private val anthropicClient = AnthropicClient(transport)

  suspend fun completeWithBoundedRetry(
    settings: AiSettings,
    apiKey: String?,
    request: AiCompletionRequest,
    onTextDelta: suspend (String) -> Unit,
  ): AiCompletionResponse {
    val providerId = settings.activeProvider
    val descriptor = AiProviderCatalog.find(providerId)
    val config = settings.configFor(providerId)
    val baseUrl =
      AiEndpointValidator.validateAndNormalizeBaseUrl(settings.resolvedBaseUrl(providerId)).getOrElse { err ->
        throw AiProviderException(
          kind = AiProviderErrorKind.INVALID_ENDPOINT,
          message = err.message ?: "Invalid endpoint URL for ${descriptor.displayName}.",
        )
      }

    if (providerId != AiProviderId.CUSTOM && apiKey.isNullOrBlank()) {
      throw AiProviderException(
        kind = AiProviderErrorKind.MISSING_API_KEY,
        message = "No API key configured for ${descriptor.displayName}.",
      )
    }

    val effectiveRequest =
      request.copy(
        stream =
          request.stream &&
            settings.streamingEnabled &&
            (providerId != AiProviderId.CUSTOM || config.customSupportsStreaming),
        tools =
          if (settings.toolCallingEnabled && (providerId != AiProviderId.CUSTOM || config.customSupportsTools)) {
            request.tools
          } else {
            emptyList()
          },
      )

    var attempt = 0
    val maxAttempts = 3
    while (true) {
      attempt++
      try {
        return dispatchSingleAttempt(descriptor.apiFamily, providerId, baseUrl, apiKey.orEmpty(), config, effectiveRequest, onTextDelta)
      } catch (e: AiProviderException) {
        val canRetry = e.isTransientRetryable && attempt < maxAttempts
        if (!canRetry) throw e
        val backoffMs = (e.retryAfterSec?.coerceIn(1, 6)?.times(1000L)) ?: (800L * attempt)
        delay(backoffMs)
      }
    }
  }

  private suspend fun dispatchSingleAttempt(
    family: AiApiFamily,
    providerId: AiProviderId,
    baseUrl: String,
    apiKey: String,
    config: com.example.ai.model.AiProviderConfig,
    request: AiCompletionRequest,
    onTextDelta: suspend (String) -> Unit,
  ): AiCompletionResponse {
    return when (family) {
      AiApiFamily.GEMINI -> geminiClient.complete(baseUrl, apiKey, request, onTextDelta)
      AiApiFamily.ANTHROPIC -> anthropicClient.complete(baseUrl, apiKey, request, onTextDelta)
      AiApiFamily.OPENAI_COMPATIBLE -> openAiClient.complete(providerId, baseUrl, apiKey, config, request, onTextDelta)
    }
  }

  suspend fun fetchModels(
    providerId: AiProviderId,
    settings: AiSettings,
    apiKey: String?,
  ): List<AiModelOption> {
    val descriptor = AiProviderCatalog.find(providerId)
    val config = settings.configFor(providerId)
    val baseUrl =
      AiEndpointValidator.validateAndNormalizeBaseUrl(settings.resolvedBaseUrl(providerId)).getOrElse { err ->
        throw AiProviderException(
          kind = AiProviderErrorKind.INVALID_ENDPOINT,
          message = err.message ?: "Invalid endpoint URL.",
        )
      }
    if (providerId != AiProviderId.CUSTOM && apiKey.isNullOrBlank()) {
      throw AiProviderException(
        kind = AiProviderErrorKind.MISSING_API_KEY,
        message = "Enter an API key for ${descriptor.displayName} first.",
      )
    }
    return when (descriptor.apiFamily) {
      AiApiFamily.GEMINI -> geminiClient.listModels(baseUrl, apiKey.orEmpty(), settings.requestTimeoutSec)
      AiApiFamily.ANTHROPIC -> anthropicClient.listModels(baseUrl, apiKey.orEmpty(), settings.requestTimeoutSec)
      AiApiFamily.OPENAI_COMPATIBLE -> {
        if (providerId == AiProviderId.MINIMAX) {
          descriptor.curatedModels
        } else {
          openAiClient.listModels(providerId, baseUrl, apiKey, config, settings.requestTimeoutSec)
        }
      }
    }
  }

  suspend fun testConnection(
    providerId: AiProviderId,
    settings: AiSettings,
    apiKey: String?,
  ): AiConnectionTestResult {
    val startNs = System.nanoTime()
    val descriptor = AiProviderCatalog.find(providerId)
    val config = settings.configFor(providerId)
    val modelId = settings.resolvedModelId(providerId)
    val knownSecrets = listOfNotNull(apiKey)

    return try {
      val baseUrl =
        AiEndpointValidator.validateAndNormalizeBaseUrl(settings.resolvedBaseUrl(providerId)).getOrElse { err ->
          return AiConnectionTestResult(false, err.message ?: "Invalid endpoint URL.")
        }

      if (providerId != AiProviderId.CUSTOM && apiKey.isNullOrBlank()) {
        return AiConnectionTestResult(false, "API key is missing for ${descriptor.displayName}.")
      }
      if (modelId.isBlank()) {
        return AiConnectionTestResult(false, "Model identifier is required.")
      }

      // If provider supports model listing, probe /models first (cheap & reliable), then fall back or probe chat for MiniMax/Custom
      var discoveredCount: Int? = null
      if (descriptor.supportsModelDiscovery && providerId != AiProviderId.CUSTOM) {
        val models = fetchModels(providerId, settings, apiKey)
        discoveredCount = models.size
        val elapsed = (System.nanoTime() - startNs) / 1_000_000L
        return AiConnectionTestResult(
          success = true,
          message = "Connected to ${descriptor.displayName} (${models.size} models discovered)",
          latencyMs = elapsed,
          discoveredModelCount = discoveredCount,
        )
      }

      // Probe minimal 1-token non-streaming completion for MiniMax or Custom endpoint
      val testReq =
        AiCompletionRequest(
          modelId = modelId,
          messages = listOf(AiProtocolMessage.User("Reply with OK.")),
          tools = emptyList(),
          temperature = if (AiProviderCatalog.isReasoningModelId(modelId)) null else 0f,
          maxOutputTokens = 16,
          stream = false,
          timeoutSec = settings.requestTimeoutSec.coerceAtMost(25),
        )
      dispatchSingleAttempt(descriptor.apiFamily, providerId, baseUrl, apiKey.orEmpty(), config, testReq) {}
      val elapsed = (System.nanoTime() - startNs) / 1_000_000L
      AiConnectionTestResult(
        success = true,
        message = "Connected to ${descriptor.displayName} ($modelId)",
        latencyMs = elapsed,
        discoveredModelCount = discoveredCount,
      )
    } catch (e: AiProviderException) {
      AiConnectionTestResult(
        success = false,
        message = AiSecretRedactor.redact(e.message, knownSecrets),
      )
    } catch (e: Exception) {
      AiConnectionTestResult(
        success = false,
        message = AiSecretRedactor.redact(e.message ?: "Connection test failed", knownSecrets),
      )
    }
  }
}
