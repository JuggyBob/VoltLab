package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioOutputState
import com.example.audio.AudioWaveformSynth
import com.example.bom.BomChecklistState
import com.example.bom.BomEngine
import com.example.bom.BomExportFormat
import com.example.bom.KiCadDiagnostic
import com.example.bom.KiCadNetlistExporter
import com.example.catalog.TroubleshootingCatalog
import com.example.data.CheckpointComparisonEngine
import com.example.data.ReviewRepository
import com.example.data.VoltLabDatabase
import com.example.exam.ExamConfig
import com.example.exam.ExamScoringEngine
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.i18n.LocalizationManager
import com.example.learning.SpacedRepetitionEngine
import com.example.model.AnalysisMode
import com.example.model.AppLanguage
import com.example.model.CircuitProject
import com.example.model.EditorPreferences
import com.example.model.HierarchicalSubcircuitDef
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SubcircuitPinMapping
import com.example.model.ThemeMode
import com.example.model.Wire
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.MnaEngine
import com.example.simulation.MnaTransientState
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.SignalProcessing
import com.example.simulation.ThermalStatus
import com.example.subcircuit.SubcircuitClipboard
import com.example.subcircuit.SubcircuitCloneHelper
import com.example.ui.components.BomSheet
import com.example.ui.components.FunctionGeneratorSheet
import com.example.ui.screens.QuickDrillScreen
import com.example.ui.theme.VoltLabTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AdvancedFeaturesV220Test {
  @get:Rule
  val composeTestRule = createComposeRule()

  private fun dividerProject(r2Value: String = "1000"): CircuitProject =
    CircuitProject(
      id = "v220_div",
      name = "Test Divider",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "10")),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1000")),
          PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to r2Value)),
          PlacedComponent("vm1", "voltmeter", "VM1", 4f, 0f),
          PlacedComponent("g1", "ground", "GND", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "v1", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "r2", "p1"),
          Wire("w3", "r2", "p2", "v1", "neg"),
          Wire("w4", "v1", "neg", "g1", "gnd"),
          Wire("w5", "r1", "p2", "vm1", "pos"),
          Wire("w6", "g1", "gnd", "vm1", "neg"),
        ),
      simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
    )

  // --- 1. BOM & KiCad Netlist ---

  @Test
  fun `bom groups identical resistors excludes probes keeps package honest and escapes csv formulas`() {
    val nonStd =
      PlacedComponent("r3", "resistor", "R3", 2f, 2f, params = mapOf("resistance" to "1234"))
    val proj =
      dividerProject("1000").copy(
        components = dividerProject("1000").components + nonStd,
      )
    val entries = BomEngine.generate(proj)

    // Virtual voltmeter and ground must NOT appear
    assertTrue(entries.none { it.typeId == "voltmeter" || it.typeId == "ground" })

    val r1k = entries.first { it.typeId == "resistor" && it.rawNumericValue == 1000.0 }
    assertEquals(2, r1k.quantity)
    assertEquals(listOf("R1", "R2"), r1k.references)
    assertNull("Generic resistor should not invent an unconfirmed package hint", r1k.defaultPackageHint)
    assertEquals(true, r1k.isStandardE12)

    val rNonStd = entries.first { it.typeId == "resistor" && it.rawNumericValue == 1234.0 }
    assertEquals(false, rNonStd.isStandardE12)
    assertTrue(rNonStd.eSeriesSuggestions.isNotEmpty())
    // Non-mutating check: source project still has 1234
    assertEquals("1234", proj.components.first { it.id == "r3" }.params["resistance"])

    // Formula-injection safety in CSV
    val checklist = mapOf(r1k.entryKey to BomChecklistState(obtained = true, obtainedQty = 2, notes = "=HYPERLINK(\"x\")"))
    val csv = BomEngine.export(proj, entries, checklist, BomExportFormat.CSV)
    assertTrue("CSV must neutralize leading '=' formula chars", csv.contains("\"'=HYPERLINK("))
    val md = BomEngine.export(proj, entries, checklist, BomExportFormat.MARKDOWN)
    assertTrue(md.contains("# Test Divider — Bill of Materials"))
    assertTrue(md.contains("1 / ${entries.size} obtained"))
  }

  @Test
  fun `kicad netlist produces valid version E s-expression with GND net and honest diagnostics`() {
    val mystery = PlacedComponent("u9", "arduino_uno", "U9", 6f, 0f)
    val proj = dividerProject().copy(components = dividerProject().components + mystery)
    val res = KiCadNetlistExporter.export(proj)

    assertEquals("E", res.formatVersion)
    assertTrue(res.netlistText.startsWith("(export (version \"E\")"))
    assertTrue(res.netlistText.contains("(net (code \"1\") (name \"GND\")"))
    assertTrue(res.netlistText.contains("(comp (ref \"R1\")"))
    assertTrue(res.missingFootprintCount > 0)
    assertTrue(res.diagnostics.any { it.severity == KiCadDiagnostic.Severity.WARNING })
    assertTrue(res.diagnostics.any { it.severity == KiCadDiagnostic.Severity.UNSUPPORTED && it.refDes == "U9" })
  }

  // --- 2. Audio Waveform Synth & Audio FFT ---

  @Test
  fun `audio synth clamps gain returns zero for dc and audio fft resolves 1khz sine peak`() {
    assertEquals(0.0, AudioWaveformSynth.sample("DC", 0.25), 1e-9)
    assertEquals(1.0, AudioWaveformSynth.sample("Square", 0.1), 1e-9)
    assertEquals(-1.0, AudioWaveformSynth.sample("Square", 0.7), 1e-9)

    val buf = ShortArray(1024)
    AudioWaveformSynth.fillPcm16(buf, "Sine", 1000.0, 44100, gain = 5.0f, dutyCyclePct = 50.0, startPhase = 0.0)
    val maxSample = buf.maxOf { abs(it.toInt()) }
    val clampedExpected = (AudioOutputState.MAX_SAFE_GAIN * Short.MAX_VALUE).toInt()
    assertTrue("Gain > MAX_SAFE_GAIN must be clamped ($maxSample <= ${clampedExpected + 2})", maxSample <= clampedExpected + 2)

    val fs = 44100
    val n = 2048
    val tone = FloatArray(n) { i -> (0.5 * sin(2.0 * PI * 1000.0 * i / fs)).toFloat() }
    val fftHann = SignalProcessing.computeAudioFft(tone, fs, n, SignalProcessing.AudioWindowType.HANN)
    val fftRect = SignalProcessing.computeAudioFft(tone, fs, n, SignalProcessing.AudioWindowType.RECTANGULAR)
    assertEquals(fs.toDouble() / n, fftHann.resolutionHz, 1e-6)
    assertTrue("Hann peak (${fftHann.peakFreqHz}) should be near 1000 Hz", abs(fftHann.peakFreqHz - 1000.0) <= fftHann.resolutionHz)
    assertTrue("0.5 amplitude sine peak should be near -6 dBFS (got ${fftHann.peakDbfs})", fftHann.peakDbfs in -8.5..-4.0)
    assertTrue(fftRect.peakFreqHz in 950.0..1050.0)
  }

  // --- 3. Exam / Practical Mode ---

  @Test
  fun `exam scoring separates electrical correctness from policy score and handles timeout and hints`() {
    val cfg = ExamConfig(durationMinutes = 1, lockHints = false, hintPenaltyPoints = 15, attemptPenaltyPoints = 10, maxScore = 100)
    var s = ExamScoringEngine.startSession("trouble", "c1", "Open Resistor", cfg, nowMillis = 1000L)
    s = ExamScoringEngine.recordHintUsed(s)
    s = ExamScoringEngine.recordAttempt(s)
    s = ExamScoringEngine.recordAttempt(s)
    s = ExamScoringEngine.tick(s, 30)

    val passed = ExamScoringEngine.evaluate(s, electricallyPassed = true, electricalMessage = "Circuit matches spec")
    assertTrue(passed.electricallyPassed)
    assertTrue(passed.examPassed)
    assertEquals(75, passed.examScore) // 100 - 15 hint - 10 extra attempt

    val failedElectrical = ExamScoringEngine.evaluate(s, electricallyPassed = false, electricalMessage = "Still open")
    assertFalse(failedElectrical.electricallyPassed)
    assertFalse(failedElectrical.examPassed)
    assertEquals(0, failedElectrical.examScore)

    val timedOut = ExamScoringEngine.tick(s, 60)
    assertTrue(timedOut.timedOut)
    val timedOutRes = ExamScoringEngine.evaluate(timedOut, electricallyPassed = true, electricalMessage = "Late fix")
    assertTrue("Electrical result remains true even on timeout", timedOutRes.electricallyPassed)
    assertFalse("Exam policy result fails on timeout", timedOutRes.examPassed)

    val md = ExamScoringEngine.formatSummaryMarkdown(timedOutRes)
    assertTrue(md.contains("TIME EXPIRED"))
    assertTrue(md.contains("Electrical Result:** PASS"))
    assertTrue(md.contains("Exam Policy Result:** NOT PASSED"))
  }

  // --- 4. Failure Physics & Thermal Assessment ---

  @Test
  fun `slow blow fuse accumulates i2t energy and electrolytic reverse bias flags thermal runaway risk`() {
    // 10V across 0.05Ω fuse = ~200A (or bounded by series resistor 1Ω -> ~9.5A through 1A slow-blow fuse)
    val proj =
      CircuitProject(
        id = "fuse_test",
        name = "Fuse I2t",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "10")),
            PlacedComponent(
              "f1",
              "fuse",
              "F1",
              0f,
              0f,
              params = mapOf("ratedCurrent" to "1", "tripCharacteristic" to "Slow-Blow", "i2tRating" to "0.5", "blown" to "false"),
            ),
            PlacedComponent("r1", "resistor", "R1", 4f, 0f, params = mapOf("resistance" to "2")),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "f1", "p1"),
            Wire("w2", "f1", "p2", "r1", "p1"),
            Wire("w3", "r1", "p2", "v1", "neg"),
            Wire("w4", "v1", "neg", "g1", "gnd"),
          ),
        simulationSettings = SimulationSettings(analysisMode = AnalysisMode.TRANSIENT, durationSec = 0.005, timeStepSec = 0.001),
      )

    fun runStep(p: CircuitProject, st: MnaTransientState, dt: Double, isTrans: Boolean) =
      MnaEngine.solveStep(
        components = p.components,
        connectivity = ConnectivityAnalyzer.analyze(p.components, p.wires),
        state = st,
        timeSec = dt,
        dtSec = dt,
        isTransient = isTrans,
      )

    // Slow-blow survives a very short 5ms surge (~4.88A -> excess I²t ≈ 22.8 * 0.005 = 0.114 < 0.5)
    val stateSlow = MnaTransientState()
    repeat(5) { runStep(proj, stateSlow, 0.001, true) }
    assertFalse("Slow-blow fuse should survive brief 5ms surge below I²t limit", "f1" in stateSlow.blownFuses)
    assertTrue("Thermal energy should accumulate during surge", (stateSlow.fuseThermalEnergy["f1"] ?: 0.0) > 0.0)

    // Fast-blow trips immediately under the same surge
    val fastProj =
      proj.copy(
        components =
          proj.components.map {
            if (it.id == "f1") it.copy(params = it.params + ("tripCharacteristic" to "Fast-Blow")) else it
          },
      )
    val stateFast = MnaTransientState()
    runStep(fastProj, stateFast, 0.001, true)
    assertTrue("Fast-blow fuse should trip immediately over rated current", "f1" in stateFast.blownFuses)

    // Resetting blown=true -> false clears latched state and thermal energy
    val blownParamProj =
      fastProj.copy(
        components =
          fastProj.components.map {
            if (it.id == "f1") it.copy(params = it.params + ("blown" to "true")) else it
          },
      )
    runStep(blownParamProj, stateFast, 0.001, true)
    stateFast.fuseThermalEnergy["f1"] = 0.9
    val replacedProj =
      fastProj.copy(
        components =
          fastProj.components.map {
            if (it.id == "f1") it.copy(params = mapOf("ratedCurrent" to "100", "tripCharacteristic" to "Slow-Blow", "blown" to "false")) else it
          },
      )
    runStep(replacedProj, stateFast, 0.001, true)
    assertFalse("Resetting fuse must clear blown state when below rating", "f1" in stateFast.blownFuses)

    // Reverse-biased electrolytic triggers THERMAL_RUNAWAY_RISK
    val revCapProj =
      CircuitProject(
        id = "rev_cap",
        name = "Reverse Cap",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "9")),
            PlacedComponent("c1", "capacitor_electrolytic", "C1", 0f, 0f, params = mapOf("capacitance" to "100u")),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            // Positive connected to p2 (cathode/neg) and ground to p1 (anode/pos) -> reversed!
            Wire("w1", "v1", "pos", "c1", "p2"),
            Wire("w2", "c1", "p1", "v1", "neg"),
            Wire("w3", "v1", "neg", "g1", "gnd"),
          ),
      )
    val revSnap = runStep(revCapProj, MnaTransientState(), 0.0, false).first
    val revReport = OverstressAnalyzer.analyze(revCapProj, revSnap)
    val c1Report = revReport.reportsByComponentId["c1"]
    assertNotNull(c1Report)
    assertTrue(c1Report!!.polarityReversed)
    assertEquals(ThermalStatus.THERMAL_RUNAWAY_RISK, c1Report.thermal?.status)

    // Unrated component (e.g., arduino_uno) reports no fabricated thermal model (null or UNKNOWN)
    val unkProj = dividerProject().copy(components = dividerProject().components + PlacedComponent("u1", "arduino_uno", "U1", 6f, 0f))
    val unkSnap = runStep(unkProj, MnaTransientState(), 0.0, false).first
    val unkReport = OverstressAnalyzer.analyze(unkProj, unkSnap)
    val u1Thermal = unkReport.reportsByComponentId["u1"]?.thermal
    assertTrue("Unrated device must not fabricate thermal estimate", u1Thermal == null || u1Thermal.status == ThermalStatus.UNKNOWN)
  }

  // --- 5. Subcircuit Clone & Clipboard ---

  @Test
  fun `subcircuit cloning isolates internal ids and clipboard round-trips cleanly`() {
    val srcDef =
      HierarchicalSubcircuitDef(
        id = "sub_orig",
        name = "Amp Block",
        shortPrefix = "AMP",
        pins = listOf(SubcircuitPinMapping("in", "IN", "c_in", "p1"), SubcircuitPinMapping("out", "OUT", "c_in", "p2")),
        internalComponents = listOf(PlacedComponent("c_in", "resistor", "R1", 0f, 0f, params = mapOf("resistance" to "4.7k"))),
        internalWires = emptyList(),
      )
    SubcircuitClipboard.copy(srcDef)
    assertEquals("sub_orig", SubcircuitClipboard.copied.value?.id)

    val (d1, p1) = SubcircuitCloneHelper.instantiateIntoProject(srcDef, listOf(srcDef), emptyList(), 0f, 0f)
    val (d2, p2) = SubcircuitCloneHelper.instantiateIntoProject(srcDef, listOf(srcDef, d1), listOf(p1), 4f, 0f)
    assertNotEquals(srcDef.id, d1.id)
    assertNotEquals(d1.id, d2.id)
    assertNotEquals(d1.internalComponents.first().id, d2.internalComponents.first().id)
    assertEquals(d1.internalComponents.first().id, d1.pins.first().internalComponentId)
    assertEquals("AMP1", p1.label)
    assertEquals("AMP2", p2.label)
    SubcircuitClipboard.clear()
    assertNull(SubcircuitClipboard.copied.value)
  }

  // --- 6. Checkpoint Comparison Engine ---

  @Test
  fun `checkpoint comparison reports param diffs re-simulates dc and flags unmatched nodes honestly`() {
    val projA = dividerProject("1000")
    val projB = dividerProject("3000")
    val report = CheckpointComparisonEngine.compareProjects("Base", projA, "Modified", projB, runAcAndTransient = false)
    assertTrue(report.dcConvergedA && report.dcConvergedB)
    assertEquals(1, report.changedComponents.size)
    assertEquals("R2", report.changedComponents.first().label)
    assertTrue(report.totalPowerB < report.totalPowerA)
    assertEquals(0, report.unmatchedNodeCount)

    // Add a disconnected extra resistor -> must flag unmatched node rather than faking a pair
    val projC =
      projA.copy(
        components = projA.components + PlacedComponent("r_extra", "resistor", "RX", 8f, 0f, params = mapOf("resistance" to "10k")),
      )
    val reportTopo = CheckpointComparisonEngine.compareProjects("Base", projA, "TopoChange", projC, runAcAndTransient = false)
    assertTrue(reportTopo.addedComponents.contains("RX"))
    assertTrue("Unmatched nodes must be explicitly counted when topology differs", reportTopo.unmatchedNodeCount > 0)
  }

  // --- 7. Spaced-Repetition Engine ---

  @Test
  fun `sm2 scheduler advances interval on good recall resets on lapse and seeds adaptive cards`() {
    val r1 = SpacedRepetitionEngine.schedule(2.5, 0.0, 0, 0, quality = 4, nowMillis = 0L)
    assertEquals(1, r1.repetitions)
    assertEquals(1.0, r1.intervalDays, 1e-6)
    val r2 = SpacedRepetitionEngine.schedule(r1.easeFactor, r1.intervalDays, r1.repetitions, r1.lapses, quality = 4, nowMillis = 0L)
    assertEquals(2, r2.repetitions)
    assertEquals(6.0, r2.intervalDays, 1e-6)
    val rLapse = SpacedRepetitionEngine.schedule(r2.easeFactor, r2.intervalDays, r2.repetitions, r2.lapses, quality = 1, nowMillis = 0L)
    assertEquals(0, rLapse.repetitions)
    assertEquals(1, rLapse.lapses)
    assertEquals(0.5, rLapse.intervalDays, 1e-6)

    val firstChallenge = TroubleshootingCatalog.all.first()
    val prefs = EditorPreferences(troubleAttempts = mapOf(firstChallenge.id to 3), troubleHintsUsed = mapOf(firstChallenge.id to 2))
    val deck = SpacedRepetitionEngine.buildSeedDeck(prefs, emptyList(), nowMillis = 1000L)
    assertTrue(deck.any { it.cardType == "resistor_color" })
    assertTrue("Adaptive troubleshooting weakness card should be seeded", deck.any { it.sourceType == "troubleshoot" && it.sourceId == firstChallenge.id })
  }

  // --- 8. Compose Robolectric Smoke Tests ---

  @Test
  fun `redesigned function generator renders waveform preview vhigh vlow and real audio toggle`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN)
    val fgen = PlacedComponent("fg1", "function_generator", "FG1", 0f, 0f)
    val pulse = PlacedComponent("pg1", "pulse_generator", "PG1", 2f, 0f)

    composeTestRule.setContent {
      VoltLabTheme(themeMode = ThemeMode.DARK) {
        CompositionLocalProvider(LocalStrings provides bundle.ui) {
          FunctionGeneratorSheet(
            components = listOf(fgen, pulse),
            onUpdateParams = { _, _ -> },
            onAddFunctionGenerator = {},
            onDismiss = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("fgen_preview_label").assertIsDisplayed()
    composeTestRule.onNodeWithTag("fgen_audio_toggle_btn").assertIsDisplayed()
  }

  @Test
  fun `bom sheet renders entries and opens kicad preview dialog`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN)
    composeTestRule.setContent {
      VoltLabTheme(themeMode = ThemeMode.DARK) {
        CompositionLocalProvider(LocalStrings provides bundle.ui) {
          BomSheet(
            project = dividerProject(),
            checklist = emptyMap(),
            onUpdateChecklist = { _, _ -> },
            onResetChecklist = {},
            onApplyStandardValue = { _, _, _ -> },
            onLocateComponents = {},
            onStatusToast = {},
            onDismiss = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("bom_export_kicad_btn").performClick()
    composeTestRule.waitForIdle()
    // KiCad preview dialog confirms format version "E"
    composeTestRule.onNodeWithTag("kicad_confirm_save_btn").assertIsDisplayed()
  }

  @Test
  fun `quick drill screen loads seeded deck from room v3 and shows feedback on choice`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundle = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN)
    val db = Room.inMemoryDatabaseBuilder(context, VoltLabDatabase::class.java).allowMainThreadQueries().build()
    val repo = ReviewRepository(db.reviewCardDao())

    try {
      composeTestRule.setContent {
        VoltLabTheme(themeMode = ThemeMode.DARK) {
          CompositionLocalProvider(LocalStrings provides bundle.ui) {
            QuickDrillScreen(
              reviewRepository = repo,
              preferences = EditorPreferences(animationsEnabled = false),
              customLabs = emptyList(),
              onBack = {},
            )
          }
        }
      }
      composeTestRule.waitUntil(timeoutMillis = 5000) {
        runCatching { composeTestRule.onNodeWithTag("drill_choice_0").fetchSemanticsNode() }.isSuccess
      }
      composeTestRule.onNodeWithTag("drill_choice_0").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("drill_next_btn").assertIsDisplayed()
    } finally {
      db.close()
    }
  }

  @Test
  fun `all 8 localization bundles have 100 percent parity with english keys`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val en = LocalizationManager.loadRawBundleForValidation(context, AppLanguage.EN).ui.entries
    AppLanguage.entries.forEach { lang ->
      val entries = LocalizationManager.loadRawBundleForValidation(context, lang).ui.entries
      val missing = en.keys - entries.keys
      val extra = entries.keys - en.keys
      assertTrue("${lang.name} missing keys: ${missing.take(5)}", missing.isEmpty())
      assertTrue("${lang.name} extra keys: ${extra.take(5)}", extra.isEmpty())
    }
  }
}
