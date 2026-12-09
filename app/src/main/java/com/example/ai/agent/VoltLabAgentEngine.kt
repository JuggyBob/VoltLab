package com.example.ai.agent

import com.example.ai.model.AiChatMessage
import com.example.ai.model.AiChatRole
import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProviderCatalog
import com.example.ai.model.AiResponseStyle
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiToolActivityState
import com.example.ai.network.AiCompletionRequest
import com.example.ai.network.AiProtocolMessage
import com.example.ai.network.AiProviderErrorKind
import com.example.ai.network.AiProviderException
import com.example.ai.network.AiProviderRouter
import com.example.ai.security.AiSecretRedactor
import com.example.ai.tools.AiToolErrorBuilder
import com.example.ai.tools.AiToolErrorCategory
import com.example.ai.tools.AiToolExecutionOutcome
import com.example.ai.tools.AiToolPrecheckResult
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.VoltLabToolEngine
import com.example.ai.tools.VoltLabToolSchemas
import com.example.model.CircuitProject
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.UUID

interface VoltLabAgentCallbacks {
  fun onTextDelta(fullText: String)
  fun onToolActivitiesUpdated(activities: List<AiToolActivityItem>)
  suspend fun awaitUserApproval(approval: AiPendingApproval): Boolean
}

sealed interface VoltLabAgentResult {
  data class Success(
    val finalText: String,
    val toolActivities: List<AiToolActivityItem>,
    val referencedComponents: List<AiComponentRef>,
    val providerName: String,
    val modelId: String,
  ) : VoltLabAgentResult

  data class Cancelled(
    val partialText: String,
    val toolActivities: List<AiToolActivityItem>,
    val referencedComponents: List<AiComponentRef>,
  ) : VoltLabAgentResult

  data class Failure(
    val message: String,
    val kind: AiProviderErrorKind,
    val partialText: String,
    val toolActivities: List<AiToolActivityItem>,
  ) : VoltLabAgentResult
}

