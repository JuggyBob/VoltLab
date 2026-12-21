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
import com.example.ai.model.AiModelOption
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProjectConversationsFile
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiProviderConfig
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiTutorContext
import com.example.ai.network.AiCompletionRequest
import com.example.ai.network.AiConnectionTestResult
import com.example.ai.network.AiEndpointValidator
import com.example.ai.network.AiProtocolMessage
import com.example.ai.network.AiProviderErrorKind
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiKeyMetadata
import com.example.ai.security.AiKeyVault
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.VoltLabToolEngine
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UiStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
  private var loadConversationsJob: Job? = null
  private var vaultSyncJob: Job? = null
  private var pendingApprovalDeferred: CompletableDeferred<Boolean>? = null
  private var lastBoundProjectId: String = ""
  private var lastSyncedSelectedIds: Set<String> = emptySet()
  private var lastUiStrings: UiStrings? = null
  private var currentTurnToken: Long = 0L
  private var activeTutorContext: AiTutorContext? = null
  private val deletedThreadIds = mutableSetOf<String>()
  private val threadPersistenceMutex = Mutex()

  private fun uiStr(
    key: String,
    fallback: String,
    overrideStrings: UiStrings? = null,
  ): String {
    val s = overrideStrings ?: lastUiStrings
    val resolved = s?.get(key)
    return if (resolved != null && resolved != key) resolved else fallback
  }

  private fun uiFmt(
    key: String,
    fallback: String,
    overrideStrings: UiStrings? = null,
    vararg args: Any?,
  ): String {
    val nonNullArgs: Array<Any> = Array(args.size) { args[it] ?: "" }
    val s = overrideStrings ?: lastUiStrings
    if (s != null) {
      val raw = s[key]
      if (raw != key) return s.format(key, *nonNullArgs)
    }
    return String.format(java.util.Locale.ROOT, fallback, *nonNullArgs)
  }

  private fun launchSafely(block: suspend () -> Unit): Job =
    viewModelScope.launch {
      try {
        block()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        val msg = e.message?.takeIf { it.isNotBlank() } ?: uiStr("ai_err_action_failed", "Failed to update AI state.")
        _uiState.update { it.copy(errorBanner = msg) }
      }
    }

  fun syncWorkspaceState(
    project: CircuitProject,
    selectedComponentIds: Set<String>,
    settings: AiSettings,
    strings: UiStrings? = null,
    tutorContext: AiTutorContext? = null,
  ) {
    if (strings != null) {
      lastUiStrings = strings
    }
    activeTutorContext = tutorContext
    val scopedProjectId = tutorContext?.let { "custom_lab_${it.labId}" } ?: project.id
    val displayTitle = tutorContext?.labTitle?.ifBlank { project.name } ?: project.name

    val normSettings = settings.normalized()
    val provider = AiProviderCatalog.find(normSettings.activeProvider)
    val modelId = normSettings.resolvedModelId()
    val focused =
      if (selectedComponentIds.size == 1) {
        project.components.firstOrNull { it.id == selectedComponentIds.first() }?.let {
          AiComponentRef(it.id, it.label, it.typeId)
        }
      } else null

    val projectChanged = scopedProjectId != lastBoundProjectId && scopedProjectId.isNotBlank() && scopedProjectId != "temp"
    if (projectChanged && lastBoundProjectId.isNotBlank()) {
      cancelGeneration()
    }
    val selectionChanged = selectedComponentIds != lastSyncedSelectedIds
    lastSyncedSelectedIds = selectedComponentIds

    _uiState.update { st ->
      val keepThreads = !projectChanged
      val nextFocused =
        when {
          focused != null -> focused
          projectChanged || selectionChanged -> null
          else -> st.focusedComponent?.takeIf { ref -> project.components.any { it.id == ref.componentId } }
        }
      st.copy(
        projectId = scopedProjectId,
        projectName = displayTitle,
        focusedComponent = nextFocused,
        activeProviderName = provider.displayName,
        activeModelId = modelId,
        activeThreadId = if (keepThreads) st.activeThreadId else "",
        threads = if (keepThreads) st.threads else emptyList(),
        messages = if (keepThreads) st.messages else emptyList(),
        errorBanner = if (keepThreads) st.errorBanner else null,
        lastFailedPrompt = if (keepThreads) st.lastFailedPrompt else null,
      )
    }

    vaultSyncJob?.cancel()
    vaultSyncJob =
      launchSafely {
        val (hasKey, customUrlValid) =
          withContext(Dispatchers.IO) {
            val keyPresent =
              normSettings.activeProvider == AiProviderId.CUSTOM ||
                !keyVault.getApiKey(normSettings.activeProvider).isNullOrBlank()
            val urlOk =
              if (normSettings.activeProvider == AiProviderId.CUSTOM) {
                AiEndpointValidator.validateAndNormalizeBaseUrl(
                  normSettings.resolvedBaseUrl(AiProviderId.CUSTOM),
                  allowHttpLocal = true,
                  allowPrivateHosts = true,
                ).isSuccess
              } else true
            keyPresent to urlOk
          }
        _uiState.update { st ->
          if (st.projectId != scopedProjectId) st
          else {
            st.copy(
              hasActiveKey = if (normSettings.activeProvider == AiProviderId.CUSTOM) customUrlValid && modelId.isNotBlank() else hasKey,
              needsSetupBanner = !hasKey || modelId.isBlank() || !customUrlValid,
            )
          }
        }
      }

    if (projectChanged) {
      lastBoundProjectId = scopedProjectId
      deletedThreadIds.clear()
      loadConversationsJob?.cancel()
      val targetProjectId = scopedProjectId
      loadConversationsJob =
        launchSafely {
          val loaded = withContext(Dispatchers.IO) { conversationRepository.loadProjectConversations(targetProjectId) }
          if (_uiState.value.projectId != targetProjectId) return@launchSafely
          val filteredThreads = loaded.threads.filterNot { it.id in deletedThreadIds }
          conversationsFile = loaded.copy(threads = filteredThreads)
          val active =
            filteredThreads.firstOrNull { it.id == loaded.activeThreadId }
              ?: filteredThreads.firstOrNull()
          _uiState.update {
            if (it.projectId != targetProjectId) it
            else {
              it.copy(
                activeThreadId = active?.id.orEmpty(),
                threads = filteredThreads,
                messages = active?.messages.orEmpty(),
              )
            }
          }
        }
    }
  }

  fun clearFocusedComponent() {
    _uiState.update { it.copy(focusedComponent = null) }
  }

  fun setPermissionMode(mode: AiPermissionMode) {
    launchSafely {
      aiPreferencesRepository.updateSettings { it.copy(permissionMode = mode) }
    }
  }

  suspend fun knownSecretValuesAsync(): List<String> =
    withContext(Dispatchers.IO) { keyVault.allKnownSecretValues() }

  suspend fun keyMetadataMapAsync(): Map<AiProviderId, AiKeyMetadata> =
    withContext(Dispatchers.IO) { keyVault.getAllKeyMetadata() }

  suspend fun saveApiKeyAsync(providerId: AiProviderId, rawKey: String): Boolean =
    withContext(Dispatchers.IO) { keyVault.saveApiKey(providerId, rawKey) }

  suspend fun deleteApiKeyAsync(providerId: AiProviderId) {
    withContext(Dispatchers.IO) { keyVault.deleteApiKey(providerId) }
  }

  fun keyMetadataMap(): Map<AiProviderId, AiKeyMetadata> = keyVault.getAllKeyMetadata()

  fun saveApiKey(providerId: AiProviderId, rawKey: String): Boolean {
    return keyVault.saveApiKey(providerId, rawKey)
  }

  fun deleteApiKey(providerId: AiProviderId) {
    keyVault.deleteApiKey(providerId)
  }

  private val _optimisticProvider = MutableStateFlow<AiProviderId?>(null)

  suspend fun selectActiveProvider(providerId: AiProviderId) {
    _optimisticProvider.value = providerId
    try {
      aiPreferencesRepository.selectActiveProvider(providerId)
    } finally {
      if (_optimisticProvider.value == providerId) {
        _optimisticProvider.value = null
      }
    }
  }

  val settingsFlow: kotlinx.coroutines.flow.Flow<AiSettings>
    get() =
      combine(aiPreferencesRepository.aiSettings, _optimisticProvider) { stored, pending ->
        if (pending != null) stored.copy(activeProvider = pending) else stored
      }

  suspend fun updateProviderConfig(
    providerId: AiProviderId,
    transform: (AiProviderConfig) -> AiProviderConfig,
  ) {
    aiPreferencesRepository.updateProviderConfig(providerId, transform)
  }

  fun flushProviderConfig(
    providerId: AiProviderId,
    selectedModelId: String? = null,
    baseUrlOverride: String? = null,
  ) {
    launchSafely {
      aiPreferencesRepository.updateProviderConfig(providerId) { cfg ->
        cfg.copy(
          selectedModelId = selectedModelId ?: cfg.selectedModelId,
          baseUrlOverride = baseUrlOverride ?: cfg.baseUrlOverride,
        )
      }
    }
  }

  suspend fun updateSettings(transform: (AiSettings) -> AiSettings) {
    aiPreferencesRepository.updateSettings(transform)
  }

  suspend fun testProviderConnection(
    providerId: AiProviderId,
    settings: AiSettings,
  ): AiConnectionTestResult {
    val apiKey = withContext(Dispatchers.IO) { keyVault.getApiKey(providerId) }
    return providerRouter.testConnection(providerId, settings, apiKey)
  }

  suspend fun refreshProviderModels(
    providerId: AiProviderId,
    settings: AiSettings,
  ): List<AiModelOption> {
    val apiKey = withContext(Dispatchers.IO) { keyVault.getApiKey(providerId) }
    val models = providerRouter.fetchModels(providerId, settings, apiKey)
    aiPreferencesRepository.updateProviderConfig(providerId) {
      it.copy(discoveredModels = models, lastModelRefreshMillis = System.currentTimeMillis())
    }
    return models
  }

  fun buildSuggestedPrompts(
    project: CircuitProject,
    simulation: SimulationSnapshot,
    focused: AiComponentRef?,
    strings: UiStrings,
    tutorContext: AiTutorContext? = activeTutorContext,
  ): List<String> {
    if (tutorContext != null) {
      return listOf(
        uiStr("custom_lab_tutor_prompt_measure", "What should I measure first?", strings),
        uiStr("custom_lab_tutor_prompt_why", "Why doesn't the circuit match the target yet?", strings),
        uiStr("custom_lab_tutor_prompt_formula", "Walk me through the formula with my values", strings),
        uiStr("custom_lab_tutor_prompt_check", "Check my current circuit progress", strings),
      ).distinct()
    }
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
    strings: UiStrings? = null,
  ) {
    if (strings != null) {
      lastUiStrings = strings
    }
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isEmpty() || _uiState.value.isSending) return

    val normSettings = settings.normalized()
    val snap = gateway.snapshot()
    val turnTutorContext = activeTutorContext
    val turnProjectId = _uiState.value.projectId.ifBlank { snap.project.id.ifBlank { "default" } }
    val providerDesc = AiProviderCatalog.find(normSettings.activeProvider)
    val modelId = normSettings.resolvedModelId()
    val focusedSnapshot = _uiState.value.focusedComponent
    val defaultThreadTitle = uiStr("ai_title", "VoltLab AI", strings)

    val customUrlInvalid =
      normSettings.activeProvider == AiProviderId.CUSTOM &&
        AiEndpointValidator.validateUrlSyntax(
          normSettings.resolvedBaseUrl(AiProviderId.CUSTOM),
          allowHttpLocal = true,
          allowPrivateHosts = true,
        ).isFailure

    if (modelId.isBlank() || customUrlInvalid) {
      _uiState.update {
        it.copy(
          errorBanner = uiStr("ai_err_config_endpoint", "Configure a valid endpoint URL and model ID in Settings → AI Tools.", strings),
          needsSetupBanner = true,
          lastFailedPrompt = cleanPrompt,
        )
      }
      return
    }

    val threadId = _uiState.value.activeThreadId.ifBlank { UUID.randomUUID().toString() }
    deletedThreadIds.remove(threadId)
    val priorMessages = _uiState.value.messages
    val userMsg =
      AiChatMessage(
        id = UUID.randomUUID().toString(),
        role = AiChatRole.USER,
        text = cleanPrompt,
        selectedComponentContext = focusedSnapshot,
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
    val turnToken = ++currentTurnToken
    activeTurnJob =
      viewModelScope.launch {
        var result: VoltLabAgentResult? = null
        var knownSecrets: List<String> = emptyList()
        var resolvedApiKey: String? = null
        var cancelledSilently = false
        try {
          val (apiKey, allVaultSecrets, customEndpointError) =
            withContext(Dispatchers.IO) {
              val key = keyVault.getApiKey(normSettings.activeProvider)
              val all = keyVault.allKnownSecretValues()
              val urlErr =
                if (normSettings.activeProvider == AiProviderId.CUSTOM) {
                  AiEndpointValidator.validateAndNormalizeBaseUrl(
                    normSettings.resolvedBaseUrl(AiProviderId.CUSTOM),
                    allowHttpLocal = true,
                    allowPrivateHosts = true,
                  ).exceptionOrNull()?.message
                } else null
              Triple(key, all, urlErr)
            }
          resolvedApiKey = apiKey
          knownSecrets = (allVaultSecrets + listOfNotNull(apiKey)).distinct()

          if (customEndpointError != null) {
            _uiState.update { st ->
              if (currentTurnToken != turnToken || st.projectId != turnProjectId) st
              else {
                st.copy(
                  messages = st.messages.filterNot { it.id == assistantPlaceholderId || it.id == userMsg.id },
                  errorBanner = customEndpointError,
                  needsSetupBanner = true,
                  lastFailedPrompt = cleanPrompt,
                )
              }
            }
            cancelledSilently = true
            return@launch
          }

          if (normSettings.activeProvider != AiProviderId.CUSTOM && apiKey.isNullOrBlank()) {
            _uiState.update { st ->
              if (currentTurnToken != turnToken || st.projectId != turnProjectId) st
              else {
                st.copy(
                  messages = st.messages.filterNot { it.id == assistantPlaceholderId || it.id == userMsg.id },
                  errorBanner = uiFmt("ai_err_config_key", "Configure an API key for %s in Settings → AI Tools.", strings, providerDesc.displayName),
                  needsSetupBanner = true,
                  lastFailedPrompt = cleanPrompt,
                )
              }
            }
            cancelledSilently = true
            return@launch
          }

          // Persist the user message right away so app kill mid-turn does not lose the prompt
          withContext(Dispatchers.IO) {
            runCatching {
              threadPersistenceMutex.withLock {
                if (threadId !in deletedThreadIds) {
                  val loaded =
                    if (conversationsFile.projectId == turnProjectId) conversationsFile
                    else conversationRepository.loadProjectConversations(turnProjectId)
                  val filteredLoaded = loaded.copy(threads = loaded.threads.filterNot { it.id in deletedThreadIds })
                  val draftMessages = priorMessages + userMsg
                  val existingThread = filteredLoaded.threads.firstOrNull { it.id == threadId }
                  val preserveAutoTitle = existingThread?.isAutoGeneratedTitle == true && existingThread.title.isNotBlank()
                  val threadTitle =
                    if (preserveAutoTitle) existingThread!!.title
                    else AiChatTitleHelper.fallbackTitle(
                      draftMessages.firstOrNull { it.role == AiChatRole.USER }?.text.orEmpty(),
                      defaultThreadTitle,
                    )
                  val draftThread =
                    AiConversationThread(
                      id = threadId,
                      projectId = turnProjectId,
                      title = threadTitle,
                      createdAtMillis = existingThread?.createdAtMillis ?: System.currentTimeMillis(),
                      updatedAtMillis = System.currentTimeMillis(),
                      messages = draftMessages,
                      isAutoGeneratedTitle = preserveAutoTitle,
                      titleGeneratedAtMillis = if (preserveAutoTitle) existingThread?.titleGeneratedAtMillis else null,
                    )
                  val merged = conversationRepository.upsertThread(filteredLoaded.copy(projectId = turnProjectId), draftThread)
                  conversationRepository.saveProjectConversations(merged, knownSecrets)
                  if (conversationsFile.projectId == turnProjectId || conversationsFile.projectId.isBlank()) {
                    conversationsFile = merged
                  }
                }
              }
            }
          }

          result =
            agentEngine.runTurn(
              settings = normSettings,
              apiKey = apiKey,
              historyMessages = priorMessages,
              userPrompt = cleanPrompt,
              focusedComponent = focusedSnapshot,
              responseLanguageName = responseLanguageName,
              extraKnownSecrets = knownSecrets,
              tutorContext = turnTutorContext,
              callbacks =
                object : VoltLabAgentCallbacks {
                  override fun onTextDelta(fullText: String) {
                    _uiState.update { st ->
                      if (currentTurnToken != turnToken || st.projectId != turnProjectId || st.activeThreadId != threadId) st
                      else {
                        st.copy(
                          messages =
                            st.messages.map { m ->
                              if (m.id == assistantPlaceholderId) m.copy(text = fullText) else m
                            }
                        )
                      }
                    }
                  }

                  override fun onToolActivitiesUpdated(activities: List<AiToolActivityItem>) {
                    _uiState.update { st ->
                      if (currentTurnToken != turnToken || st.projectId != turnProjectId || st.activeThreadId != threadId) st
                      else {
                        st.copy(
                          liveToolActivities = activities,
                          messages =
                            st.messages.map { m ->
                              if (m.id == assistantPlaceholderId) m.copy(toolActivities = activities) else m
                            },
                        )
                      }
                    }
                  }

                  override suspend fun awaitUserApproval(approval: AiPendingApproval): Boolean {
                    val deferred = CompletableDeferred<Boolean>()
                    pendingApprovalDeferred?.cancel()
                    pendingApprovalDeferred = deferred
                    _uiState.update { st ->
                      if (currentTurnToken != turnToken || st.projectId != turnProjectId) st
                      else {
                        st.copy(
                          pendingApproval =
                            approval.copy(
                              onDecision = { approved ->
                                deferred.complete(approved)
                                _uiState.update { s ->
                                  if (s.pendingApproval?.approvalId == approval.approvalId) s.copy(pendingApproval = null) else s
                                }
                              }
                            )
                        )
                      }
                    }
                    return try {
                      deferred.await()
                    } finally {
                      if (pendingApprovalDeferred === deferred) pendingApprovalDeferred = null
                      _uiState.update { s ->
                        if (s.pendingApproval?.approvalId == approval.approvalId) s.copy(pendingApproval = null) else s
                      }
                    }
                  }
                },
            )
        } finally {
          val finalResult = result
          if (!cancelledSilently) {
            val res = finalResult
            val finalAssistantMsg =
              when (res) {
                is VoltLabAgentResult.Success ->
                  AiChatMessage(
                    id = assistantPlaceholderId,
                    role = AiChatRole.ASSISTANT,
                    text = res.finalText,
                    toolActivities = res.toolActivities,
                    referencedComponents = res.referencedComponents,
                    replayExchanges = res.replayExchanges,
                    reasoningContent = res.reasoningContent,
                    isStreaming = false,
                    providerName = res.providerName,
                    modelId = res.modelId,
                  )
                is VoltLabAgentResult.Cancelled ->
                  AiChatMessage(
                    id = assistantPlaceholderId,
                    role = AiChatRole.ASSISTANT,
                    text = res.partialText,
                    toolActivities = res.toolActivities,
                    referencedComponents = res.referencedComponents,
                    replayExchanges = res.replayExchanges,
                    reasoningContent = res.reasoningContent,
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
                      if (res.partialText.isNotBlank()) "${res.partialText}\n\n${uiFmt("ai_err_prefix", "**Error:** %s", strings, res.message)}"
                      else res.message,
                    toolActivities = res.toolActivities,
                    replayExchanges = res.replayExchanges,
                    reasoningContent = res.reasoningContent,
                    isStreaming = false,
                    isError = true,
                    providerName = providerDesc.displayName,
                    modelId = modelId,
                  )
                null ->
                  AiChatMessage(
                    id = assistantPlaceholderId,
                    role = AiChatRole.ASSISTANT,
                    text = uiStr("ai_err_unexpected_body", "Assistant turn ended unexpectedly before completing.", strings),
                    isStreaming = false,
                    isError = true,
                    providerName = providerDesc.displayName,
                    modelId = modelId,
                  )
              }

            val finalMessagesForThread =
              (priorMessages + userMsg + finalAssistantMsg)
                .filterNot { it.role == AiChatRole.ASSISTANT && it.wasCancelled && it.text.isBlank() && it.toolActivities.isEmpty() }

            var saveError: String? = null
            var latestProjFile: AiProjectConversationsFile? = null
            withContext(Dispatchers.IO + NonCancellable) {
              threadPersistenceMutex.withLock {
                if (threadId !in deletedThreadIds) {
                  runCatching {
                    val loaded =
                      if (conversationsFile.projectId == turnProjectId) conversationsFile
                      else conversationRepository.loadProjectConversations(turnProjectId)
                    val filteredLoaded = loaded.copy(threads = loaded.threads.filterNot { it.id in deletedThreadIds })
                    val existingThread = filteredLoaded.threads.firstOrNull { it.id == threadId }
                    val preserveAutoTitle = existingThread?.isAutoGeneratedTitle == true && existingThread.title.isNotBlank()
                    val threadTitle =
                      if (preserveAutoTitle) existingThread!!.title
                      else AiChatTitleHelper.fallbackTitle(
                        finalMessagesForThread.firstOrNull { it.role == AiChatRole.USER }?.text.orEmpty(),
                        defaultThreadTitle,
                      )
                    val updatedThread =
                      AiConversationThread(
                        id = threadId,
                        projectId = turnProjectId,
                        title = threadTitle,
                        createdAtMillis = existingThread?.createdAtMillis ?: System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis(),
                        messages = finalMessagesForThread,
                        isAutoGeneratedTitle = preserveAutoTitle,
                        titleGeneratedAtMillis = if (preserveAutoTitle) existingThread?.titleGeneratedAtMillis else null,
                      )
                    val merged = conversationRepository.upsertThread(filteredLoaded.copy(projectId = turnProjectId), updatedThread)
                    conversationRepository.saveProjectConversations(merged, knownSecrets)
                    latestProjFile = merged
                  }.onFailure { err ->
                    saveError = err.message ?: uiStr("ai_err_save_conv", "Failed to save AI conversation.", strings)
                  }
                }
              }
            }

            val errorBannerText =
              when {
                res is VoltLabAgentResult.Failure -> res.message
                res == null -> uiStr("ai_err_unexpected", "Assistant turn ended unexpectedly.", strings)
                saveError != null -> saveError
                else -> null
              }
            val needsSetup =
              res is VoltLabAgentResult.Failure &&
                (res.kind == AiProviderErrorKind.MISSING_API_KEY ||
                  res.kind == AiProviderErrorKind.AUTH_FAILED ||
                  res.kind == AiProviderErrorKind.INVALID_ENDPOINT)

            val isSameActiveView = _uiState.value.projectId == turnProjectId
            if (isSameActiveView && threadId !in deletedThreadIds) {
              latestProjFile?.let { conversationsFile = it }
              _uiState.update { st ->
                if (st.projectId != turnProjectId || currentTurnToken != turnToken) {
                  st.copy(threads = latestProjFile?.threads ?: st.threads)
                } else {
                  st.copy(
                    activeThreadId = if (st.activeThreadId == threadId) threadId else st.activeThreadId,
                    threads = latestProjFile?.threads ?: st.threads,
                    messages = if (st.activeThreadId == threadId) finalMessagesForThread else st.messages,
                    isSending = false,
                    streamingMessageId = null,
                    pendingApproval = null,
                    errorBanner = errorBannerText,
                    needsSetupBanner = needsSetup || st.needsSetupBanner,
                    lastFailedPrompt = if (res is VoltLabAgentResult.Failure || res == null) cleanPrompt else null,
                  )
                }
              }
            }
            // Generate a concise, language-matched title for normal circuit editor chats (never AI Custom Labs).
            if (turnTutorContext == null && res is VoltLabAgentResult.Success && threadId !in deletedThreadIds) {
              val savedThread = latestProjFile?.threads?.firstOrNull { it.id == threadId }
              val needsAutoTitle = savedThread != null && !savedThread.isAutoGeneratedTitle
              val firstUserText = (priorMessages + userMsg).firstOrNull { it.role == AiChatRole.USER }?.text.orEmpty()
              val firstAssistantText = finalAssistantMsg.text
              if (needsAutoTitle && firstUserText.isNotBlank() && firstAssistantText.isNotBlank()) {
                scheduleConversationTitleGeneration(
                  projectId = turnProjectId,
                  threadId = threadId,
                  settings = normSettings,
                  apiKey = resolvedApiKey,
                  modelId = modelId,
                  userMessage = firstUserText,
                  assistantReply = firstAssistantText,
                  responseLanguageName = responseLanguageName,
                  defaultTitle = defaultThreadTitle,
                  knownSecrets = knownSecrets,
                )
              }
            }
          }

          _uiState.update { st ->
            if (currentTurnToken == turnToken) {
              st.copy(isSending = false, streamingMessageId = null, pendingApproval = null)
            } else st
          }
        }
      }
  }

  private fun scheduleConversationTitleGeneration(
    projectId: String,
    threadId: String,
    settings: AiSettings,
    apiKey: String?,
    modelId: String,
    userMessage: String,
    assistantReply: String,
    responseLanguageName: String,
    defaultTitle: String,
    knownSecrets: List<String>,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val fallback = AiChatTitleHelper.fallbackTitle(userMessage, defaultTitle)
      val rawTitle =
        runCatching {
          providerRouter.completeWithBoundedRetry(
            settings = settings,
            apiKey = apiKey,
            request =
              AiCompletionRequest(
                modelId = modelId,
                messages =
                  listOf(
                    AiProtocolMessage.System(AiChatTitleHelper.buildSystemPrompt(responseLanguageName)),
                    AiProtocolMessage.User(AiChatTitleHelper.buildUserPrompt(userMessage, assistantReply)),
                  ),
                tools = emptyList(),
                temperature = 0.2f,
                maxOutputTokens = 48,
                stream = false,
                timeoutSec = 20,
              ),
            onTextDelta = {},
          ).text
        }.getOrNull()

      val cleanTitle = AiChatTitleHelper.sanitizeTitle(rawTitle, fallback)
      val isAiTitle = !rawTitle.isNullOrBlank() && cleanTitle != fallback && cleanTitle.isNotBlank()
      if (!isAiTitle) return@launch

      var updatedFile: AiProjectConversationsFile? = null
      runCatching {
        threadPersistenceMutex.withLock {
          if (threadId !in deletedThreadIds) {
            val loaded =
              if (conversationsFile.projectId == projectId) conversationsFile
              else conversationRepository.loadProjectConversations(projectId)
            val target = loaded.threads.firstOrNull { it.id == threadId } ?: return@withLock
            if (target.isAutoGeneratedTitle) return@withLock
            val renamed =
              target.copy(
                title = cleanTitle,
                isAutoGeneratedTitle = true,
                titleGeneratedAtMillis = System.currentTimeMillis(),
              )
            val merged = conversationRepository.upsertThread(loaded.copy(projectId = projectId), renamed)
            conversationRepository.saveProjectConversations(merged, knownSecrets)
            if (conversationsFile.projectId == projectId || conversationsFile.projectId.isBlank()) {
              conversationsFile = merged
            }
            updatedFile = merged
          }
        }
      }

      updatedFile?.let { file ->
        if (_uiState.value.projectId == projectId) {
          _uiState.update { st ->
            if (st.projectId == projectId) st.copy(threads = file.threads) else st
          }
        }
      }
    }
  }

  fun cancelGeneration() {
    currentTurnToken++
    pendingApprovalDeferred?.complete(false)
    pendingApprovalDeferred = null
    activeTurnJob?.cancel()
    activeTurnJob = null
    _uiState.update { st ->
      st.copy(
        isSending = false,
        streamingMessageId = null,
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
    val prevFile = conversationsFile
    val target = prevFile.threads.firstOrNull { it.id == threadId } ?: return
    val currentProjId = _uiState.value.projectId
    val nextFile = prevFile.copy(activeThreadId = target.id)
    conversationsFile = nextFile
    _uiState.update {
      it.copy(
        activeThreadId = target.id,
        messages = target.messages,
        errorBanner = null,
      )
    }
    launchSafely {
      withContext(Dispatchers.IO) {
        threadPersistenceMutex.withLock {
          if (conversationsFile.projectId == currentProjId) {
            val secrets = keyVault.allKnownSecretValues()
            conversationRepository.saveProjectConversations(nextFile, secrets)
          }
        }
      }
    }
  }

  fun deleteThread(threadId: String) {
    val projectId = _uiState.value.projectId.ifBlank { return }
    deletedThreadIds.add(threadId)
    if (_uiState.value.activeThreadId == threadId && _uiState.value.isSending) {
      cancelGeneration()
    }
    val prevFile = conversationsFile
    val prevUi = _uiState.value
    // Optimistically remove from visible UI immediately so user cannot tap/send into deleted thread
    val optimisticThreads = prevUi.threads.filterNot { it.id == threadId }
    val nextActive =
      if (prevUi.activeThreadId == threadId) optimisticThreads.firstOrNull()
      else optimisticThreads.firstOrNull { it.id == prevUi.activeThreadId }
    conversationsFile = prevFile.copy(activeThreadId = nextActive?.id.orEmpty(), threads = optimisticThreads)
    _uiState.update { st ->
      if (st.projectId != projectId) st
      else {
        st.copy(
          activeThreadId = nextActive?.id.orEmpty(),
          threads = optimisticThreads,
          messages = nextActive?.messages.orEmpty(),
        )
      }
    }

    viewModelScope.launch {
      try {
        val next =
          withContext(Dispatchers.IO) {
            threadPersistenceMutex.withLock {
              conversationRepository.deleteThread(projectId, threadId)
            }
          }
        if (_uiState.value.projectId != projectId) return@launch
        conversationsFile = next
        val active = next.threads.firstOrNull { it.id == next.activeThreadId }
        _uiState.update {
          if (it.projectId != projectId) it
          else {
            it.copy(
              activeThreadId = active?.id.orEmpty(),
              threads = next.threads,
              messages = active?.messages.orEmpty(),
            )
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        deletedThreadIds.remove(threadId)
        if (_uiState.value.projectId == projectId) {
          conversationsFile = prevFile
          _uiState.update { st ->
            if (st.projectId != projectId) st
            else {
              st.copy(
                activeThreadId = prevUi.activeThreadId,
                threads = prevUi.threads,
                messages = prevUi.messages,
                errorBanner = e.message?.takeIf { it.isNotBlank() } ?: uiStr("ai_err_action_failed", "Failed to update AI state."),
              )
            }
          }
        }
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
    // Avoid silent stale state if already destroyed
  }
}

internal object AiChatTitleHelper {
  const val MAX_TITLE_CHARS = 56

  fun buildSystemPrompt(languageName: String): String =
    "Generate a concise 3-to-6-word conversation title in $languageName describing the electronics circuit chat. " +
      "Return ONLY the plain-text title. No quotes, no markdown, no bullets, no trailing punctuation, no explanation."

  fun buildUserPrompt(userMessage: String, assistantReply: String): String =
    "User: ${userMessage.trim().take(360)}\nAssistant: ${assistantReply.trim().take(360)}"

  fun fallbackTitle(userMessage: String, defaultTitle: String): String {
    val cleaned =
      userMessage
        .replace(Regex("""[\r\n\t]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trim('"', '\'', '`', '*', '#', '.', ',', ';', ':', '-', '—', '–')
    if (cleaned.isBlank()) return defaultTitle
    return if (cleaned.length <= 48) cleaned else cleaned.take(47).trimEnd() + "…"
  }

  fun sanitizeTitle(raw: String?, fallback: String): String {
    if (raw.isNullOrBlank()) return fallback
    val firstLine =
      raw
        .replace("\r\n", "\n")
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotBlank() }
        .orEmpty()
    val cleaned =
      firstLine
        .removePrefix("Title:")
        .removePrefix("title:")
        .replace(Regex("""[*_`#]+"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trim('"', '\'', '“', '”', '‘', '’', '«', '»', '「', '」', '.', ',', ';', ':', '-', '—', '–', '!', '?')
        .trim()
    if (cleaned.isBlank() || cleaned.length < 2) return fallback
    return if (cleaned.length <= MAX_TITLE_CHARS) cleaned else cleaned.take(MAX_TITLE_CHARS - 1).trimEnd() + "…"
  }
}
