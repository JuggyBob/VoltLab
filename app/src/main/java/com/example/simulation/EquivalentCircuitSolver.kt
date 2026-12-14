package com.example.simulation

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.LocalizedCatalogBundle
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.model.Wire
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs

data class VoltageDividerResult(
  val vOutVolts: Double,
  val currentAmps: Double,
  val powerR1Watts: Double,
  val powerR2Watts: Double,
)

data class RcFilterResult(
  val tauSec: Double,
  val cutoffHz: Double,
)

data class TheveninResult(
  val netA: Int,
  val netB: Int,
  val vThVolts: Double,
  val rThOhms: Double,
  val iNortonAmps: Double,
  val isOpenCircuit: Boolean = false,
  val note: String = "",
)

/**
 * Analytical closed-form circuit calculators + numerical MNA Thevenin/Norton port extractor.
 * Cleanly separated from the core MnaEngine solver.
 */
object EquivalentCircuitSolver {
  fun seriesResistors(values: List<Double>): Double =
    values.filter { it > 0.0 }.sum()

  fun parallelResistors(values: List<Double>): Double {
    val valid = values.filter { it > 0.0 }
    if (valid.isEmpty()) return 0.0
    val sumInv = valid.sumOf { 1.0 / it }
    return if (sumInv > 0.0) 1.0 / sumInv else 0.0
  }

  fun seriesCapacitors(values: List<Double>): Double {
    val valid = values.filter { it > 0.0 }
    if (valid.isEmpty()) return 0.0
    val sumInv = valid.sumOf { 1.0 / it }
    return if (sumInv > 0.0) 1.0 / sumInv else 0.0
  }

  fun parallelCapacitors(values: List<Double>): Double =
    values.filter { it > 0.0 }.sum()

  fun seriesInductors(values: List<Double>): Double =
    values.filter { it > 0.0 }.sum()

  fun parallelInductors(values: List<Double>): Double {
    val valid = values.filter { it > 0.0 }
    if (valid.isEmpty()) return 0.0
    val sumInv = valid.sumOf { 1.0 / it }
    return if (sumInv > 0.0) 1.0 / sumInv else 0.0
  }

  fun solveVoltageDivider(vin: Double, r1: Double, r2: Double): VoltageDividerResult {
    val safeR1 = r1.coerceAtLeast(1e-6)
    val safeR2 = r2.coerceAtLeast(1e-6)
    val i = vin / (safeR1 + safeR2)
    val vOut = i * safeR2
    return VoltageDividerResult(
      vOutVolts = vOut,
      currentAmps = i,
      powerR1Watts = i * i * safeR1,
      powerR2Watts = i * i * safeR2,
    )
  }

  fun solveRcFilter(rOhms: Double, cFarads: Double): RcFilterResult {
    val tau = (rOhms * cFarads).coerceAtLeast(1e-15)
    return RcFilterResult(
      tauSec = tau,
      cutoffHz = 1.0 / (2.0 * PI * tau),
    )
  }

