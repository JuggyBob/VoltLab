package com.example.ai.tools

import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPendingMutationItem
import com.example.ai.network.AiToolSpec
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.LocalizedCatalogBundle
import com.example.model.ParameterSweepPoint
import com.example.model.SimulationSnapshot
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloEngine
import com.example.simulation.MonteCarloResult
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.TheveninResult
import com.example.simulation.TroubleshootingCoachEngine
import com.example.simulation.TroubleshootingCoachReport
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class CircuitMutationResult(
  val updatedProject: CircuitProject,
  val createdComponentIds: List<String> = emptyList(),
  val touchedComponentIds: List<String> = emptyList(),
  val summary: String = "",
)

sealed interface AiBatchApplyResult {
  data class Success(
    val newRevision: Long,
    val updatedProject: CircuitProject,
    val simulation: SimulationSnapshot,
    val createdComponentIds: List<String>,
    val touchedComponentIds: List<String>,
    val summary: String,
  ) : AiBatchApplyResult

  data class StaleRevision(
    val expectedRevision: Long,
    val actualRevision: Long,
  ) : AiBatchApplyResult

  data class ValidationFailure(
    val errorJson: String,
  ) : AiBatchApplyResult
}

data class WorkbenchStateSnapshot(
  val project: CircuitProject,
  val simulation: SimulationSnapshot,
  val circuitRevision: Long,
  val selectedComponentIds: Set<String>,
  val localization: LocalizedCatalogBundle? = null,
)

interface CircuitWorkbenchGateway {
  fun snapshot(): WorkbenchStateSnapshot

  suspend fun runSimulation(
    mode: AnalysisMode,
    durationSec: Double? = null,
    timeStepSec: Double? = null,
    acStartHz: Double? = null,
    acStopHz: Double? = null,
    acPointsPerDecade: Int? = null,
  ): Pair<Long, SimulationSnapshot>

  suspend fun runParameterSweep(
    componentId: String,
    paramKey: String,
    startVal: Double,
    stopVal: Double,
    steps: Int,
    logarithmic: Boolean,
    probeNetId: Int?,
  ): List<ParameterSweepPoint>

  suspend fun computeThevenin(
    netA: Int,
    netB: Int,
  ): TheveninResult

  suspend fun runMonteCarlo(config: MonteCarloConfig): MonteCarloResult {
    val st = snapshot()
    return MonteCarloEngine.run(st.project, config, st.localization)
  }

  fun analyzeOverstress(): CircuitOverstressSummary {
    val st = snapshot()
    return OverstressAnalyzer.analyze(st.project, st.simulation)
  }

  fun diagnoseTroubleshootingCoach(): TroubleshootingCoachReport {
    val st = snapshot()
    return TroubleshootingCoachEngine.analyze(st.project, st.simulation, st.localization)
  }

  suspend fun applyMutation(
    expectedRevision: Long,
    mutator: (CircuitProject) -> Result<CircuitMutationResult>,
  ): AiBatchApplyResult

  fun focusComponent(componentId: String)
}

sealed interface AiValidatedBatchOp {
  data class AddComponent(
    val tempRef: String?,
    val assignedId: String,
    val typeId: String,
    val label: String,
    val x: Float,
    val y: Float,
    val rotationDeg: Int,
    val params: Map<String, String>,
    val annotation: String,
  ) : AiValidatedBatchOp

  data class UpdateComponentParams(
    val targetRef: String,
    val newLabel: String?,
    val newAnnotation: String?,
    val updatedParams: Map<String, String>,
  ) : AiValidatedBatchOp

  data class MoveOrRotateComponent(
    val targetRef: String,
    val x: Float?,
    val y: Float?,
    val rotationDeg: Int?,
    val mirrored: Boolean?,
  ) : AiValidatedBatchOp

  data class RemoveComponent(
    val targetRef: String,
  ) : AiValidatedBatchOp

  data class ConnectWire(
    val fromRef: String,
    val fromPinId: String,
    val toRef: String,
    val toPinId: String,
    val colorTag: String,
  ) : AiValidatedBatchOp

  data class RemoveWire(
    val wireId: String,
  ) : AiValidatedBatchOp

  data class SetNetLabel(
    val netId: Int,
    val label: String,
  ) : AiValidatedBatchOp

  data object AutoArrangeCircuit : AiValidatedBatchOp

  data class CreateHierarchicalSubcircuit(
    val subcircuitId: String,
    val instanceId: String,
    val name: String,
    val shortPrefix: String,
    val componentIds: Set<String>,
  ) : AiValidatedBatchOp
}

data class AiValidatedMutationPlan(
  val toolName: String,
  val expectedRevision: Long,
  val operations: List<AiValidatedBatchOp>,
  val approvalItems: List<AiPendingMutationItem>,
  val summary: String,
  val hasDestructiveOps: Boolean,
)

enum class AiToolErrorCategory {
  INVALID_ARGUMENTS_JSON,
  MISSING_REQUIRED_PARAMETER,
  INVALID_PARAMETER_TYPE,
  INVALID_PARAMETER_VALUE,
  UNKNOWN_TOOL,
  COMPONENT_NOT_FOUND,
  UNKNOWN_COMPONENT_TYPE,
  UNSUPPORTED_PROPERTY,
  INVALID_PIN_ID,
  WIRE_NOT_FOUND,
  INVALID_CONNECTION,
  SIMULATION_FAILED,
  STALE_CIRCUIT_STATE,
  PERMISSION_DENIED,
  PERMISSION_DENIED_BY_USER,
  TOOL_TIMEOUT,
  INTERNAL_ERROR,
}

data class AiToolExecutionOutcome(
  val isError: Boolean,
  val resultJson: String,
  val activitySummary: String,
  val activityDetail: String = "",
  val referencedComponents: List<AiComponentRef> = emptyList(),
  val updatedRevision: Long? = null,
)

object AiToolErrorBuilder {
  fun build(
    category: AiToolErrorCategory,
    message: String,
    field: String? = null,
    expected: String? = null,
    received: String? = null,
    retryable: Boolean = true,
    circuitRevision: Long? = null,
    availableOptions: List<String> = emptyList(),
    extra: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null,
  ): String {
    val obj =
      buildJsonObject {
        put("success", false)
        put("errorCategory", category.name)
        put("message", message)
        if (field != null) put("field", field)
        if (expected != null) put("expected", expected)
        if (received != null) put("received", received)
        put("retryable", retryable)
        if (circuitRevision != null) put("circuitRevision", circuitRevision)
        if (availableOptions.isNotEmpty()) {
          put("availableOptions", JsonArray(availableOptions.take(25).map { JsonPrimitive(it) }))
        }
        if (extra != null) extra()
      }
    return obj.toString()
  }
}

sealed interface AiToolPrecheckResult {
  data class ReadyReadOnly(
    val toolName: String,
    val normalizedArgs: JsonObject,
  ) : AiToolPrecheckResult

  data class ReadyMutation(
    val plan: AiValidatedMutationPlan,
  ) : AiToolPrecheckResult

  data class ValidationError(
    val outcome: AiToolExecutionOutcome,
  ) : AiToolPrecheckResult
}

data class AiToolDefinitionEntry(
  val spec: AiToolSpec,
  val isMutating: Boolean,
  val isReadOnlyParallelSafe: Boolean,
)
