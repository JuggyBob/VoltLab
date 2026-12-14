package com.example

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiToolActivityItem
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.CircuitMutationResult
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.agent.VoltLabAgentCallbacks
import com.example.ai.tools.WorkbenchStateSnapshot
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshot
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.TheveninResult

internal class InMemoryCircuitGateway(
  initialProject: CircuitProject,
  var focusedComponentId: String? = null,
) : CircuitWorkbenchGateway {
  private val simulator = CircuitSimulator()
  private var revision: Long = 1L
  var project: CircuitProject = initialProject
    private set
  private var simulation: SimulationSnapshot = simulate(initialProject)

  private fun simulate(proj: CircuitProject): SimulationSnapshot =
    when (proj.simulationSettings.analysisMode) {
      AnalysisMode.DC_OP -> simulator.solveDcOperatingPoint(proj)
      AnalysisMode.AC_SWEEP -> simulator.runAcAnalysis(proj)
      AnalysisMode.TRANSIENT -> {
        simulator.reset()
        simulator.runTransientBatch(proj, proj.simulationSettings.durationSec.coerceAtMost(0.02))
      }
    }

  fun bumpRevisionExternally() {
    revision++
  }

  override fun snapshot(): WorkbenchStateSnapshot =
    WorkbenchStateSnapshot(
      project = project,
      simulation = simulation,
      circuitRevision = revision,
      selectedComponentIds = focusedComponentId?.let { setOf(it) } ?: emptySet(),
    )

  override suspend fun runSimulation(
    mode: AnalysisMode,
    durationSec: Double?,
    timeStepSec: Double?,
    acStartHz: Double?,
    acStopHz: Double?,
    acPointsPerDecade: Int?,
  ): Pair<Long, SimulationSnapshot> {
    val updatedSettings =
      project.simulationSettings.copy(
        analysisMode = mode,
        durationSec = durationSec ?: project.simulationSettings.durationSec,
        timeStepSec = timeStepSec ?: project.simulationSettings.timeStepSec,
        acStartHz = acStartHz ?: project.simulationSettings.acStartHz,
        acStopHz = acStopHz ?: project.simulationSettings.acStopHz,
        acPointsPerDecade = acPointsPerDecade ?: project.simulationSettings.acPointsPerDecade,
      )
    project = project.copy(simulationSettings = updatedSettings)
    simulation = simulate(project)
    revision++
    return revision to simulation
  }

  override suspend fun runParameterSweep(
    componentId: String,
    paramKey: String,
    startVal: Double,
    stopVal: Double,
    steps: Int,
    logarithmic: Boolean,
    probeNetId: Int?,
  ): List<ParameterSweepPoint> =
    simulator.runParameterSweep(project, componentId, paramKey, startVal, stopVal, steps, logarithmic, probeNetId)

  override suspend fun computeThevenin(netA: Int, netB: Int): TheveninResult =
    EquivalentCircuitSolver.computeTheveninNorton(project, netA, netB)

  override suspend fun runMonteCarlo(config: com.example.simulation.MonteCarloConfig): com.example.simulation.MonteCarloResult =
    com.example.simulation.MonteCarloEngine.run(project, config)

  override fun analyzeOverstress(): com.example.simulation.CircuitOverstressSummary =
    com.example.simulation.OverstressAnalyzer.analyze(project, simulation)

  override fun diagnoseTroubleshootingCoach(): com.example.simulation.TroubleshootingCoachReport =
    com.example.simulation.TroubleshootingCoachEngine.analyze(project, simulation)

  override suspend fun applyMutation(
    expectedRevision: Long,
    mutator: (CircuitProject) -> Result<CircuitMutationResult>,
  ): AiBatchApplyResult {
    if (expectedRevision != revision) {
      return AiBatchApplyResult.StaleRevision(expectedRevision, revision)
    }
    val res = mutator(project).getOrElse {
      return AiBatchApplyResult.ValidationFailure("""{"success":false,"errorCategory":"INTERNAL_ERROR","message":"${it.message}"}""")
    }
    project = res.updatedProject
    simulation = simulate(project)
    revision++
    return AiBatchApplyResult.Success(
      newRevision = revision,
      updatedProject = project,
      simulation = simulation,
      createdComponentIds = res.createdComponentIds,
      touchedComponentIds = res.touchedComponentIds,
      summary = res.summary,
    )
  }

  override fun focusComponent(componentId: String) {
    focusedComponentId = componentId
  }
}

internal fun sampleDividerProject(
  id: String = "div_proj",
  name: String = "Voltage Divider 10V",
  vSource: String = "10",
  r1Val: String = "1000",
  r2Val: String = "1000",
  r1PowerRating: String? = null,
): CircuitProject {
  val r1Params = buildMap {
    put("resistance", r1Val)
    if (r1PowerRating != null) put("powerRating", r1PowerRating)
  }
  val r2Params = buildMap {
    put("resistance", r2Val)
    if (r1PowerRating != null) put("powerRating", "0.25")
  }
  return CircuitProject(
    id = id,
    name = name,
    components =
      listOf(
        PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to vSource)),
        PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = r1Params),
        PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = r2Params),
        PlacedComponent("g1", "ground", "GND", -4f, 4f),
      ),
    wires =
      listOf(
        Wire("w1", "v1", "pos", "r1", "p1"),
        Wire("w2", "r1", "p2", "r2", "p1"),
        Wire("w3", "r2", "p2", "v1", "neg"),
        Wire("w4", "v1", "neg", "g1", "gnd"),
      ),
    simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
  )
}

internal fun noopAiCallbacks(approvalDecision: Boolean = true): VoltLabAgentCallbacks =
  object : VoltLabAgentCallbacks {
    override fun onTextDelta(fullText: String) {}
    override fun onToolActivitiesUpdated(activities: List<AiToolActivityItem>) {}
    override suspend fun awaitUserApproval(approval: AiPendingApproval): Boolean = approvalDecision
  }

internal fun ComposeContentTestRule.skipOnboardingIfShown() {
  waitUntil(timeoutMillis = 5000) {
    onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty() ||
      onAllNodesWithText("VoltLab Workbench").fetchSemanticsNodes().isNotEmpty()
  }
  if (onAllNodesWithTag("onboarding_skip_btn").fetchSemanticsNodes().isNotEmpty()) {
    onNodeWithTag("onboarding_skip_btn").performClick()
    waitUntil(timeoutMillis = 5000) {
      onAllNodesWithText("VoltLab Workbench").fetchSemanticsNodes().isNotEmpty()
    }
  }
  waitForIdle()
}
