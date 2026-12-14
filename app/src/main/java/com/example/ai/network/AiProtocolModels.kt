package com.example.ai.network

import kotlinx.serialization.json.JsonObject

data class AiToolSpec(
  val name: String,
  val description: String,
  val parametersSchema: JsonObject,
)

data class AiToolCall(
  val id: String,
  val name: String,
  val rawArgumentsJson: String,
  val metadata: Map<String, String> = emptyMap(),
)

data class AiToolExecutionMessage(
  val toolCallId: String,
  val toolName: String,
  val resultJson: String,
  val isError: Boolean,
)

data class AiImageAttachment(
  val mimeType: String,
  val base64Data: String,
)

sealed interface AiProtocolMessage {
  data class System(val text: String) : AiProtocolMessage

  data class User(
    val text: String,
    val images: List<AiImageAttachment> = emptyList(),
  ) : AiProtocolMessage

  data class Assistant(
    val text: String,
    val toolCalls: List<AiToolCall> = emptyList(),
    val reasoningContent: String? = null,
  ) : AiProtocolMessage

  data class ToolResults(
    val results: List<AiToolExecutionMessage>,
  ) : AiProtocolMessage
}

data class AiCompletionRequest(
  val modelId: String,
  val messages: List<AiProtocolMessage>,
  val tools: List<AiToolSpec> = emptyList(),
  val temperature: Float? = 0.3f,
  val maxOutputTokens: Int = 2048,
  val stream: Boolean = true,
  val timeoutSec: Int = 45,
)

data class AiTokenUsage(
  val inputTokens: Int = 0,
  val outputTokens: Int = 0,
)

data class AiCompletionResponse(
  val text: String,
  val toolCalls: List<AiToolCall> = emptyList(),
  val reasoningContent: String? = null,
  val finishReason: String = "",
  val usage: AiTokenUsage? = null,
)

enum class AiProviderErrorKind {
  MISSING_API_KEY,
  INVALID_ENDPOINT,
  AUTH_FAILED,
  RATE_LIMITED,
  MODEL_NOT_FOUND,
  TOOLS_UNSUPPORTED,
  SERVER_ERROR,
  NETWORK_ERROR,
  TIMEOUT,
  INVALID_RESPONSE,
  CANCELLED,
}

class AiProviderException(
  val kind: AiProviderErrorKind,
  val httpStatus: Int? = null,
  val retryAfterSec: Int? = null,
  override val message: String,
  override val cause: Throwable? = null,
) : Exception(message, cause) {
  val isTransientRetryable: Boolean
    get() =
      kind == AiProviderErrorKind.RATE_LIMITED ||
        kind == AiProviderErrorKind.SERVER_ERROR ||
        kind == AiProviderErrorKind.NETWORK_ERROR ||
        kind == AiProviderErrorKind.TIMEOUT
}

data class AiConnectionTestResult(
  val success: Boolean,
  val message: String,
  val latencyMs: Long = 0L,
  val discoveredModelCount: Int? = null,
)
