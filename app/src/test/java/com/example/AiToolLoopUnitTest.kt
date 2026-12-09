package com.example

import com.example.ai.agent.VoltLabAgentCallbacks
import com.example.ai.agent.VoltLabAgentEngine
import com.example.ai.agent.VoltLabAgentResult
import com.example.ai.model.AiComponentRef
import com.example.ai.model.AiPendingApproval
import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.model.AiToolActivityItem
import com.example.ai.model.AiToolActivityState
import com.example.ai.network.AiHttpResponse
import com.example.ai.network.AiHttpTransport
import com.example.ai.network.AiProviderErrorKind
import com.example.ai.network.AiProviderRouter
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.CircuitMutationResult
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.VoltLabToolEngine
import com.example.ai.tools.WorkbenchStateSnapshot
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.TheveninResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiToolLoopUnitTest {

  private class InMemoryCircuitGateway(initialProject: CircuitProject) : CircuitWorkbenchGateway {
    private val simulator = CircuitSimulator()
    private var revision: Long = 1L
    private var project: CircuitProject = initialProject
    private fun simulate(proj: CircuitProject): SimulationSnapshot =
      when (proj.simulationSettings.analysisMode) {
        AnalysisMode.DC_OP -> simulator.solveDcOperatingPoint(proj)
        AnalysisMode.AC_SWEEP -> simulator.runAcAnalysis(proj)
        AnalysisMode.TRANSIENT -> {
          simulator.reset()
          simulator.runTransientBatch(proj, proj.simulationSettings.durationSec.coerceAtMost(0.02))
        }
      }

    private var simulation: SimulationSnapshot = simulate(initialProject)
    var focusedComponentId: String? = null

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

  private fun dividerProject(): CircuitProject =
    CircuitProject(
      id = "div_proj",
      name = "Voltage Divider 10V",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "10")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1000")),
          PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "1000")),
          PlacedComponent("g1", "ground", "GND", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "r2", "p1"),
          Wire("w3", "r2", "p2", "v1", "neg"),
          Wire("w4", "v1", "neg", "g1", "gnd"),
        ),
    )

  private class ScriptedOpenAiTransport(
    private val responder: suspend (turnIndex: Int, bodyJson: String) -> AiHttpResponse,
  ) : AiHttpTransport {
    var turnCounter = 0
    val recordedRequests = mutableListOf<String>()

    override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")

    override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
      recordedRequests += bodyJson
      val currentTurn = ++turnCounter
      return responder(currentTurn, bodyJson)
    }

    override suspend fun postSseStream(
      url: String,
      headers: Map<String, String>,
      bodyJson: String,
      timeoutSec: Int,
      onEvent: suspend (String?, String) -> Unit,
    ) = postJson(url, headers, bodyJson, timeoutSec)
  }

  private fun toolCallResponse(vararg calls: Triple<String, String, String>): AiHttpResponse {
    val callsJson =
      calls.joinToString(",") { (id, name, argsJson) ->
        val escapedArgs = Json.encodeToString(kotlinx.serialization.serializer(), argsJson)
        """{"id":"$id","type":"function","function":{"name":"$name","arguments":$escapedArgs}}"""
      }
    return AiHttpResponse(
      200,
      """{"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":null,"tool_calls":[$callsJson]}}]}""",
    )
  }

  private fun finalAnswerResponse(text: String): AiHttpResponse {
    val escaped = Json.encodeToString(kotlinx.serialization.serializer(), text)
    return AiHttpResponse(
      200,
      """{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":$escaped}}]}""",
    )
  }

  private fun noopCallbacks(approvalDecision: Boolean = true): VoltLabAgentCallbacks =
    object : VoltLabAgentCallbacks {
      override fun onTextDelta(fullText: String) {}
      override fun onToolActivitiesUpdated(activities: List<AiToolActivityItem>) {}
      override suspend fun awaitUserApproval(approval: AiPendingApproval): Boolean = approvalDecision
    }

  @Test
  fun happyPath_runsInspectionSimulationTheveninAndSweepTools() = runBlocking {
    val gw = InMemoryCircuitGateway(dividerProject())
    val transport =
      ScriptedOpenAiTransport { turn, _ ->
        when (turn) {
          1 ->
            toolCallResponse(
              Triple("c1", "get_circuit_overview", "{}"),
              Triple("c2", "list_nets_and_wires", "{}"),
            )
          2 ->
            toolCallResponse(
              Triple("c3", "run_simulation_analysis", """{"analysisMode":"DC_OP"}"""),
              Triple("c4", "compute_thevenin_equivalent", """{"netA":2,"netB":0}"""),
              Triple("c5", "run_parameter_sweep", """{"componentId":"r2","paramKey":"resistance","startVal":1000,"stopVal":3000,"steps":3}"""),
            )
          else -> finalAnswerResponse("Midpoint voltage for R1 and R2 is **5.00 V**.")
        }
      }
    val engine = VoltLabAgentEngine(AiProviderRouter(transport), gw, VoltLabToolEngine(gw))
    val result =
      engine.runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Analyze the voltage divider",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(),
      )

    assertTrue(result is VoltLabAgentResult.Success)
    val ok = result as VoltLabAgentResult.Success
    assertTrue(ok.finalText.contains("5.00 V"))
    assertEquals(5, ok.toolActivities.size)
    assertTrue(ok.toolActivities.all { it.state == AiToolActivityState.SUCCEEDED })
    assertTrue(ok.referencedComponents.any { it.label == "R1" })
  }

  @Test
  fun selfCorrectionLoop_recoversFromMalformedJsonUnknownToolInvalidIdAndInvalidPin() = runBlocking {
    val gw = InMemoryCircuitGateway(dividerProject())
    val transport =
      ScriptedOpenAiTransport { turn, body ->
        when (turn) {
          1 ->
            toolCallResponse(
              Triple("bad_json", "inspect_component", "{broken_json"),
              Triple("bad_tool", "nonexistent_tool", "{}"),
              Triple("bad_id", "inspect_component", """{"componentId":"R999"}"""),
            )
          2 -> {
            // Verify structured errors were returned to the model in turn 2 request
            assertTrue(body.contains("INVALID_ARGUMENTS_JSON"))
            assertTrue(body.contains("UNKNOWN_TOOL"))
            assertTrue(body.contains("COMPONENT_NOT_FOUND"))
            // Model now retries with valid componentId
            toolCallResponse(
              Triple("good_id", "inspect_component", """{"componentId":"r1"}"""),
              Triple("bad_pin", "connect_wire", """{"fromComponentId":"r1","fromPinId":"wrongPin","toComponentId":"r2","toPinId":"p1"}"""),
            )
          }
          3 -> {
            assertTrue(body.contains("INVALID_PIN_ID"))
            finalAnswerResponse("Recovered after validating R1.")
          }
          else -> finalAnswerResponse("Done")
        }
      }

    val engine = VoltLabAgentEngine(AiProviderRouter(transport), gw, VoltLabToolEngine(gw))
    val res =
      engine.runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, permissionMode = AiPermissionMode.BUILD, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Inspect and test recovery",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(),
      )
    assertTrue(res is VoltLabAgentResult.Success)
    val ok = res as VoltLabAgentResult.Success
    assertTrue(ok.toolActivities.any { it.toolName == "inspect_component" && it.state == AiToolActivityState.RETRY_RECOVERED })
  }

  @Test
  fun explainMode_blocksMutationsAndOmitsMutatingSchemas() = runBlocking {
    val gw = InMemoryCircuitGateway(dividerProject())
    val transport =
      ScriptedOpenAiTransport { turn, body ->
        if (turn == 1) {
          // Mutating tools must NOT even be advertised in EXPLAIN mode
          assertFalse(body.contains("update_component_params"))
          // Even if the model hallucinates calling one, engine blocks it cleanly
          toolCallResponse(Triple("m1", "update_component_params", """{"componentId":"r1","params":{"resistance":"2200"}}"""))
        } else {
          assertTrue(body.contains("PERMISSION_DENIED"))
          finalAnswerResponse("Cannot modify circuit in Explain mode.")
        }
      }
    val engine = VoltLabAgentEngine(AiProviderRouter(transport), gw, VoltLabToolEngine(gw))
    val res =
      engine.runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, permissionMode = AiPermissionMode.EXPLAIN, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Change R1 to 2.2k",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(),
      )
    assertTrue(res is VoltLabAgentResult.Success)
    // Resistance stayed untouched at 1000
    assertEquals("1000", gw.snapshot().project.components.first { it.id == "r1" }.params["resistance"])
  }

  @Test
  fun assistMode_respectsApprovalRejectionAndCommitsApproval() = runBlocking {
    // Rejection path
    val gwReject = InMemoryCircuitGateway(dividerProject())
    var approvalShown = false
    val transportReject =
      ScriptedOpenAiTransport { turn, body ->
        when (turn) {
          1 -> toolCallResponse(Triple("u1", "update_component_params", """{"componentId":"r2","params":{"resistance":"4700"}}"""))
          else -> {
            assertTrue(body.contains("PERMISSION_DENIED_BY_USER"))
            finalAnswerResponse("Understood, I did not apply the change.")
          }
        }
      }
    val resReject =
      VoltLabAgentEngine(AiProviderRouter(transportReject), gwReject, VoltLabToolEngine(gwReject)).runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, permissionMode = AiPermissionMode.ASSIST, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Change R2 to 4.7k",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks =
          object : VoltLabAgentCallbacks {
            override fun onTextDelta(fullText: String) {}
            override fun onToolActivitiesUpdated(activities: List<AiToolActivityItem>) {}
            override suspend fun awaitUserApproval(approval: AiPendingApproval): Boolean {
              approvalShown = true
              return false
            }
          },
      )
    assertTrue(approvalShown)
    assertTrue(resReject is VoltLabAgentResult.Success)
    assertEquals("1000", gwReject.snapshot().project.components.first { it.id == "r2" }.params["resistance"])
    assertTrue((resReject as VoltLabAgentResult.Success).toolActivities.any { it.state == AiToolActivityState.REJECTED })

    // Approval path
    val gwApprove = InMemoryCircuitGateway(dividerProject())
    val transportApprove =
      ScriptedOpenAiTransport { turn, body ->
        when (turn) {
          1 -> toolCallResponse(Triple("u2", "update_component_params", """{"componentId":"r2","params":{"resistance":"3000"}}"""))
          else -> {
            assertTrue(body.contains("componentCount"))
            finalAnswerResponse("Updated R2 to 3k Ohm.")
          }
        }
      }
    val resApprove =
      VoltLabAgentEngine(AiProviderRouter(transportApprove), gwApprove, VoltLabToolEngine(gwApprove)).runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, permissionMode = AiPermissionMode.ASSIST, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Change R2 to 3k",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(approvalDecision = true),
      )
    assertTrue(resApprove is VoltLabAgentResult.Success)
    assertEquals("3000", gwApprove.snapshot().project.components.first { it.id == "r2" }.params["resistance"])
  }

  @Test
  fun buildMode_executesBatchTempRefEditsAndCatchesStaleRevisionAndRunawayLoop() = runBlocking {
    // 1. Atomic multi-op batch edit with tempRef
    val emptyProj = CircuitProject(id = "empty_build", name = "Build Test")
    val gw = InMemoryCircuitGateway(emptyProj)
    val transport =
      ScriptedOpenAiTransport { turn, _ ->
        when (turn) {
          1 ->
            toolCallResponse(
              Triple(
                "batch1",
                "apply_circuit_edits",
                """{
                  "operations": [
                    {"op":"add_component","tempRef":"src","typeId":"dc_voltage_source","x":-4,"y":0,"params":{"voltage":"5"}},
                    {"op":"add_component","tempRef":"res","typeId":"resistor","x":0,"y":0,"params":{"resistance":"1000"}},
                    {"op":"add_component","tempRef":"gnd","typeId":"ground","x":-4,"y":4},
                    {"op":"connect_wire","fromTempRef":"src","fromPinId":"pos","toTempRef":"res","toPinId":"p1"},
                    {"op":"connect_wire","fromTempRef":"res","fromPinId":"p2","toTempRef":"src","toPinId":"neg"},
                    {"op":"connect_wire","fromTempRef":"src","fromPinId":"neg","toTempRef":"gnd","toPinId":"gnd"}
                  ]
                }""",
              )
            )
          else -> finalAnswerResponse("Built 5V + 1k circuit.")
        }
      }
    val res =
      VoltLabAgentEngine(AiProviderRouter(transport), gw, VoltLabToolEngine(gw)).runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, permissionMode = AiPermissionMode.BUILD, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Build a 5V source feeding a 1k resistor to ground",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(),
      )
    assertTrue(res is VoltLabAgentResult.Success)
    assertEquals(3, gw.snapshot().project.components.size)
    assertEquals(3, gw.snapshot().project.wires.size)
    assertTrue(gw.snapshot().simulation.converged)
    assertFalse(gw.snapshot().simulation.status == SimulationStatus.ERROR)

    // 2. Stale revision detection
    val outdatedSnap = gw.snapshot().copy(circuitRevision = 1L)
    val precheck =
      com.example.ai.tools.VoltLabMutationPlanner.precheckMutation(
        "update_component_params",
        Json.parseToJsonElement(
          """{"componentId":"${gw.snapshot().project.components.first { it.typeId == "resistor" }.id}","params":{"resistance":"2000"}}"""
        ).jsonObject,
        outdatedSnap,
      ) as com.example.ai.tools.AiToolPrecheckResult.ReadyMutation
    val staleResult = VoltLabToolEngine(gw).executeApprovedMutation(precheck.plan)
    assertTrue(staleResult.isError)
    assertTrue(staleResult.resultJson.contains("STALE_CIRCUIT_STATE"))

    // 3. Identical failing call 3-repeat loop guard
    val loopGw = InMemoryCircuitGateway(dividerProject())
    val loopTransport =
      ScriptedOpenAiTransport { turn, _ ->
        if (turn <= 5) {
          toolCallResponse(Triple("rep_$turn", "inspect_component", """{"componentId":"missing_forever"}"""))
        } else {
          finalAnswerResponse("Stopped after loop guard.")
        }
      }
    val loopRes =
      VoltLabAgentEngine(AiProviderRouter(loopTransport), loopGw, VoltLabToolEngine(loopGw)).runTurn(
        settings = AiSettings(activeProvider = AiProviderId.OPENAI, maxToolSteps = 6, streamingEnabled = false),
        apiKey = "sk-test",
        historyMessages = emptyList(),
        userPrompt = "Loop test",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(),
      )
    assertTrue(loopRes is VoltLabAgentResult.Success)
    assertTrue((loopRes as VoltLabAgentResult.Success).toolActivities.any { it.summary.contains("Stopped repeated") })
  }

  @Test
  fun failedSolverDiagnostics_toolsUnsupportedFallback_andCancellationWorkCleanly() = runBlocking {
    // 1. Broken circuit missing ground & source -> run_simulation_analysis reports SIMULATION_FAILED cleanly
    val noGround =
      CircuitProject(
        id = "no_gnd",
        name = "No Ground",
        components =
          listOf(
            PlacedComponent("r1", "resistor", "R1", 0f, 0f, params = mapOf("resistance" to "1000")),
            PlacedComponent("r2", "resistor", "R2", 4f, 0f, params = mapOf("resistance" to "2200")),
          ),
        wires = listOf(Wire("w1", "r1", "p2", "r2", "p1")),
      )
    val gw = InMemoryCircuitGateway(noGround)
    val simOutcome =
      VoltLabToolEngine(gw).executeReadOnly(
        com.example.ai.tools.AiToolPrecheckResult.ReadyReadOnly(
          "run_simulation_analysis",
          Json.parseToJsonElement("""{"analysisMode":"DC_OP"}""").jsonObject,
        )
      )
    assertFalse(simOutcome.isError)
    assertTrue(simOutcome.resultJson.contains("\"success\":false"))
    assertTrue(simOutcome.resultJson.contains("SIMULATION_FAILED"))

    // 2. TOOLS_UNSUPPORTED fallback answers without tools on step 1
    var sawToolsField = false
    val noToolsTransport =
      object : AiHttpTransport {
        var calls = 0
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          calls++
          if (calls == 1) {
            sawToolsField = bodyJson.contains("\"tools\"")
            return AiHttpResponse(400, """{"error":{"message":"This model does not support tool calling."}}""")
          }
          assertFalse(bodyJson.contains("\"tools\""))
          return finalAnswerResponse("Fallback summary without tools.")
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ) = postJson(url, headers, bodyJson, timeoutSec)
      }
    val fallbackRes =
      VoltLabAgentEngine(AiProviderRouter(noToolsTransport), gw, VoltLabToolEngine(gw)).runTurn(
        settings =
          AiSettings(
            activeProvider = AiProviderId.CUSTOM,
            streamingEnabled = false,
            providerConfigs =
              mapOf(
                AiProviderId.CUSTOM to
                  com.example.ai.model.AiProviderConfig(
                    baseUrlOverride = "https://custom.local/v1",
                    selectedModelId = "custom-llama",
                  )
              ),
          ),
        apiKey = null,
        historyMessages = emptyList(),
        userPrompt = "Explain",
        focusedComponent = null,
        responseLanguageName = "English",
        callbacks = noopCallbacks(),
      )
    assertTrue(sawToolsField)
    assertTrue(fallbackRes is VoltLabAgentResult.Success)

    // 3. Coroutine cancellation safely returns Cancelled without crashing
    val slowTransport =
      object : AiHttpTransport {
        override suspend fun get(url: String, headers: Map<String, String>, timeoutSec: Int) = AiHttpResponse(200, "{}")
        override suspend fun postJson(url: String, headers: Map<String, String>, bodyJson: String, timeoutSec: Int): AiHttpResponse {
          delay(5_000)
          return finalAnswerResponse("Too late")
        }

        override suspend fun postSseStream(
          url: String,
          headers: Map<String, String>,
          bodyJson: String,
          timeoutSec: Int,
          onEvent: suspend (String?, String) -> Unit,
        ) = postJson(url, headers, bodyJson, timeoutSec)
      }
    val cancelEngine = VoltLabAgentEngine(AiProviderRouter(slowTransport), gw, VoltLabToolEngine(gw))
    val deferred =
      async {
        cancelEngine.runTurn(
          settings = AiSettings(activeProvider = AiProviderId.OPENAI, streamingEnabled = false),
          apiKey = "sk-test",
          historyMessages = emptyList(),
          userPrompt = "Slow call",
          focusedComponent = null,
          responseLanguageName = "English",
          callbacks = noopCallbacks(),
        )
      }
    delay(50)
    deferred.cancel(CancellationException("User pressed stop"))
    // Ensure cancellation propagates/completes cleanly
    assertTrue(deferred.isCancelled)
  }
}
