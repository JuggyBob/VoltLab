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
  fun `qr code generator builds valid square matrix up to v40 and covers max share uri length`() {
    val matrix = QrCodeGenerator.encode("voltlab://circuit?v=2&d=ABC123TEST")
    assertNotNull(matrix)
    assertEquals(matrix!!.size, matrix.modules.size)
    assertTrue(matrix.size >= 21)

    // Regression: 1227-char payload (Series RLC Resonance) previously returned null because table stopped at V20
    val rlc1227 = QrCodeGenerator.encode("voltlab://circuit?v=2&d=" + "A".repeat(1227 - 24))
    assertNotNull("1227-char payload must generate a valid QR matrix", rlc1227)
    assertEquals(25, rlc1227!!.version)
    assertEquals(117, rlc1227.size)

    // Full CircuitShareCodec.MAX_QR_URI_CHARS (2200) must always encode cleanly
    val maxShare = QrCodeGenerator.encode("A".repeat(2200))
    assertNotNull("2200-char payload must generate a valid QR matrix", maxShare)
    assertEquals(35, maxShare!!.version)
    assertEquals(157, maxShare.size)

    // Version 32 alignment pattern quirk (step 26: 6, 34, 60, 86, 112, 138) -> center at (34, 60) is dark
    val v32 = QrCodeGenerator.encode("A".repeat(1900))
    assertNotNull(v32)
    assertEquals(32, v32!!.version)
    assertEquals(145, v32.size)
    assertTrue("V32 alignment center (34,60) must be dark", v32.get(34, 60))
    assertFalse("V32 alignment inner ring (34,61) must be light", v32.get(34, 61))
    assertTrue("V32 alignment outer ring (34,62) must be dark", v32.get(34, 62))

    // Version 40-L exact byte boundary: 2953 succeeds, 2954 returns null
    val v40Max = QrCodeGenerator.encode("A".repeat(2953))
    assertNotNull(v40Max)
    assertEquals(40, v40Max!!.version)
    assertEquals(177, v40Max.size)
    assertNull(QrCodeGenerator.encode("A".repeat(2954)))
  }

  @Test
  fun `qr generator applies penalty rule 3 and automatic utf8 eci header`() {
    // Rule 3: compare two 11x11 grids with 50/50 checkerboard background except row 5
    // Grid A has 10111010000 (triggers Rule 3 for both left/right quiet zones); Grid B permutes the same 5 dark bits with no finder-like pattern
    val size = 11
    val gridA = Array(size) { r -> BooleanArray(size) { c -> (r + c) % 2 == 0 } }
    val gridB = Array(size) { r -> BooleanArray(size) { c -> (r + c) % 2 == 0 } }
    val finderRow = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
    val safeRow = booleanArrayOf(false, true, true, false, true, false, false, true, true, false, false)
    gridA[5] = finderRow
    gridB[5] = safeRow
    val delta = QrCodeGenerator.penaltyScore(gridA, size) - QrCodeGenerator.penaltyScore(gridB, size)
    assertTrue("Rule 3 must penalize finder-like row sharply (got delta=$delta)", delta >= 40)

    // Non-ASCII UTF-8 (Cyrillic, Japanese, Emoji) encodes cleanly with ECI #26 overhead accounted for:
    // 16 UTF-8 bytes fits V1-L (19*8 - 24 = 128 bits = 16 bytes), 17 UTF-8 bytes bumps to V2-L
    val utf8_16Bytes = "A".repeat(14) + "é" // 14 + 2 = 16 UTF-8 bytes
    val utf8_17Bytes = "A".repeat(15) + "é" // 15 + 2 = 17 UTF-8 bytes
    val qr16 = QrCodeGenerator.encode(utf8_16Bytes)
    val qr17 = QrCodeGenerator.encode(utf8_17Bytes)
    val ascii17 = QrCodeGenerator.encode("A".repeat(17))
    assertNotNull(qr16)
    assertNotNull(qr17)
    assertNotNull(ascii17)
    assertEquals("16-byte UTF-8 with ECI should fit V1-L", 1, qr16!!.version)
    assertEquals("17-byte UTF-8 with ECI must bump to V2-L", 2, qr17!!.version)
    assertEquals("17-byte ASCII without ECI still fits V1-L", 1, ascii17!!.version)

    assertNotNull(QrCodeGenerator.encode("Привет мир • 回路テスト • ⚡🔧"))
  }

  @Test
  fun `qr matrices match iso 18004 format copies dark module version info and decode round trip`() {
    val validFormatsL = intArrayOf(0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976)
    val payloads =
      listOf(
        "HELLO",
        "voltlab://circuit?v=2&d=ABC123TEST",
        "Привет мир • 回路テスト • ⚡🔧",
        "voltlab://circuit?v=2&d=" + "A".repeat(1227 - 24), // V25-L (Series RLC length)
        "B".repeat(1900), // V32-L (alignment quirk)
        "C".repeat(2200), // V35-L (MAX_QR_URI_CHARS)
        "D".repeat(2953), // V40-L (max byte capacity)
      )

    for (text in payloads) {
      val qr = QrCodeGenerator.encode(text)!!
      val s = qr.size
      // 1. Mandatory always-dark module at (row = size - 8, col = 8)
      assertTrue("Dark module at (${s - 8}, 8) must be true for V${qr.version}", qr.get(s - 8, 8))

      // 2. Read BOTH copies of 15-bit format info per ISO/IEC 18004 Figure 25
      var fmt1 = 0
      for (i in 0..5) if (qr.get(i, 8)) fmt1 = fmt1 or (1 shl i)
      if (qr.get(7, 8)) fmt1 = fmt1 or (1 shl 6)
      if (qr.get(8, 8)) fmt1 = fmt1 or (1 shl 7)
      if (qr.get(8, 7)) fmt1 = fmt1 or (1 shl 8)
      for (i in 9..14) if (qr.get(8, 14 - i)) fmt1 = fmt1 or (1 shl i)

      var fmt2 = 0
      for (i in 0..7) if (qr.get(8, s - 1 - i)) fmt2 = fmt2 or (1 shl i)
      for (i in 8..14) if (qr.get(s - 15 + i, 8)) fmt2 = fmt2 or (1 shl i)

      assertEquals("Format copies 1 and 2 must match bit-for-bit for V${qr.version}", fmt1, fmt2)
      val mask = validFormatsL.indexOf(fmt1)
      assertTrue("Format bits 0x${fmt1.toString(16)} must be a valid ECC-L format word (V${qr.version})", mask in 0..7)

      // 3. Verify BOTH version info blocks (V >= 7) match BCH(18,6)
      if (qr.version >= 7) {
        var v1 = 0
        var v2 = 0
        for (i in 0 until 18) {
          val a = s - 11 + (i % 3)
          val b = i / 3
          if (qr.get(b, a)) v1 = v1 or (1 shl i)
          if (qr.get(a, b)) v2 = v2 or (1 shl i)
        }
        assertEquals("Version info copies must match for V${qr.version}", v1, v2)
        assertEquals("Version payload bits must equal version", qr.version, v1 ushr 12)
      }

      // 4. Verify finder pattern centers & timing patterns are intact
      assertTrue(qr.get(3, 3) && qr.get(3, s - 4) && qr.get(s - 4, 3))
      assertFalse(qr.get(7, 7) || qr.get(7, s - 8) || qr.get(s - 8, 7))
      for (i in 8 until s - 8 step 2) {
        assertTrue("Timing pattern row 6 col $i must be dark (V${qr.version})", qr.get(6, i))
        assertTrue("Timing pattern row $i col 6 must be dark (V${qr.version})", qr.get(i, 6))
      }

      // 5. For V1 (single block, no interleaving needed), unmask & decode full bit stream back to exact text
      if (qr.version == 1) {
        val fn = Array(s) { BooleanArray(s) }
        for (r0c0 in listOf(0 to 0, 0 to s - 7, s - 7 to 0)) {
          for (dr in -1..7) for (dc in -1..7) {
            val r = r0c0.first + dr; val c = r0c0.second + dc
            if (r in 0 until s && c in 0 until s) fn[r][c] = true
          }
        }
        for (i in 8 until s - 8) { fn[6][i] = true; fn[i][6] = true }
        fn[s - 8][8] = true
        for (i in 0..8) { fn[8][i] = true; fn[i][8] = true }
        for (i in s - 8 until s) { fn[8][i] = true; fn[i][8] = true }

        val bits = ArrayList<Int>()
        var up = true
        var right = s - 1
        while (right >= 1) {
          if (right == 6) right--
          for (step in 0 until s) {
            val r = if (up) s - 1 - step else step
            for (dc in 0..1) {
              val c = right - dc
              if (!fn[r][c]) {
                val m =
                  when (mask) {
                    0 -> (r + c) % 2 == 0
                    1 -> r % 2 == 0
                    2 -> c % 3 == 0
                    3 -> (r + c) % 3 == 0
                    4 -> (r / 2 + c / 3) % 2 == 0
                    5 -> (r * c) % 2 + (r * c) % 3 == 0
                    6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
                    else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
                  }
                bits.add(if (qr.get(r, c) xor m) 1 else 0)
              }
            }
          }
          up = !up
          right -= 2
        }
        fun readBits(pos: Int, count: Int): Int {
          var v = 0
          for (k in 0 until count) v = (v shl 1) or bits[pos + k]
          return v
        }
        var p = 0
        val mode0 = readBits(p, 4); p += 4
        if (mode0 == 0b0111) {
          val eci = readBits(p, 8); p += 8
          assertEquals("ECI designator must be 26 (UTF-8)", 26, eci)
          assertEquals("Byte mode must follow ECI", 0b0100, readBits(p, 4)); p += 4
        } else {
          assertEquals("Expected Byte mode 0100", 0b0100, mode0)
        }
        val len = readBits(p, 8); p += 8
        val out = ByteArray(len) { readBits(p + it * 8, 8).toByte() }
        assertEquals(text, String(out, Charsets.UTF_8))
      }
    }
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
