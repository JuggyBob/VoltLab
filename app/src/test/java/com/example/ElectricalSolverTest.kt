package com.example

import com.example.catalog.DemoCircuitsCatalog
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.SimulationStatus
import com.example.model.WarningSeverity
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import com.example.simulation.ConnectivityAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp

class ElectricalSolverTest {
  private fun c(
    id: String,
    typeId: String,
    label: String = id,
    params: Map<String, String> = emptyMap(),
  ) = PlacedComponent(id = id, typeId = typeId, label = label, x = 0f, y = 0f, params = params)

  private fun w(id: String, c1: String, p1: String, c2: String, p2: String) =
    Wire(id = id, fromComponentId = c1, fromPinId = p1, toComponentId = c2, toPinId = p2)

  @Test
  fun `dc voltage divider computes exact 6V midpoint and 3mA current`() {
    val demo = DemoCircuitsCatalog.all.first { it.id == "demo_voltage_divider" }.project
    val sim = CircuitSimulator()
    val snap = sim.solveDcOperatingPoint(demo)

    assertEquals(SimulationStatus.RUNNING, snap.status)
    assertTrue(snap.converged)

    val vMid = snap.componentStates["vm1"]?.voltageDropVolts ?: error("Missing voltmeter state")
    val iMain = snap.componentStates["am1"]?.branchCurrentAmps ?: error("Missing ammeter state")
    assertEquals(6.0, vMid, 0.02)
    assertEquals(0.003, iMain, 0.0001)
  }

  @Test
  fun `series parallel resistor network produces 5V midpoint and 5mA total current`() {
    val demo = DemoCircuitsCatalog.all.first { it.id == "demo_series_parallel" }.project
    val sim = CircuitSimulator()
    val snap = sim.solveDcOperatingPoint(demo)

    assertTrue(snap.converged)
    val vMid = snap.pinStates["vp1" to "p"]?.voltage ?: error("Missing Vmid probe")
    val iR1 = abs(snap.componentStates["r1"]?.branchCurrentAmps ?: 0.0)
    val iR2 = abs(snap.componentStates["r2"]?.branchCurrentAmps ?: 0.0)
    val iR3 = abs(snap.componentStates["r3"]?.branchCurrentAmps ?: 0.0)

    assertEquals(5.0, vMid, 0.02)
    assertEquals(0.005, iR1, 0.0002)
    assertEquals(0.0025, iR2, 0.0002)
    assertEquals(0.0025, iR3, 0.0002)
  }

  @Test
  fun `rc transient charging matches analytical exponential at tau = 10ms`() {
    // 10 V DC step -> 10 kOhm -> 1 uF Cap (tau = 10 ms)
    val project =
      CircuitProject(
        id = "rc_test",
        name = "RC Test",
        simulationSettings = SimulationSettings(AnalysisMode.TRANSIENT, timeStepSec = 0.0002, durationSec = 0.01),
        components =
          listOf(
            c("v1", "dc_voltage_source", "V1", mapOf("voltage" to "10.0")),
            c("r1", "resistor", "R1", mapOf("resistance" to "10000")),
            c("c1", "capacitor", "C1", mapOf("capacitance" to "1e-6", "initialVoltage" to "0")),
            c("vp", "voltage_probe", "Vcap"),
            c("gnd", "ground", "GND"),
          ),
        wires =
          listOf(
            w("w1", "v1", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "c1", "p1"),
            w("w3", "r1", "p2", "vp", "p"),
            w("w4", "c1", "p2", "v1", "neg"),
            w("w5", "v1", "neg", "gnd", "gnd"),
          ),
      )

    val sim = CircuitSimulator()
    // 50 steps * 0.0002 s = 0.01 s = 1 * tau
    val snap = sim.runTransientBatch(project, durationSec = 0.01, dtSec = 0.0002)
    val vCap = snap.pinStates["vp" to "p"]?.voltage ?: error("Missing Vcap")
    val expected = 10.0 * (1.0 - exp(-1.0)) // ~6.321 V

    // Backward Euler with dt/tau = 0.02 is accurate within ~1%
    assertEquals(expected, vCap, 0.15)
  }

