package com.example.ai.tools

import com.example.editor.EditorViewModel
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ParameterSweepPoint
import com.example.model.SimulationSnapshot
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloResult
import com.example.simulation.TheveninResult
import com.example.simulation.TroubleshootingCoachReport

class EditorViewModelWorkbenchGateway(
  private val editorViewModel: EditorViewModel,
) : CircuitWorkbenchGateway {
  override fun snapshot(): WorkbenchStateSnapshot {
    val state = editorViewModel.uiState.value
    return WorkbenchStateSnapshot(
      project = state.project,
      simulation = state.simulation,
      circuitRevision = state.circuitRevision,
      selectedComponentIds = state.selectedComponentIds,
      localization = editorViewModel.currentLocalizationBundle(),
    )
  }

  override suspend fun runSimulation(
    mode: AnalysisMode,
    durationSec: Double?,
    timeStepSec: Double?,
    acStartHz: Double?,
    acStopHz: Double?,
    acPointsPerDecade: Int?,
  ): Pair<Long, SimulationSnapshot> =
    editorViewModel.runSimulationForAi(
      mode = mode,
      durationSec = durationSec,
      timeStepSec = timeStepSec,
      acStartHz = acStartHz,
      acStopHz = acStopHz,
      acPointsPerDecade = acPointsPerDecade,
    )

  override suspend fun runParameterSweep(
    componentId: String,
    paramKey: String,
    startVal: Double,
    stopVal: Double,
    steps: Int,
    logarithmic: Boolean,
    probeNetId: Int?,
  ): List<ParameterSweepPoint> =
    editorViewModel.runParameterSweepForAi(
      componentId = componentId,
      paramKey = paramKey,
      startVal = startVal,
      stopVal = stopVal,
      steps = steps,
      logarithmic = logarithmic,
      probeNetId = probeNetId,
    )

  override suspend fun computeThevenin(
    netA: Int,
    netB: Int,
  ): TheveninResult = editorViewModel.computeTheveninForAi(netA, netB)

  override suspend fun runMonteCarlo(config: MonteCarloConfig): MonteCarloResult =
    editorViewModel.runMonteCarloForAi(config)

  override fun analyzeOverstress(): CircuitOverstressSummary =
    editorViewModel.computeOverstressForAi()

  override fun diagnoseTroubleshootingCoach(): TroubleshootingCoachReport =
    editorViewModel.computeCoachForAi()

  override suspend fun applyMutation(
    expectedRevision: Long,
    mutator: (CircuitProject) -> Result<CircuitMutationResult>,
  ): AiBatchApplyResult = editorViewModel.applyAiBatchMutation(expectedRevision, mutator)

  override fun focusComponent(componentId: String) {
    editorViewModel.focusComponentFromAi(componentId)
  }
}
