package com.example.simulation

import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

class AcPhasorSolverTest {

  private fun rcLowPassProject(freqHz: Double = 1000.0, rOhms: Double = 1000.0, capF: Double = 159.155e-9): CircuitProject =
    CircuitProject(
      id = "phasor_rc",
      name = "RC Low Pass",
      components =
        listOf(
          PlacedComponent("vac", "ac_voltage_source", "V1", -4f, 0f, params = mapOf("amplitude" to "10", "frequency" to freqHz.toString())),
          PlacedComponent("r1", "resistor", "R1", 0f, -2f, params = mapOf("resistance" to rOhms.toString())),
          PlacedComponent("c1", "capacitor", "C1", 0f, 2f, params = mapOf("capacitance" to capF.toString())),
          PlacedComponent("g1", "ground", "GND", -4f, 4f),
        ),
      wires =
        listOf(
          Wire("w1", "vac", "pos", "r1", "p1"),
          Wire("w2", "r1", "p2", "c1", "p1"),
          Wire("w3", "c1", "p2", "vac", "neg"),
          Wire("w4", "vac", "neg", "g1", "gnd"),
        ),
    )

  @Test
  fun analyze_rcLowPassAtCutoff_yieldsMinus3DbAndMinus45DegAndLeadingCurrent() {
    val freq = 1000.0
    val r = 1000.0
    val c = 1.0 / (2.0 * PI * r * freq) // exact fc = 1 kHz
    val proj = rcLowPassProject(freq, r, c)

    val rmsRes = AcPhasorSolver.analyze(proj, frequencyHz = freq, convention = PhasorConvention.RMS)
    assertTrue(rmsRes.converged)
    assertEquals(ReactiveBehavior.CAPACITIVE, rmsRes.dominantPhaseCharacter)

    // Find capacitor impedance entry
    val cEntry = rmsRes.componentImpedances.first { it.componentId == "c1" }
    assertEquals(0.05, cEntry.impedance.re, 0.05)
    assertEquals(-1000.0, cEntry.impedance.im, 0.5)
    assertEquals(-90.0, cEntry.impedanceAngleDeg, 0.2)

    // Vout across C1 should be Vin / sqrt(2) ∠ -45°
    val expectedVoutMagRms = (10.0 / sqrt(2.0)) / sqrt(2.0) // 5.0 Vrms
    assertEquals(expectedVoutMagRms, cEntry.voltagePhasor.mag, 0.05)
    assertEquals(-45.0, cEntry.voltagePhasor.angleDeg, 0.5)
  }

  @Test
  fun analyze_peakVsRms_scalesMagnitudesBySqrt2WhileRealAndReactivePowerStayInvariant() {
    val proj = rcLowPassProject(freqHz = 1000.0, rOhms = 1000.0, capF = 100e-9)
    val rms = AcPhasorSolver.analyze(proj, frequencyHz = 1000.0, convention = PhasorConvention.RMS)
    val peak = AcPhasorSolver.analyze(proj, frequencyHz = 1000.0, convention = PhasorConvention.PEAK)
    assertTrue(rms.converged && peak.converged)

    assertEquals(peak.excitationPhasor.mag, rms.excitationPhasor.mag * sqrt(2.0), 1e-4)
    assertEquals(rms.totalRealPowerWatts, peak.totalRealPowerWatts, 1e-4)
    assertEquals(rms.totalReactivePowerVar, peak.totalReactivePowerVar, 1e-4)
  }

  @Test
  fun analyze_seriesRlcAtResonance_cancelsNetReactanceAndReportsResonanceFrequency() {
    // L = 1mH, C = 1uF -> f0 = 5032.92 Hz
    val l = 1e-3
    val c = 1e-6
    val f0 = 1.0 / (2.0 * PI * sqrt(l * c))
    val proj =
      CircuitProject(
        id = "rlc_res",
        name = "Series RLC",
        components =
          listOf(
            PlacedComponent("vac", "ac_voltage_source", "V1", -6f, 0f, params = mapOf("amplitude" to "10", "frequency" to f0.toString())),
            PlacedComponent("r1", "resistor", "R1", -2f, -2f, params = mapOf("resistance" to "100")),
            PlacedComponent("l1", "inductor", "L1", 2f, -2f, params = mapOf("inductance" to l.toString())),
            PlacedComponent("c1", "capacitor", "C1", 2f, 2f, params = mapOf("capacitance" to c.toString())),
            PlacedComponent("g1", "ground", "GND", -6f, 4f),
          ),
        wires =
          listOf(
            Wire("w1", "vac", "pos", "r1", "p1"),
            Wire("w2", "r1", "p2", "l1", "p1"),
            Wire("w3", "l1", "p2", "c1", "p1"),
            Wire("w4", "c1", "p2", "vac", "neg"),
            Wire("w5", "vac", "neg", "g1", "gnd"),
          ),
      )

    val res = AcPhasorSolver.analyze(proj, frequencyHz = f0, convention = PhasorConvention.RMS)
    assertTrue(res.converged)
    assertNotNull(res.resonance)
    assertEquals(f0, res.resonance!!.resonantFreqHz, 1.0)
    assertEquals(0.0, res.totalReactivePowerVar, 1e-3)
    assertEquals(1.0, res.powerFactor ?: 0.0, 0.01)
    assertEquals(ReactiveBehavior.RESISTIVE, res.dominantPhaseCharacter)

    // Verify |Z_L| ~= |Z_C| and reactive parts cancel (while physical ESR/R_s remains in real part)
    val zl = res.componentImpedances.first { it.componentId == "l1" }.impedance
    val zc = res.componentImpedances.first { it.componentId == "c1" }.impedance
    assertEquals(abs(zl.im), abs(zc.im), 0.1)
    assertTrue(abs(zl.im + zc.im) < 0.2)
  }
}
