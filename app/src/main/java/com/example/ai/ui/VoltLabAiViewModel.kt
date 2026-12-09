package com.example.ai.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.agent.VoltLabAgentCallbacks
import com.example.ai.agent.VoltLabAgentEngine
import com.example.ai.agent.VoltLabAgentResult
import com.example.ai.data.AiConversationRepository
import com.example.ai.data.AiPreferencesRepository
import com.example.ai.model.AiChatMessage
import com.example.ai.model.AiChatRole
import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiConversationThread
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProjectConversationsFile
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.network.AiProviderErrorKind
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiKeyVault
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.VoltLabToolEngine
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UiStrings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class VoltLabAiUiState(
  val projectId: String = "",
  val projectName: String = "",
  val activeThreadId: String = "",
  val threads: List<AiConversationThread> = emptyList(),
  val messages: List<AiChatMessage> = emptyList(),
  val isSending: Boolean = false,
  val streamingMessageId: String? = null,
  val liveToolActivities: List<AiToolActivityItem> = emptyList(),
  val pendingApproval: AiPendingApproval? = null,
  val focusedComponent: AiComponentRef? = null,
  val hasActiveKey: Boolean = false,
  val activeProviderName: String = "",
  val activeModelId: String = "",
  val errorBanner: String? = null,
  val needsSetupBanner: Boolean = false,
  val lastFailedPrompt: String? = null,
)

