package com.example

import com.example.ai.model.AiPermissionMode
import com.example.ai.model.AiProviderId
import com.example.ai.model.AiSettings
import com.example.ai.network.AiToolCall
import com.example.ai.tools.AiBatchApplyResult
import com.example.ai.tools.AiToolPrecheckResult
import com.example.ai.tools.CircuitMutationResult
import com.example.ai.tools.CircuitWorkbenchGateway
import com.example.ai.tools.VoltLabToolEngine
import com.example.ai.tools.WorkbenchStateSnapshot
import com.example.breadboard.BreadboardEngine
import com.example.layout.AutoLayoutEngine
import com.example.model.AnalysisMode
import com.example.model.BreadboardLayoutState
import com.example.model.BreadboardPartPlacement
import com.example.model.CircuitProject
import com.example.model.ComponentToleranceSpec
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.ParameterSweepPoint
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshot
import com.example.model.SubcircuitPinMapping
import com.example.model.SubcircuitPortSide
import com.example.model.ToleranceDistribution
import com.example.model.Wire
import com.example.sharing.QrCodeGenerator
import com.example.simulation.CircuitSimulator
import com.example.simulation.ComponentToleranceEngine
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloEngine
import com.example.simulation.MonteCarloResult
import com.example.simulation.MonteCarloTarget
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.StressLevel
import com.example.simulation.SubcircuitExpander
import com.example.simulation.TheveninResult
import com.example.simulation.TroubleshootingCoachEngine
import com.example.spice.SpiceCodec
import com.example.spice.SpiceDiagnosticSeverity
import com.example.vision.DraftConfidence
import com.example.vision.PhotoCircuitReconstructor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FeatureExpansionTest {

  private fun voltageDividerProject(
    vSource: String = "10",
    r1Val: String = "1k",
    r2Val: String = "1k",
    r1PowerRating: String = "0.25",
  ): CircuitProject =
    sampleDividerProject(
      id = "test_div",
      name = "Divider",
      vSource = vSource,
      r1Val = r1Val,
      r2Val = r2Val,
      r1PowerRating = r1PowerRating,
    )

  // --- Feature A: Monte Carlo & Tolerance Analysis ---

  @Test
  fun `monte carlo with identical seed produces deterministic identical statistics`() = runBlocking {
    val proj =
      voltageDividerProject(vSource = "10", r1Val = "1k", r2Val = "1k").copy(
        tolerances =
          mapOf(
            "r1" to ComponentToleranceSpec("r1", "resistance", 5.0, ToleranceDistribution.UNIFORM),
            "r2" to ComponentToleranceSpec("r2", "resistance", 5.0, ToleranceDistribution.UNIFORM),
          )
      )
    val cfg = MonteCarloConfig(trialCount = 25, seed = 1337L, analysisMode = AnalysisMode.DC_OP, target = MonteCarloTarget.NODE_VOLTAGE)
    val r1 = MonteCarloEngine.run(proj, cfg)
    val r2 = MonteCarloEngine.run(proj, cfg)

    assertEquals(25, r1.succeededTrials)
    assertEquals(r1.samples, r2.samples)
    assertEquals(r1.meanValue, r2.meanValue, 1e-12)
    assertEquals(r1.stdDevValue, r2.stdDevValue, 1e-12)
    assertEquals(r1.p50Value, r2.p50Value, 1e-12)
    assertTrue(r1.worstCaseLow <= r1.minValue + 1e-9)
    assertTrue(r1.worstCaseHigh >= r1.maxValue - 1e-9)
  }

  @Test
  fun `tolerance sampler honors uniform and normal bounds strictly`() {
    val uniformSpec = ComponentToleranceSpec("r1", "resistance", 10.0, ToleranceDistribution.UNIFORM)
    val normalSpec = ComponentToleranceSpec("r1", "resistance", 10.0, ToleranceDistribution.NORMAL)
    val rng = Random(99L)
    repeat(200) {
      val uVal = ComponentToleranceEngine.samplePerturbedValue(1000.0, uniformSpec, rng)
      val nVal = ComponentToleranceEngine.samplePerturbedValue(1000.0, normalSpec, rng)
      assertTrue("Uniform sample out of +-10% range: $uVal", uVal in 900.0..1100.0)
      assertTrue("Normal sample out of +-10% clamped band: $nVal", nVal in 900.0..1100.0)
    }
  }

  @Test
  fun `monte carlo stops promptly on coroutine cancellation`() = runBlocking {
    val proj = voltageDividerProject()
    val cfg = MonteCarloConfig(trialCount = 200, seed = 7L, analysisMode = AnalysisMode.TRANSIENT)
    var maxCompletedSeen = 0
    lateinit var job: Deferred<MonteCarloResult>
    job =
      async {
        MonteCarloEngine.run(proj, cfg) { completed, _ ->
          maxCompletedSeen = completed
          if (completed >= 5) {
            job.cancel(CancellationException("user cancelled"))
          }
        }
      }
    var caught = false
    try {
      job.await()
    } catch (_: CancellationException) {
      caught = true
    }
    assertTrue(caught)
    assertTrue("Expected Monte Carlo to abort early, completed=$maxCompletedSeen", maxCompletedSeen < 200)
  }

  // --- Feature B: Power Dissipation & Overstress Detection ---

  @Test
  fun `overstress analyzer classifies safe approaching exceeding and unknown accurately`() {
    val proj =
      CircuitProject(
        id = "stress_test",
        name = "Stress Test",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -6f, 0f, params = mapOf("voltage" to "10")),
            // 100 ohm directly across 10V -> P = 1.0W > 0.25W rating -> EXCEEDING
            PlacedComponent("r_hot", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "100", "powerRating" to "0.25")),
            // 470 ohm across 10V -> P = 0.2127W / 0.25W = 85.1% -> APPROACHING (>=80%)
            PlacedComponent("r_warm", "resistor", "R2", 0f, 0f, params = mapOf("resistance" to "470", "powerRating" to "0.25")),
            // 10k ohm across 10V -> P = 0.01W / 0.25W = 4% -> SAFE
            PlacedComponent("r_cool", "resistor", "R3", 0f, 2f, params = mapOf("resistance" to "10k", "powerRating" to "0.25")),
            PlacedComponent("g1", "ground", "GND1", -6f, 5f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r_hot", "p1"),
            Wire("w2", "r_hot", "p2", "g1", "gnd"),
            Wire("w3", "v1", "pos", "r_warm", "p1"),
            Wire("w4", "r_warm", "p2", "g1", "gnd"),
            Wire("w5", "v1", "pos", "r_cool", "p1"),
            Wire("w6", "r_cool", "p2", "g1", "gnd"),
            Wire("w7", "v1", "neg", "g1", "gnd"),
          ),
      )

    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val summary = OverstressAnalyzer.analyze(proj, snap)

    assertEquals(StressLevel.EXCEEDING, summary.reportsByComponentId["r_hot"]?.overallStatus)
    assertEquals(StressLevel.APPROACHING, summary.reportsByComponentId["r_warm"]?.overallStatus)
    assertEquals(StressLevel.SAFE, summary.reportsByComponentId["r_cool"]?.overallStatus)
    assertTrue(summary.exceedingCount >= 1)
    assertTrue(summary.approachingCount >= 1)
    // Digital logic gate has no fake invented wattage limit
    val digitalProj =
      CircuitProject(
        id = "dig_unknown",
        name = "Unknown",
        components = listOf(PlacedComponent("u1", "and_gate", "U1", 0f, 0f)),
      )
    val digSummary = OverstressAnalyzer.analyze(digitalProj, SimulationSnapshot())
    assertEquals(StressLevel.UNKNOWN, digSummary.reportsByComponentId["u1"]?.overallStatus)
  }

  // --- Feature C: Bidirectional SPICE Netlist Import & Export ---

  @Test
  fun `spice codec exports and imports passives sources diodes subcircuits and reports diagnostics`() {
    val div = voltageDividerProject(vSource = "12", r1Val = "2.2k", r2Val = "4.7k")
    val exported = SpiceCodec.exportNetlist(div)
    assertTrue(exported.contains("R1 "))
    assertTrue(exported.contains("R2 "))
    assertTrue(exported.contains("DC 12"))

    val customSpice =
      """
      * RC Lowpass + Subcircuit + Unknown Directive Test
      .PARAM RLOAD=4.7k
      .SUBCKT ATTEN IN OUT GND
      RA IN OUT 1k
      RB OUT GND 1k
      .ENDS ATTEN
      V1 IN 0 DC 10
      R1 IN N1 1000
      C1 N1 0 1u
      D1 N1 0 D_GEN
      R2 N1 0 {RLOAD}
      X1 N1 N2 0 ATTEN
      .MODEL D_GEN D(IS=1e-14 N=1.0)
      .TRAN 100u 20m
      .MYSTERY_DIRECTIVE FOOBAR
      .END
      """.trimIndent()

    val res = SpiceCodec.importNetlist(customSpice, "Test Spice")
    assertTrue(res.project.components.any { it.typeId == "resistor" && it.label.equals("R1", true) })
    assertTrue(res.project.components.any { it.typeId == "resistor" && it.label.equals("R2", true) && it.params["resistance"] == "4700" })
    assertTrue(res.project.components.any { it.typeId == "capacitor" })
    assertTrue(res.project.components.any { it.typeId == "diode" })
    assertTrue(res.project.subcircuitDefinitions.any { it.name.equals("ATTEN", ignoreCase = true) })
    assertTrue(res.supportedCount >= 6)
    assertTrue(res.diagnostics.any { it.severity == SpiceDiagnosticSeverity.UNSUPPORTED && it.rawLine.contains("MYSTERY_DIRECTIVE") })
  }

  // --- Feature D: Hierarchical Subcircuits & MNA Expansion ---

  @Test
  fun `hierarchical subcircuit expander isolates internal nodes per instance and solves accurately`() {
    // Define a 2:1 resistive divider block: IN -> R_top(1k) -> OUT -> R_bot(1k) -> GND
    val blockDef =
      HierarchicalSubcircuitDef(
        id = "sub_div2",
        name = "Half Divider",
        shortPrefix = "DIV",
        pins =
          listOf(
            SubcircuitPinMapping("p_in", "IN", "sr1", "p1", SubcircuitPortSide.LEFT),
            SubcircuitPinMapping("p_out", "OUT", "sr1", "p2", SubcircuitPortSide.RIGHT),
            SubcircuitPinMapping("p_gnd", "GND", "sr2", "p2", SubcircuitPortSide.RIGHT),
          ),
        internalComponents =
          listOf(
            PlacedComponent("sr1", "resistor", "Ra", 0f, -1f, params = mapOf("resistance" to "1k")),
            PlacedComponent("sr2", "resistor", "Rb", 0f, 1f, params = mapOf("resistance" to "1k")),
          ),
        internalWires = listOf(Wire("sw1", "sr1", "p2", "sr2", "p1")),
      )

    // Place TWO instances fed by 12V and 6V respectively
    val top =
      CircuitProject(
        id = "hier_test",
        name = "Two Subcircuits",
        subcircuitDefinitions = listOf(blockDef),
        components =
          listOf(
            PlacedComponent("v12", "dc_voltage_source", "V1", -8f, -3f, params = mapOf("voltage" to "12")),
            PlacedComponent("v6", "dc_voltage_source", "V2", -8f, 3f, params = mapOf("voltage" to "6")),
            PlacedComponent("blk1", HierarchicalSubcircuitDef.TYPE_ID, "DIV1", 0f, -3f, customComponentId = "sub_div2", params = mapOf("subcircuitId" to "sub_div2")),
            PlacedComponent("blk2", HierarchicalSubcircuitDef.TYPE_ID, "DIV2", 0f, 3f, customComponentId = "sub_div2", params = mapOf("subcircuitId" to "sub_div2")),
            PlacedComponent("tp1", "test_point", "TP1", 6f, -3f),
            PlacedComponent("tp2", "test_point", "TP2", 6f, 3f),
            PlacedComponent("g1", "ground", "GND1", -8f, 8f),
          ),
        wires =
          listOf(
            Wire("w1", "v12", "pos", "blk1", "p_in"),
            Wire("w2", "blk1", "p_out", "tp1", "tp"),
            Wire("w3", "blk1", "p_gnd", "g1", "gnd"),
            Wire("w4", "v12", "neg", "g1", "gnd"),
            Wire("w5", "v6", "pos", "blk2", "p_in"),
            Wire("w6", "blk2", "p_out", "tp2", "tp"),
            Wire("w7", "blk2", "p_gnd", "g1", "gnd"),
            Wire("w8", "v6", "neg", "g1", "gnd"),
          ),
      )

    val expanded = SubcircuitExpander.expand(top)
    assertEquals(4, expanded.flatProject.components.count { it.typeId == "resistor" })
    val snap = CircuitSimulator().solveDcOperatingPoint(top)
    assertTrue(snap.converged)
    val tp1V = snap.pinStates["tp1" to "tp"]?.voltage ?: 0.0
    val tp2V = snap.pinStates["tp2" to "tp"]?.voltage ?: 0.0
    assertEquals(6.0, tp1V, 0.05)
    assertEquals(3.0, tp2V, 0.05)

    // Recursion / depth guard: nested depth > MAX_HIERARCHY_DEPTH does not infinite-loop
    val selfRec =
      HierarchicalSubcircuitDef(
        id = "self_rec",
        name = "Recursive",
        internalComponents = listOf(PlacedComponent("inner", HierarchicalSubcircuitDef.TYPE_ID, "REC", 0f, 0f, customComponentId = "self_rec")),
      )
    val badProj =
      CircuitProject(
        id = "rec_proj",
        name = "Rec",
        subcircuitDefinitions = listOf(selfRec),
        components = listOf(PlacedComponent("outer", HierarchicalSubcircuitDef.TYPE_ID, "REC0", 0f, 0f, customComponentId = "self_rec")),
      )
    val guarded = SubcircuitExpander.expand(badProj)
    assertTrue(guarded.expansionErrors.isNotEmpty())
  }

  // --- Feature E: Interactive Breadboard ---

  @Test
  fun `breadboard engine syncs layout creates strip wires and detects strip shorts`() {
    val div = voltageDividerProject()
    val synced = BreadboardEngine.ensureSynchronizedLayout(div)
    assertEquals(div.components.count { it.typeId != "ground" && it.typeId != "junction" }, synced.placements.size)
    assertEquals(0, BreadboardEngine.detectStripShorts(synced, div).size)

    // Force both leads of R1 into the exact same tie strip column (A5, E5)
    val r1Placement = BreadboardPartPlacement("r1", mapOf("p1" to "A5", "p2" to "E5"))
    val shortedLayout = synced.copy(placements = synced.placements + ("r1" to r1Placement))
    val shorts = BreadboardEngine.detectStripShorts(shortedLayout, div)
    assertEquals(1, shorts.size)
    assertEquals("T_5", shorts.first().stripId)

    // Verify wire sync bridges pins placed on identical strip or connected via jumper
    val simple =
      CircuitProject(
        id = "bb_sync",
        name = "BB Sync",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", 0f, 0f),
            PlacedComponent("r1", "resistor", "R1", 4f, 0f),
          ),
      )
    val manualBb =
      BreadboardLayoutState(
        placements =
          mapOf(
            "v1" to BreadboardPartPlacement("v1", mapOf("pos" to "A2", "neg" to "BN2")),
            "r1" to BreadboardPartPlacement("r1", mapOf("p1" to "D2", "p2" to "BN8")),
          )
      )
    val updated = BreadboardEngine.syncProjectWiresFromBreadboard(simple, manualBb)
    val conn = ConnectivityAnalyzer.analyzeProject(updated)
    assertEquals(conn.netByTerminal["v1" to "pos"], conn.netByTerminal["r1" to "p1"])
    assertNotNull(conn.groundNetId)
  }

  // --- Feature F: Photo-to-Circuit Reconstruction & Vision Gate ---

  @Test
  fun `photo reconstructor parses draft json builds project and blocks non-vision models`() {
    val rawOutput =
      """
      Here is the reconstructed circuit:
      ```json
      {
        "proposedName": "Bench LED Driver",
        "summary": "5V supply with 330 ohm resistor driving red LED",
        "overallConfidence": "HIGH",
        "parts": [
          {"refId": "V1", "label": "V1", "typeId": "dc_voltage_source", "primaryParamKey": "voltage", "primaryParamValue": "5", "confidence": "HIGH"},
          {"refId": "R1", "label": "R1", "typeId": "resistor", "primaryParamKey": "resistance", "primaryParamValue": "330", "confidence": "MEDIUM"},
          {"refId": "D1", "label": "LED1", "typeId": "led", "primaryParamKey": "color", "primaryParamValue": "Red", "confidence": "LOW", "note": "polarity faint"}
        ],
        "connections": [
          {"fromRefId": "V1", "fromPinId": "pos", "toRefId": "R1", "toPinId": "p1"},
          {"fromRefId": "R1", "fromPinId": "p2", "toRefId": "D1", "toPinId": "anode"}
        ],
        "ambiguities": ["LED cathode ground wire partially cropped"]
      }
      ```
      """.trimIndent()

    val draft = PhotoCircuitReconstructor.parseDraftJson(rawOutput)
    assertEquals("Bench LED Driver", draft.proposedName)
    assertEquals(DraftConfidence.HIGH, draft.overallConfidence)
    assertEquals(3, draft.parts.size)
    assertEquals(2, draft.connections.size)
    assertEquals(1, draft.ambiguities.size)

    val proj = PhotoCircuitReconstructor.buildNewProject(draft)
    assertEquals(3, proj.components.size)
    assertEquals(2, proj.wires.size)

    val blockedSettings =
      AiSettings(
        activeProvider = AiProviderId.ALIBABA_CLOUD,
        providerConfigs = mapOf(AiProviderId.ALIBABA_CLOUD to com.example.ai.model.AiProviderConfig(selectedModelId = "qwen3-max")),
      )
    val check = PhotoCircuitReconstructor.checkVisionCapability(blockedSettings)
    assertFalse(check.supported)
    assertTrue(check.reason?.contains("vision", ignoreCase = true) == true)
  }

  // --- Feature G: Smart Auto-Arrange ---

  @Test
  fun `auto layout arranges cluttered overlapping circuit with zero overlaps and intact topology`() {
    val stacked =
      CircuitProject(
        id = "messy",
        name = "Messy",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", 0f, 0f),
            PlacedComponent("r1", "resistor", "R1", 0.5f, 0.2f),
            PlacedComponent("r2", "resistor", "R2", 1.0f, -0.3f),
            PlacedComponent("c1", "capacitor", "C1", 0.2f, 0.4f),
            PlacedComponent("g1", "ground", "GND1", 0.1f, -0.2f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "r2", "p1"),
            Wire("w3", "r2", "p2", "c1", "p1"),
            Wire("w4", "c1", "p2", "g1", "gnd"),
            Wire("w5", "v1", "neg", "g1", "gnd"),
          ),
      )

    val plan = AutoLayoutEngine.plan(stacked)
    assertTrue(plan.movedComponents > 0)
    assertTrue(plan.overlapsBefore > 0)
    assertEquals(0, plan.overlapsAfter)
    assertEquals(stacked.components.map { it.id }.toSet(), plan.updatedProject.components.map { it.id }.toSet())
    assertEquals(stacked.wires.size, plan.updatedProject.wires.size)
  }

  // --- Feature H: Troubleshooting Coach ---

  @Test
  fun `troubleshooting coach distinguishes confirmed faults from possible causes without mutating circuit`() {
    val ungroundedOpen =
      CircuitProject(
        id = "coach_test",
        name = "Broken",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", 0f, 0f, params = mapOf("voltage" to "9")),
            PlacedComponent("r1", "resistor", "R1", 4f, 0f, params = mapOf("resistance" to "100")),
          ),
        wires = listOf(Wire("w1", "v1", "pos", "r1", "p1")),
      )
    val beforeCopy = ungroundedOpen.copy()
    val snap = CircuitSimulator().solveDcOperatingPoint(ungroundedOpen)
    val report = TroubleshootingCoachEngine.analyze(ungroundedOpen, snap)

    assertTrue(report.confirmedFaults.isNotEmpty())
    assertEquals(5, report.hints.size)
    assertEquals(beforeCopy, ungroundedOpen)
  }

  // --- Feature I (QR Generator JVM check) ---

  @Test
  fun `qr code generator builds valid square matrix and rejects oversized text cleanly`() {
    val matrix = QrCodeGenerator.encode("voltlab://circuit?v=2&d=ABC123TEST")
    assertNotNull(matrix)
    assertEquals(matrix!!.size, matrix.modules.size)
    assertTrue(matrix.size >= 21)

    val huge = "A".repeat(4000)
    assertNull(QrCodeGenerator.encode(huge))
  }

  // --- VoltLab AI Tools Integration (Features A–G) ---

  @Test
  fun `new voltlab ai tools execute read-only analysis and approved mutations accurately`() = runBlocking {
    val gw = InMemoryCircuitGateway(voltageDividerProject())
    val engine = VoltLabToolEngine(gw)
    val json = Json { ignoreUnknownKeys = true }

    // 1. analyze_overstress
    val stressPre = engine.precheck(AiToolCall("c1", "analyze_overstress", "{}"), AiPermissionMode.EXPLAIN)
    assertTrue(stressPre is AiToolPrecheckResult.ReadyReadOnly)
    val stressOut = engine.executeReadOnly(stressPre as AiToolPrecheckResult.ReadyReadOnly)
    assertFalse(stressOut.isError)
    assertTrue(json.parseToJsonElement(stressOut.resultJson).jsonObject["success"]?.jsonPrimitive?.content == "true")

    // 2. run_monte_carlo
    val mcPre = engine.precheck(AiToolCall("c2", "run_monte_carlo", """{"trialCount":20,"seed":5,"globalTolerancePercent":5.0}"""), AiPermissionMode.EXPLAIN)
    val mcOut = engine.executeReadOnly(mcPre as AiToolPrecheckResult.ReadyReadOnly)
    assertFalse(mcOut.isError)
    val mcObj = json.parseToJsonElement(mcOut.resultJson).jsonObject
    assertEquals(20, mcObj["succeededTrials"]?.jsonPrimitive?.int)

    // 3. diagnose_troubleshooting_coach
    val coachPre = engine.precheck(AiToolCall("c3", "diagnose_troubleshooting_coach", "{}"), AiPermissionMode.EXPLAIN)
    val coachOut = engine.executeReadOnly(coachPre as AiToolPrecheckResult.ReadyReadOnly)
    assertFalse(coachOut.isError)
    assertEquals("true", json.parseToJsonElement(coachOut.resultJson).jsonObject["readOnly"]?.jsonPrimitive?.content)

    // 4. export_spice_netlist
    val spicePre = engine.precheck(AiToolCall("c4", "export_spice_netlist", "{}"), AiPermissionMode.EXPLAIN)
    val spiceOut = engine.executeReadOnly(spicePre as AiToolPrecheckResult.ReadyReadOnly)
    assertFalse(spiceOut.isError)
    assertTrue(json.parseToJsonElement(spiceOut.resultJson).jsonObject["spiceNetlist"]?.jsonPrimitive?.content?.contains("R1") == true)

    // 5. inspect_breadboard
    val bbPre = engine.precheck(AiToolCall("c5", "inspect_breadboard", "{}"), AiPermissionMode.EXPLAIN)
    val bbOut = engine.executeReadOnly(bbPre as AiToolPrecheckResult.ReadyReadOnly)
    assertFalse(bbOut.isError)
    assertTrue(json.parseToJsonElement(bbOut.resultJson).jsonObject["placements"]?.jsonArray?.isNotEmpty() == true)

    // 6. auto_arrange_circuit blocked in EXPLAIN, succeeds in BUILD
    val blockedAuto = engine.precheck(AiToolCall("c6", "auto_arrange_circuit", "{}"), AiPermissionMode.EXPLAIN)
    assertTrue(blockedAuto is AiToolPrecheckResult.ValidationError)

    val autoPre = engine.precheck(AiToolCall("c7", "auto_arrange_circuit", "{}"), AiPermissionMode.BUILD)
    assertTrue(autoPre is AiToolPrecheckResult.ReadyMutation)
    val autoOut = engine.executeApprovedMutation((autoPre as AiToolPrecheckResult.ReadyMutation).plan)
    assertFalse(autoOut.isError)

    // 7. create_hierarchical_subcircuit + inspect_subcircuit
    val subPre = engine.precheck(AiToolCall("c8", "create_hierarchical_subcircuit", """{"name":"Divider Pair","shortPrefix":"DIV","componentIds":["r1","r2"]}"""), AiPermissionMode.BUILD)
    assertTrue(subPre is AiToolPrecheckResult.ReadyMutation)
    val subOut = engine.executeApprovedMutation((subPre as AiToolPrecheckResult.ReadyMutation).plan)
    assertFalse(subOut.isError)
    assertEquals(1, gw.project.subcircuitDefinitions.size)

    val inspSubPre = engine.precheck(AiToolCall("c9", "inspect_subcircuit", "{}"), AiPermissionMode.EXPLAIN)
    val inspSubOut = engine.executeReadOnly(inspSubPre as AiToolPrecheckResult.ReadyReadOnly)
    assertFalse(inspSubOut.isError)
    assertEquals(1, json.parseToJsonElement(inspSubOut.resultJson).jsonObject["definitionCount"]?.jsonPrimitive?.int)
  }
}
