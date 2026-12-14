package com.example.ai.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiChatRole {
  USER,
  ASSISTANT,
}

@Serializable
enum class AiToolActivityState {
  RUNNING,
  SUCCEEDED,
  RETRY_RECOVERED,
  REJECTED,
  FAILED,
}

@Serializable
data class AiComponentRef(
  val componentId: String,
  val label: String,
  val typeId: String = "",
)

@Serializable
data class AiToolActivityItem(
  val id: String,
  val toolName: String,
  val summary: String,
  val state: AiToolActivityState,
  val detail: String = "",
  val attemptCount: Int = 1,
)

@Serializable
data class AiPendingMutationItem(
  val actionTitle: String,
  val detail: String,
  val isDestructive: Boolean = false,
)

data class AiPendingApproval(
  val approvalId: String,
  val expectedRevision: Long,
  val title: String,
  val summary: String,
  val items: List<AiPendingMutationItem>,
  val onDecision: (approved: Boolean) -> Unit,
)

@Serializable
data class AiToolCallSnapshot(
  val id: String,
  val name: String,
  val rawArgumentsJson: String,
  val metadata: Map<String, String> = emptyMap(),
)

@Serializable
data class AiToolResultSnapshot(
  val toolCallId: String,
  val toolName: String,
  val resultJson: String,
  val isError: Boolean,
)

@Serializable
data class AiAgentStepExchange(
  val assistantText: String = "",
  val reasoningContent: String? = null,
  val toolCalls: List<AiToolCallSnapshot> = emptyList(),
  val toolResults: List<AiToolResultSnapshot> = emptyList(),
)

@Serializable
data class AiChatMessage(
  val id: String,
  val role: AiChatRole,
  val text: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val selectedComponentContext: AiComponentRef? = null,
  val toolActivities: List<AiToolActivityItem> = emptyList(),
  val referencedComponents: List<AiComponentRef> = emptyList(),
  val replayExchanges: List<AiAgentStepExchange> = emptyList(),
  val reasoningContent: String? = null,
  val isStreaming: Boolean = false,
  val isError: Boolean = false,
  val providerName: String = "",
  val modelId: String = "",
  val wasCancelled: Boolean = false,
)

@Serializable
data class AiConversationThread(
  val id: String,
  val projectId: String,
  val title: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val messages: List<AiChatMessage> = emptyList(),
)

@Serializable
data class AiProjectConversationsFile(
  val projectId: String,
  val activeThreadId: String = "",
  val threads: List<AiConversationThread> = emptyList(),
)