class VoltLabAgentEngine(
  private val providerRouter: AiProviderRouter,
  private val gateway: CircuitWorkbenchGateway,
  private val toolEngine: VoltLabToolEngine,
) {
  suspend fun runTurn(
    settings: AiSettings,
    apiKey: String?,
    historyMessages: List<AiChatMessage>,
    userPrompt: String,
    focusedComponent: AiComponentRef?,
    responseLanguageName: String,
    callbacks: VoltLabAgentCallbacks,
  ): VoltLabAgentResult {
    val providerDesc = AiProviderCatalog.find(settings.activeProvider)
    val modelId = settings.resolvedModelId()
    val knownSecrets = listOfNotNull(apiKey)
    val activities = mutableListOf<AiToolActivityItem>()
    val referencedMap = linkedMapOf<String, AiComponentRef>()
    focusedComponent?.let { referencedMap[it.componentId] = it }

    var latestStreamedText = ""
    val priorFailedToolNames = mutableSetOf<String>()
    val consecutiveIdenticalFailureCounts = mutableMapOf<String, Int>()
    var toolsDisabledFallback = false

    val protocolMessages = mutableListOf<AiProtocolMessage>()
    protocolMessages += AiProtocolMessage.System(buildSystemPrompt(settings, focusedComponent, responseLanguageName))
    for (msg in historyMessages.takeLast(14)) {
      if (msg.isError || msg.text.isBlank()) continue
      protocolMessages +=
        when (msg.role) {
          AiChatRole.USER -> AiProtocolMessage.User(msg.text)
          AiChatRole.ASSISTANT -> AiProtocolMessage.Assistant(msg.text)
        }
    }
    protocolMessages += AiProtocolMessage.User(buildUserTurnPayload(userPrompt, focusedComponent))

    val maxSteps = settings.maxToolSteps.coerceIn(1, 20)

    try {
      for (step in 1..maxSteps) {
        currentCoroutineContext().ensureActive()

        val allowMutations = settings.permissionMode != AiPermissionMode.EXPLAIN
        val toolsForTurn =
          if (settings.toolCallingEnabled && !toolsDisabledFallback) {
            VoltLabToolSchemas.specs(allowMutations = allowMutations)
          } else {
            emptyList()
          }
        val temperatureForTurn =
          if (AiProviderCatalog.isReasoningModelId(modelId)) null else settings.temperature

        val request =
          AiCompletionRequest(
            modelId = modelId,
            messages = protocolMessages.toList(),
            tools = toolsForTurn,
            temperature = temperatureForTurn,
            maxOutputTokens = settings.maxOutputTokens.coerceIn(256, 16384),
            stream = settings.streamingEnabled,
            timeoutSec = settings.requestTimeoutSec.coerceIn(10, 180),
          )

        val response =
          try {
            val sb = StringBuilder()
            providerRouter.completeWithBoundedRetry(settings, apiKey, request) { delta ->
              sb.append(delta)
              latestStreamedText = sb.toString()
              callbacks.onTextDelta(latestStreamedText)
            }
          } catch (e: AiProviderException) {
            if (e.kind == AiProviderErrorKind.TOOLS_UNSUPPORTED && toolsForTurn.isNotEmpty() && step == 1) {
              toolsDisabledFallback = true
              activities +=
                AiToolActivityItem(
                  id = UUID.randomUUID().toString(),
                  toolName = "tool_mode",
                  summary = "Model declined tool calling; answering with circuit summary only",
                  state = AiToolActivityState.RETRY_RECOVERED,
                )
              callbacks.onToolActivitiesUpdated(activities.toList())
              val noToolReq = request.copy(tools = emptyList())
              val sbFallback = StringBuilder()
              providerRouter.completeWithBoundedRetry(settings, apiKey, noToolReq) { delta ->
                sbFallback.append(delta)
                latestStreamedText = sbFallback.toString()
                callbacks.onTextDelta(latestStreamedText)
              }
            } else {
              throw e
            }
          }

        currentCoroutineContext().ensureActive()

        if (response.text.isNotBlank() && response.text != latestStreamedText) {
          latestStreamedText = response.text
          callbacks.onTextDelta(latestStreamedText)
        }

        protocolMessages +=
          AiProtocolMessage.Assistant(
            text = response.text,
            toolCalls = response.toolCalls,
            reasoningContent = response.reasoningContent,
          )

        if (response.toolCalls.isEmpty()) {
          val finalComps = mergeReferencedComponents(response.text, referencedMap, gateway.snapshot().project)
          return VoltLabAgentResult.Success(
            finalText = response.text.ifBlank { latestStreamedText },
            toolActivities = activities.toList(),
            referencedComponents = finalComps,
            providerName = providerDesc.displayName,
            modelId = modelId,
          )
        }

        // Process tool calls cleanly: precheck all -> execute parallel read-only -> gate & run mutations
        val indexedCalls = response.toolCalls.mapIndexed { idx, call -> idx to call }
        val prechecks = indexedCalls.map { (idx, call) -> idx to toolEngine.precheck(call, settings.permissionMode) }
        val outcomesByIdx = arrayOfNulls<AiToolExecutionOutcome>(response.toolCalls.size)

        // Register initial UI activities
        val activityIdxByCallIdx = mutableMapOf<Int, Int>()
        for ((idx, call) in indexedCalls) {
          val pre = prechecks[idx].second
          val initialSummary =
            when (pre) {
              is AiToolPrecheckResult.ReadyReadOnly -> "Running ${call.name}..."
              is AiToolPrecheckResult.ReadyMutation -> "Preparing: ${pre.plan.summary}"
              is AiToolPrecheckResult.ValidationError -> pre.outcome.activitySummary
            }
          val item =
            AiToolActivityItem(
              id = UUID.randomUUID().toString(),
              toolName = call.name,
              summary = initialSummary,
              state = if (pre is AiToolPrecheckResult.ValidationError) AiToolActivityState.FAILED else AiToolActivityState.RUNNING,
              detail = if (pre is AiToolPrecheckResult.ValidationError) pre.outcome.activityDetail else "",
            )
          activityIdxByCallIdx[idx] = activities.size
          activities += item
        }
        callbacks.onToolActivitiesUpdated(activities.toList())

        // 1. Handle immediate validation errors + loop guards
        val readOnlyReady = mutableListOf<Pair<Int, AiToolPrecheckResult.ReadyReadOnly>>()
        val mutationReady = mutableListOf<Pair<Int, AiToolPrecheckResult.ReadyMutation>>()

        for ((idx, pre) in prechecks) {
          val call = response.toolCalls[idx]
          val callSig = "${call.name}:${call.rawArgumentsJson.trim()}"
          val repeatCount = consecutiveIdenticalFailureCounts[callSig] ?: 0
          if (repeatCount >= 3) {
            val guardedOutcome =
              AiToolExecutionOutcome(
                isError = true,
                resultJson =
                  AiToolErrorBuilder.build(
                    category = AiToolErrorCategory.INVALID_PARAMETER_VALUE,
                    message = "Repeated identical failing call '$callSig' 3 times. Stop repeating identical arguments; either fix the error fields or explain the issue to the user.",
                    retryable = false,
                    circuitRevision = gateway.snapshot().circuitRevision,
                  ),
                activitySummary = "Stopped repeated failing ${call.name} call",
              )
            outcomesByIdx[idx] = guardedOutcome
            updateActivity(activities, activityIdxByCallIdx.getValue(idx), guardedOutcome, AiToolActivityState.FAILED, repeatCount + 1)
            continue
          }

          when (pre) {
            is AiToolPrecheckResult.ValidationError -> {
              outcomesByIdx[idx] = pre.outcome
              priorFailedToolNames += call.name
              consecutiveIdenticalFailureCounts[callSig] = repeatCount + 1
              updateActivity(activities, activityIdxByCallIdx.getValue(idx), pre.outcome, AiToolActivityState.FAILED, repeatCount + 1)
            }
            is AiToolPrecheckResult.ReadyReadOnly -> readOnlyReady += idx to pre
            is AiToolPrecheckResult.ReadyMutation -> mutationReady += idx to pre
          }
        }
        callbacks.onToolActivitiesUpdated(activities.toList())

        // 2. Execute read-only tools (parallelizable ones concurrently; analysis solvers sequentially)
        val parallelReads = readOnlyReady.filter { VoltLabToolSchemas.find(it.second.toolName)?.isReadOnlyParallelSafe == true }
        val sequentialReads = readOnlyReady.filter { VoltLabToolSchemas.find(it.second.toolName)?.isReadOnlyParallelSafe != true }

        if (parallelReads.size > 1) {
          val results =
            coroutineScope {
              parallelReads.map { (idx, ready) ->
                async { idx to toolEngine.executeReadOnly(ready) }
              }.awaitAll()
            }
          for ((idx, outcome) in results) {
            recordOutcome(idx, response.toolCalls[idx], outcome, outcomesByIdx, activities, activityIdxByCallIdx, priorFailedToolNames, consecutiveIdenticalFailureCounts, referencedMap)
          }
          callbacks.onToolActivitiesUpdated(activities.toList())
        } else {
          for ((idx, ready) in parallelReads) {
            currentCoroutineContext().ensureActive()
            val outcome = toolEngine.executeReadOnly(ready)
            recordOutcome(idx, response.toolCalls[idx], outcome, outcomesByIdx, activities, activityIdxByCallIdx, priorFailedToolNames, consecutiveIdenticalFailureCounts, referencedMap)
            callbacks.onToolActivitiesUpdated(activities.toList())
          }
        }

        for ((idx, ready) in sequentialReads) {
          currentCoroutineContext().ensureActive()
          val outcome = toolEngine.executeReadOnly(ready)
          recordOutcome(idx, response.toolCalls[idx], outcome, outcomesByIdx, activities, activityIdxByCallIdx, priorFailedToolNames, consecutiveIdenticalFailureCounts, referencedMap)
          callbacks.onToolActivitiesUpdated(activities.toList())
        }

        // 3. Execute mutating tools (respecting Assist approval & Build destructive guard)
        if (mutationReady.isNotEmpty()) {
          val needsApproval =
            settings.permissionMode == AiPermissionMode.ASSIST ||
              (settings.permissionMode == AiPermissionMode.BUILD &&
                settings.confirmDestructiveInBuildMode &&
                mutationReady.any { it.second.plan.hasDestructiveOps })

          var approved = true
          if (needsApproval) {
            val combinedItems = mutationReady.flatMap { it.second.plan.approvalItems }
            val approval =
              AiPendingApproval(
                approvalId = UUID.randomUUID().toString(),
                expectedRevision = mutationReady.first().second.plan.expectedRevision,
                title = if (combinedItems.size == 1) combinedItems.first().actionTitle else "Review ${combinedItems.size} circuit edits",
                summary = mutationReady.joinToString("; ") { it.second.plan.summary },
                items = combinedItems,
                onDecision = {},
              )
            approved = callbacks.awaitUserApproval(approval)
          }

          currentCoroutineContext().ensureActive()

          if (!approved) {
            for ((idx, pre) in mutationReady) {
              val rejOutcome =
                AiToolExecutionOutcome(
                  isError = true,
                  resultJson =
                    AiToolErrorBuilder.build(
                      category = AiToolErrorCategory.PERMISSION_DENIED_BY_USER,
                      message = "User declined applying '${pre.plan.summary}'. Respect this rejection: do NOT re-request the same edit unless the user asks.",
                      retryable = false,
                      circuitRevision = gateway.snapshot().circuitRevision,
                    ),
                  activitySummary = "Edit rejected by user: ${pre.plan.summary}",
                )
              outcomesByIdx[idx] = rejOutcome
              updateActivity(activities, activityIdxByCallIdx.getValue(idx), rejOutcome, AiToolActivityState.REJECTED, 1)
            }
            callbacks.onToolActivitiesUpdated(activities.toList())
          } else {
            var expectedRev = mutationReady.first().second.plan.expectedRevision
            for ((idx, pre) in mutationReady) {
              currentCoroutineContext().ensureActive()
              val adjustedPlan = pre.plan.copy(expectedRevision = expectedRev)
              val outcome = toolEngine.executeApprovedMutation(adjustedPlan)
              outcome.updatedRevision?.let { expectedRev = it }
              recordOutcome(idx, response.toolCalls[idx], outcome, outcomesByIdx, activities, activityIdxByCallIdx, priorFailedToolNames, consecutiveIdenticalFailureCounts, referencedMap)
              callbacks.onToolActivitiesUpdated(activities.toList())
            }
          }
        }

        // Feed every tool result back to the model cleanly
        val turnToolResults =
          response.toolCalls.mapIndexed { idx, call ->
            val out = outcomesByIdx[idx]
              ?: AiToolExecutionOutcome(
                isError = true,
                resultJson = AiToolErrorBuilder.build(AiToolErrorCategory.INTERNAL_ERROR, "Missing tool execution outcome."),
                activitySummary = "Internal tool error",
              )
            com.example.ai.network.AiToolExecutionMessage(
              toolCallId = call.id,
              toolName = call.name,
              resultJson = out.resultJson,
              isError = out.isError,
            )
          }
        protocolMessages += AiProtocolMessage.ToolResults(turnToolResults)
      }

      // If maxToolSteps reached while model kept requesting tools, do one final tool-less summary pass
      currentCoroutineContext().ensureActive()
      protocolMessages +=
        AiProtocolMessage.User(
          "Tool step budget ($maxSteps) reached. Provide your clear engineering conclusion now based solely on the verified tool results above, and state any remaining checks needed."
        )
      val finalReq =
        AiCompletionRequest(
          modelId = modelId,
          messages = protocolMessages.toList(),
          tools = emptyList(),
          temperature = if (AiProviderCatalog.isReasoningModelId(modelId)) null else settings.temperature,
          maxOutputTokens = settings.maxOutputTokens.coerceIn(256, 16384),
          stream = settings.streamingEnabled,
          timeoutSec = settings.requestTimeoutSec.coerceIn(10, 180),
        )
      val sbFinal = StringBuilder()
      val finalResp =
        providerRouter.completeWithBoundedRetry(settings, apiKey, finalReq) { delta ->
          sbFinal.append(delta)
          latestStreamedText = sbFinal.toString()
          callbacks.onTextDelta(latestStreamedText)
        }
      val answerText = finalResp.text.ifBlank { latestStreamedText }
      val finalComps = mergeReferencedComponents(answerText, referencedMap, gateway.snapshot().project)
      return VoltLabAgentResult.Success(
        finalText = answerText,
        toolActivities = activities.toList(),
        referencedComponents = finalComps,
        providerName = providerDesc.displayName,
        modelId = modelId,
      )
    } catch (_: CancellationException) {
      val partialComps = mergeReferencedComponents(latestStreamedText, referencedMap, gateway.snapshot().project)
      return VoltLabAgentResult.Cancelled(
        partialText = latestStreamedText,
        toolActivities = activities.toList(),
        referencedComponents = partialComps,
      )
    } catch (e: AiProviderException) {
      return VoltLabAgentResult.Failure(
        message = AiSecretRedactor.redact(e.message, knownSecrets),
        kind = e.kind,
        partialText = latestStreamedText,
        toolActivities = activities.toList(),
      )
    } catch (e: Exception) {
      return VoltLabAgentResult.Failure(
        message = AiSecretRedactor.redact(e.message ?: "Unexpected assistant error.", knownSecrets),
        kind = AiProviderErrorKind.INVALID_RESPONSE,
        partialText = latestStreamedText,
        toolActivities = activities.toList(),
      )
    }
  }

  private fun recordOutcome(
    idx: Int,
    call: com.example.ai.network.AiToolCall,
    outcome: AiToolExecutionOutcome,
    outcomesByIdx: Array<AiToolExecutionOutcome?>,
    activities: MutableList<AiToolActivityItem>,
    activityIdxByCallIdx: Map<Int, Int>,
    priorFailedToolNames: MutableSet<String>,
    consecutiveFailures: MutableMap<String, Int>,
    referencedMap: LinkedHashMap<String, AiComponentRef>,
  ) {
    outcomesByIdx[idx] = outcome
    outcome.referencedComponents.forEach { referencedMap[it.componentId] = it }
    val sig = "${call.name}:${call.rawArgumentsJson.trim()}"
    val actIdx = activityIdxByCallIdx.getValue(idx)
    if (outcome.isError) {
      priorFailedToolNames += call.name
      val count = (consecutiveFailures[sig] ?: 0) + 1
      consecutiveFailures[sig] = count
      updateActivity(activities, actIdx, outcome, AiToolActivityState.FAILED, count)
    } else {
      consecutiveFailures.remove(sig)
      val finalState =
        if (call.name in priorFailedToolNames) AiToolActivityState.RETRY_RECOVERED
        else AiToolActivityState.SUCCEEDED
      updateActivity(activities, actIdx, outcome, finalState, 1)
    }
  }

  private fun updateActivity(
    activities: MutableList<AiToolActivityItem>,
    actIdx: Int,
    outcome: AiToolExecutionOutcome,
    state: AiToolActivityState,
    attempts: Int,
  ) {
    val prev = activities[actIdx]
    activities[actIdx] =
      prev.copy(
        summary = outcome.activitySummary,
        state = state,
        detail = outcome.activityDetail,
        attemptCount = attempts,
      )
  }

  private fun mergeReferencedComponents(
    text: String,
    toolRefs: Map<String, AiComponentRef>,
    project: CircuitProject,
  ): List<AiComponentRef> {
    val result = linkedMapOf<String, AiComponentRef>()
    result.putAll(toolRefs)
    for (comp in project.components) {
      if (comp.label.length >= 2 && Regex("\\b${Regex.escape(comp.label)}\\b").containsMatchIn(text)) {
        result[comp.id] = AiComponentRef(comp.id, comp.label, comp.typeId)
      }
    }
    return result.values.toList()
  }

  private fun buildSystemPrompt(
    settings: AiSettings,
    focusedComponent: AiComponentRef?,
    responseLanguageName: String,
  ): String {
    val snap = gateway.snapshot()
    val proj = snap.project
    val sim = snap.simulation
    val styleInstruction =
      when (settings.responseStyle) {
        AiResponseStyle.CONCISE -> "Keep explanations crisp, direct, and focused on actionable engineering numbers."
        AiResponseStyle.BALANCED -> "Give clear, well-structured engineering explanations with formulas and key values."
        AiResponseStyle.TEACHING -> "Explain underlying electronics principles step-by-step alongside exact values and intuition."
      }
    val modeInstruction =
      when (settings.permissionMode) {
        AiPermissionMode.EXPLAIN ->
          "Permission Mode is EXPLAIN (READ-ONLY): you may inspect the circuit and run simulations/analyses, but you MUST NOT mutate the circuit."
        AiPermissionMode.ASSIST ->
          "Permission Mode is ASSIST: inspect and analyze freely. Circuit modifications automatically prompt the user for confirmation before taking effect. Use apply_circuit_edits when building or rewiring multiple parts at once."
        AiPermissionMode.BUILD ->
          "Permission Mode is BUILD: inspect, run simulations, and apply circuit edits directly to help the user build or repair circuits."
      }

    return buildString {
      appendLine("You are VoltLab AI, an electronics and circuit design assistant embedded inside VoltLab.")
      appendLine("Respond in $responseLanguageName unless the user writes in another language.")
      appendLine(styleInstruction)
      appendLine(modeInstruction)
      appendLine("Engineering accuracy rules:")
      appendLine("- ALWAYS inspect the actual circuit with tools instead of guessing component IDs, pin IDs, values, or node voltages.")
      appendLine("- Never fabricate simulation outputs or claim a circuit edit succeeded unless a tool confirmed success.")
      appendLine("- When referencing components, cite their exact schematic label (e.g., R1, C2, U1).")
      appendLine("- Render mathematical expressions in clean LaTeX using inline \$...\$ or display \$\$...\$\$ syntax.")
      appendLine("- Before adding components or wires, verify valid typeIds and pin IDs via list_available_component_types if unsure.")
      if (settings.includeCircuitContextAutomatically) {
        appendLine()
        appendLine("Current Workspace Snapshot:")
        appendLine("- Project: ${proj.name} (id=${proj.id}, revision=${snap.circuitRevision})")
        appendLine("- Topology: ${proj.components.size} components, ${proj.wires.size} wires, mode=${proj.simulationSettings.analysisMode.name}")
        if (settings.includeSimulationValuesInContext && proj.components.isNotEmpty()) {
          appendLine("- Simulation Status: ${sim.status.name}, converged=${sim.converged}, totalPower=${UnitFormatter.formatSI(sim.totalPowerWatts, "W")}")
          if (sim.errorMessage != null) appendLine("- Solver Error: ${sim.errorMessage}")
          if (sim.warnings.isNotEmpty()) {
            appendLine("- Warnings: ${sim.warnings.joinToString("; ") { "${it.title}: ${it.message}" }}")
          }
        }
        if (focusedComponent != null) {
          appendLine("- Selected Component Focus: ${focusedComponent.label} (id=${focusedComponent.componentId}, typeId=${focusedComponent.typeId})")
        }
      }
    }
  }

  private fun buildUserTurnPayload(
    userPrompt: String,
    focusedComponent: AiComponentRef?,
  ): String {
    return if (focusedComponent != null) {
      "[Focused component on canvas: ${focusedComponent.label}, componentId=${focusedComponent.componentId}, typeId=${focusedComponent.typeId}]\n\n$userPrompt"
    } else {
      userPrompt
    }
  }
}
