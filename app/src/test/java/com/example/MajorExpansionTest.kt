package com.example

import com.example.catalog.CircuitTemplatesCatalog
import com.example.catalog.ComponentCatalog
import com.example.catalog.GeometryHelper
import com.example.catalog.TroubleshootingCatalog
import com.example.data.CircuitExporter
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.SignalProcessing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class MajorExpansionTest {

  @Test
  fun signalProcessing_measuresSineAndDutyAndFftAccurately() {
    val freq = 100.0
    val amp = 5.0
    val n = 512
    val dt = 0.05 / n // 5 cycles in 50 ms
    val times = DoubleArray(n) { it * dt }
    val sine = DoubleArray(n) { amp * sin(2.0 * PI * freq * times[it]) }

    val m = SignalProcessing.measureWaveform(times, sine)
    assertEquals(amp, m.max, 0.05)
    assertEquals(-amp, m.min, 0.05)
    assertEquals(2 * amp, m.peakToPeak, 0.1)
    assertEquals(amp / sqrt(2.0), m.rms, 0.1)
    assertEquals(freq, m.frequencyHz, 2.5)
    assertEquals(50.0, m.dutyCyclePercent, 3.0)
    assertTrue(m.riseTimeSec > 0.0)
    assertTrue(m.fallTimeSec > 0.0)

    val fft = SignalProcessing.computeFftSpectrum(times, sine)
    assertTrue(fft.bins.isNotEmpty())
    assertEquals(freq, fft.fundamentalHz, 25.0)
    assertTrue("Pure sine THD should be low, got ${fft.thdPercent}", fft.thdPercent < 15.0)
  }

  @Test
  fun equivalentCircuitSolver_calculatesSeriesParallelDividerAndThevenin() {
    assertEquals(600.0, EquivalentCircuitSolver.seriesResistors(listOf(100.0, 200.0, 300.0)), 1e-6)
    assertEquals(50.0, EquivalentCircuitSolver.parallelResistors(listOf(100.0, 100.0)), 1e-6)
    assertEquals(50.0, EquivalentCircuitSolver.seriesCapacitors(listOf(100.0, 100.0)), 1e-6)
    assertEquals(200.0, EquivalentCircuitSolver.parallelCapacitors(listOf(100.0, 100.0)), 1e-6)

    val div = EquivalentCircuitSolver.solveVoltageDivider(vin = 12.0, r1 = 1000.0, r2 = 2000.0)
    assertEquals(8.0, div.vOutVolts, 1e-4)

    // Real MNA Thevenin port check on 10V divider (R1=1k, R2=1k -> Vth=5.0V, Rth=500 Ohm)
    val proj = CircuitProject(
      id = "th_test",
      name = "Thevenin Test",
      components = listOf(
        PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "10")),
        PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1000")),
        PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "1000")),
        PlacedComponent("g", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        Wire("w1", "v1", "pos", "r1", "p1"),
        Wire("w2", "r1", "p2", "r2", "p1"),
        Wire("w3", "r2", "p2", "v1", "neg"),
        Wire("w4", "v1", "neg", "g", "gnd"),
      ),
    )
    val conn = ConnectivityAnalyzer.analyze(proj.components, proj.wires)
    val midNet = conn.netByTerminal["r1" to "p2"]!!
    val th = EquivalentCircuitSolver.computeTheveninNorton(proj, midNet, 0)
    assertFalse(th.isOpenCircuit)
    assertEquals(5.0, th.vThVolts, 0.05)
    assertEquals(500.0, th.rThOhms, 5.0)
    assertEquals(0.010, th.iNortonAmps, 0.001)
  }

  @Test
  fun parameterSweep_runsMnaOverMultipleStepsWithoutMutatingProject() {
    val proj = CircuitProject(
      id = "sweep_test",
      name = "Sweep Divider",
      components = listOf(
        PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "10")),
        PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1000")),
        PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to "1000")),
        PlacedComponent("g", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        Wire("w1", "v1", "pos", "r1", "p1"),
        Wire("w2", "r1", "p2", "r2", "p1"),
        Wire("w3", "r2", "p2", "v1", "neg"),
        Wire("w4", "v1", "neg", "g", "gnd"),
      ),
    )
    val conn = ConnectivityAnalyzer.analyze(proj.components, proj.wires)
    val midNet = conn.netByTerminal["r1" to "p2"]!!
    val sim = CircuitSimulator()
    val points = sim.runParameterSweep(
      project = proj,
      componentId = "r2",
      paramKey = "resistance",
      startVal = 1000.0,
      stopVal = 9000.0,
      steps = 5,
      logarithmic = false,
      probeNetId = midNet,
    )
    assertEquals(5, points.size)
    assertEquals(5.0, points.first().outputVoltage, 0.1)
    assertEquals(9.0, points.last().outputVoltage, 0.1)
  }

  @Test
  fun customSubcircuits_solveAccuratelyInMna() {
    val proj = CircuitProject(
      id = "sub_test",
      name = "Subcircuit Test",
      components = listOf(
        PlacedComponent("v1", "dc_voltage_source", "V1", -5f, 0f, params = mapOf("voltage" to "12")),
        PlacedComponent(
          id = "sub3",
          typeId = "custom_subcircuit_3pin",
          label = "DIV1",
          x = 0f,
          y = 0f,
          params = mapOf("resistanceOhms" to "1000", "dividerRatio" to "0.25"),
        ),
        PlacedComponent("g", "ground", "GND", -5f, 5f),
      ),
      wires = listOf(
        Wire("w1", "v1", "pos", "sub3", "in"),
        Wire("w2", "sub3", "gnd", "v1", "neg"),
        Wire("w3", "v1", "neg", "g", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    assertTrue(snap.converged)
    val vOut = snap.pinStates["sub3" to "out"]?.voltage ?: 0.0
    assertEquals(3.0, vOut, 0.15)
  }

  @Test
  fun componentCatalogSearch_matchesNaturalAliases() {
    assertTrue(ComponentCatalog.search("nfet").any { it.typeId == "nmos" })
    assertTrue(ComponentCatalog.search("cap").any { it.typeId == "capacitor" })
    assertTrue(ComponentCatalog.search("7805").any { it.typeId == "vreg_7805" })
    assertTrue(ComponentCatalog.search("2n2222").any { it.typeId == "npn_bjt" })
  }

  @Test
  fun routedWirePointsAndExporter_produceValidGeometrySvgAndCsv() {
    val tpl = CircuitTemplatesCatalog.all.first().project
    val compMap = tpl.components.associateBy { it.id }
    for (wire in tpl.wires) {
      val poly = GeometryHelper.routedWirePointsFor(wire, compMap, tpl.components, ComponentCatalog::find)
      assertTrue("Wire ${wire.id} should route cleanly", poly != null && poly.size >= 2)
    }
    val svg = CircuitExporter.exportSvg(tpl)
    assertTrue(svg.contains("<svg"))
    assertTrue(svg.contains("</svg>"))

    val transient = CircuitSimulator().runTransientBatch(tpl, durationSec = 0.01, dtSec = 0.001)
    val csv = CircuitExporter.exportCsvTransient(transient.oscilloscopeHistory)
    assertTrue(csv.startsWith("time_s"))
  }

  @Test
  fun all24TroubleshootingChallenges_failWhenFaultedAndPassWhenRepaired() {
    val challenges = TroubleshootingCatalog.all
    assertEquals(24, challenges.size)

    val sim = CircuitSimulator()
    for (ch in challenges) {
      val faultSnap = when (ch.faultedProject.simulationSettings.analysisMode) {
        AnalysisMode.AC_SWEEP -> sim.runAcAnalysis(ch.faultedProject)
        AnalysisMode.TRANSIENT -> sim.runTransientBatch(ch.faultedProject)
        AnalysisMode.DC_OP -> sim.solveDcOperatingPoint(ch.faultedProject)
      }
      val (faultPassed, faultMsg) = ch.verifyFix(faultSnap, ch.faultedProject)
      assertFalse("${ch.id} faulted circuit unexpectedly passed: $faultMsg", faultPassed)

      val fixedSnap = when (ch.repairedProject.simulationSettings.analysisMode) {
        AnalysisMode.AC_SWEEP -> sim.runAcAnalysis(ch.repairedProject)
        AnalysisMode.TRANSIENT -> sim.runTransientBatch(ch.repairedProject)
        AnalysisMode.DC_OP -> sim.solveDcOperatingPoint(ch.repairedProject)
      }
      val (fixedPassed, fixedMsg) = ch.verifyFix(fixedSnap, ch.repairedProject)
      assertTrue("${ch.id} repaired circuit failed verification: $fixedMsg", fixedPassed)
    }
  }
}