  /**
   * Computes the exact DC Thevenin & Norton equivalent seen between [netA] (+) and [netB] (-)
   * in [project] using open-circuit MNA solution and 1 mA test-current injection with
   * independent sources deactivated.
   */
  fun computeTheveninNorton(
    project: CircuitProject,
    netA: Int,
    netB: Int,
    localization: LocalizedCatalogBundle? = null,
  ): TheveninResult {
    val strings = localization?.ui
    if (netA == netB) {
      return TheveninResult(netA, netB, 0.0, 0.0, 0.0, note = strings?.get("dmm_select_distinct") ?: "Select two distinct circuit nets.")
    }
    val expanded = SubcircuitExpander.expand(project)
    val flatProj = expanded.flatProject
    val sim = CircuitSimulator()
    val ocSnap = sim.solveDcOperatingPoint(flatProj, localization)
    if (!ocSnap.converged || ocSnap.errorMessage != null) {
      return TheveninResult(
        netA,
        netB,
        0.0,
        0.0,
        0.0,
        isOpenCircuit = true,
        note = ocSnap.errorMessage ?: strings?.get("sim_singular_err") ?: "Circuit did not converge.",
      )
    }
    val vA = ocSnap.nodeVoltages[netA] ?: 0.0
    val vB = ocSnap.nodeVoltages[netB] ?: 0.0
    val vTh = vA - vB

    // Build passive network with independent sources zeroed out
    val zeroedComponents =
      flatProj.components.map { comp ->
        when (comp.typeId) {
          "dc_voltage_source", "battery", "battery_pack", "power_rail" ->
            comp.copy(params = comp.params + ("voltage" to "0.0"))
          "ac_voltage_source", "function_generator" ->
            comp.copy(params = comp.params + ("offset" to "0.0") + ("amplitude" to "0.0"))
          "pulse_generator" ->
            comp.copy(params = comp.params + ("vLow" to "0.0") + ("vHigh" to "0.0"))
          "clock_generator", "pwm_controller" ->
            comp.copy(params = comp.params + ("vHigh" to "0.0") + ("dutyCycle" to "0.0"))
          "microphone" ->
            comp.copy(params = comp.params + ("amplitude" to "0.0"))
          "dc_current_source" ->
            comp.copy(params = comp.params + ("current" to "0.0"))
          "ac_current_source" ->
            comp.copy(params = comp.params + ("offset" to "0.0") + ("amplitude" to "0.0"))
          "custom_subcircuit_2pin" ->
            if (comp.params["behavior"] == "VOLTAGE_SOURCE") comp.copy(params = comp.params + ("voltageVolts" to "0.0"))
            else comp
          else -> comp
        }
      }

    // Find a representative pin on netA and netB to attach our 1mA test current source
    val pinA = ocSnap.netByTerminal.entries.firstOrNull { it.value == netA }?.key
    val pinB = ocSnap.netByTerminal.entries.firstOrNull { it.value == netB }?.key
    if (pinA == null || pinB == null) {
      return TheveninResult(
        netA,
        netB,
        vTh,
        0.0,
        0.0,
        isOpenCircuit = true,
        note = strings?.get("eq_th_floating") ?: "Unable to locate terminals for chosen nets.",
      )
    }

    val testId = "__th_test_" + UUID.randomUUID().toString().take(6)
    val iTest = 0.001 // 1 mA
    val testComp =
      PlacedComponent(
        id = testId,
        typeId = "dc_current_source",
        label = "ITEST",
        x = 0f,
        y = 0f,
        params = mapOf("current" to iTest.toString()),
      )
    val testWires =
      listOf(
        Wire(id = "${testId}_w1", fromComponentId = testId, fromPinId = "out", toComponentId = pinA.first, toPinId = pinA.second),
        Wire(id = "${testId}_w2", fromComponentId = testId, fromPinId = "in", toComponentId = pinB.first, toPinId = pinB.second),
      )

    val zeroProject = flatProj.copy(components = zeroedComponents + testComp, wires = flatProj.wires + testWires)
    val rSnap = sim.solveDcOperatingPoint(zeroProject, localization)
    if (!rSnap.converged || rSnap.errorMessage != null) {
      return TheveninResult(
        netA,
        netB,
        vTh,
        0.0,
        0.0,
        isOpenCircuit = true,
        note = rSnap.errorMessage ?: strings?.get("sim_singular_err") ?: "Passive port test did not converge.",
      )
    }
    val vTestA = rSnap.pinStates[pinA]?.voltage ?: 0.0
    val vTestB = rSnap.pinStates[pinB]?.voltage ?: 0.0
    val rTh = (vTestA - vTestB) / iTest
    val isOpen = !rTh.isFinite() || abs(rTh) > 1e9
    val iNorton = if (!isOpen && abs(rTh) > 1e-6) vTh / rTh else 0.0
    val desc =
      when {
        isOpen -> strings?.get("eq_th_floating") ?: "Open-circuit port (> 1 GΩ); voltage defined only via leakage."
        else -> strings?.get("eq_th_valid") ?: "DC Thevenin/Norton model (independent sources deactivated)."
      }

    return TheveninResult(
      netA = netA,
      netB = netB,
      vThVolts = vTh,
      rThOhms = rTh,
      iNortonAmps = iNorton,
      isOpenCircuit = isOpen,
      note = desc,
    )
  }
}
