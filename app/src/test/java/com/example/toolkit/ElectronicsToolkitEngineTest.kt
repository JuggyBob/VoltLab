package com.example.toolkit

import com.example.model.CircuitProject
import com.example.simulation.CircuitSimulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElectronicsToolkitEngineTest {

  @Test
  fun eSeriesMatchingAndColorBands_roundTripAccurately() {
    val e12 = ElectronicsToolkitEngine.nearestStandardValue(4650.0, ESeries.E12)
    assertEquals(4700.0, e12.nearestValue, 1e-6)

    val e24 = ElectronicsToolkitEngine.nearestStandardValue(465.0, ESeries.E24)
    assertEquals(470.0, e24.nearestValue, 1e-6)

    val encoded4 = ElectronicsToolkitEngine.encodeResistorValue(4700.0, bandCount = 4, tolerancePct = 5.0)
    assertEquals(
      listOf(ResistorBandColor.YELLOW, ResistorBandColor.VIOLET, ResistorBandColor.RED, ResistorBandColor.GOLD),
      encoded4.bands,
    )
    val decoded4 = ElectronicsToolkitEngine.decodeResistorBands(encoded4.bands)
    assertNotNull(decoded4)
    assertEquals(4700.0, decoded4!!.resistanceOhms, 1e-3)

    val encoded5 = ElectronicsToolkitEngine.encodeResistorValue(10500.0, bandCount = 5, tolerancePct = 1.0)
    val decoded5 = ElectronicsToolkitEngine.decodeResistorBands(encoded5.bands)
    assertNotNull(decoded5)
    assertEquals(10500.0, decoded5!!.resistanceOhms, 1.0)
  }

  @Test
  fun calculators_ohmsDividerLedFilterOpAmp555AcZ_computeExactFormulas() {
    val ohm = ElectronicsToolkitEngine.solveOhmsLaw(voltage = 12.0, current = null, resistance = 1000.0, power = null)
    assertTrue(ohm.valid)
    assertEquals(0.012, ohm.currentA, 1e-6)
    assertEquals(0.144, ohm.powerW, 1e-6)

    val div = ElectronicsToolkitEngine.solveVoltageDivider(10.0, 1000.0, 1000.0, rLoadOhms = 1000.0)
    assertEquals(5.0, div.vOutUnloaded, 1e-6)
    assertEquals(10.0 / 3.0, div.vOutLoaded ?: 0.0, 1e-4)

    val led = ElectronicsToolkitEngine.solveLedResistor(5.0, 2.0, 15.0)
    assertTrue(led.valid)
    assertEquals(200.0, led.exactOhms, 1e-3)
    assertEquals(200.0, led.nearestE24Ohms, 1e-3)

    val rc = ElectronicsToolkitEngine.solveRcRlFilter(isRc = true, rOhms = 1000.0, reactiveValue = 159.155e-9, testFreqHz = 1000.0)
    assertEquals(1000.0, rc.cutoffFreqHz, 2.0)
    assertEquals(-3.01, rc.gainDbAtTestFreq ?: 0.0, 0.1)

    val oa = ElectronicsToolkitEngine.solveOpAmpGain(isInverting = false, r1Ohms = 1000.0, rfOhms = 9000.0, vIn = 0.5)
    assertEquals(10.0, oa.gain, 1e-6)
    assertEquals(5.0, oa.vOutIdeal, 1e-6)

    val t555 = ElectronicsToolkitEngine.solveTimer555(astable = true, r1Ohms = 1000.0, r2Ohms = 10000.0, capF = 10e-6)
    assertNotNull(t555.frequencyHz)
    assertTrue((t555.dutyCyclePct ?: 0.0) in 50.0..60.0)

    val acZ = ElectronicsToolkitEngine.solveAcImpedance(1000.0, 100.0, 10e-3, 1e-6)
    assertTrue(acZ.impedanceMagOhms > 100.0)
    assertNotNull(acZ.resonantFreqHz)
  }

  @Test
  fun generatedSubcircuits_simulateCleanlyInMnaEngine() {
    val sim = CircuitSimulator()

    val divBp = ElectronicsToolkitEngine.buildVoltageDividerSubcircuit(10.0, 1000.0, 1000.0)
    val divProj = CircuitProject(id = "bp1", name = divBp.title, components = divBp.components, wires = divBp.wires)
    val divSnap = sim.solveDcOperatingPoint(divProj)
    assertTrue(divSnap.converged)
    assertTrue(divSnap.nodeVoltages.values.any { kotlin.math.abs(it - 5.0) < 0.05 })

    val oaBp = ElectronicsToolkitEngine.buildOpAmpSubcircuit(isInverting = true, r1Ohms = 1000.0, rfOhms = 2000.0, vIn = 1.5)
    val oaProj = CircuitProject(id = "bp2", name = oaBp.title, components = oaBp.components, wires = oaBp.wires)
    val oaSnap = sim.solveDcOperatingPoint(oaProj)
    assertTrue(oaSnap.converged)
    assertTrue(oaSnap.nodeVoltages.values.any { kotlin.math.abs(it - (-3.0)) < 0.1 })

    val t555Bp = ElectronicsToolkitEngine.buildTimer555Subcircuit(astable = true, r1Ohms = 1000.0, r2Ohms = 4700.0, capF = 1e-6)
    val t555Proj = CircuitProject(id = "bp3", name = t555Bp.title, components = t555Bp.components, wires = t555Bp.wires)
    val t555Snap = sim.runTransientBatch(t555Proj, 0.01)
    assertTrue(t555Snap.converged)
  }
}