class VoltLabAiViewModel(
  private val keyVault: AiKeyVault,
  private val aiPreferencesRepository: AiPreferencesRepository,
  private val conversationRepository: AiConversationRepository,
  private val gateway: CircuitWorkbenchGateway,
  private val providerRouter: AiProviderRouter = AiProviderRouter(),
) : ViewModel() {
  private val toolEngine = VoltLabToolEngine(gateway)
  private val agentEngine = VoltLabAgentEngine(providerRouter, gateway, toolEngine)

  private val _uiState = MutableStateFlow(VoltLabAiUiState())
  val uiState: StateFlow<VoltLabAiUiState> = _uiState.asStateFlow()

  private var conversationsFile = AiProjectConversationsFile(projectId = "")
  private var activeTurnJob: Job? = null
  private var pendingApprovalDeferred: CompletableDeferred<Boolean>? = null
  private var lastBoundProjectId: String = ""

  fun syncWorkspaceState(
    project: CircuitProject,
    selectedComponentIds: Set<String>,
    settings: AiSettings,
  ) {
    val provider = AiProviderCatalog.find(settings.activeProvider)
    val hasKey =
      settings.activeProvider == AiProviderId.CUSTOM ||
        !keyVault.getApiKey(settings.activeProvider).isNullOrBlank()
    val modelId = settings.resolvedModelId()
    val focused =
      if (selectedComponentIds.size == 1) {
        project.components.firstOrNull { it.id == selectedComponentIds.first() }?.let {
          AiComponentRef(it.id, it.label, it.typeId)
        }
      } else null

    _uiState.update { st ->
      st.copy(
        projectId = project.id,
        projectName = project.name,
        focusedComponent = focused ?: st.focusedComponent?.takeIf { ref -> project.components.any { it.id == ref.componentId } },
        hasActiveKey = hasKey,
        needsSetupBanner = !hasKey || modelId.isBlank() || (settings.activeProvider == AiProviderId.CUSTOM && settings.resolvedBaseUrl(AiProviderId.CUSTOM).isBlank()),
        activeProviderName = provider.displayName,
        activeModelId = modelId,
      )
    }

    if (project.id != lastBoundProjectId && project.id.isNotBlank() && project.id != "temp") {
      lastBoundProjectId = project.id
      viewModelScope.launch {
        val loaded = conversationRepository.loadProjectConversations(project.id)
        conversationsFile = loaded
        val active =
          loaded.threads.firstOrNull { it.id == loaded.activeThreadId }
            ?: loaded.threads.firstOrNull()
        _uiState.update {
          it.copy(
            activeThreadId = active?.id.orEmpty(),
            threads = loaded.threads,
            messages = active?.messages.orEmpty(),
          )
        }
      }
    }
  }

  fun clearFocusedComponent() {
    _uiState.update { it.copy(focusedComponent = null) }
  }

  fun setPermissionMode(mode: AiPermissionMode) {
    viewModelScope.launch {
      aiPreferencesRepository.updateSettings { it.copy(permissionMode = mode) }
    }
  }

  fun buildSuggestedPrompts(
    project: CircuitProject,
    simulation: SimulationSnapshot,
    focused: AiComponentRef?,
    strings: UiStrings,
  ): List<String> {
    val list = mutableListOf<String>()
    if (focused != null) {
      list += strings.format("ai_prompt_inspect_part", focused.label)
    }
    if (project.components.isEmpty()) {
      list += strings["ai_prompt_build_divider"]
      list += strings["ai_prompt_build_rc"]
      list += strings["ai_prompt_explain_ohm"]
    } else {
      if (simulation.status == SimulationStatus.ERROR || simulation.warnings.isNotEmpty()) {
        list += strings["ai_prompt_diagnose_issue"]
      } else {
        list += strings["ai_prompt_explain_circuit"]
      }
      list += strings["ai_prompt_check_limits"]
      if (list.size < 4) {
        list += strings["ai_prompt_run_analysis"]
      }
    }
    return list.distinct().take(4)
  }

  fun sendMessage(
    prompt: String,
    settings: AiSettings,
    responseLanguageName: String,
  ) {
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isEmpty() || _uiState.value.isSending) return

    val snap = gateway.snapshot()
    val projectId = snap.project.id.ifBlank { "default" }
    val apiKey = keyVault.getApiKey(settings.activeProvider)
    val providerDesc = AiProviderCatalog.find(settings.activeProvider)
    val modelId = settings.resolvedModelId()
    val knownSecrets = listOfNotNull(apiKey)

    if (settings.activeProvider != AiProviderId.CUSTOM && apiKey.isNullOrBlank()) {
      _uiState.update {
        it.copy(
          errorBanner = "Configure an API key for ${providerDesc.displayName} in Settings -> AI Tools.",
          needsSetupBanner = true,
          lastFailedPrompt = cleanPrompt,
        )
      }
      return
    }
    if (modelId.isBlank() || (settings.activeProvider == AiProviderId.CUSTOM && settings.resolvedBaseUrl(AiProviderId.CUSTOM).isBlank())) {
      _uiState.update {
        it.copy(
          errorBanner = "Configure endpoint URL and model ID in Settings -> AI Tools.",
          needsSetupBanner = true,
          lastFailedPrompt = cleanPrompt,
        )
      }
      return
    }

    val threadId =
      _uiState.value.activeThreadId.ifBlank { UUID.randomUUID().toString() }
    val priorMessages = _uiState.value.messages
    val userMsg =
      AiChatMessage(
        id = UUID.randomUUID().toString(),
        role = AiChatRole.USER,
        text = cleanPrompt,
        selectedComponentContext = _uiState.value.focusedComponent,
      )
    val assistantPlaceholderId = UUID.randomUUID().toString()
    val assistantPlaceholder =
      AiChatMessage(
        id = assistantPlaceholderId,
        role = AiChatRole.ASSISTANT,
        text = "",
        isStreaming = true,
        providerName = providerDesc.displayName,
        modelId = modelId,
      )

    val initialMessages = priorMessages + userMsg + assistantPlaceholder
    _uiState.update {
      it.copy(
        activeThreadId = threadId,
        messages = initialMessages,
        isSending = true,
        streamingMessageId = assistantPlaceholderId,
        liveToolActivities = emptyList(),
        errorBanner = null,
        lastFailedPrompt = null,
      )
    }

    activeTurnJob?.cancel()
    activeTurnJob =
      viewModelScope.launch {
        val result =
          agentEngine.runTurn(
            settings = settings,
            apiKey = apiKey,
            historyMessages = priorMessages,
            userPrompt = cleanPrompt,
            focusedComponent = _uiState.value.focusedComponent,
            responseLanguageName = responseLanguageName,
            callbacks =
              object : VoltLabAgentCallbacks {
                override fun onTextDelta(fullText: String) {
                  _uiState.update { st ->
                    st.copy(
                      messages =
                        st.messages.map { m ->
                          if (m.id == assistantPlaceholderId) m.copy(text = fullText) else m
                        }
                    )
                  }
                }

                override fun onToolActivitiesUpdated(activities: List<AiToolActivityItem>) {
                  _uiState.update { st ->
                    st.copy(
                      liveToolActivities = activities,
                      messages =
                        st.messages.map { m ->
                          if (m.id == assistantPlaceholderId) m.copy(toolActivities = activities) else m
                        },
                    )
                  }
                }

                override suspend fun awaitUserApproval(approval: AiPendingApproval): Boolean {
                  val deferred = CompletableDeferred<Boolean>()
                  pendingApprovalDeferred?.cancel()
                  pendingApprovalDeferred = deferred
                  _uiState.update { st ->
                    st.copy(
                      pendingApproval =
                        approval.copy(
                          onDecision = { approved ->
                            deferred.complete(approved)
                            _uiState.update { s -> s.copy(pendingApproval = null) }
                          }
                        )
                    )
                  }
                  return try {
                    deferred.await()
                  } finally {
                    pendingApprovalDeferred = null
                    _uiState.update { s -> s.copy(pendingApproval = null) }
                  }
                }
              },
          )

        val finalAssistantMsg =
          when (result) {
            is VoltLabAgentResult.Success ->
              AiChatMessage(
                id = assistantPlaceholderId,
                role = AiChatRole.ASSISTANT,
                text = result.finalText,
                toolActivities = result.toolActivities,
                referencedComponents = result.referencedComponents,
                isStreaming = false,
                providerName = result.providerName,
                modelId = result.modelId,
              )
            is VoltLabAgentResult.Cancelled ->
              AiChatMessage(
                id = assistantPlaceholderId,
                role = AiChatRole.ASSISTANT,
                text = result.partialText,
                toolActivities = result.toolActivities,
                referencedComponents = result.referencedComponents,
                isStreaming = false,
                wasCancelled = true,
                providerName = providerDesc.displayName,
                modelId = modelId,
              )
            is VoltLabAgentResult.Failure ->
              AiChatMessage(
                id = assistantPlaceholderId,
                role = AiChatRole.ASSISTANT,
                text =
                  if (result.partialText.isNotBlank()) "${result.partialText}\n\n**Error:** ${result.message}"
                  else result.message,
                toolActivities = result.toolActivities,
                isStreaming = false,
                isError = true,
                providerName = providerDesc.displayName,
                modelId = modelId,
              )
          }

        val updatedMessages =
          _uiState.value.messages
            .map { if (it.id == assistantPlaceholderId) finalAssistantMsg else it }
            .filterNot { it.role == AiChatRole.ASSISTANT && it.wasCancelled && it.text.isBlank() && it.toolActivities.isEmpty() }

        val threadTitle =
          updatedMessages.firstOrNull { it.role == AiChatRole.USER }?.text?.take(48)?.ifBlank { "VoltLab AI" }
            ?: "VoltLab AI"
        val updatedThread =
          AiConversationThread(
            id = threadId,
            projectId = projectId,
            title = threadTitle,
            createdAtMillis = conversationsFile.threads.firstOrNull { it.id == threadId }?.createdAtMillis ?: System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
            messages = updatedMessages,
          )
        conversationsFile = conversationRepository.upsertThread(conversationsFile.copy(projectId = projectId), updatedThread)
        conversationRepository.saveProjectConversations(conversationsFile, knownSecrets)

        val errorBannerText =
          if (result is VoltLabAgentResult.Failure) result.message else null
        val needsSetup =
          result is VoltLabAgentResult.Failure &&
            (result.kind == AiProviderErrorKind.MISSING_API_KEY ||
              result.kind == AiProviderErrorKind.AUTH_FAILED ||
              result.kind == AiProviderErrorKind.INVALID_ENDPOINT)

        _uiState.update { st ->
          st.copy(
            activeThreadId = threadId,
            threads = conversationsFile.threads,
            messages = updatedMessages,
            isSending = false,
            streamingMessageId = null,
            pendingApproval = null,
            errorBanner = errorBannerText,
            needsSetupBanner = needsSetup || st.needsSetupBanner,
            lastFailedPrompt = if (result is VoltLabAgentResult.Failure) cleanPrompt else null,
          )
        }
      }
  }

  fun cancelGeneration() {
    pendingApprovalDeferred?.complete(false)
    pendingApprovalDeferred = null
    activeTurnJob?.cancel()
    activeTurnJob = null
    _uiState.update { st ->
      st.copy(
        isSending = false,
        pendingApproval = null,
      )
    }
  }

  fun startNewThread() {
    if (_uiState.value.isSending) cancelGeneration()
    _uiState.update {
      it.copy(
        activeThreadId = "",
        messages = emptyList(),
        liveToolActivities = emptyList(),
        errorBanner = null,
      )
    }
  }

  fun switchThread(threadId: String) {
    if (_uiState.value.isSending) cancelGeneration()
    val target = conversationsFile.threads.firstOrNull { it.id == threadId } ?: return
    conversationsFile = conversationsFile.copy(activeThreadId = target.id)
    _uiState.update {
      it.copy(
        activeThreadId = target.id,
        messages = target.messages,
        errorBanner = null,
      )
    }
    viewModelScope.launch {
      conversationRepository.saveProjectConversations(conversationsFile)
    }
  }

  fun deleteThread(threadId: String) {
    val projectId = _uiState.value.projectId.ifBlank { return }
    viewModelScope.launch {
      val next = conversationRepository.deleteThread(projectId, threadId)
      conversationsFile = next
      val active = next.threads.firstOrNull { it.id == next.activeThreadId }
      _uiState.update {
        it.copy(
          activeThreadId = active?.id.orEmpty(),
          threads = next.threads,
          messages = active?.messages.orEmpty(),
        )
      }
    }
  }

  fun clearErrorBanner() {
    _uiState.update { it.copy(errorBanner = null) }
  }

  override fun onCleared() {
    super.onCleared()
    pendingApprovalDeferred?.cancel()
    activeTurnJob?.cancel()
  }
}
