package com.example.math

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.Wire
import com.example.simulation.CircuitSimulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class CircuitMathSolverTest {

  private fun dividerProject(vIn: String = "10", r1: String = "1k", r2: String = "2k"): CircuitProject =
    CircuitProject(
      id = "math_div",
      name = "Divider Math Test",
      components =
        listOf(
          PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to vIn)),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to r1)),
          PlacedComponent("r2", "resistor", "R2", 0f, 2f, params = mapOf("resistance" to r2)),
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

  @Test
  fun solve_divider_derivesExactTheoryAndMatchesSimulation() {
    val proj = dividerProject(vIn = "12", r1 = "1k", r2 = "2k")
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    assertTrue(snap.converged)

    val result = CircuitMathSolver.solve(proj, snap, MathAnalysisTopic.VOLTAGE_DIVIDER)
    assertTrue(result.steps.isNotEmpty())
    assertTrue(result.comparisons.isNotEmpty())
    val vOutRow = result.comparisons.firstOrNull { it.unit == "V" }
    assertNotNull(vOutRow)
    assertEquals(8.0, vOutRow!!.theoreticalValue, 0.01)
    assertEquals(8.0, vOutRow.simulatedValue, 0.01)
    assertEquals(0.0, vOutRow.percentError ?: 0.0, 0.2)
  }

  @Test
  fun solve_seriesParallelOhmsKclKvlThevenin_allProduceValidSteps() {
    val proj = dividerProject(vIn = "10", r1 = "1k", r2 = "1k")
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)

    for (topic in listOf(
      MathAnalysisTopic.OHMS_LAW,
      MathAnalysisTopic.SERIES_PARALLEL,
      MathAnalysisTopic.KCL_NODAL,
      MathAnalysisTopic.KVL_LOOPS,
      MathAnalysisTopic.THEVENIN_NORTON,
    )) {
      val res = CircuitMathSolver.solve(proj, snap, topic)
      assertTrue("Topic $topic should yield steps", res.steps.isNotEmpty())
      assertTrue("Step numbers must be sequential", res.steps.map { it.stepNumber } == (1..res.steps.size).toList())
    }
  }

  @Test
  fun solve_rcFilter_computesTimeConstantAndCutoff() {
    val proj =
      CircuitProject(
        id = "rc_math",
        name = "RC Math",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "5")),
            PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
            PlacedComponent("c1", "capacitor", "C1", 0f, 2f, params = mapOf("capacitance" to "1u")),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "c1", "p1"),
            Wire("w3", "c1", "p2", "v1", "neg"),
            Wire("w4", "v1", "neg", "g1", "gnd"),
          ),
        simulationSettings = SimulationSettings(analysisMode = AnalysisMode.DC_OP),
      )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val res = CircuitMathSolver.solve(proj, snap, MathAnalysisTopic.RC_RL_FILTERS)
    assertTrue(res.steps.isNotEmpty())
    // tau = 1k * 1u = 1 ms -> fc = 1 / (2*pi*1ms) ~= 159.15 Hz
    val fcRow = res.comparisons.firstOrNull { it.unit == "Hz" }
    if (fcRow != null) {
      assertEquals(1.0 / (2.0 * PI * 1e-3), fcRow.theoreticalValue, 0.5)
    }
    assertTrue(res.steps.any { it.resultSummary.contains("1.00") || it.resultSummary.contains("159") })
  }

  @Test
  fun solve_zeroVoltSource_handlesDivideByZeroGracefullyAndFlagsNonlinearParts() {
    val proj = dividerProject(vIn = "0", r1 = "1k", r2 = "1k")
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val res = CircuitMathSolver.solve(proj, snap, MathAnalysisTopic.VOLTAGE_DIVIDER)
    for (row in res.comparisons) {
      if (row.theoreticalValue == 0.0 && row.simulatedValue != 0.0) {
        assertNull(row.percentError)
      }
      assertTrue(row.theoreticalValue.isFinite())
      assertTrue(row.simulatedValue.isFinite())
    }

    val diodeProj =
      CircuitProject(
        id = "nl_math",
        name = "Diode Nonlinear",
        components =
          listOf(
            PlacedComponent("v1", "dc_voltage_source", "V1", -4f, 0f, params = mapOf("voltage" to "5")),
            PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to "1k")),
            PlacedComponent("d1", "led", "LED1", 0f, 2f),
            PlacedComponent("g1", "ground", "GND", -4f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "v1", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "d1", "anode"),
            Wire("w3", "d1", "cathode", "v1", "neg"),
            Wire("w4", "v1", "neg", "g1", "gnd"),
          ),
      )
    val diodeSnap = CircuitSimulator().solveDcOperatingPoint(diodeProj)
    val nlRes = CircuitMathSolver.solve(diodeProj, diodeSnap, MathAnalysisTopic.AUTO_OVERVIEW)
    assertTrue(nlRes.limitations.any { it.contains("Non-linear", ignoreCase = true) })
  }
}