  @Test
  fun `rl transient step current converges toward V over R`() {
    // 5V DC -> 100 mH inductor -> 100 Ohm resistor (tau = 1 ms)
    val project =
      CircuitProject(
        id = "rl_test",
        name = "RL Test",
        components =
          listOf(
            c("v1", "dc_voltage_source", "V1", mapOf("voltage" to "5.0")),
            c("l1", "inductor", "L1", mapOf("inductance" to "0.1", "seriesResistance" to "0.01")),
            c("r1", "resistor", "R1", mapOf("resistance" to "100")),
            c("gnd", "ground", "GND"),
          ),
        wires =
          listOf(
            w("w1", "v1", "pos", "l1", "p1"),
            w("w2", "l1", "p2", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
      )

    val sim = CircuitSimulator()
    // Run to 1 ms (1 tau): i(tau) = (5/100)*(1 - e^-1) = 31.6 mA
    val snap1Tau = sim.runTransientBatch(project, durationSec = 0.001, dtSec = 0.00002)
    val i1Tau = abs(snap1Tau.componentStates["r1"]?.branchCurrentAmps ?: 0.0)
    assertEquals(0.05 * (1.0 - exp(-1.0)), i1Tau, 0.002)

    // Run to 8 ms (steady state): ~50 mA
    val snapSs = sim.runTransientBatch(project, durationSec = 0.008, dtSec = 0.00005)
    val iSs = abs(snapSs.componentStates["r1"]?.branchCurrentAmps ?: 0.0)
    assertEquals(0.05, iSs, 0.002)
  }

  @Test
  fun `diode conducts forward and blocks reverse`() {
    val forwardProject =
      CircuitProject(
        id = "d_fwd",
        name = "Diode Forward",
        components =
          listOf(
            c("v1", "dc_voltage_source", "V1", mapOf("voltage" to "5.0")),
            c("d1", "diode", "D1"),
            c("r1", "resistor", "R1", mapOf("resistance" to "1000")),
            c("gnd", "ground", "GND"),
          ),
        wires =
          listOf(
            w("w1", "v1", "pos", "d1", "anode"),
            w("w2", "d1", "cathode", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
      )

    val fwdSnap = CircuitSimulator().solveDcOperatingPoint(forwardProject)
    val iFwd = abs(fwdSnap.componentStates["r1"]?.branchCurrentAmps ?: 0.0)
    assertTrue("Forward current should be ~4.3 mA, was $iFwd", iFwd in 0.0038..0.0048)

    val reverseProject =
      forwardProject.copy(
        id = "d_rev",
        wires =
          listOf(
            w("w1", "v1", "pos", "d1", "cathode"),
            w("w2", "d1", "anode", "r1", "p1"),
            w("w3", "r1", "p2", "v1", "neg"),
            w("w4", "v1", "neg", "gnd", "gnd"),
          ),
      )

    val revSnap = CircuitSimulator().solveDcOperatingPoint(reverseProject)
    val iRev = abs(revSnap.componentStates["r1"]?.branchCurrentAmps ?: 0.0)
    assertTrue("Reverse leakage current should be near 0, was $iRev", iRev < 1e-4)
  }

  @Test
  fun `zener regulator clamps 12V supply down to ~5_1V`() {
    val demo = DemoCircuitsCatalog.all.first { it.id == "demo_zener_regulator" }.project
    val snap = CircuitSimulator().solveDcOperatingPoint(demo)

    val vOut = snap.componentStates["vm"]?.voltageDropVolts ?: error("Missing voltmeter")
    assertEquals(5.1, vOut, 0.35)
  }

  @Test
  fun `npn transistor switch turns LED on when base driven and off when base grounded`() {
    val demoOn = DemoCircuitsCatalog.all.first { it.id == "demo_npn_switch" }.project
    val snapOn = CircuitSimulator().solveDcOperatingPoint(demoOn)
    val ledStateOn = snapOn.componentStates["led"] ?: error("Missing LED state")
    assertTrue("LED should glow when BJT base is HIGH, illum=${ledStateOn.illumination}", ledStateOn.illumination > 0.3f)

    val demoOff =
      demoOn.copy(
        components =
          demoOn.components.map {
            if (it.id == "sw") it.copy(params = it.params + ("state" to "false")) else it
          }
      )
    val snapOff = CircuitSimulator().solveDcOperatingPoint(demoOff)
    val ledStateOff = snapOff.componentStates["led"] ?: error("Missing LED state")
    assertTrue("LED should be off when BJT base is LOW, illum=${ledStateOff.illumination}", ledStateOff.illumination < 0.02f)
  }

  @Test
  fun `opamp inverting amplifier achieves exact Av = -5 gain`() {
    // 1.0 V DC input -> Rin=1k -> U1(-) -> Rf=5k -> OUT should equal -5.0 V
    val project =
      CircuitProject(
        id = "opamp_dc",
        name = "OpAmp Inverting DC",
        components =
          listOf(
            c("v1", "dc_voltage_source", "VIN", mapOf("voltage" to "1.0")),
            c("rin", "resistor", "Rin", mapOf("resistance" to "1000")),
            c("rf", "resistor", "Rf", mapOf("resistance" to "5000")),
            c("u1", "opamp", "U1"),
            c("vp", "voltage_probe", "Vout"),
            c("gnd", "ground", "GND"),
          ),
        wires =
          listOf(
            w("w1", "v1", "pos", "rin", "p1"),
            w("w2", "rin", "p2", "u1", "in_n"),
            w("w3", "rf", "p1", "u1", "in_n"),
            w("w4", "rf", "p2", "u1", "out"),
            w("w5", "u1", "out", "vp", "p"),
            w("w6", "u1", "in_p", "gnd", "gnd"),
            w("w7", "v1", "neg", "gnd", "gnd"),
          ),
      )

    val snap = CircuitSimulator().solveDcOperatingPoint(project)
    val vOut = snap.pinStates["vp" to "p"]?.voltage ?: error("Missing Vout")
    assertEquals(-5.0, vOut, 0.08)
  }

  @Test
  fun `ac frequency sweep on RC low pass filter locates -3dB cutoff accurately`() {
    // R = 1 kOhm, C = 159.15 nF -> fc = 1 / (2 * pi * 1000 * 159.15e-9) = 1000 Hz
    val capVal = 1.0 / (2.0 * PI * 1000.0 * 1000.0)
    val project =
      CircuitProject(
        id = "ac_rc",
        name = "AC Low Pass",
        simulationSettings =
          SimulationSettings(
            analysisMode = AnalysisMode.AC_SWEEP,
            acStartHz = 10.0,
            acStopHz = 100000.0,
            acPointsPerDecade = 20,
          ),
        components =
          listOf(
            c("ac", "ac_voltage_source", "VAC1", mapOf("amplitude" to "1.0", "frequency" to "1000.0")),
            c("r1", "resistor", "R1", mapOf("resistance" to "1000")),
            c("c1", "capacitor", "C1", mapOf("capacitance" to capVal.toString())),
            c("vp", "voltage_probe", "Vout"),
            c("gnd", "ground", "GND"),
          ),
        wires =
          listOf(
            w("w1", "ac", "pos", "r1", "p1"),
            w("w2", "r1", "p2", "c1", "p1"),
            w("w3", "r1", "p2", "vp", "p"),
            w("w4", "c1", "p2", "ac", "neg"),
            w("w5", "ac", "neg", "gnd", "gnd"),
          ),
      )

    val snap = CircuitSimulator().runAcAnalysis(project)
    assertTrue(snap.acSweepPoints.isNotEmpty())
    val passband = snap.acSweepPoints.first()
    val nearFc = snap.acSweepPoints.minByOrNull { abs(it.frequencyHz - 1000.0) }!!
    val stopband = snap.acSweepPoints.last()

    assertEquals(0.0, passband.magnitudeDb, 0.2)
    assertEquals(-3.01, nearFc.magnitudeDb, 0.5)
    assertEquals(-45.0, nearFc.phaseDeg, 5.0)
    assertTrue("Stopband at 100kHz should attenuate strongly, got ${stopband.magnitudeDb} dB", stopband.magnitudeDb < -35.0)
  }

  @Test
  fun `half adder digital logic gates match binary addition truth table`() {
    val base = DemoCircuitsCatalog.all.first { it.id == "demo_half_adder" }.project
    val sim = CircuitSimulator()

    fun eval(a: Boolean, b: Boolean): Pair<Boolean, Boolean> {
      val proj =
        base.copy(
          components =
            base.components.map {
              when (it.id) {
                "inA" -> it.copy(params = it.params + ("state" to a.toString()))
                "inB" -> it.copy(params = it.params + ("state" to b.toString()))
                else -> it
              }
            }
        )
      val snap = sim.solveDcOperatingPoint(proj)
      val sum = snap.componentStates["indS"]?.logicHigh == true
      val carry = snap.componentStates["indC"]?.logicHigh == true
      return sum to carry
    }

    assertEquals(false to false, eval(false, false))
    assertEquals(true to false, eval(true, false))
    assertEquals(true to false, eval(false, true))
    assertEquals(false to true, eval(true, true))
  }

  @Test
  fun `connectivity analyzer detects floating components, missing ground, and shorted voltage sources`() {
    val broken =
      CircuitProject(
        id = "broken",
        name = "Broken",
        components =
          listOf(
            c("r_float", "resistor", "R_FLOAT"),
            c("v_short", "dc_voltage_source", "V_SHORT"),
          ),
        wires = listOf(w("w_short", "v_short", "pos", "v_short", "neg")),
      )

    val report = ConnectivityAnalyzer.analyze(broken.components, broken.wires)
    assertTrue("R_FLOAT should be flagged floating", "r_float" in report.floatingComponents)
    assertTrue(
      "Shorted source error should be reported",
      report.warnings.any { it.severity == WarningSeverity.ERROR && it.title.contains("Shorted", ignoreCase = true) },
    )
    assertTrue(
      "Missing explicit ground warning should be reported",
      report.warnings.any { it.title.contains("Ground", ignoreCase = true) },
    )
  }

  @Test
  fun `all 18 demo circuits simulate without fatal errors`() {
    val sim = CircuitSimulator()
    for (demo in DemoCircuitsCatalog.all) {
      sim.reset()
      val snap =
        when (demo.project.simulationSettings.analysisMode) {
          AnalysisMode.DC_OP -> sim.solveDcOperatingPoint(demo.project)
          AnalysisMode.TRANSIENT -> sim.runTransientBatch(demo.project, durationSec = demo.project.simulationSettings.durationSec.coerceAtMost(0.05), dtSec = demo.project.simulationSettings.timeStepSec)
          AnalysisMode.AC_SWEEP -> sim.runAcAnalysis(demo.project)
        }
      assertNotNull(snap)
      assertTrue(
        "Demo ${demo.id} failed with error: ${snap.errorMessage}",
        snap.status != SimulationStatus.ERROR,
      )
    }
  }
}
