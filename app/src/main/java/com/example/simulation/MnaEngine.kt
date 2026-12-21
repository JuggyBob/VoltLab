package com.example.simulation

import com.example.catalog.ComponentCatalog
import com.example.model.AcFrequencyPoint
import com.example.model.AnalysisMode
import com.example.model.ComponentRuntimeState
import com.example.model.ConnectivityReport
import com.example.model.PinElectricalState
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.SimulationWarning
import com.example.model.UiStrings
import com.example.model.UnitFormatter
import com.example.model.WarningSeverity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Stateful simulation context holding reactive component histories (capacitor voltages,
 * inductor currents), latching flip-flop / 555 / counter / thyristor states, and
 * edge-detector memories across transient time steps.
 */
class MnaTransientState {
  val capVoltages = mutableMapOf<String, Double>()
  val capCurrents = mutableMapOf<String, Double>()
  val indCurrents = mutableMapOf<String, Double>()
  val latchStates = mutableMapOf<String, Boolean>()
  val counterValues = mutableMapOf<String, Int>()
  val prevClkHigh = mutableMapOf<String, Boolean>()
  val blownFuses = mutableSetOf<String>()
  val fuseThermalEnergy = mutableMapOf<String, Double>()
  val prevParamBlown = mutableMapOf<String, Boolean>()
  val scrLatched = mutableMapOf<String, Boolean>()
  val relayEnergized = mutableMapOf<String, Boolean>()
  val stepperAngle = mutableMapOf<String, Float>()
  val servoAngle = mutableMapOf<String, Float>()
  val servoPulseHighSec = mutableMapOf<String, Double>()
  val servoFrameSec = mutableMapOf<String, Double>()
  val servoPrevHigh = mutableMapOf<String, Boolean>()
  val servoTargetDeg = mutableMapOf<String, Float>()
  val servoEnergized = mutableMapOf<String, Boolean>()
  val prevCoilSigns = mutableMapOf<String, Pair<Int, Int>>()
  val freqCrossings = mutableMapOf<String, MutableList<Double>>()
  val prevFreqInputHigh = mutableMapOf<String, Boolean>()

  fun reset() {
    capVoltages.clear()
    capCurrents.clear()
    indCurrents.clear()
    latchStates.clear()
    counterValues.clear()
    prevClkHigh.clear()
    blownFuses.clear()
    fuseThermalEnergy.clear()
    prevParamBlown.clear()
    scrLatched.clear()
    relayEnergized.clear()
    stepperAngle.clear()
    servoAngle.clear()
    servoPulseHighSec.clear()
    servoFrameSec.clear()
    servoPrevHigh.clear()
    servoTargetDeg.clear()
    servoEnergized.clear()
    prevCoilSigns.clear()
    freqCrossings.clear()
    prevFreqInputHigh.clear()
  }

  fun pruneExcept(activeIds: Set<String>) {
    indCurrents.keys.retainAll { key ->
      val baseId =
        when {
          key.endsWith("_mag") -> key.removeSuffix("_mag")
          key.endsWith("_lm") -> key.removeSuffix("_lm")
          else -> key
        }
      baseId in activeIds
    }
    capVoltages.keys.retainAll { key ->
      val baseId =
        when {
          key.endsWith("_cp") -> key.removeSuffix("_cp")
          key.endsWith("_cm") -> key.removeSuffix("_cm")
          else -> key
        }
      baseId in activeIds
    }
    latchStates.keys.retainAll(activeIds)
    counterValues.keys.retainAll(activeIds)
    prevClkHigh.keys.retainAll(activeIds)
    blownFuses.retainAll(activeIds)
    fuseThermalEnergy.keys.retainAll(activeIds)
    prevParamBlown.keys.retainAll(activeIds)
    scrLatched.keys.retainAll(activeIds)
    relayEnergized.keys.retainAll(activeIds)
    stepperAngle.keys.retainAll(activeIds)
    servoAngle.keys.retainAll(activeIds)
    servoPulseHighSec.keys.retainAll(activeIds)
    servoFrameSec.keys.retainAll(activeIds)
    servoPrevHigh.keys.retainAll(activeIds)
    servoTargetDeg.keys.retainAll(activeIds)
    servoEnergized.keys.retainAll(activeIds)
    prevCoilSigns.keys.retainAll(activeIds)
    freqCrossings.keys.retainAll(activeIds)
    prevFreqInputHigh.keys.retainAll(activeIds)
  }
}

object MnaEngine {
  private const val VT = 0.02585 // Thermal voltage kT/q at 300K
  private const val G_MIN = 1e-11
  private const val MAX_EXP_ARG = 100.0

  fun solveStep(
    components: List<PlacedComponent>,
    connectivity: ConnectivityReport,
    state: MnaTransientState,
    timeSec: Double,
    dtSec: Double,
    isTransient: Boolean,
    ambientTempC: Double = 25.0,
    prevSolution: DoubleArray? = null,
    strings: UiStrings? = null,
  ): Pair<SimulationSnapshot, DoubleArray?> {
    if (connectivity.groundNetId == null || (connectivity.netCount == 0 && components.none { it.typeId == "power_rail" })) {
      return SimulationSnapshot(
        status = if (components.isEmpty()) SimulationStatus.STOPPED else SimulationStatus.ERROR,
        warnings = connectivity.warnings,
        errorMessage = connectivity.warnings.firstOrNull { it.severity == WarningSeverity.ERROR }?.message,
      ) to null
    }

    val nNets = connectivity.netCount
    val netOf = connectivity.netByTerminal

    fun net(compId: String, pinId: String): Int = netOf[compId to pinId] ?: -1
    fun isConn(compId: String, pinId: String): Boolean = connectivity.isConnected(compId, pinId)

    // Identify extra MNA branch current rows (independent voltage sources, transformers, controlled sources)
    val vSourceComponents = mutableListOf<PlacedComponent>()
    val transformerComponents = mutableListOf<PlacedComponent>()
    val txCtComponents = mutableListOf<PlacedComponent>()
    val vcvsComponents = mutableListOf<PlacedComponent>()
    val ccvsComponents = mutableListOf<PlacedComponent>()
    val cccsComponents = mutableListOf<PlacedComponent>()
    for (c in components) {
      when (c.typeId) {
        "dc_voltage_source",
        "battery",
        "battery_pack",
        "ac_voltage_source",
        "function_generator",
        "pulse_generator",
        "clock_generator",
        "power_rail" -> vSourceComponents.add(c)
        "transformer",
        "coupled_inductor" -> transformerComponents.add(c)
        "transformer_ct" -> txCtComponents.add(c)
        "vcvs" -> vcvsComponents.add(c)
        "ccvs" -> ccvsComponents.add(c)
        "cccs" -> cccsComponents.add(c)
      }
    }

    val vBranchBase = nNets
    val txBranchBase = nNets + vSourceComponents.size
    val txCtBranchBase = txBranchBase + transformerComponents.size * 2
    val vcvsBranchBase = txCtBranchBase + txCtComponents.size * 3
    val ccvsBranchBase = vcvsBranchBase + vcvsComponents.size
    val cccsBranchBase = ccvsBranchBase + ccvsComponents.size * 2
    val totalUnknowns = cccsBranchBase + cccsComponents.size

    if (totalUnknowns == 0) {
      return SimulationSnapshot(
        status = SimulationStatus.STOPPED,
        warnings = connectivity.warnings,
      ) to DoubleArray(0)
    }

    state.pruneExcept(components.mapTo(HashSet(components.size)) { it.id })

    // Initialize capacitor initial voltages & inductor initial currents on first transient step
    if (isTransient && dtSec > 0.0) {
      for (c in components) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        if (c.typeId in capTypes && !state.capVoltages.containsKey(c.id)) {
          state.capVoltages[c.id] = UnitFormatter.getDouble(def, c.params, "initialVoltage")
        }
        if (c.typeId in indTypes && !state.indCurrents.containsKey(c.id)) {
          state.indCurrents[c.id] = UnitFormatter.getDouble(def, c.params, "initialCurrent")
        }
        if ((c.typeId == "transformer" || c.typeId == "coupled_inductor" || c.typeId == "transformer_ct") && !state.indCurrents.containsKey("${c.id}_mag")) {
          state.indCurrents["${c.id}_mag"] = 0.0
        }
        if (c.typeId == "crystal") {
          state.indCurrents.putIfAbsent("${c.id}_lm", 0.0)
          state.capVoltages.putIfAbsent("${c.id}_cm", 0.0)
          state.capVoltages.putIfAbsent("${c.id}_cp", 0.0)
        }
        if (c.typeId == "varactor_diode" && !state.capVoltages.containsKey(c.id)) {
          state.capVoltages[c.id] = 0.0
        }
      }
    }

    // Check whether circuit contains nonlinear devices
    val hasNonlinear =
      components.any {
        it.typeId in nonlinearTypes
      }

    var x =
      if (prevSolution != null && prevSolution.size == totalUnknowns) {
        prevSolution.clone()
      } else {
        DoubleArray(totalUnknowns)
      }

    val maxIterations = if (hasNonlinear) 45 else 2
    var converged = false
    var iters = 0
    val warnings = connectivity.warnings.toMutableList()
    val latchedOpAmps = mutableMapOf<String, Double>()
    val opAmpStampedGm = mutableMapOf<String, Double>()

    // Helper to read voltage of a net from current vector x
    fun vNet(n: Int, vec: DoubleArray): Double = if (n <= 0 || n > nNets) 0.0 else vec[n - 1]

    for (iter in 0 until maxIterations) {
      opAmpStampedGm.clear()
      iters = iter + 1
      val a = Array(totalUnknowns) { DoubleArray(totalUnknowns) }
      val b = DoubleArray(totalUnknowns)

      // Gmin stabilization from every non-ground node to ground
      for (i in 0 until nNets) {
        a[i][i] += G_MIN
      }

      fun stampConductance(n1: Int, n2: Int, g: Double) {
        if (g == 0.0 || g.isNaN() || g.isInfinite()) return
        if (n1 > 0) a[n1 - 1][n1 - 1] += g
        if (n2 > 0) a[n2 - 1][n2 - 1] += g
        if (n1 > 0 && n2 > 0) {
          a[n1 - 1][n2 - 1] -= g
          a[n2 - 1][n1 - 1] -= g
        }
      }

      fun stampCurrentSource(nFrom: Int, nTo: Int, current: Double) {
        // Current flows from nFrom to nTo
        if (current == 0.0 || current.isNaN() || current.isInfinite()) return
        if (nFrom > 0) b[nFrom - 1] -= current
        if (nTo > 0) b[nTo - 1] += current
      }

      fun stampNorton(nPos: Int, nNeg: Int, vTarget: Double, rOut: Double) {
        val g = 1.0 / max(rOut, 1e-4)
        stampConductance(nPos, nNeg, g)
        stampCurrentSource(nNeg, nPos, vTarget * g)
      }

      fun stampLinearizedDiode(
        nA: Int,
        nK: Int,
        vPrev: Double,
        isCurrent: Double,
        nIdeality: Double,
        rSeries: Double = 0.5,
        maxForwardV: Double = 1.2,
      ) {
        val nVt = nIdeality * VT
        val maxG = 1.0 / max(rSeries, 0.05)
        val vKnee = (nVt * ln((maxG * nVt / max(isCurrent, 1e-48)).coerceAtLeast(1.0))).coerceAtMost(maxForwardV)
        val vClamped = vPrev.coerceAtLeast(-40.0)
        val (iD, gD) =
          if (vClamped <= vKnee) {
            val arg = (vClamped / nVt).coerceIn(-40.0, MAX_EXP_ARG)
            val expVal = exp(arg)
            val i = isCurrent * (expVal - 1.0) + vClamped * 1e-9
            val g = min(maxG, (isCurrent / nVt) * expVal + 1e-9)
            i to g
          } else {
            val iKnee = isCurrent * (exp((vKnee / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0)
            val i = iKnee + maxG * (vClamped - vKnee)
            i to maxG
          }
        val iEq = iD - gD * vClamped
        stampConductance(nA, nK, gD)
        stampCurrentSource(nA, nK, iEq)
      }

      fun stampVoltageBranch(branchIdx: Int, nPos: Int, nNeg: Int, voltage: Double, seriesR: Double) {
        if (nPos > 0) {
          a[nPos - 1][branchIdx] += 1.0
          a[branchIdx][nPos - 1] += 1.0
        }
        if (nNeg > 0) {
          a[nNeg - 1][branchIdx] -= 1.0
          a[branchIdx][nNeg - 1] -= 1.0
        }
        a[branchIdx][branchIdx] -= max(seriesR, 1e-5)
        b[branchIdx] = voltage
      }

      // 1. Stamp independent voltage sources & power rails
      for ((idx, c) in vSourceComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val branchIdx = vBranchBase + idx
        when (c.typeId) {
          "dc_voltage_source" -> {
            val v = UnitFormatter.getDouble(def, c.params, "voltage")
            val r = UnitFormatter.getDouble(def, c.params, "seriesR")
            stampVoltageBranch(branchIdx, net(c.id, "pos"), net(c.id, "neg"), v, r)
          }
          "battery", "battery_pack" -> {
            val v = UnitFormatter.getDouble(def, c.params, "voltage")
            val r = UnitFormatter.getDouble(def, c.params, if (c.typeId == "battery") "internalR" else "internalR")
            stampVoltageBranch(branchIdx, net(c.id, "pos"), net(c.id, "neg"), v, r)
          }
          "power_rail" -> {
            val v = UnitFormatter.getDouble(def, c.params, "voltage")
            stampVoltageBranch(branchIdx, net(c.id, "vcc"), 0, v, 0.001)
          }
          "ac_voltage_source" -> {
            val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            val offset = UnitFormatter.getDouble(def, c.params, "offset")
            val phaseRad = Math.toRadians(UnitFormatter.getDouble(def, c.params, "phase"))
            val v = if (isTransient) offset + amp * sin(2.0 * PI * freq * timeSec + phaseRad) else offset
            stampVoltageBranch(branchIdx, net(c.id, "pos"), net(c.id, "neg"), v, 0.001)
          }
          "function_generator" -> {
            val v = evaluateFunctionGen(def, c, timeSec, isTransient)
            stampVoltageBranch(branchIdx, net(c.id, "pos"), net(c.id, "neg"), v, 0.01)
          }
          "pulse_generator" -> {
            val vLow = UnitFormatter.getDouble(def, c.params, "vLow")
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            val duty = UnitFormatter.getDouble(def, c.params, "dutyCycle") / 100.0
            val phase = ((timeSec * freq) % 1.0 + 1.0) % 1.0
            val v = if (phase < duty) vHigh else vLow
            stampVoltageBranch(branchIdx, net(c.id, "pos"), net(c.id, "neg"), v, 0.01)
          }
          "clock_generator" -> {
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val duty = UnitFormatter.getDouble(def, c.params, "dutyCycle") / 100.0
            val phase = ((timeSec * freq) % 1.0 + 1.0) % 1.0
            val v = if (phase < duty) vHigh else 0.0
            stampVoltageBranch(branchIdx, net(c.id, "out"), net(c.id, "gnd"), v, 1.0)
          }
        }
      }

      // 2. Stamp transformers & coupled inductors with magnetizing inductance (blocks DC, couples AC)
      for ((idx, c) in transformerComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, c.params, "ratio").coerceAtLeast(0.05) // N1 / N2
        val rw = UnitFormatter.getDouble(def, c.params, "windingR").coerceAtLeast(0.05)
        val lm = if (c.typeId == "coupled_inductor") 0.05 else 0.5
        val bP = txBranchBase + idx * 2
        val bS = bP + 1
        val p1 = net(c.id, "p1")
        val p2 = net(c.id, "p2")
        val s1 = net(c.id, "s1")
        val s2 = net(c.id, "s2")
        // KCL contributions
        if (p1 > 0) a[p1 - 1][bP] += 1.0
        if (p2 > 0) a[p2 - 1][bP] -= 1.0
        if (s1 > 0) a[s1 - 1][bS] += 1.0
        if (s2 > 0) a[s2 - 1][bS] -= 1.0
        // Primary winding equation: Vp - Ip*Rw - ratio*Vs = 0
        if (p1 > 0) a[bP][p1 - 1] += 1.0
        if (p2 > 0) a[bP][p2 - 1] -= 1.0
        if (s1 > 0) a[bP][s1 - 1] -= ratio
        if (s2 > 0) a[bP][s2 - 1] += ratio
        a[bP][bP] -= rw
        // Magnetizing core equation: ratio*Vs - Zmag*(Ip + Is/ratio) = -(Lm/dt)*Imag_prev
        val zMag =
          if (isTransient && dtSec > 0.0) 1e-3 + (lm / dtSec)
          else 1e-3
        val iMagPrev = state.indCurrents["${c.id}_mag"] ?: 0.0
        if (s1 > 0) a[bS][s1 - 1] += ratio
        if (s2 > 0) a[bS][s2 - 1] -= ratio
        a[bS][bP] -= zMag
        a[bS][bS] -= zMag / ratio
        b[bS] = if (isTransient && dtSec > 0.0) -(lm / dtSec) * iMagPrev else 0.0
        // Soft return path on secondary if floating relative to primary ground
        if (s2 > 0) a[s2 - 1][s2 - 1] += 1e-6
        // Leakage conductance across primary for DC stability
        stampConductance(p1, p2, 1e-5)
      }

      // 2b. Stamp center-tapped transformers (3 branch currents: Ip, Is1(s1->ct), Is2(ct->s2))
      for ((idx, c) in txCtComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, c.params, "ratio").coerceAtLeast(0.05) // Np / Ns_total
        val halfRatio = ratio * 2.0
        val rw = UnitFormatter.getDouble(def, c.params, "windingR").coerceAtLeast(0.05)
        val rwSec = rw * 0.5
        val lm = UnitFormatter.getDouble(def, c.params, "magnetizingL").coerceAtLeast(0.01)
        val bP = txCtBranchBase + idx * 3
        val bS1 = bP + 1
        val bS2 = bP + 2
        val p1 = net(c.id, "p1")
        val p2 = net(c.id, "p2")
        val s1 = net(c.id, "s1")
        val ct = net(c.id, "ct")
        val s2 = net(c.id, "s2")
        // KCL contributions
        if (p1 > 0) a[p1 - 1][bP] += 1.0
        if (p2 > 0) a[p2 - 1][bP] -= 1.0
        if (s1 > 0) a[s1 - 1][bS1] += 1.0
        if (ct > 0) {
          a[ct - 1][bS1] -= 1.0
          a[ct - 1][bS2] += 1.0
        }
        if (s2 > 0) a[s2 - 1][bS2] -= 1.0
        // Primary winding equation: V(p1)-V(p2) - Ip*Rw - halfRatio*((V(s1)-V(ct)) - Is1*rwSec) = 0
        if (p1 > 0) a[bP][p1 - 1] += 1.0
        if (p2 > 0) a[bP][p2 - 1] -= 1.0
        if (s1 > 0) a[bP][s1 - 1] -= halfRatio
        if (ct > 0) a[bP][ct - 1] += halfRatio
        a[bP][bP] -= rw
        a[bP][bS1] += halfRatio * rwSec
        // Secondary winding symmetry equation: (V(s1)-V(ct)) - Is1*rwSec - (V(ct)-V(s2)) + Is2*rwSec = 0
        if (s1 > 0) a[bS1][s1 - 1] += 1.0
        if (ct > 0) a[bS1][ct - 1] -= 2.0
        if (s2 > 0) a[bS1][s2 - 1] += 1.0
        a[bS1][bS1] -= rwSec
        a[bS1][bS2] += rwSec
        // Magnetizing core equation: halfRatio*((V(s1)-V(ct)) - Is1*rwSec) - zMag*(Ip + (Is1+Is2)/halfRatio) = -(Lm/dt)*Imag_prev
        val zMag = if (isTransient && dtSec > 0.0) 1e-3 + (lm / dtSec) else 1e-3
        val iMagPrev = state.indCurrents["${c.id}_mag"] ?: 0.0
        if (s1 > 0) a[bS2][s1 - 1] += halfRatio
        if (ct > 0) a[bS2][ct - 1] -= halfRatio
        a[bS2][bP] -= zMag
        a[bS2][bS1] -= (zMag / halfRatio + halfRatio * rwSec)
        a[bS2][bS2] -= zMag / halfRatio
        b[bS2] = if (isTransient && dtSec > 0.0) -(lm / dtSec) * iMagPrev else 0.0
        if (ct > 0) a[ct - 1][ct - 1] += 1e-6
        stampConductance(p1, p2, 1e-5)
      }

      // 2c. Stamp VCVS (SPICE E-element)
      for ((idx, c) in vcvsComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val gain = UnitFormatter.getDouble(def, c.params, "gain")
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1e-4)
        val bIdx = vcvsBranchBase + idx
        val cP = net(c.id, "ctrl_p")
        val cN = net(c.id, "ctrl_n")
        val oP = net(c.id, "out_p")
        val oN = net(c.id, "out_n")
        stampConductance(cP, cN, 1e-9)
        if (oP > 0) {
          a[oP - 1][bIdx] += 1.0
          a[bIdx][oP - 1] += 1.0
        }
        if (oN > 0) {
          a[oN - 1][bIdx] -= 1.0
          a[bIdx][oN - 1] -= 1.0
          a[oN - 1][oN - 1] += 1e-9
        }
        if (cP > 0) a[bIdx][cP - 1] -= gain
        if (cN > 0) a[bIdx][cN - 1] += gain
        a[bIdx][bIdx] -= rOut
      }

      // 2d. Stamp CCVS (SPICE H-element)
      for ((idx, c) in ccvsComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val rm = UnitFormatter.getDouble(def, c.params, "transresistance")
        val rSense = UnitFormatter.getDouble(def, c.params, "rSense").coerceAtLeast(1e-4)
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1e-4)
        val bSense = ccvsBranchBase + idx * 2
        val bOut = bSense + 1
        val cP = net(c.id, "ctrl_p")
        val cN = net(c.id, "ctrl_n")
        val oP = net(c.id, "out_p")
        val oN = net(c.id, "out_n")
        if (cP > 0) {
          a[cP - 1][bSense] += 1.0
          a[bSense][cP - 1] += 1.0
        }
        if (cN > 0) {
          a[cN - 1][bSense] -= 1.0
          a[bSense][cN - 1] -= 1.0
        }
        a[bSense][bSense] -= rSense
        if (oP > 0) {
          a[oP - 1][bOut] += 1.0
          a[bOut][oP - 1] += 1.0
        }
        if (oN > 0) {
          a[oN - 1][bOut] -= 1.0
          a[bOut][oN - 1] -= 1.0
          a[oN - 1][oN - 1] += 1e-9
        }
        a[bOut][bOut] -= rOut
        a[bOut][bSense] -= rm
      }

      // 2e. Stamp CCCS (SPICE F-element)
      for ((idx, c) in cccsComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val gain = UnitFormatter.getDouble(def, c.params, "gain")
        val rSense = UnitFormatter.getDouble(def, c.params, "rSense").coerceAtLeast(1e-4)
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(10.0)
        val bSense = cccsBranchBase + idx
        val cP = net(c.id, "ctrl_p")
        val cN = net(c.id, "ctrl_n")
        val oP = net(c.id, "out_p")
        val oN = net(c.id, "out_n")
        if (cP > 0) {
          a[cP - 1][bSense] += 1.0
          a[bSense][cP - 1] += 1.0
        }
        if (cN > 0) {
          a[cN - 1][bSense] -= 1.0
          a[bSense][cN - 1] -= 1.0
        }
        a[bSense][bSense] -= rSense
        // Output current gain * Isense exits out_p into load and returns into out_n
        if (oP > 0) a[oP - 1][bSense] -= gain
        if (oN > 0) {
          a[oN - 1][bSense] += gain
          a[oN - 1][oN - 1] += 1e-9
        }
        stampConductance(oP, oN, 1.0 / rOut)
      }

      // 3. Stamp all remaining passive, semiconductor, IC, digital, electro, MCU, instrument elements
      for (c in components) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        when (c.typeId) {
          "resistor", "variable_resistor", "thermistor_ntc", "thermistor_ptc", "ldr" -> {
            val r = computeEffectiveResistanceOhms(c.typeId, def, c.params, ambientTempC)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          "potentiometer", "trimmer" -> {
            val rTot = UnitFormatter.getDouble(def, c.params, "resistance")
            val pos = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 0.99)
            val taper = if (c.typeId == "potentiometer") UnitFormatter.getString(def, c.params, "taper") else "Linear"
            val eff = if (taper == "Logarithmic") (10.0.pow(pos) - 1.0) / 9.0 else pos
            val rA = max(rTot * eff, 0.5)
            val rB = max(rTot * (1.0 - eff), 0.5)
            val na = net(c.id, "p1")
            val nb = net(c.id, "p2")
            val nw = net(c.id, "wiper")
            stampConductance(na, nw, 1.0 / rA)
            stampConductance(nw, nb, 1.0 / rB)
          }
          "fuse", "circuit_breaker" -> {
            val paramBlown = UnitFormatter.getBool(def, c.params, "blown")
            if (state.prevParamBlown[c.id] == true && !paramBlown) {
              state.blownFuses.remove(c.id)
              state.fuseThermalEnergy.remove(c.id)
            }
            state.prevParamBlown[c.id] = paramBlown
            val isBlown = paramBlown || c.id in state.blownFuses
            val r = if (isBlown) 1e8 else 0.05
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          in capTypes -> {
            val cap = UnitFormatter.getDouble(def, c.params, "capacitance")
            val esr = if (c.params.containsKey("esr") || def.params.any { it.key == "esr" }) UnitFormatter.getDouble(def, c.params, "esr") else 0.02
            val leakR = if (def.params.any { it.key == "leakageR" }) UnitFormatter.getDouble(def, c.params, "leakageR") else 1e8
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            stampConductance(n1, n2, 1.0 / max(leakR, 1e4))
            if (isTransient && dtSec > 0.0) {
              val vPrev = state.capVoltages[c.id] ?: UnitFormatter.getDouble(def, c.params, "initialVoltage")
              val rEq = esr + dtSec / max(cap, 1e-13)
              val gEq = 1.0 / rEq
              stampConductance(n1, n2, gEq)
              stampCurrentSource(n2, n1, gEq * vPrev)
            }
          }
          in indTypes -> {
            val ind = UnitFormatter.getDouble(def, c.params, "inductance")
            val rs = UnitFormatter.getDouble(def, c.params, "seriesResistance").coerceAtLeast(0.01)
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            if (!isTransient || dtSec <= 0.0) {
              stampConductance(n1, n2, 1.0 / rs)
            } else {
              val iPrev = state.indCurrents[c.id] ?: UnitFormatter.getDouble(def, c.params, "initialCurrent")
              val zL = ind / dtSec
              val gEq = 1.0 / (rs + zL)
              val iNorton = gEq * zL * iPrev
              stampConductance(n1, n2, gEq)
              stampCurrentSource(n1, n2, iNorton)
            }
          }
          "crystal" -> {
            val fs = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(1e3)
            val rs = UnitFormatter.getDouble(def, c.params, "esr").coerceAtLeast(1.0)
            val cm = UnitFormatter.getDouble(def, c.params, "motionalC").coerceAtLeast(1e-16)
            val cp = UnitFormatter.getDouble(def, c.params, "shuntC").coerceAtLeast(1e-13)
            val lm = 1.0 / ((2.0 * PI * fs).let { it * it } * cm)
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            stampConductance(n1, n2, 1e-9)
            if (isTransient && dtSec > 0.0) {
              val gCp = cp / dtSec
              val vCpPrev = state.capVoltages["${c.id}_cp"] ?: 0.0
              stampConductance(n1, n2, gCp)
              stampCurrentSource(n2, n1, gCp * vCpPrev)
              val zL = lm / dtSec
              val zC = dtSec / cm
              val rEq = rs + zL + zC
              val gM = 1.0 / rEq
              val iMPrev = state.indCurrents["${c.id}_lm"] ?: 0.0
              val vCmPrev = state.capVoltages["${c.id}_cm"] ?: 0.0
              stampConductance(n1, n2, gM)
              stampCurrentSource(n1, n2, gM * (zL * iMPrev - vCmPrev))
            }
          }
          "tvs_diode" -> {
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            val vBr = UnitFormatter.getDouble(def, c.params, "clampVoltage").coerceAtLeast(1.0)
            val bi = UnitFormatter.getBool(def, c.params, "bidirectional")
            val rClamp = UnitFormatter.getDouble(def, c.params, "rClamp").coerceAtLeast(0.05)
            val dv = vNet(n1, x) - vNet(n2, x)
            val gClamp = 1.0 / rClamp
            stampConductance(n1, n2, 1e-8)
            if (bi) {
              when {
                dv >= vBr - 0.1 -> {
                  stampConductance(n1, n2, gClamp)
                  stampCurrentSource(n2, n1, vBr * gClamp)
                }
                -dv >= vBr - 0.1 -> {
                  stampConductance(n2, n1, gClamp)
                  stampCurrentSource(n1, n2, vBr * gClamp)
                }
              }
            } else {
              stampLinearizedDiode(n1, n2, dv, 1e-9, 1.5, rClamp, 1.4)
              if (-dv > vBr - 0.1) {
                stampConductance(n2, n1, gClamp)
                stampCurrentSource(n1, n2, vBr * gClamp)
              }
            }
          }
          "varistor" -> {
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            val vv = UnitFormatter.getDouble(def, c.params, "varistorVoltage").coerceAtLeast(1.0)
            val alpha = UnitFormatter.getDouble(def, c.params, "clampExponent").coerceIn(2.0, 40.0)
            val dv = vNet(n1, x) - vNet(n2, x)
            val vAbs = abs(dv)
            val i0 = 0.001
            val maxG = 5.0
            val uMax = (maxG * vv / (alpha * i0)).pow(1.0 / (alpha - 1.0)).coerceAtLeast(1.0)
            val vMax = vv * uMax
            val u = (vAbs / vv).coerceAtMost(uMax)
            val (iMag, gMov) =
              if (vAbs <= vMax) {
                val iVal = i0 * u.pow(alpha)
                val gVal = ((alpha * i0 / vv) * u.pow(alpha - 1.0)).coerceIn(1e-8, maxG)
                iVal to gVal
              } else {
                val iAtMax = i0 * uMax.pow(alpha)
                (iAtMax + maxG * (vAbs - vMax)) to maxG
              }
            val iSigned = if (dv >= 0.0) iMag else -iMag
            val iEq = iSigned - gMov * dv
            stampConductance(n1, n2, gMov + 1e-8)
            stampCurrentSource(n1, n2, iEq)
          }
          "polyfuse" -> {
            val rCold = UnitFormatter.getDouble(def, c.params, "coldResistance").coerceAtLeast(0.01)
            val rTrip = UnitFormatter.getDouble(def, c.params, "trippedResistance").coerceAtLeast(20.0)
            val r = if (c.id in state.blownFuses) rTrip else rCold
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          "vccs" -> {
            val cP = net(c.id, "ctrl_p")
            val cN = net(c.id, "ctrl_n")
            val oP = net(c.id, "out_p")
            val oN = net(c.id, "out_n")
            val gm = UnitFormatter.getDouble(def, c.params, "transconductance")
            val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(10.0)
            stampConductance(cP, cN, 1e-9)
            stampConductance(oP, oN, 1.0 / rOut)
            if (oN > 0) a[oN - 1][oN - 1] += 1e-9
            if (oP > 0 && cP > 0) a[oP - 1][cP - 1] -= gm
            if (oP > 0 && cN > 0) a[oP - 1][cN - 1] += gm
            if (oN > 0 && cP > 0) a[oN - 1][cP - 1] += gm
            if (oN > 0 && cN > 0) a[oN - 1][cN - 1] -= gm
          }
          "dc_current_source" -> {
            val curr = UnitFormatter.getDouble(def, c.params, "current")
            stampCurrentSource(net(c.id, "in"), net(c.id, "out"), curr)
          }
          "ac_current_source" -> {
            val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            val offset = UnitFormatter.getDouble(def, c.params, "offset")
            val curr = if (isTransient) offset + amp * sin(2.0 * PI * freq * timeSec) else offset
            stampCurrentSource(net(c.id, "in"), net(c.id, "out"), curr)
          }
          "diode", "rectifier_diode", "schottky_diode" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val nId = UnitFormatter.getDouble(def, c.params, "ideality")
            val isCur = resolveDiodeIs(c, def, nId)
            val vPrev = (vNet(na, x) - vNet(nk, x)).coerceIn(-50.0, 1.5)
            stampLinearizedDiode(na, nk, vPrev, isCur, nId, 0.5)
          }
          "led" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage")
            // Scale Is so knee aligns accurately with specified Vf at ~10 mA (supports high-Vf blue/white LEDs)
            val nId = 2.0
            val isCur = (0.010 / exp((vf / (nId * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
            val vPrev = (vNet(na, x) - vNet(nk, x)).coerceIn(-20.0, vf + 0.5)
            stampLinearizedDiode(na, nk, vPrev, isCur, nId, 2.0, maxForwardV = vf + 0.5)
          }
          "photodiode" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val lux = UnitFormatter.getDouble(def, c.params, "lux")
            val sens = UnitFormatter.getDouble(def, c.params, "sensitivity")
            val vPrev = vNet(na, x) - vNet(nk, x)
            stampLinearizedDiode(na, nk, vPrev, 1e-9, 1.5, 2.0)
            // Photocurrent flows from cathode to anode internally
            stampCurrentSource(nk, na, lux * sens)
          }
          "zener_diode" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val vz = UnitFormatter.getDouble(def, c.params, "zenerVoltage")
            val rz = UnitFormatter.getDouble(def, c.params, "zenerResistance").coerceAtLeast(0.5)
            val isFwd = resolveZenerFwdIs(c, def)
            val vD = vNet(na, x) - vNet(nk, x)
            // Forward conduction honoring configured forwardVoltage Vf
            stampLinearizedDiode(na, nk, vD, isFwd, 1.7, 0.8)
            // Reverse Zener breakdown when V(K) - V(A) > vz  <=>  -vD > vz
            val vRev = -vD
            if (vRev > vz - 0.1) {
              val gZ = 1.0 / rz
              stampConductance(nk, na, gZ)
              stampCurrentSource(na, nk, vz * gZ)
            }
          }
          "varactor_diode" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val c0 = UnitFormatter.getDouble(def, c.params, "capacitanceZero").coerceAtLeast(1e-13)
            val vj = UnitFormatter.getDouble(def, c.params, "junctionPotential").coerceAtLeast(0.2)
            val m = UnitFormatter.getDouble(def, c.params, "gradingCoeff").coerceIn(0.2, 2.5)
            val vD = vNet(na, x) - vNet(nk, x)
            stampLinearizedDiode(na, nk, vD, 1e-12, 1.5, 1.0)
            if (isTransient && dtSec > 0.0) {
              val vr = max(0.0, -vD)
              val cj = c0 / (1.0 + vr / vj).pow(m)
              val vPrev = state.capVoltages[c.id] ?: 0.0
              val gC = cj / dtSec
              stampConductance(na, nk, gC)
              stampCurrentSource(nk, na, gC * vPrev)
            }
          }
          "rgb_led" -> {
            val nk = net(c.id, "cathode")
            val channels =
              listOf(
                "r" to "vfRed",
                "g" to "vfGreen",
                "b" to "vfBlue",
              )
            for ((pinId, vfKey) in channels) {
              val na = net(c.id, pinId)
              if (na < 0) continue
              val vf = UnitFormatter.getDouble(def, c.params, vfKey)
              val isCur = (0.010 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
              val vPrev = (vNet(na, x) - vNet(nk, x)).coerceIn(-20.0, vf + 0.5)
              stampLinearizedDiode(na, nk, vPrev, isCur, 2.0, 2.0, maxForwardV = vf + 0.5)
            }
          }
          "solar_cell" -> {
            val nPos = net(c.id, "pos")
            val nNeg = net(c.id, "neg")
            val voc = UnitFormatter.getDouble(def, c.params, "voc").coerceAtLeast(0.4)
            val isc = UnitFormatter.getDouble(def, c.params, "isc").coerceAtLeast(1e-4)
            val irr = UnitFormatter.getDouble(def, c.params, "irradiance").coerceAtLeast(0.0)
            val iPh = isc * irr
            stampCurrentSource(nNeg, nPos, iPh)
            val nId = (voc / 0.65).coerceIn(1.0, 60.0)
            val nVt = nId * VT
            val isCell = (isc / (exp((voc / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0).coerceAtLeast(1.0)).coerceIn(1e-45, 1e-2)
            val dv = vNet(nPos, x) - vNet(nNeg, x)
            stampLinearizedDiode(nPos, nNeg, dv, isCell, nId, 0.25, maxForwardV = voc + 0.5)
          }
          "diac" -> {
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            val vbo = UnitFormatter.getDouble(def, c.params, "breakoverV")
            val v = vNet(n1, x) - vNet(n2, x)
            if (abs(v) >= vbo) {
              stampConductance(n1, n2, 1.0 / 15.0)
            } else {
              stampConductance(n1, n2, 1e-7)
            }
          }
          "scr" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val ng = net(c.id, "gate")
            val vTrig = UnitFormatter.getDouble(def, c.params, "triggerV")
            val vGk = vNet(ng, x) - vNet(nk, x)
            val vAk = vNet(na, x) - vNet(nk, x)
            stampConductance(ng, nk, 1.0 / 200.0)
            val latched = state.scrLatched[c.id] ?: false
            if ((latched || vGk >= vTrig) && vAk > 0.5) {
              stampLinearizedDiode(na, nk, vAk, 1e-6, 1.6, 0.2)
            } else {
              stampConductance(na, nk, 1e-7)
            }
          }
          "triac" -> {
            val n1 = net(c.id, "mt1")
            val n2 = net(c.id, "mt2")
            val ng = net(c.id, "gate")
            val vTrig = UnitFormatter.getDouble(def, c.params, "triggerV")
            val vG = abs(vNet(ng, x) - vNet(n1, x))
            stampConductance(ng, n1, 1.0 / 220.0)
            val latched = state.scrLatched[c.id] ?: false
            if (latched || vG >= vTrig) {
              stampConductance(n1, n2, 1.0 / 0.5)
            } else {
              stampConductance(n1, n2, 1e-7)
            }
          }
          "bridge_rectifier" -> {
            val ac1 = net(c.id, "ac1")
            val ac2 = net(c.id, "ac2")
            val pos = net(c.id, "pos")
            val neg = net(c.id, "neg")
            val vf = UnitFormatter.getDouble(def, c.params, "vfPerDiode")
            val isCur = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
            stampLinearizedDiode(ac1, pos, vNet(ac1, x) - vNet(pos, x), isCur, 1.8, 0.5, vf + 0.4)
            stampLinearizedDiode(ac2, pos, vNet(ac2, x) - vNet(pos, x), isCur, 1.8, 0.5, vf + 0.4)
            stampLinearizedDiode(neg, ac1, vNet(neg, x) - vNet(ac1, x), isCur, 1.8, 0.5, vf + 0.4)
            stampLinearizedDiode(neg, ac2, vNet(neg, x) - vNet(ac2, x), isCur, 1.8, 0.5, vf + 0.4)
          }
          "optocoupler" -> {
            val na = net(c.id, "a")
            val nk = net(c.id, "k")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val ctr = UnitFormatter.getDouble(def, c.params, "ctr") / 100.0
            val vf = UnitFormatter.getDouble(def, c.params, "ledVf")
            val isLed = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
            val vLed = vNet(na, x) - vNet(nk, x)
            stampLinearizedDiode(na, nk, vLed, isLed, 1.8, 2.0, vf + 0.4)
            val iLed = max(0.0, (vLed - vf) / 2.0 + isLed * (exp((vLed / (1.8 * VT)).coerceIn(-20.0, MAX_EXP_ARG)) - 1.0)).coerceAtMost(0.1)
            val iTarget = ctr * iLed
            val vCe = vNet(nc, x) - vNet(ne, x)
            val satFactor = tanh(max(vCe, 0.0) / 0.2)
            stampCurrentSource(nc, ne, iTarget * satFactor)
            stampConductance(nc, ne, 1e-6)
          }
          "npn_bjt" -> {
            val nb = net(c.id, "b")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val betaF = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
            val betaR = 4.0
            val isCur = resolveBjtIs(c, def)
            val maxG = 10.0
            val vKnee = VT * min(MAX_EXP_ARG, ln((maxG * VT / isCur).coerceAtLeast(1.0)))

            val vBe = (vNet(nb, x) - vNet(ne, x)).coerceAtLeast(-40.0)
            val (iF, gF) =
              if (vBe <= vKnee) {
                val e = exp((vBe / VT).coerceAtLeast(-40.0))
                isCur * (e - 1.0) to (isCur / VT) * e
              } else {
                val iK = isCur * (exp((vKnee / VT).coerceAtMost(MAX_EXP_ARG)) - 1.0)
                (iK + maxG * (vBe - vKnee)) to maxG
              }

            val vBc = (vNet(nb, x) - vNet(nc, x)).coerceAtLeast(-40.0)
            val (iR, gR) =
              if (vBc <= vKnee) {
                val e = exp((vBc / VT).coerceAtLeast(-40.0))
                isCur * (e - 1.0) to (isCur / VT) * e
              } else {
                val iK = isCur * (exp((vKnee / VT).coerceAtMost(MAX_EXP_ARG)) - 1.0)
                (iK + maxG * (vBc - vKnee)) to maxG
              }

            // Base-Emitter diode (If / betaF)
            val gPi = gF / betaF + 1e-8
            val iBe = iF / betaF + 1e-8 * vBe
            stampConductance(nb, ne, gPi)
            stampCurrentSource(nb, ne, iBe - gPi * vBe)

            // Base-Collector diode (Ir / betaR)
            val gMu = gR / betaR + 1e-8
            val iBc = iR / betaR + 1e-8 * vBc
            stampConductance(nb, nc, gMu)
            stampCurrentSource(nb, nc, iBc - gMu * vBc)

            // Collector-Emitter transport current: iCE = iF(vBe) - iR(vBc)
            val iCEq = (iF - iR) - gF * vBe + gR * vBc
            if (nc > 0 && nb > 0) a[nc - 1][nb - 1] += gF - gR
            if (nc > 0 && ne > 0) a[nc - 1][ne - 1] -= gF
            if (nc > 0 && nc > 0) a[nc - 1][nc - 1] += gR
            if (ne > 0 && nb > 0) a[ne - 1][nb - 1] -= gF - gR
            if (ne > 0 && ne > 0) a[ne - 1][ne - 1] += gF
            if (ne > 0 && nc > 0) a[ne - 1][nc - 1] -= gR
            stampConductance(nc, ne, 1e-6)
            stampCurrentSource(nc, ne, iCEq)
          }
          "darlington_npn", "phototransistor" -> {
            val isPhoto = c.typeId == "phototransistor"
            val nb = net(c.id, "b")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val betaF = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
            val betaR = 2.0
            val vbeScale =
              if (c.typeId == "darlington_npn") {
                (UnitFormatter.getDouble(def, c.params, "vbeOn") / 0.675).coerceIn(1.4, 2.8)
              } else {
                1.0
              }
            val nVt = vbeScale * VT
            val isCur = 1e-13
            val maxG = 10.0
            val vKnee = nVt * min(MAX_EXP_ARG, ln((maxG * nVt / isCur).coerceAtLeast(1.0)))

            val vBe = (vNet(nb, x) - vNet(ne, x)).coerceAtLeast(-40.0)
            val (iF, gF) =
              if (vBe <= vKnee) {
                val e = exp((vBe / nVt).coerceAtLeast(-40.0))
                isCur * (e - 1.0) to (isCur / nVt) * e
              } else {
                val iK = isCur * (exp((vKnee / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0)
                (iK + maxG * (vBe - vKnee)) to maxG
              }
            val vBc = (vNet(nb, x) - vNet(nc, x)).coerceAtLeast(-40.0)
            val (iR, gR) =
              if (vBc <= vKnee) {
                val e = exp((vBc / nVt).coerceAtLeast(-40.0))
                isCur * (e - 1.0) to (isCur / nVt) * e
              } else {
                val iK = isCur * (exp((vKnee / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0)
                (iK + maxG * (vBc - vKnee)) to maxG
              }

            val gPi = gF / betaF + 1e-8
            val iBe = iF / betaF + 1e-8 * vBe
            stampConductance(nb, ne, gPi)
            stampCurrentSource(nb, ne, iBe - gPi * vBe)

            val gMu = gR / betaR + 1e-8
            val iBc = iR / betaR + 1e-8 * vBc
            stampConductance(nb, nc, gMu)
            stampCurrentSource(nb, nc, iBc - gMu * vBc)

            val iCEq = (iF - iR) - gF * vBe + gR * vBc
            if (nc > 0 && nb > 0) a[nc - 1][nb - 1] += gF - gR
            if (nc > 0 && ne > 0) a[nc - 1][ne - 1] -= gF
            if (nc > 0 && nc > 0) a[nc - 1][nc - 1] += gR
            if (ne > 0 && nb > 0) a[ne - 1][nb - 1] -= gF - gR
            if (ne > 0 && ne > 0) a[ne - 1][ne - 1] += gF
            if (ne > 0 && nc > 0) a[ne - 1][nc - 1] -= gR
            stampConductance(nc, ne, 1e-6)
            stampCurrentSource(nc, ne, iCEq)
            if (isPhoto) {
              val lux = UnitFormatter.getDouble(def, c.params, "lux").coerceAtLeast(0.0)
              val sens = UnitFormatter.getDouble(def, c.params, "sensitivity").coerceAtLeast(0.0)
              val iPhoto = lux * sens
              val vCe = vNet(nc, x) - vNet(ne, x)
              val satFactor = tanh(max(vCe, 0.0) / 0.2)
              val dSat = (1.0 - satFactor * satFactor) / 0.2 * (if (vCe > 0.0) iPhoto else 0.0)
              stampConductance(nc, ne, dSat)
              stampCurrentSource(nc, ne, iPhoto * satFactor - dSat * vCe)
            }
          }
          "pnp_bjt" -> {
            val nb = net(c.id, "b")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val betaF = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
            val betaR = 4.0
            val isCur = resolveBjtIs(c, def)
            val maxG = 10.0
            val vKnee = VT * min(MAX_EXP_ARG, ln((maxG * VT / isCur).coerceAtLeast(1.0)))

            val vEb = (vNet(ne, x) - vNet(nb, x)).coerceAtLeast(-40.0)
            val (iF, gF) =
              if (vEb <= vKnee) {
                val e = exp((vEb / VT).coerceAtLeast(-40.0))
                isCur * (e - 1.0) to (isCur / VT) * e
              } else {
                val iK = isCur * (exp((vKnee / VT).coerceAtMost(MAX_EXP_ARG)) - 1.0)
                (iK + maxG * (vEb - vKnee)) to maxG
              }

            val vCb = (vNet(nc, x) - vNet(nb, x)).coerceAtLeast(-40.0)
            val (iR, gR) =
              if (vCb <= vKnee) {
                val e = exp((vCb / VT).coerceAtLeast(-40.0))
                isCur * (e - 1.0) to (isCur / VT) * e
              } else {
                val iK = isCur * (exp((vKnee / VT).coerceAtMost(MAX_EXP_ARG)) - 1.0)
                (iK + maxG * (vCb - vKnee)) to maxG
              }

            // Emitter-Base diode (If / betaF)
            val gPi = gF / betaF + 1e-8
            val iEb = iF / betaF + 1e-8 * vEb
            stampConductance(ne, nb, gPi)
            stampCurrentSource(ne, nb, iEb - gPi * vEb)

            // Collector-Base diode (Ir / betaR)
            val gMu = gR / betaR + 1e-8
            val iCb = iR / betaR + 1e-8 * vCb
            stampConductance(nc, nb, gMu)
            stampCurrentSource(nc, nb, iCb - gMu * vCb)

            // Emitter-Collector transport current: iEC = iF(vEb) - iR(vCb)
            val iECq = (iF - iR) - gF * vEb + gR * vCb
            if (ne > 0 && ne > 0) a[ne - 1][ne - 1] += gF
            if (ne > 0 && nb > 0) a[ne - 1][nb - 1] -= gF - gR
            if (ne > 0 && nc > 0) a[ne - 1][nc - 1] -= gR
            if (nc > 0 && ne > 0) a[nc - 1][ne - 1] -= gF
            if (nc > 0 && nb > 0) a[nc - 1][nb - 1] += gF - gR
            if (nc > 0 && nc > 0) a[nc - 1][nc - 1] += gR
            stampConductance(ne, nc, 1e-6)
            stampCurrentSource(ne, nc, iECq)
          }
          "nmos", "igbt" -> {
            val isIgbt = c.typeId == "igbt"
            val ng = net(c.id, "g")
            val nd = if (!isIgbt) net(c.id, "d") else net(c.id, "c")
            val ns = if (!isIgbt) net(c.id, "s") else net(c.id, "e")
            val vth = UnitFormatter.getDouble(def, c.params, "vth")
            val kp = if (!isIgbt) UnitFormatter.getDouble(def, c.params, "kp") else 0.8
            val vceKnee =
              if (isIgbt) (UnitFormatter.getDouble(def, c.params, "vceSat") * 0.5).coerceIn(0.0, 2.5)
              else 0.0
            val rdsMin =
              if (!isIgbt) UnitFormatter.getDouble(def, c.params, "rdsOn")
              else max(0.2, vceKnee * 0.3)
            stampConductance(ng, ns, 1e-9)
            val vGs = vNet(ng, x) - vNet(ns, x)
            val vDs = vNet(nd, x) - vNet(ns, x)
            if (vGs <= vth) {
              stampConductance(nd, ns, 1e-7)
            } else if (isIgbt && vDs >= 0.0 && vDs < vceKnee) {
              stampConductance(nd, ns, 1e-3)
            } else {
              val vDsEff = if (vDs >= 0.0) vDs - vceKnee else vDs
              val vOv = vGs - vth
              val idRaw: Double
              val gm: Double
              val gds: Double
              if (vDsEff >= vOv) {
                // Saturation
                idRaw = 0.5 * kp * vOv * vOv * (1.0 + 0.01 * max(vDsEff, 0.0))
                gm = kp * vOv
                gds = 0.005 * kp * vOv * vOv + 1e-5
              } else if (vDs >= 0.0) {
                // Triode
                idRaw = kp * (vOv * vDsEff - 0.5 * vDsEff * vDsEff)
                gm = kp * vDsEff
                gds = max(kp * (vOv - vDsEff), 1e-5).coerceAtMost(1.0 / rdsMin)
              } else {
                // Body diode reverse conduction
                idRaw = vDs / max(rdsMin, 0.2)
                gm = 0.0
                gds = 1.0 / max(rdsMin, 0.2)
              }
              val iEq = idRaw - gm * vGs - gds * vDs
              if (nd > 0 && ng > 0) a[nd - 1][ng - 1] += gm
              if (nd > 0 && ns > 0) a[nd - 1][ns - 1] -= gm
              if (ns > 0 && ng > 0) a[ns - 1][ng - 1] -= gm
              if (ns > 0 && ns > 0) a[ns - 1][ns - 1] += gm
              stampConductance(nd, ns, gds)
              stampCurrentSource(nd, ns, iEq)
            }
          }
          "pmos" -> {
            val ng = net(c.id, "g")
            val nd = net(c.id, "d")
            val ns = net(c.id, "s")
            val vth = UnitFormatter.getDouble(def, c.params, "vth")
            val kp = UnitFormatter.getDouble(def, c.params, "kp")
            val rdsMin = UnitFormatter.getDouble(def, c.params, "rdsOn")
            stampConductance(ng, ns, 1e-9)
            val vSg = vNet(ns, x) - vNet(ng, x)
            val vSd = vNet(ns, x) - vNet(nd, x)
            if (vSg <= vth) {
              stampConductance(ns, nd, 1e-7)
            } else {
              val vOv = vSg - vth
              val idRaw: Double
              val gm: Double
              val gds: Double
              if (vSd >= vOv) {
                idRaw = 0.5 * kp * vOv * vOv
                gm = kp * vOv
                gds = 1e-4
              } else if (vSd >= 0.0) {
                idRaw = kp * (vOv * vSd - 0.5 * vSd * vSd)
                gm = kp * vSd
                gds = max(kp * (vOv - vSd), 1e-5).coerceAtMost(1.0 / rdsMin)
              } else {
                idRaw = vSd / max(rdsMin, 0.2)
                gm = 0.0
                gds = 1.0 / max(rdsMin, 0.2)
              }
              val iEq = idRaw - gm * vSg - gds * vSd
              if (ns > 0 && ns > 0) a[ns - 1][ns - 1] += gm
              if (ns > 0 && ng > 0) a[ns - 1][ng - 1] -= gm
              if (nd > 0 && ns > 0) a[nd - 1][ns - 1] -= gm
              if (nd > 0 && ng > 0) a[nd - 1][ng - 1] += gm
              stampConductance(ns, nd, gds)
              stampCurrentSource(ns, nd, iEq)
            }
          }
          "jfet_n" -> {
            val ng = net(c.id, "g")
            val nd = net(c.id, "d")
            val ns = net(c.id, "s")
            val idss = UnitFormatter.getDouble(def, c.params, "idss")
            val vp = UnitFormatter.getDouble(def, c.params, "vp")
            stampConductance(ng, ns, 1e-9)
            val vGs = vNet(ng, x) - vNet(ns, x)
            val vDs = vNet(nd, x) - vNet(ns, x)
            if (vGs <= -vp) {
              stampConductance(nd, ns, 1e-7)
            } else {
              val ratio = (1.0 + vGs / vp).coerceIn(0.0, 2.0)
              val iSat = idss * ratio * ratio
              val gds = (iSat / max(abs(vDs), 0.5)).coerceIn(1e-5, 0.5)
              val iD = iSat * tanh(vDs / 0.5)
              val iEq = iD - gds * vDs
              stampConductance(nd, ns, gds)
              stampCurrentSource(nd, ns, iEq)
            }
          }
          "pjfet" -> {
            val ng = net(c.id, "g")
            val nd = net(c.id, "d")
            val ns = net(c.id, "s")
            val idss = UnitFormatter.getDouble(def, c.params, "idss").coerceAtLeast(1e-5)
            val vp = UnitFormatter.getDouble(def, c.params, "vp").coerceAtLeast(0.2)
            stampConductance(ng, ns, 1e-9)
            val vGs = vNet(ng, x) - vNet(ns, x)
            val vSd = vNet(ns, x) - vNet(nd, x)
            if (vGs >= vp) {
              stampConductance(ns, nd, 1e-7)
            } else {
              val ratio = (1.0 - vGs / vp).coerceIn(0.0, 2.0)
              val iSat = idss * ratio * ratio
              val th = tanh(vSd / 0.5)
              val iSd = iSat * th
              val gds = (iSat / 0.5 * (1.0 - th * th)).coerceIn(1e-5, 0.5)
              val gmP = (2.0 * idss * ratio / vp * th) // dIsd / d(-Vgs) = dIsd / dVsg
              val iEq = iSd - gds * vSd - gmP * (vNet(ns, x) - vNet(ng, x))
              if (ns > 0 && ns > 0) a[ns - 1][ns - 1] += gmP
              if (ns > 0 && ng > 0) a[ns - 1][ng - 1] -= gmP
              if (nd > 0 && ns > 0) a[nd - 1][ns - 1] -= gmP
              if (nd > 0 && ng > 0) a[nd - 1][ng - 1] += gmP
              stampConductance(ns, nd, gds)
              stampCurrentSource(ns, nd, iEq)
            }
          }
          "opamp" -> {
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            val nOut = net(c.id, "out")
            val nVcc = net(c.id, "vcc")
            val nVee = net(c.id, "vee")
            val gain = UnitFormatter.getDouble(def, c.params, "gain")
            val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1.0)
            val vPlusRail = if (isConn(c.id, "vcc")) vNet(nVcc, x) else UnitFormatter.getDouble(def, c.params, "vSatPos")
            val vMinusRail = if (isConn(c.id, "vee")) vNet(nVee, x) else UnitFormatter.getDouble(def, c.params, "vSatNeg")
            val vMid = 0.5 * (vPlusRail + vMinusRail)
            val vHalfSpan = max(0.5 * (vPlusRail - vMinusRail), 0.5)
            stampConductance(np, nn, 1e-7)
            val latchedRail = latchedOpAmps[c.id]
            if (latchedRail != null) {
              stampNorton(nOut, 0, latchedRail, rOut)
            } else {
              val vDiff = vNet(np, x) - vNet(nn, x)
              val arg = (gain * vDiff / vHalfSpan).coerceIn(-25.0, 25.0)
              val th = tanh(arg)
              val vTarget = vMid + vHalfSpan * th
              val dVdDiff = gain * (1.0 - th * th)
              val gOut = 1.0 / rOut
              val gm = dVdDiff * gOut
              opAmpStampedGm[c.id] = gm
              // Stamp linear Norton output + Jacobian derivative gm*(Vp - Vn)
              stampConductance(nOut, 0, gOut)
              val iEq = (vTarget - dVdDiff * vDiff) * gOut
              if (nOut > 0 && np > 0) a[nOut - 1][np - 1] -= gm
              if (nOut > 0 && nn > 0) a[nOut - 1][nn - 1] += gm
              stampCurrentSource(0, nOut, iEq)
            }
          }
          "comparator" -> {
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            val nOut = net(c.id, "out")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val vLow = if (nGnd > 0) vNet(nGnd, x) else 0.0
            val hyst = UnitFormatter.getDouble(def, c.params, "hysteresis")
            stampConductance(np, nn, 1e-7)
            val diff = vNet(np, x) - vNet(nn, x)
            val prevHigh = state.latchStates[c.id] ?: (diff > 0.0)
            val high = if (prevHigh) diff > -hyst else diff > hyst
            // Open-collector LM393 output stage: sinks LOW to GND, releases Hi-Z when HIGH (needs pull-up)
            if (high) {
              stampConductance(nOut, nGnd, 1e-8)
            } else {
              stampNorton(nOut, nGnd, vLow, 25.0)
            }
          }
          "vreg_7805" -> {
            val nIn = net(c.id, "vin")
            val nOut = net(c.id, "vout")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val vReg = UnitFormatter.getDouble(def, c.params, "vOut")
            val drop = UnitFormatter.getDouble(def, c.params, "dropout")
            stampConductance(nIn, nGnd, 1e-4)
            val vInRel = vNet(nIn, x) - vNet(nGnd, x)
            val vTarget = if (vInRel > drop) min(vReg, vInRel - drop) else max(0.0, vInRel * 0.2)
            stampNorton(nOut, nGnd, vTarget, 0.2)
          }
          "vreg_lm317" -> {
            val nIn = net(c.id, "vin")
            val nOut = net(c.id, "vout")
            val nAdj = net(c.id, "adj")
            val vRef = UnitFormatter.getDouble(def, c.params, "vRef")
            val drop = UnitFormatter.getDouble(def, c.params, "dropout")
            stampConductance(nIn, 0, 1e-4)
            stampConductance(nAdj, 0, 1e-6)
            val vIn = vNet(nIn, x)
            val vAdj = if (isConn(c.id, "adj")) vNet(nAdj, x) else 0.0
            val vMax = max(0.0, vIn - drop)
            val gOut = 1.0 / 0.2
            if (vAdj + vRef <= vMax) {
              // Stamp linear Norton + exact VCVS Jacobian ∂I_out/∂V_adj = -gOut so V_out - V_adj = vRef converges in 1-2 NR steps
              stampConductance(nOut, 0, gOut)
              if (isConn(c.id, "adj") && nOut > 0 && nAdj > 0) {
                a[nOut - 1][nAdj - 1] -= gOut
              }
              stampCurrentSource(0, nOut, gOut * vRef)
            } else {
              stampNorton(nOut, 0, vMax, 0.2)
            }
          }
          "vreg_7905" -> {
            val nIn = net(c.id, "vin")
            val nOut = net(c.id, "vout")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val vReg = UnitFormatter.getDouble(def, c.params, "vOut")
            val drop = UnitFormatter.getDouble(def, c.params, "dropout")
            stampConductance(nIn, nGnd, 1e-4)
            val vInRel = vNet(nIn, x) - vNet(nGnd, x)
            val vTarget =
              when {
                vInRel < -drop -> max(-vReg, vInRel + drop)
                vInRel < 0.0 -> min(0.0, vInRel * 0.2)
                else -> 0.0
              }
            stampNorton(nOut, nGnd, vTarget, 0.2)
          }
          "tl431" -> {
            val nRef = net(c.id, "ref")
            val nK = net(c.id, "cathode")
            val nA = net(c.id, "anode").coerceAtLeast(0)
            val vRef = UnitFormatter.getDouble(def, c.params, "vRef")
            val rClamp = UnitFormatter.getDouble(def, c.params, "rClamp").coerceAtLeast(0.05)
            stampConductance(nRef, nA, 1e-7)
            val vKa = vNet(nK, x) - vNet(nA, x)
            val vRefPin = vNet(nRef, x) - vNet(nA, x)
            if (vKa < 0.0) {
              stampLinearizedDiode(nA, nK, -vKa, 1e-12, 1.5, 0.5)
            } else {
              val gmBase = 2.0 / rClamp
              val eps = 0.005
              val u = ((vRefPin - vRef) / eps).coerceIn(-40.0, 40.0)
              val sig = 1.0 / (1.0 + exp(-u))
              val softPlus = if (u > 20.0) vRefPin - vRef else eps * ln(1.0 + exp(u))
              val sat = (vKa / 1.0).coerceIn(0.0, 1.0)
              val iShunt = gmBase * softPlus * sat + vKa * 1e-5
              val gRef = gmBase * sig * sat
              val gKa = if (vKa < 1.0) gmBase * softPlus + 1e-5 else 1e-5
              if (nK > 0 && nRef > 0) a[nK - 1][nRef - 1] += gRef
              if (nK > 0 && nA > 0) a[nK - 1][nA - 1] -= gRef
              if (nA > 0 && nRef > 0) a[nA - 1][nRef - 1] -= gRef
              if (nA > 0 && nA > 0) a[nA - 1][nA - 1] += gRef
              stampConductance(nK, nA, gKa)
              val iEq = iShunt - gRef * vRefPin - gKa * vKa
              stampCurrentSource(nK, nA, iEq)
            }
          }
          "ina_amp" -> {
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            val rg1 = net(c.id, "rg1")
            val rg2 = net(c.id, "rg2")
            val nOut = net(c.id, "out")
            val nRef = net(c.id, "ref")
            val nVcc = net(c.id, "vcc")
            val nVee = net(c.id, "vee")
            val effGain = resolveInaAmpGain(c, def, components, ::net, ambientTempC)
            val vPlusRail = if (isConn(c.id, "vcc")) vNet(nVcc, x) else UnitFormatter.getDouble(def, c.params, "vSatPos")
            val vMinusRail = if (isConn(c.id, "vee")) vNet(nVee, x) else UnitFormatter.getDouble(def, c.params, "vSatNeg")
            val vLow = min(vMinusRail, vPlusRail)
            val vHigh = max(vMinusRail, vPlusRail)
            val vRef = if (isConn(c.id, "ref")) vNet(nRef, x) else 0.0
            val vDiff = vNet(np, x) - vNet(nn, x)
            val vRaw = vRef + effGain * vDiff
            val gOut = 1.0 / 5.0
            stampConductance(np, nn, 1e-9)
            stampConductance(rg1, rg2, 1e-9)
            stampConductance(nRef, 0, 1e-8)
            stampConductance(nOut, 0, gOut)
            when {
              vRaw >= vHigh -> {
                stampCurrentSource(0, nOut, vHigh * gOut)
              }
              vRaw <= vLow -> {
                stampCurrentSource(0, nOut, vLow * gOut)
              }
              else -> {
                val gm = effGain * gOut
                if (nOut > 0 && np > 0) a[nOut - 1][np - 1] -= gm
                if (nOut > 0 && nn > 0) a[nOut - 1][nn - 1] += gm
                if (nOut > 0 && nRef > 0 && isConn(c.id, "ref")) a[nOut - 1][nRef - 1] -= gOut
              }
            }
          }
          "timer_555" -> {
            val nVcc = net(c.id, "vcc")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val nCtrl = net(c.id, "ctrl")
            val nTrig = net(c.id, "trig")
            val nThresh = net(c.id, "thresh")
            val nReset = net(c.id, "reset")
            val nDisch = net(c.id, "disch")
            val nOut = net(c.id, "out")
            val vFallback = UnitFormatter.getDouble(def, c.params, "defaultVcc")
            val vGnd = vNet(nGnd, x)
            val vCc = if (isConn(c.id, "vcc")) vNet(nVcc, x) - vGnd else vFallback
            // Internal 5k-5k-5k voltage divider
            if (isConn(c.id, "vcc") && isConn(c.id, "ctrl")) stampConductance(nVcc, nCtrl, 1.0 / 5000.0)
            if (isConn(c.id, "ctrl")) stampConductance(nCtrl, nGnd, 1.0 / 10000.0)
            val vCtrl = if (isConn(c.id, "ctrl")) vNet(nCtrl, x) - vGnd else (2.0 / 3.0) * vCc
            val vTrigThreshold = 0.5 * vCtrl
            val vThresh = if (isConn(c.id, "thresh")) vNet(nThresh, x) - vGnd else 0.0
            val vTrig = if (isConn(c.id, "trig")) vNet(nTrig, x) - vGnd else vCc
            val vRst = if (isConn(c.id, "reset")) vNet(nReset, x) - vGnd else vCc

            val prevQ = state.latchStates[c.id] ?: true
            val q =
              if (isTransient && prevSolution != null) {
                prevQ
              } else {
                when {
                  vRst < 0.7 -> false
                  vThresh >= vCtrl -> false
                  vTrig <= vTrigThreshold -> true
                  else -> prevQ
                }
              }
            // Drive OUT and DISCH
            val vOutDrive = if (q) max(0.0, vCc - 0.8) else 0.1
            stampNorton(nOut, nGnd, vOutDrive, 15.0)
            // Discharge transistor ON when q == false
            val gDisch = if (!q) 1.0 / 5.0 else 1e-8
            stampConductance(nDisch, nGnd, gDisch)
            // High impedance inputs
            if (nTrig > 0) stampConductance(nTrig, nGnd, 1e-8)
            if (nThresh > 0) stampConductance(nThresh, nGnd, 1e-8)
            if (nReset > 0) stampConductance(nReset, nGnd, 1e-8)
          }
          "pwm_controller" -> {
            val nVcc = net(c.id, "vcc")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val nOut = net(c.id, "out")
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            val duty = UnitFormatter.getDouble(def, c.params, "dutyCycle") / 100.0
            val vHighDefault = UnitFormatter.getDouble(def, c.params, "vHigh")
            val vHigh = if (isConn(c.id, "vcc")) max(0.0, vNet(nVcc, x) - vNet(nGnd, x)) else vHighDefault
            val phase = ((timeSec * freq) % 1.0 + 1.0) % 1.0
            stampNorton(nOut, nGnd, if (phase < duty) vHigh else 0.0, 15.0)
          }
          "hbridge_driver" -> {
            val in1 = vNet(net(c.id, "in1"), x) >= 2.2
            val in2 = vNet(net(c.id, "in2"), x) >= 2.2
            val nVcc = net(c.id, "vcc")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val vm = if (isConn(c.id, "vcc")) max(0.0, vNet(nVcc, x) - vNet(nGnd, x)) else UnitFormatter.getDouble(def, c.params, "vmDefault")
            val vDrop = (vm - 1.2).coerceAtLeast(0.0)
            val (vM1, vM2) =
              when {
                in1 && !in2 -> vDrop to 0.2
                !in1 && in2 -> 0.2 to vDrop
                else -> 0.0 to 0.0
              }
            stampNorton(net(c.id, "out1"), nGnd, vM1, 1.5)
            stampNorton(net(c.id, "out2"), nGnd, vM2, 1.5)
          }
          "adc_ic" -> {
            stampConductance(net(c.id, "vin"), 0, 1e-7)
            stampConductance(net(c.id, "vref"), 0, 1e-7)
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val vRef = if (isConn(c.id, "vref")) max(0.5, vNet(net(c.id, "vref"), x)) else UnitFormatter.getDouble(def, c.params, "defaultVref")
            val vIn = vNet(net(c.id, "vin"), x) - vNet(nGnd, x)
            val code = ((vIn / vRef) * 255.0).roundToInt().coerceIn(0, 255)
            stampNorton(net(c.id, "msb"), nGnd, if ((code and 0x80) != 0) 5.0 else 0.0, 25.0)
            stampNorton(net(c.id, "lsb"), nGnd, if ((code and 0x01) != 0) 5.0 else 0.0, 25.0)
          }
          "dac_ic" -> {
            val vRef = UnitFormatter.getDouble(def, c.params, "vRef")
            val nGnd = net(c.id, "gnd").coerceAtLeast(0)
            val b3 = if (vNet(net(c.id, "d3"), x) >= 2.2) 4 else 0
            val b2 = if (vNet(net(c.id, "d2"), x) >= 2.2) 2 else 0
            val b1 = if (vNet(net(c.id, "d1"), x) >= 2.2) 1 else 0
            val vOut = vRef * (b3 + b2 + b1) / 8.0
            stampNorton(net(c.id, "vout"), nGnd, vOut, 20.0)
          }
          "counter_4bit" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val count = state.counterValues[c.id] ?: 0
            stampNorton(net(c.id, "q0"), 0, if ((count and 1) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "q1"), 0, if ((count and 2) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "q2"), 0, if ((count and 4) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "q3"), 0, if ((count and 8) != 0) vHigh else 0.0, 25.0)
          }
          "shift_register" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val reg = state.counterValues[c.id] ?: 0
            stampNorton(net(c.id, "q0"), 0, if ((reg and 1) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "q1"), 0, if ((reg and 2) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "q2"), 0, if ((reg and 4) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "q3"), 0, if ((reg and 8) != 0) vHigh else 0.0, 25.0)
          }
          "mux_2to1" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val aIn = vNet(net(c.id, "a"), x) >= 2.2
            val bIn = vNet(net(c.id, "b"), x) >= 2.2
            val sel = vNet(net(c.id, "sel"), x) >= 2.2
            val out = if (sel) bIn else aIn
            stampNorton(net(c.id, "y"), 0, if (out) vHigh else 0.0, 25.0)
          }
          "demux_1to2" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val dIn = vNet(net(c.id, "d"), x) >= 2.2
            val sel = vNet(net(c.id, "sel"), x) >= 2.2
            stampNorton(net(c.id, "y0"), 0, if (!sel && dIn) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "y1"), 0, if (sel && dIn) vHigh else 0.0, 25.0)
          }
          "decoder_2to4" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val a0 = if (vNet(net(c.id, "a0"), x) >= 2.2) 1 else 0
            val a1 = if (vNet(net(c.id, "a1"), x) >= 2.2) 2 else 0
            val sel = a0 + a1
            stampNorton(net(c.id, "y0"), 0, if (sel == 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "y1"), 0, if (sel == 1) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "y2"), 0, if (sel == 2) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "y3"), 0, if (sel == 3) vHigh else 0.0, 25.0)
          }
          "encoder_4to2" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val d3 = vNet(net(c.id, "d3"), x) >= 2.2
            val d2 = vNet(net(c.id, "d2"), x) >= 2.2
            val d1 = vNet(net(c.id, "d1"), x) >= 2.2
            val code = when {
              d3 -> 3
              d2 -> 2
              d1 -> 1
              else -> 0
            }
            stampNorton(net(c.id, "a0"), 0, if ((code and 1) != 0) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "a1"), 0, if ((code and 2) != 0) vHigh else 0.0, 25.0)
          }
          "spst_switch", "push_button", "toggle_switch" -> {
            val closed = UnitFormatter.getBool(def, c.params, "closed")
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), if (closed) 100.0 else 1e-8)
          }
          "spdt_switch" -> {
            val pos = UnitFormatter.getString(def, c.params, "position")
            val com = net(c.id, "com")
            val na = net(c.id, "a")
            val nb = net(c.id, "b")
            stampConductance(com, na, if (pos == "A") 100.0 else 1e-8)
            stampConductance(com, nb, if (pos == "B") 100.0 else 1e-8)
          }
          "dpst_switch" -> {
            val closed = UnitFormatter.getBool(def, c.params, "closed")
            val g = if (closed) 100.0 else 1e-8
            stampConductance(net(c.id, "a1"), net(c.id, "a2"), g)
            stampConductance(net(c.id, "b1"), net(c.id, "b2"), g)
          }
          "dpdt_switch" -> {
            val pos = UnitFormatter.getString(def, c.params, "position")
            val gA = if (pos == "A") 100.0 else 1e-8
            val gB = if (pos == "B") 100.0 else 1e-8
            stampConductance(net(c.id, "c1"), net(c.id, "a1"), gA)
            stampConductance(net(c.id, "c1"), net(c.id, "b1"), gB)
            stampConductance(net(c.id, "c2"), net(c.id, "a2"), gA)
            stampConductance(net(c.id, "c2"), net(c.id, "b2"), gB)
          }
          "relay_spdt" -> {
            val coilR = UnitFormatter.getDouble(def, c.params, "coilR").coerceAtLeast(10.0)
            val pullIn = UnitFormatter.getDouble(def, c.params, "pullInV")
            val nc1 = net(c.id, "coil1")
            val nc2 = net(c.id, "coil2")
            stampConductance(nc1, nc2, 1.0 / coilR)
            val vCoil = abs(vNet(nc1, x) - vNet(nc2, x))
            val energized = vCoil >= pullIn
            val com = net(c.id, "com")
            stampConductance(com, net(c.id, "no"), if (energized) 50.0 else 1e-8)
            stampConductance(com, net(c.id, "nc"), if (!energized) 50.0 else 1e-8)
          }
          "dip_switch_4" -> {
            for (ch in 1..4) {
              val closed = UnitFormatter.getBool(def, c.params, "sw$ch")
              stampConductance(net(c.id, "a$ch"), net(c.id, "b$ch"), if (closed) 100.0 else 1e-8)
            }
          }
          "rotary_switch" -> {
            val pos = UnitFormatter.getString(def, c.params, "position")
            val com = net(c.id, "com")
            for (ch in 1..4) {
              stampConductance(com, net(c.id, "p$ch"), if (pos == ch.toString()) 100.0 else 1e-8)
            }
          }
          "ssr_relay" -> {
            val ip = net(c.id, "in_p")
            val inN = net(c.id, "in_n")
            val o1 = net(c.id, "out1")
            val o2 = net(c.id, "out2")
            val vTrig = UnitFormatter.getDouble(def, c.params, "triggerVoltage")
            val rOn = UnitFormatter.getDouble(def, c.params, "onResistance").coerceAtLeast(0.01)
            stampConductance(ip, inN, 1.0 / 500.0)
            val vCtrl = vNet(ip, x) - vNet(inN, x)
            val on = vCtrl >= vTrig
            stampConductance(o1, o2, if (on) 1.0 / rOn else 1e-8)
          }
          "dc_motor" -> {
            val ra = UnitFormatter.getDouble(def, c.params, "armatureR").coerceAtLeast(0.2)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / ra)
          }
          "servo_motor" -> {
            val nVcc = net(c.id, "vcc")
            val nGnd = net(c.id, "gnd").coerceAtLeast(0)
            stampConductance(nVcc, nGnd, 0.005)
            stampConductance(net(c.id, "sig"), nGnd, 1e-5)
          }
          "stepper_motor" -> {
            val r = UnitFormatter.getDouble(def, c.params, "coilR").coerceAtLeast(1.0)
            stampConductance(net(c.id, "a1"), net(c.id, "a2"), 1.0 / r)
            stampConductance(net(c.id, "b1"), net(c.id, "b2"), 1.0 / r)
          }
          "lamp" -> {
            val vR = UnitFormatter.getDouble(def, c.params, "ratedV")
            val wR = UnitFormatter.getDouble(def, c.params, "ratedW").coerceAtLeast(0.05)
            val r = (vR * vR / wR).coerceIn(1.0, 50000.0)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          "buzzer" -> {
            val r = UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(8.0)
            stampConductance(net(c.id, "pos"), net(c.id, "neg"), 1.0 / r)
          }
          "speaker" -> {
            val r = UnitFormatter.getDouble(def, c.params, "impedance").coerceAtLeast(2.0)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          "microphone" -> {
            val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            val rOut = UnitFormatter.getDouble(def, c.params, "rOut")
            val vMic = if (isTransient) amp * sin(2.0 * PI * freq * timeSec) else 0.0
            stampNorton(net(c.id, "pos"), net(c.id, "neg"), vMic, rOut)
          }
          "gate_and", "gate_or", "gate_not", "gate_nand", "gate_nor", "gate_xor", "gate_xnor", "gate_buffer", "gate_tristate" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val aHigh = vNet(net(c.id, "a"), x) >= 2.2
            val bHigh = if (c.typeId != "gate_not" && c.typeId != "gate_buffer" && c.typeId != "gate_tristate") vNet(net(c.id, "b"), x) >= 2.2 else false
            if (c.typeId == "gate_tristate") {
              val en = vNet(net(c.id, "en"), x) >= 2.2
              if (en) {
                stampNorton(net(c.id, "y"), 0, if (aHigh) vHigh else 0.0, 25.0)
              } else {
                stampConductance(net(c.id, "y"), 0, 1e-8)
              }
            } else {
              val yHigh =
                when (c.typeId) {
                  "gate_and" -> aHigh && bHigh
                  "gate_or" -> aHigh || bHigh
                  "gate_not" -> !aHigh
                  "gate_nand" -> !(aHigh && bHigh)
                  "gate_nor" -> !(aHigh || bHigh)
                  "gate_xor" -> aHigh xor bHigh
                  "gate_xnor" -> !(aHigh xor bHigh)
                  "gate_buffer" -> aHigh
                  else -> false
                }
              stampNorton(net(c.id, "y"), 0, if (yHigh) vHigh else 0.0, 25.0)
            }
          }
          "schmitt_inverter" -> {
            val nA = net(c.id, "a")
            val nY = net(c.id, "y")
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val vtPos = UnitFormatter.getDouble(def, c.params, "vtPos")
            val vtNeg = UnitFormatter.getDouble(def, c.params, "vtNeg").coerceAtMost(vtPos - 0.05)
            stampConductance(nA, 0, 1e-8)
            val vA = vNet(nA, x)
            val prevOutHigh = state.latchStates[c.id] ?: (vA < vtPos)
            val outHigh =
              if (isTransient && prevSolution != null) {
                prevOutHigh
              } else {
                if (prevOutHigh) vA < vtPos else vA < vtNeg
              }
            stampNorton(nY, 0, if (outHigh) vHigh else 0.0, 25.0)
          }
          "flipflop_d", "flipflop_jk" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val q = state.latchStates[c.id] ?: false
            stampNorton(net(c.id, "q"), 0, if (q) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "qn"), 0, if (!q) vHigh else 0.0, 25.0)
          }
          "latch_sr" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val s = vNet(net(c.id, "s"), x) >= 2.2
            val r = vNet(net(c.id, "r"), x) >= 2.2
            val q =
              when {
                s && !r -> true
                !s && r -> false
                else -> state.latchStates[c.id] ?: false
              }
            stampNorton(net(c.id, "q"), 0, if (q) vHigh else 0.0, 25.0)
            stampNorton(net(c.id, "qn"), 0, if (!q) vHigh else 0.0, 25.0)
          }
          "logic_switch" -> {
            val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
            val on = UnitFormatter.getBool(def, c.params, "state")
            stampNorton(net(c.id, "out"), 0, if (on) vHigh else 0.0, 10.0)
          }
          "logic_indicator", "test_point", "voltage_probe" -> {
            val p = if (c.typeId == "logic_indicator") "in" else if (c.typeId == "test_point") "tp" else "p"
            stampConductance(net(c.id, p), 0, 1e-7)
          }
          "digital_io_pin" -> {
            val dir = UnitFormatter.getString(def, c.params, "direction")
            if (dir == "Output") {
              val lvl = UnitFormatter.getBool(def, c.params, "level")
              val vh = UnitFormatter.getDouble(def, c.params, "vHigh")
              stampNorton(net(c.id, "pin"), 0, if (lvl) vh else 0.0, 20.0)
            } else {
              stampConductance(net(c.id, "pin"), 0, 1e-7)
            }
          }
          "seven_segment" -> {
            val com = if (isConn(c.id, "com")) net(c.id, "com").coerceAtLeast(0) else 0
            val vf = UnitFormatter.getDouble(def, c.params, "vf")
            val isLed = (0.01 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
            for (seg in listOf("a", "b", "c", "d", "e", "f", "g")) {
              val ns = net(c.id, seg)
              stampLinearizedDiode(ns, com, vNet(ns, x) - vNet(com, x), isLed, 2.0, 2.5, vf + 0.4)
            }
          }
          "led_array" -> {
            val com = if (isConn(c.id, "com")) net(c.id, "com").coerceAtLeast(0) else 0
            val vf = UnitFormatter.getDouble(def, c.params, "vf")
            val isLed = (0.01 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
            for (ch in listOf("d0", "d1", "d2", "d3")) {
              val nc = net(c.id, ch)
              stampLinearizedDiode(nc, com, vNet(nc, x) - vNet(com, x), isLed, 2.0, 2.5, vf + 0.4)
            }
          }
          "voltmeter" -> {
            val rIn = UnitFormatter.getDouble(def, c.params, "rIn").coerceAtLeast(1e4)
            stampConductance(net(c.id, "pos"), net(c.id, "neg"), 1.0 / rIn)
          }
          "ammeter", "current_probe" -> {
            val rShunt = if (c.typeId == "ammeter") UnitFormatter.getDouble(def, c.params, "rShunt") else 0.005
            val n1 = if (c.typeId == "ammeter") net(c.id, "pos") else net(c.id, "p1")
            val n2 = if (c.typeId == "ammeter") net(c.id, "neg") else net(c.id, "p2")
            stampConductance(n1, n2, 1.0 / max(rShunt, 1e-4))
          }
          "ohmmeter" -> {
            val testI = UnitFormatter.getDouble(def, c.params, "testCurrent").coerceAtLeast(1e-6)
            val vComp = 12.0
            val rSrc = vComp / testI
            val np = net(c.id, "pos")
            val nn = net(c.id, "neg")
            stampNorton(np, nn, vComp, rSrc)
          }
          "multimeter" -> {
            val mode = UnitFormatter.getString(def, c.params, "mode")
            val np = net(c.id, "pos")
            val nn = net(c.id, "neg")
            when (mode) {
              "Current" -> stampConductance(np, nn, 1.0 / 0.005)
              "Resistance", "Continuity" -> stampNorton(np, nn, 12.0, 12000.0)
              "Diode" -> stampNorton(np, nn, 5.0, 5000.0)
              else -> stampConductance(np, nn, 1e-7)
            }
          }
          "wattmeter" -> {
            stampConductance(net(c.id, "in_p"), net(c.id, "out_p"), 1.0 / 0.005)
            stampConductance(net(c.id, "v_p"), net(c.id, "v_n"), 1e-7)
          }
          "oscilloscope" -> {
            val gnd = net(c.id, "gnd").coerceAtLeast(0)
            stampConductance(net(c.id, "ch1"), gnd, 1e-7)
            stampConductance(net(c.id, "ch2"), gnd, 1e-7)
          }
          "logic_analyzer" -> {
            for (ch in listOf("d0", "d1", "d2", "d3")) stampConductance(net(c.id, ch), 0, 1e-7)
          }
          "frequency_counter" -> {
            stampConductance(net(c.id, "in"), net(c.id, "gnd").coerceAtLeast(0), 1e-7)
          }
          "custom_subcircuit_2pin" -> {
            val beh = UnitFormatter.getString(def, c.params, "behavior")
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            when (beh) {
              "VOLTAGE_SOURCE" -> {
                val v = UnitFormatter.getDouble(def, c.params, "voltageVolts")
                stampNorton(n2, n1, v, 0.1)
              }
              "DIODE_DROP" -> {
                val vf = UnitFormatter.getDouble(def, c.params, "forwardDropVolts")
                val isCur = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
                stampLinearizedDiode(n1, n2, vNet(n1, x) - vNet(n2, x), isCur, 1.8, 0.5, vf + 0.4)
              }
              else -> {
                val r = UnitFormatter.getDouble(def, c.params, "resistanceOhms").coerceAtLeast(0.1)
                stampConductance(n1, n2, 1.0 / r)
              }
            }
          }
          "custom_subcircuit_3pin" -> {
            val rTot = UnitFormatter.getDouble(def, c.params, "resistanceOhms").coerceAtLeast(10.0)
            val ratio = UnitFormatter.getDouble(def, c.params, "dividerRatio").coerceIn(0.05, 0.95)
            val nIn = net(c.id, "in")
            val nOut = net(c.id, "out")
            val nGnd = net(c.id, "gnd").coerceAtLeast(0)
            val rTop = (rTot * (1.0 - ratio)).coerceAtLeast(1.0)
            val rBot = (rTot * ratio).coerceAtLeast(1.0)
            stampConductance(nIn, nOut, 1.0 / rTop)
            stampConductance(nOut, nGnd, 1.0 / rBot)
          }
          in mcuTypes -> {
            stampMcu(c, def, timeSec, ::net, x, ::vNet, ::stampNorton, ::stampConductance)
          }
        }
      }

      val nextX = LinearSystemSolver.solveReal(a, b)
      if (nextX == null) {
        warnings.add(
          SimulationWarning(
            WarningSeverity.ERROR,
            strings?.get("sim_singular_warn_title") ?: "Solver Singular Matrix",
            strings?.get("sim_singular_warn_msg")
              ?: "Check for shorted voltage sources, floating nodes, or missing Ground (GND).",
          )
        )
        return SimulationSnapshot(
          status = SimulationStatus.ERROR,
          analysisMode = if (isTransient) AnalysisMode.TRANSIENT else AnalysisMode.DC_OP,
          simTimeSec = timeSec,
          converged = false,
          warnings = warnings,
          errorMessage = strings?.get("sim_singular_err")
            ?: "Circuit matrix singular — verify ground and avoid shorting ideal voltage sources.",
        ) to null
      }

      var maxDelta = 0.0
      for (i in nextX.indices) {
        val d = abs(nextX[i] - x[i])
        if (d > maxDelta) maxDelta = d
      }
      // Damped update on large steps
      if (hasNonlinear && maxDelta > 1.5 && iter < maxIterations - 5) {
        val alpha = 1.5 / maxDelta
        for (i in x.indices) {
          x[i] = x[i] + alpha * (nextX[i] - x[i])
        }
      } else {
        x = nextX
      }

      if (!hasNonlinear || maxDelta < 1e-5) {
        var newlyLatched = false
        if ((!isTransient || prevSolution == null) && iter < maxIterations - 3) {
          for (c in components) {
            if (c.typeId != "opamp" || c.id in latchedOpAmps) continue
            val def = ComponentCatalog.find(c.typeId) ?: continue
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            val nOut = net(c.id, "out")
            if (nOut <= 0) continue
            val gain = UnitFormatter.getDouble(def, c.params, "gain")
            val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1.0)
            val vPlusRail = if (isConn(c.id, "vcc")) vNet(net(c.id, "vcc"), x) else UnitFormatter.getDouble(def, c.params, "vSatPos")
            val vMinusRail = if (isConn(c.id, "vee")) vNet(net(c.id, "vee"), x) else UnitFormatter.getDouble(def, c.params, "vSatNeg")
            val vMid = 0.5 * (vPlusRail + vMinusRail)
            val vHalfSpan = max(0.5 * (vPlusRail - vMinusRail), 0.5)
            val vOut = vNet(nOut, x)
            if (abs(vOut - vMid) < 0.92 * vHalfSpan) {
              val gm = opAmpStampedGm[c.id] ?: continue
              val aOpen = Array(totalUnknowns) { r -> a[r].clone() }
              if (np > 0) aOpen[nOut - 1][np - 1] += gm
              if (nn > 0) aOpen[nOut - 1][nn - 1] -= gm
              val rhsTest = DoubleArray(totalUnknowns)
              rhsTest[nOut - 1] = 1.0 / rOut
              val dx = LinearSystemSolver.solveReal(aOpen, rhsTest)
              if (dx != null) {
                val loopGain = gain * (vNet(np, dx) - vNet(nn, dx))
                if (loopGain > 1.0) {
                  latchedOpAmps[c.id] = if (vOut >= vMid) vPlusRail else vMinusRail
                  newlyLatched = true
                }
              }
            }
          }
        }
        if (!newlyLatched) {
          converged = true
          break
        }
      }
    }

    // Update transient states AFTER step converges
    if (converged && isTransient && dtSec > 0.0) {
      for ((idx, tx) in transformerComponents.withIndex()) {
        val def = ComponentCatalog.find(tx.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, tx.params, "ratio").coerceAtLeast(0.05)
        val bP = txBranchBase + idx * 2
        val bS = bP + 1
        state.indCurrents["${tx.id}_mag"] = x[bP] + x[bS] / ratio
      }
      for ((idx, tx) in txCtComponents.withIndex()) {
        val def = ComponentCatalog.find(tx.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, tx.params, "ratio").coerceAtLeast(0.05)
        val halfRatio = ratio * 2.0
        val bP = txCtBranchBase + idx * 3
        val bS1 = bP + 1
        val bS2 = bP + 2
        state.indCurrents["${tx.id}_mag"] = x[bP] + (x[bS1] + x[bS2]) / halfRatio
      }
      updateTransientStates(components, state, timeSec, dtSec, ::net, x, ::vNet)
    }

    // Build pin electrical states & component runtime states
    val nodeVoltages = mutableMapOf(0 to 0.0)
    for (n in 1..nNets) {
      nodeVoltages[n] = x[n - 1]
    }

    val pinStates = mutableMapOf<Pair<String, String>, PinElectricalState>()
    for ((key, netId) in netOf) {
      pinStates[key] =
        PinElectricalState(
          componentId = key.first,
          pinId = key.second,
          netId = netId,
          voltage = nodeVoltages[netId] ?: 0.0,
        )
    }

    val compStates = mutableMapOf<String, ComponentRuntimeState>()
    var totalPower = 0.0
    val vSourceIndexByCompId = vSourceComponents.mapIndexed { i, comp -> comp.id to (vBranchBase + i) }.toMap()
    val txIndexByCompId = transformerComponents.mapIndexed { i, comp -> comp.id to (txBranchBase + i * 2) }.toMap()
    val txCtIndexByCompId = txCtComponents.mapIndexed { i, comp -> comp.id to (txCtBranchBase + i * 3) }.toMap()
    val vcvsIndexByCompId = vcvsComponents.mapIndexed { i, comp -> comp.id to (vcvsBranchBase + i) }.toMap()
    val ccvsIndexByCompId = ccvsComponents.mapIndexed { i, comp -> comp.id to (ccvsBranchBase + i * 2) }.toMap()
    val cccsIndexByCompId = cccsComponents.mapIndexed { i, comp -> comp.id to (cccsBranchBase + i) }.toMap()

    for (c in components) {
      val def = ComponentCatalog.find(c.typeId) ?: continue
      val runtime =
        computeRuntimeState(
          c = c,
          def = def,
          components = components,
          state = state,
          timeSec = timeSec,
          ambientTempC = ambientTempC,
          vSourceIndex = vSourceIndexByCompId,
          txIndex = txIndexByCompId,
          txCtIndex = txCtIndexByCompId,
          vcvsIndex = vcvsIndexByCompId,
          ccvsIndex = ccvsIndexByCompId,
          cccsIndex = cccsIndexByCompId,
          net = ::net,
          isConn = ::isConn,
          x = x,
          vNet = ::vNet,
          warnings = warnings,
          strings = strings,
        )
      compStates[c.id] = runtime
      val isCustomSource =
        c.typeId == "custom_subcircuit_2pin" &&
          UnitFormatter.getString(def, c.params, "behavior") == "VOLTAGE_SOURCE"
      if (!isCustomSource && c.typeId !in sourceTypes && runtime.powerWatts.isFinite()) {
        totalPower += runtime.powerWatts.coerceAtLeast(0.0)
      }
      // Populate directional pin currents
      if (c.typeId == "power_rail" && abs(runtime.branchCurrentAmps) > 1e-12) {
        pinStates[c.id to "vcc"]?.let { pinStates[c.id to "vcc"] = it.copy(currentIntoPin = runtime.branchCurrentAmps) }
      } else if (def.pins.size >= 2 && abs(runtime.branchCurrentAmps) > 1e-12) {
        val p0 = def.pins[0].id
        val p1 = def.pins[1].id
        val i = runtime.branchCurrentAmps
        pinStates[c.id to p0]?.let { pinStates[c.id to p0] = it.copy(currentIntoPin = i) }
        pinStates[c.id to p1]?.let { pinStates[c.id to p1] = it.copy(currentIntoPin = -i) }
      }
    }

    if (!converged) {
      warnings.add(
        SimulationWarning(
          WarningSeverity.ERROR,
          strings?.get("sim_nonconverged_title") ?: "Solver Did Not Converge",
          strings?.format("sim_nonconverged_msg", iters)
            ?: "Newton-Raphson iterations ($iters) did not converge cleanly. Check feedback loops or component values.",
        )
      )
    }

    val errorMsg =
      if (!converged) {
        strings?.format("sim_nonconverged_msg", iters)
          ?: "Newton-Raphson iterations ($iters) did not converge cleanly."
      } else {
        null
      }

    return SimulationSnapshot(
      status = if (converged) SimulationStatus.RUNNING else SimulationStatus.ERROR,
      analysisMode = if (isTransient) AnalysisMode.TRANSIENT else AnalysisMode.DC_OP,
      simTimeSec = timeSec,
      iterationCount = iters,
      converged = converged,
      nodeVoltages = nodeVoltages,
      pinStates = pinStates,
      netByTerminal = netOf,
      componentStates = compStates,
      warnings = warnings.distinctBy { it.title + it.componentId },
      errorMessage = errorMsg,
      totalPowerWatts = totalPower,
    ) to x
  }

  private fun stampMcu(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
    timeSec: Double,
    net: (String, String) -> Int,
    x: DoubleArray,
    vNet: (Int, DoubleArray) -> Double,
    stampNorton: (Int, Int, Double, Double) -> Unit,
    stampConductance: (Int, Int, Double) -> Unit,
  ) {
    val gnd = net(c.id, "gnd").coerceAtLeast(0)
    val vLogic =
      when (c.typeId) {
        "esp32", "rpi_pico" -> 3.3
        "generic_mcu" -> UnitFormatter.getDouble(def, c.params, "vLogic")
        else -> 5.0
      }
    val pwrPin =
      when (c.typeId) {
        "esp32", "rpi_pico" -> "v33"
        "generic_mcu" -> "vcc"
        else -> "v5"
      }
    stampNorton(net(c.id, pwrPin), gnd, vLogic, 0.5)
    stampConductance(net(c.id, "a0"), gnd, 1e-7)
    stampConductance(net(c.id, "d2"), gnd, 1e-7)

    val fw = UnitFormatter.getString(def, c.params, "firmware")
    val rateHz = UnitFormatter.getDouble(def, c.params, "blinkHz").coerceAtLeast(0.1)
    val phase = ((timeSec * rateHz) % 1.0 + 1.0) % 1.0
    val d2High = (vNet(net(c.id, "d2"), x) - vNet(gnd, x)) >= vLogic * 0.45
    val a0Volts = vNet(net(c.id, "a0"), x) - vNet(gnd, x)

    var vD9 = 0.0
    var vD12 = 0.0
    var vD13 = 0.0

    when {
      fw.startsWith("Blink") -> {
        vD13 = if (phase < 0.5) vLogic else 0.0
      }
      fw.startsWith("PWM Fade") -> {
        val tri = if (phase < 0.5) phase * 2.0 else (1.0 - phase) * 2.0
        vD9 = vLogic * tri
      }
      fw.startsWith("Button") -> {
        vD13 = if (d2High) vLogic else 0.0
      }
      fw.startsWith("Traffic") -> {
        when {
          phase < 0.4 -> vD9 = vLogic
          phase < 0.55 -> vD12 = vLogic
          else -> vD13 = vLogic
        }
      }
      fw.startsWith("Analog Threshold") -> {
        vD13 = if (a0Volts >= vLogic * 0.5) vLogic else 0.0
      }
      fw.startsWith("Servo Sweep") -> {
        val sweep = if (phase < 0.5) phase * 2.0 else (1.0 - phase) * 2.0
        val pulseSec = 0.001 + 0.001 * sweep // standard 50 Hz servo pulse 1 ms..2 ms
        val framePhase = ((timeSec % 0.02) + 0.02) % 0.02
        vD9 = if (framePhase < pulseSec) vLogic else 0.0
      }
    }

    if (net(c.id, "d9") > 0) stampNorton(net(c.id, "d9"), gnd, vD9, 25.0)
    if (net(c.id, "d12") > 0) stampNorton(net(c.id, "d12"), gnd, vD12, 25.0)
    if (net(c.id, "d13") > 0) stampNorton(net(c.id, "d13"), gnd, vD13, 25.0)
  }

  private fun updateTransientStates(
    components: List<PlacedComponent>,
    state: MnaTransientState,
    timeSec: Double,
    dtSec: Double,
    net: (String, String) -> Int,
    x: DoubleArray,
    vNet: (Int, DoubleArray) -> Double,
  ) {
    for (c in components) {
      val def = ComponentCatalog.find(c.typeId) ?: continue
      when (c.typeId) {
        in capTypes -> {
          val cap = UnitFormatter.getDouble(def, c.params, "capacitance")
          val esr = if (def.params.any { it.key == "esr" }) UnitFormatter.getDouble(def, c.params, "esr") else 0.02
          val vTerm = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
          val vPrev = state.capVoltages[c.id] ?: 0.0
          val iCap = (vTerm - vPrev) / (esr + dtSec / max(cap, 1e-13))
          state.capCurrents[c.id] = iCap
          state.capVoltages[c.id] = vPrev + iCap * (dtSec / max(cap, 1e-13))
        }
        in indTypes -> {
          val ind = UnitFormatter.getDouble(def, c.params, "inductance")
          val rs = UnitFormatter.getDouble(def, c.params, "seriesResistance").coerceAtLeast(0.01)
          val vTerm = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
          val iPrev = state.indCurrents[c.id] ?: 0.0
          val zL = ind / dtSec
          val iNew = (vTerm + zL * iPrev) / (rs + zL)
          state.indCurrents[c.id] = iNew
        }
        "crystal" -> {
          val fs = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(1e3)
          val rs = UnitFormatter.getDouble(def, c.params, "esr").coerceAtLeast(1.0)
          val cm = UnitFormatter.getDouble(def, c.params, "motionalC").coerceAtLeast(1e-16)
          val cp = UnitFormatter.getDouble(def, c.params, "shuntC").coerceAtLeast(1e-13)
          val lm = 1.0 / ((2.0 * PI * fs).let { it * it } * cm)
          val vTerm = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
          val zL = lm / dtSec
          val zC = dtSec / cm
          val iMPrev = state.indCurrents["${c.id}_lm"] ?: 0.0
          val vCmPrev = state.capVoltages["${c.id}_cm"] ?: 0.0
          val vCpPrev = state.capVoltages["${c.id}_cp"] ?: 0.0
          val iMNew = (vTerm + zL * iMPrev - vCmPrev) / (rs + zL + zC)
          val iCp = (vTerm - vCpPrev) * (cp / dtSec)
          state.indCurrents["${c.id}_lm"] = iMNew
          state.capVoltages["${c.id}_cm"] = vCmPrev + iMNew * zC
          state.capVoltages["${c.id}_cp"] = vTerm
          state.capCurrents[c.id] = iMNew + iCp
        }
        "varactor_diode" -> {
          val na = net(c.id, "anode")
          val nk = net(c.id, "cathode")
          val c0 = UnitFormatter.getDouble(def, c.params, "capacitanceZero").coerceAtLeast(1e-13)
          val vj = UnitFormatter.getDouble(def, c.params, "junctionPotential").coerceAtLeast(0.2)
          val m = UnitFormatter.getDouble(def, c.params, "gradingCoeff").coerceIn(0.2, 2.5)
          val vTerm = vNet(na, x) - vNet(nk, x)
          val vr = max(0.0, -vTerm)
          val cj = c0 / (1.0 + vr / vj).pow(m)
          val vPrev = state.capVoltages[c.id] ?: 0.0
          state.capCurrents[c.id] = (vTerm - vPrev) * (cj / dtSec)
          state.capVoltages[c.id] = vTerm
        }
        "schmitt_inverter" -> {
          val vtPos = UnitFormatter.getDouble(def, c.params, "vtPos")
          val vtNeg = UnitFormatter.getDouble(def, c.params, "vtNeg").coerceAtMost(vtPos - 0.05)
          val vA = vNet(net(c.id, "a"), x)
          val prevOutHigh = state.latchStates[c.id] ?: (vA < vtPos)
          state.latchStates[c.id] = if (prevOutHigh) vA < vtPos else vA < vtNeg
        }
        "timer_555" -> {
          val nGnd = net(c.id, "gnd").coerceAtLeast(0)
          val nVcc = net(c.id, "vcc")
          val vGnd = vNet(nGnd, x)
          val vCc = if (nVcc > 0 && abs(vNet(nVcc, x) - vGnd) > 0.1) vNet(nVcc, x) - vGnd else UnitFormatter.getDouble(def, c.params, "defaultVcc")
          val vCtrl = if (net(c.id, "ctrl") > 0 && abs(vNet(net(c.id, "ctrl"), x) - vGnd) > 0.1) vNet(net(c.id, "ctrl"), x) - vGnd else (2.0 / 3.0) * vCc
          val vTrig = if (net(c.id, "trig") > 0) vNet(net(c.id, "trig"), x) - vGnd else vCc
          val vThresh = if (net(c.id, "thresh") > 0) vNet(net(c.id, "thresh"), x) - vGnd else 0.0
          val vRst = if (net(c.id, "reset") > 0) vNet(net(c.id, "reset"), x) - vGnd else vCc
          val prevQ = state.latchStates[c.id] ?: true
          state.latchStates[c.id] =
            when {
              vRst < 0.7 -> false
              vThresh >= vCtrl -> false
              vTrig <= 0.5 * vCtrl -> true
              else -> prevQ
            }
        }
        "comparator" -> {
          val hyst = UnitFormatter.getDouble(def, c.params, "hysteresis")
          val diff = vNet(net(c.id, "in_p"), x) - vNet(net(c.id, "in_n"), x)
          val prev = state.latchStates[c.id] ?: (diff > 0.0)
          state.latchStates[c.id] = if (prev) diff > -hyst else diff > hyst
        }
        "flipflop_d", "flipflop_jk", "counter_4bit", "shift_register" -> {
          val clkHigh = vNet(net(c.id, "clk"), x) >= 2.2
          val wasHigh = state.prevClkHigh[c.id] ?: false
          val risingEdge = clkHigh && !wasHigh
          state.prevClkHigh[c.id] = clkHigh
          when (c.typeId) {
            "flipflop_d" -> {
              if (risingEdge) {
                state.latchStates[c.id] = vNet(net(c.id, "d"), x) >= 2.2
              }
            }
            "flipflop_jk" -> {
              if (risingEdge) {
                val j = vNet(net(c.id, "j"), x) >= 2.2
                val k = vNet(net(c.id, "k"), x) >= 2.2
                val q = state.latchStates[c.id] ?: false
                state.latchStates[c.id] =
                  when {
                    j && !k -> true
                    !j && k -> false
                    j && k -> !q
                    else -> q
                  }
              }
            }
            "counter_4bit" -> {
              val rst = vNet(net(c.id, "rst"), x) >= 2.2
              if (rst) {
                state.counterValues[c.id] = 0
              } else if (risingEdge) {
                val curr = state.counterValues[c.id] ?: 0
                state.counterValues[c.id] = (curr + 1) and 0xF
              }
            }
            "shift_register" -> {
              if (risingEdge) {
                val bit = if (vNet(net(c.id, "data"), x) >= 2.2) 1 else 0
                val curr = state.counterValues[c.id] ?: 0
                state.counterValues[c.id] = ((curr shl 1) or bit) and 0xF
              }
            }
          }
        }
        "latch_sr" -> {
          val s = vNet(net(c.id, "s"), x) >= 2.2
          val r = vNet(net(c.id, "r"), x) >= 2.2
          if (s && !r) state.latchStates[c.id] = true
          else if (!s && r) state.latchStates[c.id] = false
        }
        "fuse", "circuit_breaker" -> {
          val rated = UnitFormatter.getDouble(def, c.params, "ratedCurrent").coerceAtLeast(1e-4)
          val characteristic =
            if (def.params.any { it.key == "tripCharacteristic" }) {
              UnitFormatter.getString(def, c.params, "tripCharacteristic")
            } else {
              if (c.typeId == "circuit_breaker") "Thermal" else "Fast-Blow"
            }
          val i2tLimit =
            if (c.typeId == "fuse" && def.params.any { it.key == "i2tRating" }) {
              UnitFormatter.getDouble(def, c.params, "i2tRating").coerceAtLeast(1e-5)
            } else {
              // Nominal thermal energy scaled from rated current squared × 0.05s
              (rated * rated * 0.05).coerceAtLeast(1e-4)
            }
          val dv = abs(vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x))
          val i = if (c.id in state.blownFuses) 0.0 else dv / 0.05
          val isThermalCurve = characteristic.equals("Slow-Blow", true) || characteristic.equals("Thermal", true)
          if (i > rated) {
            if (isThermalCurve && dtSec > 0.0) {
              val excessI2 = (i * i - rated * rated).coerceAtLeast(0.0)
              val nextEnergy = (state.fuseThermalEnergy[c.id] ?: 0.0) + excessI2 * dtSec
              state.fuseThermalEnergy[c.id] = nextEnergy
              if (nextEnergy >= i2tLimit) state.blownFuses.add(c.id)
            } else {
              state.blownFuses.add(c.id)
            }
            } else if (dtSec > 0.0 && c.id !in state.blownFuses) {
            // Passive thermal cooling when operating below rated current
            val prev = state.fuseThermalEnergy[c.id] ?: 0.0
            if (prev > 0.0) {
              val cooled = (prev * kotlin.math.exp(-dtSec / 0.25)).let { if (it < i2tLimit * 1e-4) 0.0 else it }
              state.fuseThermalEnergy[c.id] = cooled
            }
          }
        }
        "polyfuse" -> {
          val iHold = UnitFormatter.getDouble(def, c.params, "holdCurrent").coerceAtLeast(1e-3)
          val iTrip = UnitFormatter.getDouble(def, c.params, "tripCurrent").coerceAtLeast(iHold * 1.1)
          val rCold = UnitFormatter.getDouble(def, c.params, "coldResistance").coerceAtLeast(0.01)
          val rTrip = UnitFormatter.getDouble(def, c.params, "trippedResistance").coerceAtLeast(20.0)
          val tripped = c.id in state.blownFuses
          val dv = abs(vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x))
          val i = dv / (if (tripped) rTrip else rCold)
          val tripEnergy = (iTrip * iTrip - iHold * iHold) * 0.04
          val prevE = state.fuseThermalEnergy[c.id] ?: 0.0
          if (!tripped) {
            if (i >= iTrip && dtSec > 0.0) {
              val nextE = prevE + (i * i - iHold * iHold).coerceAtLeast(1e-6) * dtSec
              state.fuseThermalEnergy[c.id] = nextE
              if (nextE >= tripEnergy) state.blownFuses.add(c.id)
            } else if (dtSec > 0.0 && prevE > 0.0) {
              state.fuseThermalEnergy[c.id] = (prevE * exp(-dtSec / 0.15)).let { if (it < tripEnergy * 1e-3) 0.0 else it }
            }
          } else if (dtSec > 0.0) {
            // Self-reset when fault is cleared so trickle voltage across tripped PTC drops below holding threshold
            if (i * iTrip < iHold * iHold * 0.25) {
              val nextE = prevE * exp(-dtSec / 0.12)
              state.fuseThermalEnergy[c.id] = nextE
              if (nextE < tripEnergy * 0.15) {
                state.blownFuses.remove(c.id)
                state.fuseThermalEnergy[c.id] = 0.0
              }
            } else {
              state.fuseThermalEnergy[c.id] = tripEnergy
            }
          }
        }
        "scr" -> {
          val vTrig = UnitFormatter.getDouble(def, c.params, "triggerV")
          val holdI = UnitFormatter.getDouble(def, c.params, "holdCurrent")
          val vGk = vNet(net(c.id, "gate"), x) - vNet(net(c.id, "cathode"), x)
          val vAk = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
          val was = state.scrLatched[c.id] ?: false
          val iApprox = max(0.0, (vAk - 0.7) / 0.2)
          state.scrLatched[c.id] = if (was) iApprox > holdI else (vGk >= vTrig && vAk > 0.7)
        }
        "triac" -> {
          val vTrig = UnitFormatter.getDouble(def, c.params, "triggerV")
          val holdI = UnitFormatter.getDouble(def, c.params, "holdCurrent")
          val vG = abs(vNet(net(c.id, "gate"), x) - vNet(net(c.id, "mt1"), x))
          val vMt = abs(vNet(net(c.id, "mt2"), x) - vNet(net(c.id, "mt1"), x))
          val was = state.scrLatched[c.id] ?: false
          state.scrLatched[c.id] = if (was) (vMt / 0.5) > holdI else vG >= vTrig
        }
        "servo_motor" -> {
          val nGnd = net(c.id, "gnd").coerceAtLeast(0)
          val nVcc = net(c.id, "vcc")
          val nSig = net(c.id, "sig")
          val vGnd = vNet(nGnd, x)
          val vccOk = nVcc > 0 && (vNet(nVcc, x) - vGnd) >= 2.5
          val sigConnected = nSig > 0
          val sigHigh = sigConnected && (vNet(nSig, x) - vGnd) >= 1.8
          if (!vccOk || !sigConnected) {
            state.servoEnergized[c.id] = false
            state.servoPulseHighSec[c.id] = 0.0
            state.servoFrameSec[c.id] = 0.0
            state.servoPrevHigh[c.id] = false
          } else {
            val wasHigh = state.servoPrevHigh[c.id] ?: false
            var highAccum = state.servoPulseHighSec[c.id] ?: 0.0
            var frameAccum = (state.servoFrameSec[c.id] ?: 0.0) + dtSec
            if (sigHigh) {
              highAccum += dtSec
            } else if (wasHigh && highAccum > 0.0) {
              // Falling edge of a control pulse: map 1 ms..2 ms pulse width to 0..180 deg
              val targetDeg = (((highAccum - 0.001) / 0.001) * 180.0).toFloat().coerceIn(0f, 180f)
              state.servoTargetDeg[c.id] = targetDeg
              highAccum = 0.0
            }
            if (frameAccum >= 0.02) {
              if (highAccum >= 0.0005) {
                val targetDeg = (((highAccum - 0.001) / 0.001) * 180.0).toFloat().coerceIn(0f, 180f)
                state.servoTargetDeg[c.id] = targetDeg
              }
              frameAccum = 0.0
            }
            state.servoPrevHigh[c.id] = sigHigh
            state.servoPulseHighSec[c.id] = highAccum
            state.servoFrameSec[c.id] = frameAccum
            val targetDeg = state.servoTargetDeg[c.id] ?: 90f
            val prev = state.servoAngle[c.id] ?: 90f
            val alpha = (1.0 - exp(-dtSec / 0.08)).toFloat().coerceIn(0.02f, 1f)
            state.servoAngle[c.id] = prev + (targetDeg - prev) * alpha
            state.servoEnergized[c.id] = true
          }
        }
        "stepper_motor" -> {
          val stepDeg = UnitFormatter.getDouble(def, c.params, "stepAngle").toFloat()
          val va = vNet(net(c.id, "a1"), x) - vNet(net(c.id, "a2"), x)
          val vb = vNet(net(c.id, "b1"), x) - vNet(net(c.id, "b2"), x)
          val sA = if (va > 1.0) 1 else if (va < -1.0) -1 else 0
          val sB = if (vb > 1.0) 1 else if (vb < -1.0) -1 else 0
          val prev = state.prevCoilSigns[c.id]
          if (prev != null && prev != (sA to sB) && (sA != 0 || sB != 0)) {
            val curr = state.stepperAngle[c.id] ?: 0f
            state.stepperAngle[c.id] = (curr + stepDeg) % 360f
          }
          state.prevCoilSigns[c.id] = sA to sB
        }
        "frequency_counter" -> {
          val th = UnitFormatter.getDouble(def, c.params, "threshold")
          val v = vNet(net(c.id, "in"), x) - vNet(net(c.id, "gnd").coerceAtLeast(0), x)
          val high = v >= th
          val wasHigh = state.prevFreqInputHigh[c.id] ?: false
          state.prevFreqInputHigh[c.id] = high
          if (high && !wasHigh) {
            val list = state.freqCrossings.getOrPut(c.id) { mutableListOf() }
            list.add(timeSec)
            if (list.size > 6) list.removeAt(0)
          }
        }
      }
    }
  }

  private fun sourcePinPair(typeId: String): Pair<String, String?> =
    when (typeId) {
      "power_rail" -> "vcc" to null
      "clock_generator" -> "out" to "gnd"
      else -> "pos" to "neg"
    }

  private fun evalDiodeCurrent(dv: Double, isCur: Double, nId: Double, rSeries: Double, maxForwardV: Double): Double {
    val nVt = nId * VT
    val maxG = 1.0 / max(rSeries, 0.05)
    val vKnee = (nVt * ln((maxG * nVt / max(isCur, 1e-48)).coerceAtLeast(1.0))).coerceAtMost(maxForwardV)
    val vClamped = dv.coerceAtLeast(-40.0)
    return if (vClamped <= vKnee) {
      val arg = (vClamped / nVt).coerceIn(-40.0, MAX_EXP_ARG)
      isCur * (exp(arg) - 1.0) + vClamped * 1e-9
    } else {
      val iKnee = isCur * (exp((vKnee / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0)
      iKnee + maxG * (vClamped - vKnee)
    }
  }

  private fun computeRuntimeState(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
    components: List<PlacedComponent>,
    state: MnaTransientState,
    timeSec: Double,
    ambientTempC: Double,
    vSourceIndex: Map<String, Int>,
    txIndex: Map<String, Int>,
    txCtIndex: Map<String, Int>,
    vcvsIndex: Map<String, Int>,
    ccvsIndex: Map<String, Int>,
    cccsIndex: Map<String, Int>,
    net: (String, String) -> Int,
    isConn: (String, String) -> Boolean,
    x: DoubleArray,
    vNet: (Int, DoubleArray) -> Double,
    warnings: MutableList<SimulationWarning>,
    strings: UiStrings? = null,
  ): ComponentRuntimeState {
    if (c.typeId in vSourceIndex) {
      val bIdx = vSourceIndex.getValue(c.id)
      val iBranch = x[bIdx]
      val (pPin, nPin) = sourcePinPair(c.typeId)
      val p1 = net(c.id, pPin)
      val p2 = if (nPin != null) net(c.id, nPin) else 0
      val dv = vNet(p1, x) - vNet(p2, x)
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iBranch,
        voltageDropVolts = dv,
        powerWatts = dv * iBranch,
        meterReading = UnitFormatter.formatSI(dv, "V"),
      )
    }

    if (c.typeId in txIndex) {
      val bP = txIndex.getValue(c.id)
      val bS = bP + 1
      val iP = x[bP]
      val iS = x[bS]
      val rw = UnitFormatter.getDouble(def, c.params, "windingR").coerceAtLeast(0.05)
      val vP = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
      val vS = vNet(net(c.id, "s1"), x) - vNet(net(c.id, "s2"), x)
      val pLoss = iP * iP * rw
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iP,
        voltageDropVolts = vS,
        powerWatts = abs(vS * iS) + pLoss,
        secondaryReading = "Ip=${UnitFormatter.formatSI(iP, "A", 2)} Vp=${UnitFormatter.formatSI(vP, "V", 2)}",
        meterReading = UnitFormatter.formatSI(vS, "V"),
      )
    }

    if (c.typeId in txCtIndex) {
      val bP = txCtIndex.getValue(c.id)
      val bS1 = bP + 1
      val bS2 = bP + 2
      val iP = x[bP]
      val iS1 = x[bS1]
      val iS2 = x[bS2]
      val rw = UnitFormatter.getDouble(def, c.params, "windingR").coerceAtLeast(0.05)
      val vP = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
      val vS1 = vNet(net(c.id, "s1"), x) - vNet(net(c.id, "ct"), x)
      val vS2 = vNet(net(c.id, "ct"), x) - vNet(net(c.id, "s2"), x)
      val vTotalSec = vS1 + vS2
      val pLoss = iP * iP * rw + (iS1 * iS1 + iS2 * iS2) * (0.5 * rw)
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iP,
        voltageDropVolts = vTotalSec,
        powerWatts = abs(vS1 * iS1) + abs(vS2 * iS2) + pLoss,
        secondaryReading = "±${UnitFormatter.formatSI(max(abs(vS1), abs(vS2)), "V", 2)}",
        meterReading = "${UnitFormatter.formatSI(vS1, "V", 2)} / ${UnitFormatter.formatSI(vS2, "V", 2)}",
      )
    }

    if (c.typeId in vcvsIndex) {
      val bIdx = vcvsIndex.getValue(c.id)
      val iOut = -x[bIdx]
      val vIn = vNet(net(c.id, "ctrl_p"), x) - vNet(net(c.id, "ctrl_n"), x)
      val vOut = vNet(net(c.id, "out_p"), x) - vNet(net(c.id, "out_n"), x)
      val gain = UnitFormatter.getDouble(def, c.params, "gain")
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iOut,
        voltageDropVolts = vOut,
        powerWatts = abs(vOut * iOut),
        secondaryReading = "Vin=${UnitFormatter.formatSI(vIn, "V", 2)} (${UnitFormatter.formatNumber(gain, 2)}×)",
        meterReading = UnitFormatter.formatSI(vOut, "V", 2),
      )
    }

    if (c.typeId in ccvsIndex) {
      val bSense = ccvsIndex.getValue(c.id)
      val bOut = bSense + 1
      val iSense = x[bSense]
      val iOut = -x[bOut]
      val vOut = vNet(net(c.id, "out_p"), x) - vNet(net(c.id, "out_n"), x)
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iOut,
        voltageDropVolts = vOut,
        powerWatts = abs(vOut * iOut),
        secondaryReading = "Is=${UnitFormatter.formatSI(iSense, "A", 2)}",
        meterReading = UnitFormatter.formatSI(vOut, "V", 2),
      )
    }

    if (c.typeId in cccsIndex) {
      val bSense = cccsIndex.getValue(c.id)
      val iSense = x[bSense]
      val gain = UnitFormatter.getDouble(def, c.params, "gain")
      val iOut = gain * iSense
      val vOut = vNet(net(c.id, "out_p"), x) - vNet(net(c.id, "out_n"), x)
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iOut,
        voltageDropVolts = vOut,
        powerWatts = abs(vOut * iOut),
        secondaryReading = "Is=${UnitFormatter.formatSI(iSense, "A", 2)}",
        meterReading = UnitFormatter.formatSI(iOut, "A", 2),
      )
    }

    return when (c.typeId) {
      "resistor", "variable_resistor", "thermistor_ntc", "thermistor_ptc", "ldr" -> {
        val v1 = vNet(net(c.id, "p1"), x)
        val v2 = vNet(net(c.id, "p2"), x)
        val dv = v1 - v2
        val r = computeEffectiveResistanceOhms(c.typeId, def, c.params, ambientTempC)
        val i = dv / r
        val p = dv * i
        if (c.typeId == "resistor") {
          val maxP = UnitFormatter.getDouble(def, c.params, "powerRating")
          if (p > maxP * 1.05) {
            val pFmt = UnitFormatter.formatSI(p, "W")
            val maxFmt = UnitFormatter.formatSI(maxP, "W")
            warnings.add(
              SimulationWarning(
                WarningSeverity.WARNING,
                strings?.get("sim_power_exceeded_title") ?: "Power Rating Exceeded",
                strings?.format("sim_power_exceeded_msg", c.label, pFmt, maxFmt)
                  ?: "${c.label} is dissipating $pFmt (> $maxFmt rating).",
                c.id,
              )
            )
          }
        }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = p,
          meterReading = UnitFormatter.formatSI(i, "A"),
        )
      }
      "potentiometer", "trimmer" -> {
        val rTot = UnitFormatter.getDouble(def, c.params, "resistance")
        val pos = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 0.99)
        val taper = if (c.typeId == "potentiometer") UnitFormatter.getString(def, c.params, "taper") else "Linear"
        val eff = if (taper == "Logarithmic") (10.0.pow(pos) - 1.0) / 9.0 else pos
        val rA = max(rTot * eff, 0.5)
        val rB = max(rTot * (1.0 - eff), 0.5)
        val vA = vNet(net(c.id, "p1"), x)
        val vW = vNet(net(c.id, "wiper"), x)
        val vB = vNet(net(c.id, "p2"), x)
        val iA = (vA - vW) / rA
        val iB = (vW - vB) / rB
        val pTotal = abs((vA - vW) * iA) + abs((vW - vB) * iB)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = if (abs(iA) >= abs(iB)) iA else iB,
          voltageDropVolts = vA - vB,
          powerWatts = pTotal,
          meterReading = "${(pos * 100).roundToInt()}% · ${UnitFormatter.formatSI(vW, "V", 2)}",
        )
      }
      "dc_current_source", "ac_current_source" -> {
        val curr =
          if (c.typeId == "dc_current_source") UnitFormatter.getDouble(def, c.params, "current")
          else {
            val off = UnitFormatter.getDouble(def, c.params, "offset")
            val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
            val freq = UnitFormatter.getDouble(def, c.params, "frequency")
            off + amp * sin(2.0 * PI * freq * timeSec)
          }
        val dv = vNet(net(c.id, "out"), x) - vNet(net(c.id, "in"), x)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = curr,
          voltageDropVolts = dv,
          powerWatts = dv * curr,
          meterReading = UnitFormatter.formatSI(curr, "A"),
        )
      }
      "fuse", "circuit_breaker" -> {
        val blown = UnitFormatter.getBool(def, c.params, "blown") || c.id in state.blownFuses
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val i = if (blown) 0.0 else dv / 0.05
        if (blown) {
          warnings.add(
            SimulationWarning(
              WarningSeverity.WARNING,
              strings?.get("sim_fuse_tripped_title") ?: "Overcurrent Tripped",
              strings?.format("sim_fuse_tripped_msg", c.label)
                ?: "${c.label} tripped open due to excess current.",
              c.id,
            )
          )
        }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = dv * i,
          blown = blown,
          meterReading = if (blown) (strings?.get("meter_open") ?: "OPEN") else UnitFormatter.formatSI(i, "A"),
        )
      }
      in capTypes -> {
        val cap = UnitFormatter.getDouble(def, c.params, "capacitance")
        val vRated = UnitFormatter.getDouble(def, c.params, "ratedVoltage")
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val vCap = state.capVoltages[c.id] ?: dv
        val iCap = state.capCurrents[c.id] ?: 0.0
        val energyJ = 0.5 * cap * vCap * vCap
        if (vRated > 0.0 && abs(vCap) > vRated) {
          val vFmt = UnitFormatter.formatSI(abs(vCap), "V")
          val rFmt = UnitFormatter.formatSI(vRated, "V")
          warnings.add(
            SimulationWarning(
              WarningSeverity.WARNING,
              strings?.get("sim_cap_overvoltage_title") ?: "Capacitor Overvoltage",
              strings?.format("sim_cap_overvoltage_msg", c.label, vFmt, rFmt)
                ?: "${c.label} has $vFmt across it (> $rFmt rated voltage).",
              c.id,
            )
          )
        }
        if (c.typeId == "capacitor_electrolytic" && vCap < -0.5) {
          val vFmt = UnitFormatter.formatSI(abs(vCap), "V")
          warnings.add(
            SimulationWarning(
              WarningSeverity.WARNING,
              strings?.get("sim_cap_reversed_title") ?: "Capacitor Reverse Polarity",
              strings?.format("sim_cap_reversed_msg", c.label, vFmt)
                ?: "${c.label} is reverse-biased by $vFmt.",
              c.id,
            )
          )
        }
        val esr =
          if (c.params.containsKey("esr") || def.params.any { it.key == "esr" }) {
            UnitFormatter.getDouble(def, c.params, "esr").coerceAtLeast(0.0)
          } else {
            0.02
          }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iCap,
          voltageDropVolts = vCap,
          powerWatts = iCap * iCap * esr,
          storedEnergyJoules = energyJ,
          operatingRegion = "Reactive E=${UnitFormatter.formatSI(energyJ, "J", 2)}",
          meterReading = UnitFormatter.formatSI(vCap, "V"),
        )
      }
      in indTypes -> {
        val ind = UnitFormatter.getDouble(def, c.params, "inductance")
        val rs = UnitFormatter.getDouble(def, c.params, "seriesResistance").coerceAtLeast(0.01)
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val iL = state.indCurrents[c.id] ?: (dv / rs)
        val energyJ = 0.5 * ind * iL * iL
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iL,
          voltageDropVolts = dv,
          powerWatts = iL * iL * rs,
          storedEnergyJoules = energyJ,
          operatingRegion = "Magnetic E=${UnitFormatter.formatSI(energyJ, "J", 2)}",
          meterReading = UnitFormatter.formatSI(iL, "A"),
        )
      }
      "diode", "rectifier_diode", "schottky_diode" -> {
        val dv = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val nId = UnitFormatter.getDouble(def, c.params, "ideality")
        val isCur = resolveDiodeIs(c, def, nId)
        val i = evalDiodeCurrent(dv, isCur, nId, 0.5, 1.5)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = max(0.0, dv * i),
          operatingRegion = if (dv > 0.35) "Forward" else if (dv < -0.1) "Reverse" else "Cutoff",
          meterReading = UnitFormatter.formatSI(i, "A"),
        )
      }
      "zener_diode" -> {
        val dv = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val vz = UnitFormatter.getDouble(def, c.params, "zenerVoltage")
        val rz = UnitFormatter.getDouble(def, c.params, "zenerResistance").coerceAtLeast(0.5)
        val isFwd = resolveZenerFwdIs(c, def)
        val iFwd = evalDiodeCurrent(dv, isFwd, 1.7, 0.8, 1.5)
        val vRev = -dv
        val iZ = if (vRev > vz - 0.1) (vRev - vz) / rz else 0.0
        val iNet = iFwd - iZ
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iNet,
          voltageDropVolts = dv,
          powerWatts = abs(dv * iNet),
          operatingRegion = if (vRev >= vz - 0.1) "Zener Breakdown" else if (dv > 0.35) "Forward" else "Blocking",
          meterReading = UnitFormatter.formatSI(vRev, "V"),
        )
      }
      "photodiode" -> {
        val dv = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val lux = UnitFormatter.getDouble(def, c.params, "lux")
        val sens = UnitFormatter.getDouble(def, c.params, "sensitivity")
        val iNet = evalDiodeCurrent(dv, 1e-9, 1.5, 2.0, 1.2) - lux * sens
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iNet,
          voltageDropVolts = dv,
          powerWatts = abs(dv * iNet),
          meterReading = UnitFormatter.formatSI(iNet, "A"),
        )
      }
      "diac" -> {
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val vbo = UnitFormatter.getDouble(def, c.params, "breakoverV")
        val cond = abs(dv) >= vbo
        val i = dv * (if (cond) 1.0 / 15.0 else 1e-7)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          operatingRegion = if (cond) "Breakover On" else "Blocking",
          meterReading = UnitFormatter.formatSI(i, "A"),
        )
      }
      "scr" -> {
        val vAk = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val vGk = vNet(net(c.id, "gate"), x) - vNet(net(c.id, "cathode"), x)
        val vTrig = UnitFormatter.getDouble(def, c.params, "triggerV")
        val latched = state.scrLatched[c.id] ?: false
        val on = (latched || vGk >= vTrig) && vAk > 0.5
        val iAk = if (on) evalDiodeCurrent(vAk, 1e-6, 1.6, 0.2, 1.2) else vAk * 1e-7
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iAk,
          voltageDropVolts = vAk,
          powerWatts = abs(vAk * iAk) + max(0.0, vGk * vGk / 200.0),
          operatingRegion = if (on) "Latched ON" else "Blocking",
          meterReading = UnitFormatter.formatSI(iAk, "A"),
        )
      }
      "triac" -> {
        val vMt = vNet(net(c.id, "mt1"), x) - vNet(net(c.id, "mt2"), x)
        val vG = abs(vNet(net(c.id, "gate"), x) - vNet(net(c.id, "mt1"), x))
        val vTrig = UnitFormatter.getDouble(def, c.params, "triggerV")
        val latched = state.scrLatched[c.id] ?: false
        val on = latched || vG >= vTrig
        val iMt = vMt * (if (on) 2.0 else 1e-7)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iMt,
          voltageDropVolts = vMt,
          powerWatts = abs(vMt * iMt) + vG * vG / 220.0,
          operatingRegion = if (on) "Conducting" else "Blocking",
          meterReading = UnitFormatter.formatSI(iMt, "A"),
        )
      }
      "bridge_rectifier" -> {
        val ac1 = vNet(net(c.id, "ac1"), x)
        val ac2 = vNet(net(c.id, "ac2"), x)
        val pos = vNet(net(c.id, "pos"), x)
        val neg = vNet(net(c.id, "neg"), x)
        val vf = UnitFormatter.getDouble(def, c.params, "vfPerDiode")
        val isCur = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
        val d1v = ac1 - pos
        val d2v = ac2 - pos
        val d3v = neg - ac1
        val d4v = neg - ac2
        val i1 = evalDiodeCurrent(d1v, isCur, 1.8, 0.5, vf + 0.4)
        val i2 = evalDiodeCurrent(d2v, isCur, 1.8, 0.5, vf + 0.4)
        val i3 = evalDiodeCurrent(d3v, isCur, 1.8, 0.5, vf + 0.4)
        val i4 = evalDiodeCurrent(d4v, isCur, 1.8, 0.5, vf + 0.4)
        val pTot = max(0.0, d1v * i1) + max(0.0, d2v * i2) + max(0.0, d3v * i3) + max(0.0, d4v * i4)
        val vOut = pos - neg
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = max(0.0, i1) + max(0.0, i2),
          voltageDropVolts = vOut,
          powerWatts = pTot,
          meterReading = UnitFormatter.formatSI(vOut, "V"),
        )
      }
      "optocoupler" -> {
        val vLed = vNet(net(c.id, "a"), x) - vNet(net(c.id, "k"), x)
        val vCe = vNet(net(c.id, "c"), x) - vNet(net(c.id, "e"), x)
        val ctr = UnitFormatter.getDouble(def, c.params, "ctr") / 100.0
        val vf = UnitFormatter.getDouble(def, c.params, "ledVf")
        val isLed = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
        val iLed = max(0.0, evalDiodeCurrent(vLed, isLed, 1.8, 2.0, vf + 0.4)).coerceAtMost(0.1)
        val iCol = ctr * iLed * tanh(max(vCe, 0.0) / 0.2) + vCe * 1e-6
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iCol,
          voltageDropVolts = vCe,
          powerWatts = max(0.0, vLed * iLed) + max(0.0, vCe * iCol),
          operatingRegion = if (iLed > 5e-4) "Active (CTR ${(ctr * 100).roundToInt()}%)" else "Dark",
          meterReading = UnitFormatter.formatSI(iCol, "A"),
        )
      }
      "npn_bjt", "pnp_bjt" -> {
        val isNpn = c.typeId == "npn_bjt"
        val vb = vNet(net(c.id, "b"), x)
        val vc = vNet(net(c.id, "c"), x)
        val ve = vNet(net(c.id, "e"), x)
        val betaF = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
        val betaR = 4.0
        val isCur = resolveBjtIs(c, def)
        val maxG = 10.0
        val vKnee = VT * min(MAX_EXP_ARG, ln((maxG * VT / isCur).coerceAtLeast(1.0)))
        fun ebersCurrent(vJ: Double): Double {
          val vcJ = vJ.coerceAtLeast(-40.0)
          return if (vcJ <= vKnee) {
            isCur * (exp((vcJ / VT).coerceAtLeast(-40.0)) - 1.0)
          } else {
            isCur * (exp((vKnee / VT).coerceAtMost(MAX_EXP_ARG)) - 1.0) + maxG * (vcJ - vKnee)
          }
        }
        val vJ1 = if (isNpn) vb - ve else ve - vb
        val vJ2 = if (isNpn) vb - vc else vc - vb
        val iF = ebersCurrent(vJ1)
        val iR = ebersCurrent(vJ2)
        val iB = iF / betaF + iR / betaR + 1e-8 * (vJ1 + vJ2)
        val iC = (iF - iR) - iR / betaR + (if (isNpn) (vc - ve) else (ve - vc)) * 1e-6
        val vCe = if (isNpn) vc - ve else ve - vc
        val region =
          when {
            vJ1 < 0.4 -> "Cutoff"
            vJ2 > 0.35 -> "Saturation"
            else -> "Active"
          }
        val pTotal = abs(vJ1 * iB) + abs(vCe * iC)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iC,
          voltageDropVolts = vCe,
          powerWatts = pTotal,
          operatingRegion = region,
          meterReading = "$region · ${UnitFormatter.formatSI(iC, "A")}",
        )
      }
      "nmos", "pmos", "igbt" -> {
        val isP = c.typeId == "pmos"
        val isIgbt = c.typeId == "igbt"
        val vg = vNet(net(c.id, "g"), x)
        val vd = vNet(if (isIgbt) net(c.id, "c") else net(c.id, "d"), x)
        val vs = vNet(if (isIgbt) net(c.id, "e") else net(c.id, "s"), x)
        val vth = UnitFormatter.getDouble(def, c.params, "vth")
        val kp = if (isIgbt) 0.8 else UnitFormatter.getDouble(def, c.params, "kp")
        val vceKnee =
          if (isIgbt) (UnitFormatter.getDouble(def, c.params, "vceSat") * 0.5).coerceIn(0.0, 2.5)
          else 0.0
        val rdsMin =
          if (!isIgbt) UnitFormatter.getDouble(def, c.params, "rdsOn")
          else max(0.2, vceKnee * 0.3)
        val vCtrl = if (isP) vs - vg else vg - vs
        val vChan = if (isP) vs - vd else vd - vs
        val vChanEff = if (!isP && vChan >= 0.0) max(0.0, vChan - vceKnee) else vChan
        val (iD, region) =
          when {
            vCtrl <= vth -> (vChan * 1e-7) to "Cutoff"
            isIgbt && vChan >= 0.0 && vChan < vceKnee -> (vChan * 1e-3) to "Saturation Knee"
            vChanEff >= vCtrl - vth -> {
              val vOv = vCtrl - vth
              val id = if (isP) 0.5 * kp * vOv * vOv else 0.5 * kp * vOv * vOv * (1.0 + 0.01 * max(vChanEff, 0.0))
              id to "Saturation"
            }
            vChan >= 0.0 -> {
              val vOv = vCtrl - vth
              kp * (vOv * vChanEff - 0.5 * vChanEff * vChanEff) to "Triode"
            }
            else -> (vChan / max(rdsMin, 0.2)) to "Body Diode"
          }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iD,
          voltageDropVolts = vChan,
          powerWatts = abs(vChan * iD),
          operatingRegion = region,
          meterReading = "$region · ${UnitFormatter.formatSI(iD, "A")}",
        )
      }
      "jfet_n" -> {
        val vGs = vNet(net(c.id, "g"), x) - vNet(net(c.id, "s"), x)
        val vDs = vNet(net(c.id, "d"), x) - vNet(net(c.id, "s"), x)
        val idss = UnitFormatter.getDouble(def, c.params, "idss")
        val vp = UnitFormatter.getDouble(def, c.params, "vp")
        val (iD, region) =
          if (vGs <= -vp) {
            (vDs * 1e-7) to "Pinch-off"
          } else {
            val ratio = (1.0 + vGs / vp).coerceIn(0.0, 2.0)
            val iSat = idss * ratio * ratio
            (iSat * tanh(vDs / 0.5)) to (if (abs(vDs) >= vGs + vp) "Saturation" else "Ohmic")
          }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iD,
          voltageDropVolts = vDs,
          powerWatts = abs(vDs * iD),
          operatingRegion = region,
          meterReading = UnitFormatter.formatSI(iD, "A"),
        )
      }
      "opamp" -> {
        val np = net(c.id, "in_p")
        val nn = net(c.id, "in_n")
        val nOut = net(c.id, "out")
        val gain = UnitFormatter.getDouble(def, c.params, "gain")
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1.0)
        val vPlusRail = if (isConn(c.id, "vcc")) vNet(net(c.id, "vcc"), x) else UnitFormatter.getDouble(def, c.params, "vSatPos")
        val vMinusRail = if (isConn(c.id, "vee")) vNet(net(c.id, "vee"), x) else UnitFormatter.getDouble(def, c.params, "vSatNeg")
        val vMid = 0.5 * (vPlusRail + vMinusRail)
        val vHalfSpan = max(0.5 * (vPlusRail - vMinusRail), 0.5)
        val vDiff = vNet(np, x) - vNet(nn, x)
        val vTarget = vMid + vHalfSpan * tanh((gain * vDiff / vHalfSpan).coerceIn(-25.0, 25.0))
        val vOut = vNet(nOut, x)
        val iOut = (vTarget - vOut) / rOut
        val vStageDrop = if (iOut >= 0.0) abs(vPlusRail - vOut) else abs(vOut - vMinusRail)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs(vStageDrop * iOut),
          meterReading = UnitFormatter.formatSI(vOut, "V", 2),
        )
      }
      "comparator" -> {
        val nOut = net(c.id, "out")
        val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
        val vLow = if (nGnd > 0) vNet(nGnd, x) else 0.0
        val diff = vNet(net(c.id, "in_p"), x) - vNet(net(c.id, "in_n"), x)
        val high = state.latchStates[c.id] ?: (diff > 0.0)
        val vOutNode = vNet(nOut, x)
        val vOut = vOutNode - vLow
        val iOut = if (!high) (vLow - vOutNode) / 25.0 else (vLow - vOutNode) * 1e-8
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs(vOut * iOut),
          logicHigh = high,
          operatingRegion = if (high) "Open-Collector (Hi-Z)" else "Sinking (LOW)",
          meterReading = if (high) "Hi-Z (${UnitFormatter.formatSI(vOutNode, "V", 1)})" else "LOW (${UnitFormatter.formatSI(vOutNode, "V", 1)})",
        )
      }
      "vreg_7805" -> {
        val nIn = net(c.id, "vin")
        val nOut = net(c.id, "vout")
        val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
        val vReg = UnitFormatter.getDouble(def, c.params, "vOut")
        val drop = UnitFormatter.getDouble(def, c.params, "dropout")
        val vGnd = vNet(nGnd, x)
        val vInRel = vNet(nIn, x) - vGnd
        val vOutRel = vNet(nOut, x) - vGnd
        val vTarget = if (vInRel > drop) min(vReg, vInRel - drop) else max(0.0, vInRel * 0.2)
        val iOut = (vTarget - vOutRel) / 0.2
        val pDiss = abs((vInRel - vOutRel) * iOut)
        val region = if (vInRel >= vReg + drop) "Regulating" else "Dropout"
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOutRel,
          powerWatts = pDiss,
          operatingRegion = region,
          meterReading = UnitFormatter.formatSI(vOutRel, "V", 2),
        )
      }
      "vreg_lm317" -> {
        val nIn = net(c.id, "vin")
        val nOut = net(c.id, "vout")
        val nAdj = net(c.id, "adj")
        val vRef = UnitFormatter.getDouble(def, c.params, "vRef")
        val drop = UnitFormatter.getDouble(def, c.params, "dropout")
        val vIn = vNet(nIn, x)
        val vOut = vNet(nOut, x)
        val vAdj = if (isConn(c.id, "adj")) vNet(nAdj, x) else 0.0
        val vTarget = min(vAdj + vRef, max(0.0, vIn - drop))
        val iOut = (vTarget - vOut) / 0.2
        val pDiss = abs((vIn - vOut) * iOut)
        val region = if (vIn - vOut >= drop) "Regulating" else "Dropout"
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = pDiss,
          operatingRegion = region,
          meterReading = UnitFormatter.formatSI(vOut, "V", 2),
        )
      }
      "timer_555" -> {
        val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
        val nVcc = net(c.id, "vcc")
        val vGnd = vNet(nGnd, x)
        val vCc = if (isConn(c.id, "vcc")) vNet(nVcc, x) - vGnd else UnitFormatter.getDouble(def, c.params, "defaultVcc")
        val q = state.latchStates[c.id] ?: true
        val vOutDrive = if (q) max(0.0, vCc - 0.8) else 0.1
        val vOut = vNet(net(c.id, "out"), x) - vGnd
        val iOut = (vOutDrive - vOut) / 15.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs(vOut * iOut),
          logicHigh = q,
          meterReading = if (q) "OUT HIGH" else "OUT LOW",
        )
      }
      "speaker" -> {
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val r = UnitFormatter.getDouble(def, c.params, "impedance").coerceAtLeast(2.0)
        val i = dv / r
        val p = dv * i
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = p,
          energized = p > 0.005,
          meterReading = UnitFormatter.formatSI(p, "W"),
        )
      }
      "spst_switch", "push_button", "toggle_switch" -> {
        val closed = UnitFormatter.getBool(def, c.params, "closed")
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val i = dv * (if (closed) 100.0 else 1e-8)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          energized = closed,
          meterReading = if (closed) "CLOSED (${UnitFormatter.formatSI(i, "A")})" else "OPEN",
        )
      }
      "spdt_switch" -> {
        val pos = UnitFormatter.getString(def, c.params, "position")
        val dvA = vNet(net(c.id, "com"), x) - vNet(net(c.id, "a"), x)
        val dvB = vNet(net(c.id, "com"), x) - vNet(net(c.id, "b"), x)
        val dv = if (pos == "A") dvA else dvB
        val i = dv * 100.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          meterReading = "POS $pos",
        )
      }
      "led" -> {
        val dv = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage")
        val ratedI = UnitFormatter.getDouble(def, c.params, "ratedCurrent")
        val nVt = 2.0 * VT
        val maxG = 1.0 / 2.0
        val isCur = (0.010 / exp((vf / nVt).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
        val vKnee = (nVt * ln((maxG * nVt / isCur).coerceAtLeast(1.0))).coerceAtMost(vf + 0.5)
        val i =
          when {
            dv <= 0.0 -> 0.0
            dv <= vKnee -> isCur * (exp((dv / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0)
            else -> isCur * (exp((vKnee / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0) + maxG * (dv - vKnee)
          }
        val illum = (i / ratedI).toFloat().coerceIn(0f, 1.2f)
        if (i > ratedI * 2.5) {
          val iFmt = UnitFormatter.formatSI(i, "A")
          warnings.add(
            SimulationWarning(
              WarningSeverity.WARNING,
              strings?.get("sim_led_over_title") ?: "LED Overcurrent",
              strings?.format("sim_led_over_msg", c.label, iFmt)
                ?: "${c.label} current ($iFmt) exceeds safe rating! Add a series resistor.",
              c.id,
            )
          )
        }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = max(0.0, dv * i),
          illumination = illum.coerceIn(0f, 1f),
          meterReading = UnitFormatter.formatSI(i, "A"),
        )
      }
      "lamp" -> {
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val vR = UnitFormatter.getDouble(def, c.params, "ratedV")
        val wR = UnitFormatter.getDouble(def, c.params, "ratedW").coerceAtLeast(0.05)
        val r = (vR * vR / wR).coerceIn(1.0, 50000.0)
        val i = dv / r
        val p = dv * i
        val illum = (p / wR).toFloat().coerceIn(0f, 1f)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = p,
          illumination = illum,
          meterReading = UnitFormatter.formatSI(p, "W"),
        )
      }
      "dc_motor" -> {
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val ra = UnitFormatter.getDouble(def, c.params, "armatureR").coerceAtLeast(0.2)
        val kv = UnitFormatter.getDouble(def, c.params, "kv")
        val i = dv / ra
        val rpm = (dv * kv * 0.85).toFloat()
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = dv * i,
          speedRpm = rpm,
          energized = abs(rpm) > 5f,
          meterReading = strings?.format("meter_rpm", rpm.roundToInt()) ?: "${rpm.roundToInt()} RPM",
        )
      }
      "servo_motor" -> {
        val angle = state.servoAngle[c.id] ?: 90f
        ComponentRuntimeState(
          componentId = c.id,
          angleDeg = angle,
          energized = state.servoEnergized[c.id] ?: false,
          meterReading = "${angle.roundToInt()}°",
        )
      }
      "stepper_motor" -> {
        val angle = state.stepperAngle[c.id] ?: 0f
        ComponentRuntimeState(
          componentId = c.id,
          angleDeg = angle,
          meterReading = "${angle.roundToInt()}°",
        )
      }
      "relay_spdt" -> {
        val coilR = UnitFormatter.getDouble(def, c.params, "coilR").coerceAtLeast(10.0)
        val pullIn = UnitFormatter.getDouble(def, c.params, "pullInV")
        val vCoil = abs(vNet(net(c.id, "coil1"), x) - vNet(net(c.id, "coil2"), x))
        val en = vCoil >= pullIn
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = vCoil / coilR,
          voltageDropVolts = vCoil,
          energized = en,
          meterReading =
            if (en) (strings?.get("meter_energized") ?: "ENERGIZED")
            else (strings?.get("meter_idle") ?: "IDLE"),
        )
      }
      "buzzer" -> {
        val minV = UnitFormatter.getDouble(def, c.params, "minV")
        val r = UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(8.0)
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        val active = dv >= minV
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = dv / r,
          voltageDropVolts = dv,
          energized = active,
          meterReading =
            if (active) (strings?.get("meter_sound_on") ?: "SOUND ON")
            else (strings?.get("meter_silent") ?: "SILENT"),
        )
      }
      "voltmeter" -> {
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        ComponentRuntimeState(
          componentId = c.id,
          voltageDropVolts = dv,
          meterReading = UnitFormatter.formatSI(dv, "V", 3),
        )
      }
      "ammeter", "current_probe" -> {
        val rShunt = if (c.typeId == "ammeter") UnitFormatter.getDouble(def, c.params, "rShunt") else 0.005
        val n1 = if (c.typeId == "ammeter") net(c.id, "pos") else net(c.id, "p1")
        val n2 = if (c.typeId == "ammeter") net(c.id, "neg") else net(c.id, "p2")
        val dv = vNet(n1, x) - vNet(n2, x)
        val i = dv / max(rShunt, 1e-4)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          meterReading = UnitFormatter.formatSI(i, "A", 3),
        )
      }
      "ohmmeter" -> {
        val testI = UnitFormatter.getDouble(def, c.params, "testCurrent").coerceAtLeast(1e-6)
        val vComp = 12.0
        val rSrc = vComp / testI
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        val iDut = ((vComp - dv) / rSrc).coerceAtLeast(0.0)
        val r = if (iDut <= 1e-9) 1e12 else (dv / iDut).coerceAtLeast(0.0)
        val reading = if (r > 1e7) (strings?.get("meter_open") ?: "OPEN") else UnitFormatter.formatSI(r, "Ω", 2)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iDut,
          voltageDropVolts = dv,
          meterReading = reading,
        )
      }
      "multimeter" -> {
        val mode = UnitFormatter.getString(def, c.params, "mode")
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        val reading =
          when (mode) {
            "Current" -> UnitFormatter.formatSI(dv / 0.005, "A", 3)
            "Resistance" -> {
              val iDut = ((12.0 - dv) / 12000.0).coerceAtLeast(0.0)
              val r = if (iDut <= 1e-9) 1e12 else (dv / iDut).coerceAtLeast(0.0)
              if (r > 1e7) (strings?.get("meter_dmm_ol") ?: "OL (Open)") else UnitFormatter.formatSI(r, "Ω", 2)
            }
            "Continuity" -> {
              val iDut = ((12.0 - dv) / 12000.0).coerceAtLeast(0.0)
              val r = if (iDut <= 1e-9) 1e12 else (dv / iDut).coerceAtLeast(0.0)
              if (r < 25.0) {
                val rFmt = UnitFormatter.formatSI(r, "Ω", 1)
                strings?.format("meter_dmm_beep", rFmt) ?: "BEEP ($rFmt)"
              } else {
                strings?.get("meter_open") ?: "OPEN"
              }
            }
            "Diode" -> {
              when {
                dv < 0.04 && dv >= 0.0 -> strings?.get("meter_dmm_short") ?: "0.00 V (SHORT)"
                dv in 0.04..3.6 -> {
                  val vFmt = String.format(strings?.language?.locale ?: UnitFormatter.activeLocale, "%.3f", dv)
                  strings?.format("meter_dmm_fwd", vFmt) ?: "$vFmt V (FWD)"
                }
                else -> strings?.get("meter_dmm_ol_rev") ?: "OL (Rev/Open)"
              }
            }
            else -> UnitFormatter.formatSI(dv, "V", 3)
          }
        ComponentRuntimeState(
          componentId = c.id,
          voltageDropVolts = dv,
          branchCurrentAmps = if (mode == "Current") dv / 0.005 else 0.0,
          meterReading = reading,
          secondaryReading = mode,
        )
      }
      "wattmeter" -> {
        val i = (vNet(net(c.id, "in_p"), x) - vNet(net(c.id, "out_p"), x)) / 0.005
        val v = vNet(net(c.id, "v_p"), x) - vNet(net(c.id, "v_n"), x)
        val p = v * i
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = v,
          powerWatts = p,
          meterReading = UnitFormatter.formatSI(p, "W", 2),
        )
      }
      "frequency_counter" -> {
        val crossings = state.freqCrossings[c.id]
        val reading =
          if (crossings != null && crossings.size >= 2) {
            val dtAvg = (crossings.last() - crossings.first()) / (crossings.size - 1)
            if (dtAvg > 1e-9) UnitFormatter.formatSI(1.0 / dtAvg, "Hz", 2) else "0 Hz"
          } else {
            "— Hz"
          }
        ComponentRuntimeState(componentId = c.id, meterReading = reading)
      }
      "voltage_probe", "test_point" -> {
        val pin = if (c.typeId == "voltage_probe") "p" else "tp"
        val v = vNet(net(c.id, pin), x)
        ComponentRuntimeState(
          componentId = c.id,
          voltageDropVolts = v,
          meterReading = UnitFormatter.formatSI(v, "V", 2),
        )
      }
      "logic_indicator" -> {
        val th = UnitFormatter.getDouble(def, c.params, "threshold")
        val v = vNet(net(c.id, "in"), x)
        val high = v >= th
        ComponentRuntimeState(
          componentId = c.id,
          voltageDropVolts = v,
          logicHigh = high,
          illumination = if (high) 1f else 0f,
          meterReading = if (high) "1" else "0",
        )
      }
      "logic_switch" -> {
        val on = UnitFormatter.getBool(def, c.params, "state")
        ComponentRuntimeState(
          componentId = c.id,
          logicHigh = on,
          meterReading = if (on) "1" else "0",
        )
      }
      "seven_segment" -> {
        val comV = vNet(net(c.id, "com").coerceAtLeast(0), x)
        val vf = UnitFormatter.getDouble(def, c.params, "vf")
        var mask = 0
        val segIds = listOf("a", "b", "c", "d", "e", "f", "g")
        for ((bit, segId) in segIds.withIndex()) {
          val dv = vNet(net(c.id, segId), x) - comV
          if (dv >= vf - 0.15) {
            mask = mask or (1 shl bit)
          }
        }
        ComponentRuntimeState(componentId = c.id, sevenSegMask = mask)
      }
      "led_array" -> {
        val comV = vNet(net(c.id, "com").coerceAtLeast(0), x)
        val vf = UnitFormatter.getDouble(def, c.params, "vf")
        var mask = 0
        val chIds = listOf("d0", "d1", "d2", "d3")
        for ((bit, chId) in chIds.withIndex()) {
          if (vNet(net(c.id, chId), x) - comV >= vf - 0.15) {
            mask = mask or (1 shl bit)
          }
        }
        ComponentRuntimeState(componentId = c.id, sevenSegMask = mask)
      }
      "adc_ic" -> {
        val nGnd = net(c.id, "gnd").coerceAtLeast(0)
        val vRef = if (net(c.id, "vref") > 0) max(0.5, vNet(net(c.id, "vref"), x)) else UnitFormatter.getDouble(def, c.params, "defaultVref")
        val vIn = vNet(net(c.id, "vin"), x) - vNet(nGnd, x)
        val code = ((vIn / vRef) * 255.0).roundToInt().coerceIn(0, 255)
        ComponentRuntimeState(componentId = c.id, meterReading = "0x${code.toString(16).uppercase().padStart(2, '0')} ($code)")
      }
      "counter_4bit" -> {
        val count = state.counterValues[c.id] ?: 0
        ComponentRuntimeState(componentId = c.id, meterReading = "$count (0b${count.toString(2).padStart(4, '0')})")
      }
      in mcuTypes -> {
        val fw = UnitFormatter.getString(def, c.params, "firmware")
        val fwLabel = strings?.choiceLabel(fw) ?: fw
        val v13 = vNet(net(c.id, "d13"), x)
        ComponentRuntimeState(
          componentId = c.id,
          logicHigh = v13 >= 2.0,
          activeDigitalLabel = fwLabel.substringBefore(" "),
          meterReading = "D13: ${UnitFormatter.formatSI(v13, "V", 1)}",
        )
      }
      "custom_subcircuit_2pin" -> {
        val beh = UnitFormatter.getString(def, c.params, "behavior")
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val i =
          when (beh) {
            "VOLTAGE_SOURCE" -> (-dv - UnitFormatter.getDouble(def, c.params, "voltageVolts")) / 0.1
            "DIODE_DROP" -> {
              val vf = UnitFormatter.getDouble(def, c.params, "forwardDropVolts")
              if (dv > vf) (dv - vf) / 0.5 else 0.0
            }
            else -> dv / UnitFormatter.getDouble(def, c.params, "resistanceOhms").coerceAtLeast(0.1)
          }
        val p = dv * i
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = p,
          operatingRegion = beh,
          meterReading = if (beh == "VOLTAGE_SOURCE") UnitFormatter.formatSI(-dv, "V", 2) else UnitFormatter.formatSI(i, "A", 2),
        )
      }
      "custom_subcircuit_3pin" -> {
        val vIn = vNet(net(c.id, "in"), x)
        val vOut = vNet(net(c.id, "out"), x)
        val rTot = UnitFormatter.getDouble(def, c.params, "resistanceOhms").coerceAtLeast(10.0)
        val ratio = UnitFormatter.getDouble(def, c.params, "dividerRatio").coerceIn(0.05, 0.95)
        val iIn = (vIn - vOut) / (rTot * (1.0 - ratio)).coerceAtLeast(1.0)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iIn,
          voltageDropVolts = vOut,
          powerWatts = abs((vIn - vOut) * iIn),
          operatingRegion = "Custom Ratio ${(ratio * 100).roundToInt()}%",
          meterReading = UnitFormatter.formatSI(vOut, "V", 2),
        )
      }
      "dpst_switch" -> {
        val closed = UnitFormatter.getBool(def, c.params, "closed")
        val g = if (closed) 100.0 else 1e-8
        val dvA = vNet(net(c.id, "a1"), x) - vNet(net(c.id, "a2"), x)
        val dvB = vNet(net(c.id, "b1"), x) - vNet(net(c.id, "b2"), x)
        val iA = dvA * g
        val iB = dvB * g
        val iMax = if (abs(iA) >= abs(iB)) iA else iB
        val dvMax = if (abs(dvA) >= abs(dvB)) dvA else dvB
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iMax,
          voltageDropVolts = dvMax,
          powerWatts = abs(dvA * iA) + abs(dvB * iB),
          energized = closed,
          meterReading = if (closed) "CLOSED (${UnitFormatter.formatSI(iMax, "A")})" else (strings?.get("meter_open") ?: "OPEN"),
        )
      }
      "dpdt_switch" -> {
        val pos = UnitFormatter.getString(def, c.params, "position")
        val dv1 = vNet(net(c.id, "c1"), x) - vNet(net(c.id, if (pos == "A") "a1" else "b1"), x)
        val dv2 = vNet(net(c.id, "c2"), x) - vNet(net(c.id, if (pos == "A") "a2" else "b2"), x)
        val i1 = dv1 * 100.0
        val i2 = dv2 * 100.0
        val iMax = if (abs(i1) >= abs(i2)) i1 else i2
        val dvMax = if (abs(dv1) >= abs(dv2)) dv1 else dv2
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iMax,
          voltageDropVolts = dvMax,
          powerWatts = abs(dv1 * i1) + abs(dv2 * i2),
          meterReading = "POS $pos",
        )
      }
      "pwm_controller" -> {
        val nVcc = net(c.id, "vcc")
        val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
        val vGnd = vNet(nGnd, x)
        val vHighDefault = UnitFormatter.getDouble(def, c.params, "vHigh")
        val vHigh = if (isConn(c.id, "vcc")) max(0.0, vNet(nVcc, x) - vGnd) else vHighDefault
        val freq = UnitFormatter.getDouble(def, c.params, "frequency")
        val duty = UnitFormatter.getDouble(def, c.params, "dutyCycle")
        val phase = ((timeSec * freq) % 1.0 + 1.0) % 1.0
        val vTarget = if (phase < duty / 100.0) vHigh else 0.0
        val vOut = vNet(net(c.id, "out"), x) - vGnd
        val iOut = (vTarget - vOut) / 15.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs(vOut * iOut),
          logicHigh = vOut >= 2.2,
          meterReading = "${duty.roundToInt()}% · ${UnitFormatter.formatSI(vOut, "V", 1)}",
        )
      }
      "hbridge_driver" -> {
        val in1 = vNet(net(c.id, "in1"), x) >= 2.2
        val in2 = vNet(net(c.id, "in2"), x) >= 2.2
        val nVcc = net(c.id, "vcc")
        val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
        val vGnd = vNet(nGnd, x)
        val vm = if (isConn(c.id, "vcc")) max(0.0, vNet(nVcc, x) - vGnd) else UnitFormatter.getDouble(def, c.params, "vmDefault")
        val vDrop = (vm - 1.2).coerceAtLeast(0.0)
        val (vM1, vM2, dir) =
          when {
            in1 && !in2 -> Triple(vDrop, 0.2, "FWD")
            !in1 && in2 -> Triple(0.2, vDrop, "REV")
            in1 && in2 -> Triple(0.0, 0.0, "BRAKE")
            else -> Triple(0.0, 0.0, "COAST")
          }
        val v1 = vNet(net(c.id, "out1"), x) - vGnd
        val v2 = vNet(net(c.id, "out2"), x) - vGnd
        val i1 = (vM1 - v1) / 1.5
        val i2 = (vM2 - v2) / 1.5
        val iLoad = if (abs(i1) >= abs(i2)) i1 else i2
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iLoad,
          voltageDropVolts = v1 - v2,
          powerWatts = abs((vM1 - v1) * i1) + abs((vM2 - v2) * i2),
          energized = in1 xor in2,
          operatingRegion = dir,
          meterReading = "$dir · ${UnitFormatter.formatSI(v1 - v2, "V", 1)}",
        )
      }
      "dac_ic" -> {
        val vRef = UnitFormatter.getDouble(def, c.params, "vRef")
        val nGnd = net(c.id, "gnd").coerceAtLeast(0)
        val vGnd = vNet(nGnd, x)
        val b3 = if (vNet(net(c.id, "d3"), x) >= 2.2) 4 else 0
        val b2 = if (vNet(net(c.id, "d2"), x) >= 2.2) 2 else 0
        val b1 = if (vNet(net(c.id, "d1"), x) >= 2.2) 1 else 0
        val code = b3 + b2 + b1
        val vTarget = vRef * code / 8.0
        val vOut = vNet(net(c.id, "vout"), x) - vGnd
        val iOut = (vTarget - vOut) / 20.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs(vOut * iOut),
          meterReading = "$code/8 · ${UnitFormatter.formatSI(vOut, "V", 2)}",
        )
      }
      "microphone" -> {
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(10.0)
        val i = dv / rOut
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          meterReading = UnitFormatter.formatSI(dv, "V", 2),
        )
      }
      "gate_and", "gate_or", "gate_not", "gate_nand", "gate_nor", "gate_xor", "gate_xnor", "gate_buffer", "gate_tristate" -> {
        val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
        val aHigh = vNet(net(c.id, "a"), x) >= 2.2
        val bHigh = if (c.typeId != "gate_not" && c.typeId != "gate_buffer" && c.typeId != "gate_tristate") vNet(net(c.id, "b"), x) >= 2.2 else false
        val vOut = vNet(net(c.id, "y"), x)
        if (c.typeId == "gate_tristate") {
          val en = vNet(net(c.id, "en"), x) >= 2.2
          val vTarget = if (aHigh) vHigh else 0.0
          val iOut = if (en) (vTarget - vOut) / 25.0 else -vOut * 1e-8
          ComponentRuntimeState(
            componentId = c.id,
            branchCurrentAmps = iOut,
            voltageDropVolts = vOut,
            powerWatts = abs(vOut * iOut),
            logicHigh = en && aHigh,
            operatingRegion = if (en) (if (aHigh) "HIGH" else "LOW") else "Hi-Z",
            meterReading = if (!en) "Hi-Z" else if (aHigh) "1 (${UnitFormatter.formatSI(vOut, "V", 1)})" else "0 (${UnitFormatter.formatSI(vOut, "V", 1)})",
          )
        } else {
          val yHigh =
            when (c.typeId) {
              "gate_and" -> aHigh && bHigh
              "gate_or" -> aHigh || bHigh
              "gate_not" -> !aHigh
              "gate_nand" -> !(aHigh && bHigh)
              "gate_nor" -> !(aHigh || bHigh)
              "gate_xor" -> aHigh xor bHigh
              "gate_xnor" -> !(aHigh xor bHigh)
              "gate_buffer" -> aHigh
              else -> false
            }
          val vTarget = if (yHigh) vHigh else 0.0
          val iOut = (vTarget - vOut) / 25.0
          ComponentRuntimeState(
            componentId = c.id,
            branchCurrentAmps = iOut,
            voltageDropVolts = vOut,
            powerWatts = abs(vOut * iOut),
            logicHigh = yHigh,
            meterReading = if (yHigh) "1 (${UnitFormatter.formatSI(vOut, "V", 1)})" else "0 (${UnitFormatter.formatSI(vOut, "V", 1)})",
          )
        }
      }
      "flipflop_d", "flipflop_jk", "latch_sr" -> {
        val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
        val q =
          if (c.typeId == "latch_sr") {
            val s = vNet(net(c.id, "s"), x) >= 2.2
            val r = vNet(net(c.id, "r"), x) >= 2.2
            when {
              s && !r -> true
              !s && r -> false
              else -> state.latchStates[c.id] ?: false
            }
          } else {
            state.latchStates[c.id] ?: false
          }
        val vQ = vNet(net(c.id, "q"), x)
        val vQn = vNet(net(c.id, "qn"), x)
        val iQ = ((if (q) vHigh else 0.0) - vQ) / 25.0
        val iQn = ((if (!q) vHigh else 0.0) - vQn) / 25.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iQ,
          voltageDropVolts = vQ,
          powerWatts = abs(vQ * iQ) + abs(vQn * iQn),
          logicHigh = q,
          meterReading = if (q) "Q=1" else "Q=0",
        )
      }
      "shift_register" -> {
        val reg = state.counterValues[c.id] ?: 0
        ComponentRuntimeState(
          componentId = c.id,
          logicHigh = (reg and 0xF) != 0,
          meterReading = "0b${reg.toString(2).padStart(4, '0')}",
        )
      }
      "mux_2to1" -> {
        val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
        val aIn = vNet(net(c.id, "a"), x) >= 2.2
        val bIn = vNet(net(c.id, "b"), x) >= 2.2
        val sel = vNet(net(c.id, "sel"), x) >= 2.2
        val out = if (sel) bIn else aIn
        val vY = vNet(net(c.id, "y"), x)
        val iOut = ((if (out) vHigh else 0.0) - vY) / 25.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vY,
          powerWatts = abs(vY * iOut),
          logicHigh = out,
          meterReading = if (out) "Y=1 (S=${if (sel) 1 else 0})" else "Y=0 (S=${if (sel) 1 else 0})",
        )
      }
      "demux_1to2" -> {
        val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
        val dIn = vNet(net(c.id, "d"), x) >= 2.2
        val sel = vNet(net(c.id, "sel"), x) >= 2.2
        val y0 = !sel && dIn
        val y1 = sel && dIn
        val vY0 = vNet(net(c.id, "y0"), x)
        val vY1 = vNet(net(c.id, "y1"), x)
        val i0 = ((if (y0) vHigh else 0.0) - vY0) / 25.0
        val i1 = ((if (y1) vHigh else 0.0) - vY1) / 25.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = if (sel) i1 else i0,
          voltageDropVolts = if (sel) vY1 else vY0,
          powerWatts = abs(vY0 * i0) + abs(vY1 * i1),
          logicHigh = y0 || y1,
          meterReading = "Y${if (sel) 1 else 0}=${if (dIn) 1 else 0}",
        )
      }
      "decoder_2to4" -> {
        val a0 = if (vNet(net(c.id, "a0"), x) >= 2.2) 1 else 0
        val a1 = if (vNet(net(c.id, "a1"), x) >= 2.2) 2 else 0
        val sel = a0 + a1
        ComponentRuntimeState(
          componentId = c.id,
          logicHigh = true,
          meterReading = "Y$sel=1",
        )
      }
      "encoder_4to2" -> {
        val d3 = vNet(net(c.id, "d3"), x) >= 2.2
        val d2 = vNet(net(c.id, "d2"), x) >= 2.2
        val d1 = vNet(net(c.id, "d1"), x) >= 2.2
        val code = when {
          d3 -> 3
          d2 -> 2
          d1 -> 1
          else -> 0
        }
        ComponentRuntimeState(
          componentId = c.id,
          logicHigh = code > 0,
          meterReading = "$code (0b${code.toString(2).padStart(2, '0')})",
        )
      }
      "digital_io_pin" -> {
        val dir = UnitFormatter.getString(def, c.params, "direction")
        val vPin = vNet(net(c.id, "pin"), x)
        val high = if (dir == "Output") UnitFormatter.getBool(def, c.params, "level") else vPin >= 2.0
        val iPin =
          if (dir == "Output") {
            val vh = UnitFormatter.getDouble(def, c.params, "vHigh")
            ((if (high) vh else 0.0) - vPin) / 20.0
          } else {
            vPin * 1e-7
          }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iPin,
          voltageDropVolts = vPin,
          powerWatts = abs(vPin * iPin),
          logicHigh = high,
          operatingRegion = dir,
          meterReading = "$dir: ${if (high) "1" else "0"}",
        )
      }
      "logic_analyzer" -> {
        val b0 = if (vNet(net(c.id, "d0"), x) >= 2.2) 1 else 0
        val b1 = if (vNet(net(c.id, "d1"), x) >= 2.2) 2 else 0
        val b2 = if (vNet(net(c.id, "d2"), x) >= 2.2) 4 else 0
        val b3 = if (vNet(net(c.id, "d3"), x) >= 2.2) 8 else 0
        val word = b0 or b1 or b2 or b3
        ComponentRuntimeState(
          componentId = c.id,
          logicHigh = word != 0,
          meterReading = "0b${word.toString(2).padStart(4, '0')}",
        )
      }
      "crystal" -> {
        val fs = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(1e3)
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val i = state.capCurrents[c.id] ?: (dv * 1e-9)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          operatingRegion = "fs=${UnitFormatter.formatSI(fs, "Hz", 2)}",
          meterReading = UnitFormatter.formatSI(fs, "Hz", 2),
        )
      }
      "tvs_diode" -> {
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val vBr = UnitFormatter.getDouble(def, c.params, "clampVoltage").coerceAtLeast(1.0)
        val bi = UnitFormatter.getBool(def, c.params, "bidirectional")
        val rClamp = UnitFormatter.getDouble(def, c.params, "rClamp").coerceAtLeast(0.05)
        val i =
          when {
            bi && dv >= vBr - 0.1 -> (dv - vBr) / rClamp
            bi && -dv >= vBr - 0.1 -> (dv + vBr) / rClamp
            !bi && dv > 0.4 -> evalDiodeCurrent(dv, 1e-9, 1.5, rClamp, 1.4)
            !bi && -dv >= vBr - 0.1 -> (dv + vBr) / rClamp
            else -> dv * 1e-8
          }
        val clamping = abs(dv) >= vBr - 0.1 || (!bi && dv > 0.5)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          operatingRegion = if (clamping) "Clamping" else "Standby",
          meterReading = if (clamping) "CLAMP ${UnitFormatter.formatSI(abs(dv), "V", 1)}" else UnitFormatter.formatSI(dv, "V", 2),
        )
      }
      "varistor" -> {
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val vv = UnitFormatter.getDouble(def, c.params, "varistorVoltage").coerceAtLeast(1.0)
        val alpha = UnitFormatter.getDouble(def, c.params, "clampExponent").coerceIn(2.0, 40.0)
        val iMag = 0.001 * (abs(dv) / vv).coerceAtMost(2.0).pow(alpha)
        val i = (if (dv >= 0.0) iMag else -iMag) + dv * 1e-8
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          operatingRegion = if (abs(dv) >= vv * 0.9) "Clamping" else "Blocking",
          meterReading = UnitFormatter.formatSI(dv, "V", 2),
        )
      }
      "polyfuse" -> {
        val tripped = c.id in state.blownFuses
        val rCold = UnitFormatter.getDouble(def, c.params, "coldResistance").coerceAtLeast(0.01)
        val rTrip = UnitFormatter.getDouble(def, c.params, "trippedResistance").coerceAtLeast(20.0)
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val i = dv / (if (tripped) rTrip else rCold)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          blown = tripped,
          operatingRegion = if (tripped) "Tripped (High-R)" else "Cold (Conducting)",
          meterReading = if (tripped) "TRIPPED" else UnitFormatter.formatSI(i, "A", 2),
        )
      }
      "varactor_diode" -> {
        val dv = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val c0 = UnitFormatter.getDouble(def, c.params, "capacitanceZero").coerceAtLeast(1e-13)
        val vj = UnitFormatter.getDouble(def, c.params, "junctionPotential").coerceAtLeast(0.2)
        val m = UnitFormatter.getDouble(def, c.params, "gradingCoeff").coerceIn(0.2, 2.5)
        val vr = max(0.0, -dv)
        val cj = c0 / (1.0 + vr / vj).pow(m)
        val i = evalDiodeCurrent(dv, 1e-12, 1.5, 1.0, 1.2) + (state.capCurrents[c.id] ?: 0.0)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          operatingRegion = "Cj=${UnitFormatter.formatSI(cj, "F", 2)}",
          meterReading = UnitFormatter.formatSI(cj, "F", 2),
        )
      }
      "pjfet" -> {
        val vGs = vNet(net(c.id, "g"), x) - vNet(net(c.id, "s"), x)
        val vSd = vNet(net(c.id, "s"), x) - vNet(net(c.id, "d"), x)
        val idss = UnitFormatter.getDouble(def, c.params, "idss").coerceAtLeast(1e-5)
        val vp = UnitFormatter.getDouble(def, c.params, "vp").coerceAtLeast(0.2)
        val (iSd, region) =
          if (vGs >= vp) {
            (vSd * 1e-7) to "Pinch-off"
          } else {
            val ratio = (1.0 - vGs / vp).coerceIn(0.0, 2.0)
            val iSat = idss * ratio * ratio
            (iSat * tanh(vSd / 0.5)) to (if (abs(vSd) >= vp - vGs) "Saturation" else "Ohmic")
          }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iSd,
          voltageDropVolts = vSd,
          powerWatts = abs(vSd * iSd),
          operatingRegion = region,
          meterReading = "$region · ${UnitFormatter.formatSI(iSd, "A", 2)}",
        )
      }
      "darlington_npn", "phototransistor" -> {
        val isPhoto = c.typeId == "phototransistor"
        val vb = vNet(net(c.id, "b"), x)
        val vc = vNet(net(c.id, "c"), x)
        val ve = vNet(net(c.id, "e"), x)
        val betaF = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
        val vbeScale =
          if (c.typeId == "darlington_npn") (UnitFormatter.getDouble(def, c.params, "vbeOn") / 0.675).coerceIn(1.4, 2.8)
          else 1.0
        val nVt = vbeScale * VT
        val vBe = vb - ve
        val vCe = vc - ve
        val isCur = 1e-13
        val iF = isCur * (exp((vBe / nVt).coerceIn(-40.0, 32.0)) - 1.0)
        val iPhoto =
          if (isPhoto) {
            val lux = UnitFormatter.getDouble(def, c.params, "lux").coerceAtLeast(0.0)
            val sens = UnitFormatter.getDouble(def, c.params, "sensitivity").coerceAtLeast(0.0)
            lux * sens * tanh(max(vCe, 0.0) / 0.2)
          } else 0.0
        val iC = (iF + iPhoto + vCe * 1e-6).coerceAtLeast(0.0)
        val region =
          when {
            isPhoto && iPhoto > 1e-5 -> if (vCe < 0.4) "Saturated (Lit)" else "Illuminated"
            vBe < 0.6 * vbeScale -> "Cutoff"
            vCe < 0.8 * vbeScale -> "Saturation"
            else -> "Active"
          }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iC,
          voltageDropVolts = vCe,
          powerWatts = abs(vCe * iC) + abs(vBe * (iF / betaF)),
          operatingRegion = region,
          meterReading = "$region · ${UnitFormatter.formatSI(iC, "A", 2)}",
        )
      }
      "solar_cell" -> {
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        val voc = UnitFormatter.getDouble(def, c.params, "voc").coerceAtLeast(0.4)
        val isc = UnitFormatter.getDouble(def, c.params, "isc").coerceAtLeast(1e-4)
        val irr = UnitFormatter.getDouble(def, c.params, "irradiance").coerceAtLeast(0.0)
        val nId = (voc / 0.65).coerceIn(1.0, 60.0)
        val nVt = nId * VT
        val isCell = (isc / (exp((voc / nVt).coerceAtMost(MAX_EXP_ARG)) - 1.0).coerceAtLeast(1.0)).coerceIn(1e-45, 1e-2)
        val iDiode = evalDiodeCurrent(dv, isCell, nId, 0.25, voc + 0.5)
        val iOut = (isc * irr) - iDiode
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = dv,
          powerWatts = -(dv * iOut),
          operatingRegion = if (irr > 0.05) "Generating" else "Dark",
          meterReading = "${UnitFormatter.formatSI(dv, "V", 2)} · ${UnitFormatter.formatSI(iOut, "A", 2)}",
        )
      }
      "vccs" -> {
        val gm = UnitFormatter.getDouble(def, c.params, "transconductance")
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(10.0)
        val vIn = vNet(net(c.id, "ctrl_p"), x) - vNet(net(c.id, "ctrl_n"), x)
        val vOut = vNet(net(c.id, "out_p"), x) - vNet(net(c.id, "out_n"), x)
        val iOut = gm * vIn - vOut / rOut
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs(vOut * iOut),
          secondaryReading = "Vin=${UnitFormatter.formatSI(vIn, "V", 2)}",
          meterReading = UnitFormatter.formatSI(iOut, "A", 2),
        )
      }
      "vreg_7905" -> {
        val nIn = net(c.id, "vin")
        val nOut = net(c.id, "vout")
        val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
        val vReg = UnitFormatter.getDouble(def, c.params, "vOut")
        val drop = UnitFormatter.getDouble(def, c.params, "dropout")
        val vGnd = vNet(nGnd, x)
        val vInRel = vNet(nIn, x) - vGnd
        val vOutRel = vNet(nOut, x) - vGnd
        val vTarget = if (vInRel < -drop) max(-vReg, vInRel + drop) else min(0.0, vInRel * 0.2)
        val iOut = (vTarget - vOutRel) / 0.2
        val pDiss = abs((vInRel - vOutRel) * iOut)
        val region = if (vInRel <= -(vReg + drop)) "Regulating" else "Dropout"
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOutRel,
          powerWatts = pDiss,
          operatingRegion = region,
          meterReading = UnitFormatter.formatSI(vOutRel, "V", 2),
        )
      }
      "tl431" -> {
        val nA = net(c.id, "anode").coerceAtLeast(0)
        val vKa = vNet(net(c.id, "cathode"), x) - vNet(nA, x)
        val vRefPin = vNet(net(c.id, "ref"), x) - vNet(nA, x)
        val vRef = UnitFormatter.getDouble(def, c.params, "vRef")
        val rClamp = UnitFormatter.getDouble(def, c.params, "rClamp").coerceAtLeast(0.05)
        val gmBase = 2.0 / rClamp
        val eps = 0.005
        val u = ((vRefPin - vRef) / eps).coerceIn(-40.0, 40.0)
        val softPlus = if (u > 20.0) vRefPin - vRef else eps * ln(1.0 + exp(u))
        val iShunt = if (vKa < 0.0) -evalDiodeCurrent(-vKa, 1e-12, 1.5, 0.5, 1.5) else gmBase * softPlus * (vKa / 1.0).coerceIn(0.0, 1.0)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iShunt,
          voltageDropVolts = vKa,
          powerWatts = abs(vKa * iShunt),
          operatingRegion = if (vRefPin >= vRef - 0.02 && vKa > 0.5) "Regulating" else "Cutoff",
          meterReading = UnitFormatter.formatSI(vKa, "V", 2),
        )
      }
      "ina_amp" -> {
        val effGain = resolveInaAmpGain(c, def, components, net, ambientTempC)
        val vPlusRail = if (isConn(c.id, "vcc")) vNet(net(c.id, "vcc"), x) else UnitFormatter.getDouble(def, c.params, "vSatPos")
        val vMinusRail = if (isConn(c.id, "vee")) vNet(net(c.id, "vee"), x) else UnitFormatter.getDouble(def, c.params, "vSatNeg")
        val vRef = if (isConn(c.id, "ref")) vNet(net(c.id, "ref"), x) else 0.0
        val vDiff = vNet(net(c.id, "in_p"), x) - vNet(net(c.id, "in_n"), x)
        val vTarget = (vRef + effGain * vDiff).coerceIn(min(vMinusRail, vPlusRail), max(vMinusRail, vPlusRail))
        val vOut = vNet(net(c.id, "out"), x)
        val iOut = (vTarget - vOut) / 5.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vOut,
          powerWatts = abs((if (iOut >= 0.0) vPlusRail - vOut else vOut - vMinusRail) * iOut),
          operatingRegion = "G=${UnitFormatter.formatNumber(effGain, 1)}×",
          meterReading = UnitFormatter.formatSI(vOut, "V", 2),
        )
      }
      "dip_switch_4" -> {
        var mask = 0
        var maxI = 0.0
        for (ch in 1..4) {
          val closed = UnitFormatter.getBool(def, c.params, "sw$ch")
          if (closed) {
            mask = mask or (1 shl (ch - 1))
            val dv = vNet(net(c.id, "a$ch"), x) - vNet(net(c.id, "b$ch"), x)
            val i = dv * 100.0
            if (abs(i) > abs(maxI)) maxI = i
          }
        }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = maxI,
          energized = mask != 0,
          sevenSegMask = mask,
          meterReading = "0b${mask.toString(2).padStart(4, '0').reversed()}",
        )
      }
      "rotary_switch" -> {
        val pos = UnitFormatter.getString(def, c.params, "position")
        val dv = vNet(net(c.id, "com"), x) - vNet(net(c.id, "p$pos"), x)
        val i = dv * 100.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = i,
          voltageDropVolts = dv,
          powerWatts = abs(dv * i),
          energized = true,
          meterReading = "POS $pos",
        )
      }
      "rgb_led" -> {
        val vK = vNet(net(c.id, "cathode"), x)
        val ratedI = UnitFormatter.getDouble(def, c.params, "ratedCurrent").coerceAtLeast(1e-4)
        fun chCurrent(pinId: String, vfKey: String): Pair<Double, Double> {
          val nA = net(c.id, pinId)
          if (nA < 0) return 0.0 to 0.0
          val dv = vNet(nA, x) - vK
          val vf = UnitFormatter.getDouble(def, c.params, vfKey)
          val nVt = 2.0 * VT
          val isCur = (0.010 / exp((vf / nVt).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
          val i = evalDiodeCurrent(dv, isCur, 2.0, 2.0, vf + 0.5).coerceAtLeast(0.0)
          return i to max(0.0, dv * i)
        }
        val (iR, pR) = chCurrent("r", "vfRed")
        val (iG, pG) = chCurrent("g", "vfGreen")
        val (iB, pB) = chCurrent("b", "vfBlue")
        val rGlow = (iR / ratedI).toFloat().coerceIn(0f, 1f)
        val gGlow = (iG / ratedI).toFloat().coerceIn(0f, 1f)
        val bGlow = (iB / ratedI).toFloat().coerceIn(0f, 1f)
        val iTot = iR + iG + iB
        if (maxOf(iR, iG, iB) > ratedI * 2.5) {
          val iFmt = UnitFormatter.formatSI(maxOf(iR, iG, iB), "A")
          warnings.add(
            SimulationWarning(
              WarningSeverity.WARNING,
              strings?.get("sim_led_over_title") ?: "LED Overcurrent",
              strings?.format("sim_led_over_msg", c.label, iFmt)
                ?: "${c.label} current ($iFmt) exceeds safe rating! Add series resistors.",
              c.id,
            )
          )
        }
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iTot,
          voltageDropVolts = maxOf(vNet(net(c.id, "r"), x) - vK, vNet(net(c.id, "g"), x) - vK, vNet(net(c.id, "b"), x) - vK),
          powerWatts = pR + pG + pB,
          illumination = maxOf(rGlow, gGlow, bGlow),
          redGlow = rGlow,
          greenGlow = gGlow,
          blueGlow = bGlow,
          meterReading = "RGB ${(rGlow * 100).roundToInt()}/${(gGlow * 100).roundToInt()}/${(bGlow * 100).roundToInt()}%",
        )
      }
      "ssr_relay" -> {
        val vTrig = UnitFormatter.getDouble(def, c.params, "triggerVoltage")
        val rOn = UnitFormatter.getDouble(def, c.params, "onResistance").coerceAtLeast(0.01)
        val vCtrl = vNet(net(c.id, "in_p"), x) - vNet(net(c.id, "in_n"), x)
        val on = vCtrl >= vTrig
        val vLoad = vNet(net(c.id, "out1"), x) - vNet(net(c.id, "out2"), x)
        val iLoad = vLoad * (if (on) 1.0 / rOn else 1e-8)
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iLoad,
          voltageDropVolts = vLoad,
          powerWatts = abs(vLoad * iLoad) + abs(vCtrl * vCtrl / 500.0),
          energized = on,
          operatingRegion = if (on) "ON" else "OFF",
          meterReading = if (on) "ON (${UnitFormatter.formatSI(iLoad, "A", 2)})" else "OFF",
        )
      }
      "schmitt_inverter" -> {
        val vHigh = UnitFormatter.getDouble(def, c.params, "vHigh")
        val vtPos = UnitFormatter.getDouble(def, c.params, "vtPos")
        val vtNeg = UnitFormatter.getDouble(def, c.params, "vtNeg").coerceAtMost(vtPos - 0.05)
        val vA = vNet(net(c.id, "a"), x)
        val prevOutHigh = state.latchStates[c.id] ?: (vA < vtPos)
        val outHigh = if (prevOutHigh) vA < vtPos else vA < vtNeg
        val vY = vNet(net(c.id, "y"), x)
        val iOut = ((if (outHigh) vHigh else 0.0) - vY) / 25.0
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iOut,
          voltageDropVolts = vY,
          powerWatts = abs(vY * iOut),
          logicHigh = outHigh,
          operatingRegion = if (outHigh) "HIGH" else "LOW",
          meterReading = if (outHigh) "1 (${UnitFormatter.formatSI(vY, "V", 1)})" else "0 (${UnitFormatter.formatSI(vY, "V", 1)})",
        )
      }
      else -> ComponentRuntimeState(componentId = c.id)
    }
  }

  private fun evaluateFunctionGen(
    def: com.example.model.ComponentDefinition,
    c: PlacedComponent,
    timeSec: Double,
    isTransient: Boolean,
  ): Double {
    val amp = UnitFormatter.getDouble(def, c.params, "amplitude")
    val freq = UnitFormatter.getDouble(def, c.params, "frequency")
    val offset = UnitFormatter.getDouble(def, c.params, "offset")
    val duty = (UnitFormatter.getDouble(def, c.params, "dutyCycle") / 100.0).coerceIn(0.01, 0.99)
    val phaseRad = Math.toRadians(UnitFormatter.getDouble(def, c.params, "phase"))
    val waveform = UnitFormatter.getString(def, c.params, "waveform")
    if (waveform == "DC") return offset + amp
    if (!isTransient) return offset
    val phase = ((timeSec * freq + phaseRad / (2.0 * PI)) % 1.0 + 1.0) % 1.0
    val acVal =
      when (waveform) {
        "Square" -> if (phase < duty) amp else -amp
        "Triangle" -> if (phase < 0.5) (-amp + 4.0 * amp * phase) else (amp - 4.0 * amp * (phase - 0.5))
        "Sawtooth" -> -amp + 2.0 * amp * phase
        "Pulse" -> if (phase < duty) amp else 0.0
        else -> amp * sin(2.0 * PI * freq * timeSec + phaseRad)
      }
    return offset + acVal
  }

  /**
   * Small-signal AC Frequency Sweep using complex admittance matrix Y(jw) = G + jwC + 1/(Rs + jwL).
   */
  fun runAcSweep(
    components: List<PlacedComponent>,
    connectivity: ConnectivityReport,
    dcSolution: DoubleArray?,
    startHz: Double,
    stopHz: Double,
    pointsPerDecade: Int,
    probeNetIdOverride: Int? = null,
    checkActive: () -> Unit = {},
  ): List<AcFrequencyPoint> {
    checkActive()
    val nNets = connectivity.netCount
    if (nNets == 0 || connectivity.groundNetId == null) return emptyList()
    val netOf = connectivity.netByTerminal
    fun net(compId: String, pinId: String): Int = netOf[compId to pinId] ?: -1

    val acSource =
      components.firstOrNull {
        it.typeId in setOf("ac_voltage_source", "function_generator", "ac_current_source")
      } ?: components.firstOrNull {
        it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "pulse_generator", "clock_generator", "power_rail")
      } ?: return emptyList()

    val vSources =
      components.filter {
        it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "ac_voltage_source", "function_generator", "pulse_generator", "clock_generator", "power_rail")
      }
    val txComponents =
      components.filter {
        it.typeId in setOf("transformer", "coupled_inductor")
      }
    val txBranchBase = nNets + vSources.size
    val total = nNets + vSources.size + txComponents.size * 2

    fun dcV(n: Int): Double = if (dcSolution != null && n > 0 && n <= dcSolution.size) dcSolution[n - 1] else 0.0

    // Pick output measurement node
    val probeNode =
      probeNetIdOverride?.takeIf { it in 1..nNets }
        ?: components.firstOrNull { it.typeId == "voltage_probe" }?.let { net(it.id, "p") }?.takeIf { it in 1..nNets }
        ?: components.firstOrNull { it.typeId == "oscilloscope" }?.let { net(it.id, "ch1") }?.takeIf { it in 1..nNets }
        ?: components.firstOrNull { it.typeId == "opamp" }?.let { net(it.id, "out") }?.takeIf { it in 1..nNets && it != connectivity.groundNetId }
        ?: components.firstOrNull { it.typeId == "multimeter" }?.let { net(it.id, "v_ohm") }?.takeIf { it in 1..nNets && it != connectivity.groundNetId }
        ?: nNets
    if (probeNode <= 0 || probeNode > nNets) return emptyList()

    val fMin = startHz.coerceAtLeast(0.1)
    val fMax = stopHz.coerceAtLeast(fMin * 10.0)
    val decades = log10(fMax / fMin)
    val totalPts = (decades * pointsPerDecade).roundToInt().coerceIn(10, 240)
    val results = mutableListOf<AcFrequencyPoint>()

    for (k in 0..totalPts) {
      checkActive()
      val frac = k.toDouble() / totalPts
      val freq = fMin * 10.0.pow(frac * decades)
      val sol =
        solveAcFrequencyPoint(
          components = components,
          connectivity = connectivity,
          dcSolution = dcSolution,
          frequencyHz = freq,
          acSourceId = acSource.id,
          excitation = Complex.ONE,
        ) ?: continue
      val vOut = sol[probeNode - 1]
      val mag = vOut.mag().coerceAtLeast(1e-9)
      val db = 20.0 * log10(mag)
      results.add(
        AcFrequencyPoint(
          frequencyHz = freq,
          magnitudeDb = db,
          phaseDeg = vOut.phaseDeg(),
          vOutMag = mag,
        )
      )
    }

    return results
  }

  /**
   * Assembles and solves the complex small-signal AC MNA system Y(jω)·x = rhs at [frequencyHz].
   * Returns the full complex solution vector `[v_1..v_nNets, i_vsource_0..]` or null if singular.
   */
  fun solveAcFrequencyPoint(
    components: List<PlacedComponent>,
    connectivity: ConnectivityReport,
    dcSolution: DoubleArray?,
    frequencyHz: Double,
    acSourceId: String? = null,
    excitation: Complex = Complex.ONE,
  ): Array<Complex>? {
    val nNets = connectivity.netCount
    if (nNets == 0 || connectivity.groundNetId == null) return null
    val netOf = connectivity.netByTerminal
    fun net(compId: String, pinId: String): Int = netOf[compId to pinId] ?: -1

    val acSource =
      acSourceId?.let { id -> components.firstOrNull { it.id == id } }
        ?: components.firstOrNull {
          it.typeId in setOf("ac_voltage_source", "function_generator", "ac_current_source")
        }
        ?: components.firstOrNull {
          it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "pulse_generator", "clock_generator", "power_rail")
        }
        ?: return null

    val vSources =
      components.filter {
        it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "ac_voltage_source", "function_generator", "pulse_generator", "clock_generator", "power_rail")
      }
    val txComponents =
      components.filter {
        it.typeId in setOf("transformer", "coupled_inductor")
      }
    val txCtComponents = components.filter { it.typeId == "transformer_ct" }
    val vcvsComponents = components.filter { it.typeId == "vcvs" }
    val ccvsComponents = components.filter { it.typeId == "ccvs" }
    val cccsComponents = components.filter { it.typeId == "cccs" }
    val txBranchBase = nNets + vSources.size
    val txCtBranchBase = txBranchBase + txComponents.size * 2
    val vcvsBranchBase = txCtBranchBase + txCtComponents.size * 3
    val ccvsBranchBase = vcvsBranchBase + vcvsComponents.size
    val cccsBranchBase = ccvsBranchBase + ccvsComponents.size * 2
    val total = cccsBranchBase + cccsComponents.size

    fun dcV(n: Int): Double = if (dcSolution != null && n > 0 && n <= dcSolution.size) dcSolution[n - 1] else 0.0

    val omega = 2.0 * PI * frequencyHz.coerceAtLeast(1e-3)
    val y = Array(total) { Array(total) { Complex.ZERO } }
    val rhs = Array(total) { Complex.ZERO }

    for (i in 0 until nNets) {
      y[i][i] = Complex(G_MIN, 0.0)
    }

      fun stampY(n1: Int, n2: Int, admittance: Complex) {
        if (n1 > 0) y[n1 - 1][n1 - 1] = y[n1 - 1][n1 - 1] + admittance
        if (n2 > 0) y[n2 - 1][n2 - 1] = y[n2 - 1][n2 - 1] + admittance
        if (n1 > 0 && n2 > 0) {
          y[n1 - 1][n2 - 1] = y[n1 - 1][n2 - 1] - admittance
          y[n2 - 1][n1 - 1] = y[n2 - 1][n1 - 1] - admittance
        }
      }

      for ((idx, vs) in vSources.withIndex()) {
        val bIdx = nNets + idx
        val (pPin, nPin) = sourcePinPair(vs.typeId)
        val nP = net(vs.id, pPin)
        val nN = if (nPin != null) net(vs.id, nPin) else 0
        if (nP > 0) {
          y[nP - 1][bIdx] = y[nP - 1][bIdx] + Complex.ONE
          y[bIdx][nP - 1] = y[bIdx][nP - 1] + Complex.ONE
        }
        if (nN > 0) {
          y[nN - 1][bIdx] = y[nN - 1][bIdx] - Complex.ONE
          y[bIdx][nN - 1] = y[bIdx][nN - 1] - Complex.ONE
        }
        y[bIdx][bIdx] = Complex(-0.001, 0.0)
        if (vs.id == acSource.id) {
          rhs[bIdx] = excitation
        }
      }

      for ((idx, tx) in txComponents.withIndex()) {
        val def = ComponentCatalog.find(tx.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, tx.params, "ratio").coerceAtLeast(0.05)
        val rw = UnitFormatter.getDouble(def, tx.params, "windingR").coerceAtLeast(0.05)
        val lm = if (tx.typeId == "coupled_inductor") 0.05 else 0.5
        val zMag = Complex(1e-3, omega * lm)
        val bP = txBranchBase + idx * 2
        val bS = bP + 1
        val p1 = net(tx.id, "p1")
        val p2 = net(tx.id, "p2")
        val s1 = net(tx.id, "s1")
        val s2 = net(tx.id, "s2")
        if (p1 > 0) {
          y[p1 - 1][bP] = y[p1 - 1][bP] + Complex.ONE
          y[bP][p1 - 1] = y[bP][p1 - 1] + Complex.ONE
        }
        if (p2 > 0) {
          y[p2 - 1][bP] = y[p2 - 1][bP] - Complex.ONE
          y[bP][p2 - 1] = y[bP][p2 - 1] - Complex.ONE
        }
        if (s1 > 0) {
          y[s1 - 1][bS] = y[s1 - 1][bS] + Complex.ONE
          y[bP][s1 - 1] = y[bP][s1 - 1] - Complex(ratio, 0.0)
          y[bS][s1 - 1] = y[bS][s1 - 1] + Complex(ratio, 0.0)
        }
        if (s2 > 0) {
          y[s2 - 1][bS] = y[s2 - 1][bS] - Complex.ONE
          y[bP][s2 - 1] = y[bP][s2 - 1] + Complex(ratio, 0.0)
          y[bS][s2 - 1] = y[bS][s2 - 1] - Complex(ratio, 0.0)
        }
        y[bP][bP] = y[bP][bP] - Complex(rw, 0.0)
        y[bS][bP] = y[bS][bP] - zMag
        y[bS][bS] = y[bS][bS] - (zMag * (1.0 / ratio))
        if (s2 > 0) y[s2 - 1][s2 - 1] = y[s2 - 1][s2 - 1] + Complex(1e-6, 0.0)
        stampY(p1, p2, Complex(1e-5, 0.0))
      }

      for ((idx, tx) in txCtComponents.withIndex()) {
        val def = ComponentCatalog.find(tx.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, tx.params, "ratio").coerceAtLeast(0.05)
        val halfRatio = ratio * 2.0
        val rw = UnitFormatter.getDouble(def, tx.params, "windingR").coerceAtLeast(0.05)
        val rwSec = rw * 0.5
        val lm = UnitFormatter.getDouble(def, tx.params, "magnetizingL").coerceAtLeast(0.01)
        val zMag = Complex(1e-3, omega * lm)
        val bP = txCtBranchBase + idx * 3
        val bS1 = bP + 1
        val bS2 = bP + 2
        val p1 = net(tx.id, "p1")
        val p2 = net(tx.id, "p2")
        val s1 = net(tx.id, "s1")
        val ct = net(tx.id, "ct")
        val s2 = net(tx.id, "s2")
        if (p1 > 0) {
          y[p1 - 1][bP] = y[p1 - 1][bP] + Complex.ONE
          y[bP][p1 - 1] = y[bP][p1 - 1] + Complex.ONE
        }
        if (p2 > 0) {
          y[p2 - 1][bP] = y[p2 - 1][bP] - Complex.ONE
          y[bP][p2 - 1] = y[bP][p2 - 1] - Complex.ONE
        }
        if (s1 > 0) {
          y[s1 - 1][bS1] = y[s1 - 1][bS1] + Complex.ONE
          y[bP][s1 - 1] = y[bP][s1 - 1] - Complex(halfRatio, 0.0)
          y[bS1][s1 - 1] = y[bS1][s1 - 1] + Complex.ONE
          y[bS2][s1 - 1] = y[bS2][s1 - 1] + Complex(halfRatio, 0.0)
        }
        if (ct > 0) {
          y[ct - 1][bS1] = y[ct - 1][bS1] - Complex.ONE
          y[ct - 1][bS2] = y[ct - 1][bS2] + Complex.ONE
          y[bP][ct - 1] = y[bP][ct - 1] + Complex(halfRatio, 0.0)
          y[bS1][ct - 1] = y[bS1][ct - 1] - Complex(2.0, 0.0)
          y[bS2][ct - 1] = y[bS2][ct - 1] - Complex(halfRatio, 0.0)
          y[ct - 1][ct - 1] = y[ct - 1][ct - 1] + Complex(1e-6, 0.0)
        }
        if (s2 > 0) {
          y[s2 - 1][bS2] = y[s2 - 1][bS2] - Complex.ONE
          y[bS1][s2 - 1] = y[bS1][s2 - 1] + Complex.ONE
        }
        y[bP][bP] = y[bP][bP] - Complex(rw, 0.0)
        y[bP][bS1] = y[bP][bS1] + Complex(halfRatio * rwSec, 0.0)
        y[bS1][bS1] = y[bS1][bS1] - Complex(rwSec, 0.0)
        y[bS1][bS2] = y[bS1][bS2] + Complex(rwSec, 0.0)
        y[bS2][bP] = y[bS2][bP] - zMag
        y[bS2][bS1] = y[bS2][bS1] - (zMag * (1.0 / halfRatio)) - Complex(halfRatio * rwSec, 0.0)
        y[bS2][bS2] = y[bS2][bS2] - (zMag * (1.0 / halfRatio))
        stampY(p1, p2, Complex(1e-5, 0.0))
      }

      for ((idx, c) in vcvsComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val gain = UnitFormatter.getDouble(def, c.params, "gain")
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1e-4)
        val bIdx = vcvsBranchBase + idx
        val cP = net(c.id, "ctrl_p")
        val cN = net(c.id, "ctrl_n")
        val oP = net(c.id, "out_p")
        val oN = net(c.id, "out_n")
        stampY(cP, cN, Complex(1e-9, 0.0))
        if (oP > 0) {
          y[oP - 1][bIdx] = y[oP - 1][bIdx] + Complex.ONE
          y[bIdx][oP - 1] = y[bIdx][oP - 1] + Complex.ONE
        }
        if (oN > 0) {
          y[oN - 1][bIdx] = y[oN - 1][bIdx] - Complex.ONE
          y[bIdx][oN - 1] = y[bIdx][oN - 1] - Complex.ONE
          y[oN - 1][oN - 1] = y[oN - 1][oN - 1] + Complex(1e-9, 0.0)
        }
        if (cP > 0) y[bIdx][cP - 1] = y[bIdx][cP - 1] - Complex(gain, 0.0)
        if (cN > 0) y[bIdx][cN - 1] = y[bIdx][cN - 1] + Complex(gain, 0.0)
        y[bIdx][bIdx] = y[bIdx][bIdx] - Complex(rOut, 0.0)
      }

      for ((idx, c) in ccvsComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val rm = UnitFormatter.getDouble(def, c.params, "transresistance")
        val rSense = UnitFormatter.getDouble(def, c.params, "rSense").coerceAtLeast(1e-4)
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1e-4)
        val bSense = ccvsBranchBase + idx * 2
        val bOut = bSense + 1
        val cP = net(c.id, "ctrl_p")
        val cN = net(c.id, "ctrl_n")
        val oP = net(c.id, "out_p")
        val oN = net(c.id, "out_n")
        if (cP > 0) {
          y[cP - 1][bSense] = y[cP - 1][bSense] + Complex.ONE
          y[bSense][cP - 1] = y[bSense][cP - 1] + Complex.ONE
        }
        if (cN > 0) {
          y[cN - 1][bSense] = y[cN - 1][bSense] - Complex.ONE
          y[bSense][cN - 1] = y[bSense][cN - 1] - Complex.ONE
        }
        y[bSense][bSense] = y[bSense][bSense] - Complex(rSense, 0.0)
        if (oP > 0) {
          y[oP - 1][bOut] = y[oP - 1][bOut] + Complex.ONE
          y[bOut][oP - 1] = y[bOut][oP - 1] + Complex.ONE
        }
        if (oN > 0) {
          y[oN - 1][bOut] = y[oN - 1][bOut] - Complex.ONE
          y[bOut][oN - 1] = y[bOut][oN - 1] - Complex.ONE
          y[oN - 1][oN - 1] = y[oN - 1][oN - 1] + Complex(1e-9, 0.0)
        }
        y[bOut][bOut] = y[bOut][bOut] - Complex(rOut, 0.0)
        y[bOut][bSense] = y[bOut][bSense] - Complex(rm, 0.0)
      }

      for ((idx, c) in cccsComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val gain = UnitFormatter.getDouble(def, c.params, "gain")
        val rSense = UnitFormatter.getDouble(def, c.params, "rSense").coerceAtLeast(1e-4)
        val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(10.0)
        val bSense = cccsBranchBase + idx
        val cP = net(c.id, "ctrl_p")
        val cN = net(c.id, "ctrl_n")
        val oP = net(c.id, "out_p")
        val oN = net(c.id, "out_n")
        if (cP > 0) {
          y[cP - 1][bSense] = y[cP - 1][bSense] + Complex.ONE
          y[bSense][cP - 1] = y[bSense][cP - 1] + Complex.ONE
        }
        if (cN > 0) {
          y[cN - 1][bSense] = y[cN - 1][bSense] - Complex.ONE
          y[bSense][cN - 1] = y[bSense][cN - 1] - Complex.ONE
        }
        y[bSense][bSense] = y[bSense][bSense] - Complex(rSense, 0.0)
        if (oP > 0) y[oP - 1][bSense] = y[oP - 1][bSense] - Complex(gain, 0.0)
        if (oN > 0) {
          y[oN - 1][bSense] = y[oN - 1][bSense] + Complex(gain, 0.0)
          y[oN - 1][oN - 1] = y[oN - 1][oN - 1] + Complex(1e-9, 0.0)
        }
        stampY(oP, oN, Complex(1.0 / rOut, 0.0))
      }

      if (acSource.typeId == "ac_current_source") {
        val nOut = net(acSource.id, "out")
        val nIn = net(acSource.id, "in")
        if (nOut > 0) rhs[nOut - 1] = rhs[nOut - 1] + excitation
        if (nIn > 0) rhs[nIn - 1] = rhs[nIn - 1] - excitation
      }

      for (c in components) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        when (c.typeId) {
          "resistor", "lamp", "variable_resistor", "thermistor_ntc", "thermistor_ptc", "ldr" -> {
            val r = computeEffectiveResistanceOhms(c.typeId, def, c.params, ambientTempC = 25.0)
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(1.0 / r, 0.0))
          }
          "potentiometer", "trimmer" -> {
            val rTot = UnitFormatter.getDouble(def, c.params, "resistance")
            val pos = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 0.99)
            val taper = if (c.typeId == "potentiometer") UnitFormatter.getString(def, c.params, "taper") else "Linear"
            val eff = if (taper == "Logarithmic") (10.0.pow(pos) - 1.0) / 9.0 else pos
            val rA = max(rTot * eff, 0.5)
            val rB = max(rTot * (1.0 - eff), 0.5)
            stampY(net(c.id, "p1"), net(c.id, "wiper"), Complex(1.0 / rA, 0.0))
            stampY(net(c.id, "wiper"), net(c.id, "p2"), Complex(1.0 / rB, 0.0))
          }
          "fuse", "circuit_breaker" -> {
            val blown = UnitFormatter.getBool(def, c.params, "blown")
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(1.0 / (if (blown) 1e8 else 0.05), 0.0))
          }
          "spst_switch", "push_button", "toggle_switch" -> {
            val closed = UnitFormatter.getBool(def, c.params, "closed")
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(if (closed) 100.0 else 1e-8, 0.0))
          }
          "spdt_switch" -> {
            val pos = UnitFormatter.getString(def, c.params, "position")
            stampY(net(c.id, "com"), net(c.id, "a"), Complex(if (pos == "A") 100.0 else 1e-8, 0.0))
            stampY(net(c.id, "com"), net(c.id, "b"), Complex(if (pos == "B") 100.0 else 1e-8, 0.0))
          }
          "dpst_switch" -> {
            val closed = UnitFormatter.getBool(def, c.params, "closed")
            val g = if (closed) 100.0 else 1e-8
            stampY(net(c.id, "a1"), net(c.id, "a2"), Complex(g, 0.0))
            stampY(net(c.id, "b1"), net(c.id, "b2"), Complex(g, 0.0))
          }
          "dpdt_switch" -> {
            val pos = UnitFormatter.getString(def, c.params, "position")
            val gA = if (pos == "A") 100.0 else 1e-8
            val gB = if (pos == "B") 100.0 else 1e-8
            stampY(net(c.id, "c1"), net(c.id, "a1"), Complex(gA, 0.0))
            stampY(net(c.id, "c1"), net(c.id, "b1"), Complex(gB, 0.0))
            stampY(net(c.id, "c2"), net(c.id, "a2"), Complex(gA, 0.0))
            stampY(net(c.id, "c2"), net(c.id, "b2"), Complex(gB, 0.0))
          }
          "relay_spdt" -> {
            val coilR = UnitFormatter.getDouble(def, c.params, "coilR").coerceAtLeast(10.0)
            val pullIn = UnitFormatter.getDouble(def, c.params, "pullInV")
            val nc1 = net(c.id, "coil1")
            val nc2 = net(c.id, "coil2")
            stampY(nc1, nc2, Complex(1.0 / coilR, 0.0))
            val energized = abs(dcV(nc1) - dcV(nc2)) >= pullIn
            val com = net(c.id, "com")
            stampY(com, net(c.id, "no"), Complex(if (energized) 50.0 else 1e-8, 0.0))
            stampY(com, net(c.id, "nc"), Complex(if (!energized) 50.0 else 1e-8, 0.0))
          }
          in capTypes -> {
            val cap = UnitFormatter.getDouble(def, c.params, "capacitance")
            val esr = if (def.params.any { it.key == "esr" }) UnitFormatter.getDouble(def, c.params, "esr") else 0.01
            val zCap = Complex(esr, -1.0 / max(omega * cap, 1e-18))
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex.ONE / zCap)
          }
          in indTypes -> {
            val ind = UnitFormatter.getDouble(def, c.params, "inductance")
            val rs = UnitFormatter.getDouble(def, c.params, "seriesResistance").coerceAtLeast(0.01)
            val zInd = Complex(rs, omega * ind)
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex.ONE / zInd)
          }
          "crystal" -> {
            val fs = UnitFormatter.getDouble(def, c.params, "frequency").coerceAtLeast(1e3)
            val rs = UnitFormatter.getDouble(def, c.params, "esr").coerceAtLeast(1.0)
            val cm = UnitFormatter.getDouble(def, c.params, "motionalC").coerceAtLeast(1e-16)
            val cp = UnitFormatter.getDouble(def, c.params, "shuntC").coerceAtLeast(1e-13)
            val lm = 1.0 / ((2.0 * PI * fs).let { it * it } * cm)
            val zMotional = Complex(rs, omega * lm - 1.0 / max(omega * cm, 1e-18))
            val yTotal = (Complex.ONE / zMotional) + Complex(1e-9, omega * cp)
            stampY(net(c.id, "p1"), net(c.id, "p2"), yTotal)
          }
          "polyfuse" -> {
            val rCold = UnitFormatter.getDouble(def, c.params, "coldResistance").coerceAtLeast(0.01)
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(1.0 / rCold, 0.0))
          }
          "tvs_diode", "varistor" -> {
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            val dv = dcV(n1) - dcV(n2)
            val gClamp =
              if (c.typeId == "tvs_diode") {
                val vBr = UnitFormatter.getDouble(def, c.params, "clampVoltage").coerceAtLeast(1.0)
                val bi = UnitFormatter.getBool(def, c.params, "bidirectional")
                val rClamp = UnitFormatter.getDouble(def, c.params, "rClamp").coerceAtLeast(0.05)
                if ((bi && abs(dv) >= vBr - 0.1) || (!bi && (dv > 0.5 || -dv >= vBr - 0.1))) 1.0 / rClamp else 1e-8
              } else {
                val vv = UnitFormatter.getDouble(def, c.params, "varistorVoltage").coerceAtLeast(1.0)
                val alpha = UnitFormatter.getDouble(def, c.params, "clampExponent").coerceIn(2.0, 40.0)
                val u = (abs(dv) / vv).coerceAtMost(2.0)
                ((alpha * 0.001 / vv) * u.pow(alpha - 1.0)).coerceIn(1e-8, 5.0)
              }
            stampY(n1, n2, Complex(gClamp, 0.0))
          }
          "vccs" -> {
            val cP = net(c.id, "ctrl_p")
            val cN = net(c.id, "ctrl_n")
            val oP = net(c.id, "out_p")
            val oN = net(c.id, "out_n")
            val gm = UnitFormatter.getDouble(def, c.params, "transconductance")
            val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(10.0)
            stampY(cP, cN, Complex(1e-9, 0.0))
            stampY(oP, oN, Complex(1.0 / rOut, 0.0))
            if (oN > 0) y[oN - 1][oN - 1] = y[oN - 1][oN - 1] + Complex(1e-9, 0.0)
            if (oP > 0 && cP > 0) y[oP - 1][cP - 1] = y[oP - 1][cP - 1] - Complex(gm, 0.0)
            if (oP > 0 && cN > 0) y[oP - 1][cN - 1] = y[oP - 1][cN - 1] + Complex(gm, 0.0)
            if (oN > 0 && cP > 0) y[oN - 1][cP - 1] = y[oN - 1][cP - 1] + Complex(gm, 0.0)
            if (oN > 0 && cN > 0) y[oN - 1][cN - 1] = y[oN - 1][cN - 1] - Complex(gm, 0.0)
          }
          "dip_switch_4" -> {
            for (ch in 1..4) {
              val closed = UnitFormatter.getBool(def, c.params, "sw$ch")
              stampY(net(c.id, "a$ch"), net(c.id, "b$ch"), Complex(if (closed) 100.0 else 1e-8, 0.0))
            }
          }
          "rotary_switch" -> {
            val pos = UnitFormatter.getString(def, c.params, "position")
            val com = net(c.id, "com")
            for (ch in 1..4) {
              stampY(com, net(c.id, "p$ch"), Complex(if (pos == ch.toString()) 100.0 else 1e-8, 0.0))
            }
          }
          "ssr_relay" -> {
            val vTrig = UnitFormatter.getDouble(def, c.params, "triggerVoltage")
            val rOn = UnitFormatter.getDouble(def, c.params, "onResistance").coerceAtLeast(0.01)
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            stampY(np, nn, Complex(1.0 / 500.0, 0.0))
            val on = (dcV(np) - dcV(nn)) >= vTrig
            stampY(net(c.id, "out1"), net(c.id, "out2"), Complex(if (on) 1.0 / rOn else 1e-8, 0.0))
          }
          "speaker" -> {
            val r = UnitFormatter.getDouble(def, c.params, "impedance").coerceAtLeast(2.0)
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(1.0 / r, 0.0))
          }
          "buzzer" -> {
            val r = UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(8.0)
            stampY(net(c.id, "pos"), net(c.id, "neg"), Complex(1.0 / r, 0.0))
          }
          "varactor_diode" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val vD = dcV(na) - dcV(nk)
            val c0 = UnitFormatter.getDouble(def, c.params, "capacitanceZero").coerceAtLeast(1e-13)
            val vj = UnitFormatter.getDouble(def, c.params, "junctionPotential").coerceAtLeast(0.2)
            val m = UnitFormatter.getDouble(def, c.params, "gradingCoeff").coerceIn(0.2, 2.5)
            val vr = max(0.0, -vD)
            val cj = c0 / (1.0 + vr / vj).pow(m)
            val nVt = 1.5 * VT
            val gD = min(1.0, (1e-12 / nVt) * exp((vD / nVt).coerceIn(-40.0, MAX_EXP_ARG)) + 1e-9)
            stampY(na, nk, Complex(gD, omega * cj))
          }
          "rgb_led" -> {
            val nk = net(c.id, "cathode")
            for ((pinId, vfKey) in listOf("r" to "vfRed", "g" to "vfGreen", "b" to "vfBlue")) {
              val na = net(c.id, pinId)
              if (na < 0) continue
              val vD = dcV(na) - dcV(nk)
              val vf = UnitFormatter.getDouble(def, c.params, vfKey)
              val isCur = (0.010 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
              val nVt = 2.0 * VT
              val gD = min(0.5, (isCur / nVt) * exp((vD / nVt).coerceIn(-40.0, MAX_EXP_ARG)) + 1e-9)
              stampY(na, nk, Complex(gD, 0.0))
            }
          }
          "diode", "rectifier_diode", "schottky_diode", "zener_diode", "led" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val vD = dcV(na) - dcV(nk)
            val (isCur, nId, rSeries) =
              when (c.typeId) {
                "led" -> {
                  val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage")
                  Triple((0.010 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4), 2.0, 2.0)
                }
                "zener_diode" -> Triple(resolveZenerFwdIs(c, def), 1.7, 0.8)
                else -> {
                  val nId = UnitFormatter.getDouble(def, c.params, "ideality")
                  Triple(resolveDiodeIs(c, def, nId), nId, 0.5)
                }
              }
            val nVt = nId * VT
            val maxG = 1.0 / max(rSeries, 0.05)
            var gD = min(maxG, (isCur / nVt) * exp((vD / nVt).coerceIn(-40.0, MAX_EXP_ARG)) + 1e-9)
            if (c.typeId == "zener_diode") {
              val vz = UnitFormatter.getDouble(def, c.params, "zenerVoltage")
              val rz = UnitFormatter.getDouble(def, c.params, "zenerResistance").coerceAtLeast(0.5)
              if (-vD > vz - 0.1) gD += 1.0 / rz
            }
            stampY(na, nk, Complex(gD, 0.0))
          }
          "opamp" -> {
            val gain = UnitFormatter.getDouble(def, c.params, "gain").coerceAtMost(100000.0)
            val rOut = UnitFormatter.getDouble(def, c.params, "rOut").coerceAtLeast(1.0)
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            val nOut = net(c.id, "out")
            val gOut = 1.0 / rOut
            val gm = gain * gOut
            stampY(nOut, 0, Complex(gOut, 0.0))
            if (nOut > 0 && np > 0) y[nOut - 1][np - 1] = y[nOut - 1][np - 1] - Complex(gm, 0.0)
            if (nOut > 0 && nn > 0) y[nOut - 1][nn - 1] = y[nOut - 1][nn - 1] + Complex(gm, 0.0)
          }
          "ina_amp" -> {
            val effGain = resolveInaAmpGain(c, def, components, ::net, 25.0)
            val np = net(c.id, "in_p")
            val nn = net(c.id, "in_n")
            val nRef = net(c.id, "ref")
            val nOut = net(c.id, "out")
            val gOut = 1.0 / 5.0
            val gm = effGain * gOut
            stampY(np, nn, Complex(1e-9, 0.0))
            stampY(net(c.id, "rg1"), net(c.id, "rg2"), Complex(1e-9, 0.0))
            stampY(nOut, 0, Complex(gOut, 0.0))
            if (nOut > 0 && np > 0) y[nOut - 1][np - 1] = y[nOut - 1][np - 1] - Complex(gm, 0.0)
            if (nOut > 0 && nn > 0) y[nOut - 1][nn - 1] = y[nOut - 1][nn - 1] + Complex(gm, 0.0)
            if (nOut > 0 && nRef > 0) y[nOut - 1][nRef - 1] = y[nOut - 1][nRef - 1] - Complex(gOut, 0.0)
          }
          "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor" -> {
            val isNpn = c.typeId != "pnp_bjt"
            val nb = net(c.id, "b")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val beta = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
            val vbeScale =
              if (c.typeId == "darlington_npn") (UnitFormatter.getDouble(def, c.params, "vbeOn") / 0.675).coerceIn(1.4, 2.8)
              else 1.0
            val nVt = vbeScale * VT
            val isCur =
              if (c.typeId == "npn_bjt" || c.typeId == "pnp_bjt") resolveBjtIs(c, def)
              else 1e-13
            val vJ =
              if (dcSolution != null) {
                val raw = if (isNpn) dcV(nb) - dcV(ne) else dcV(ne) - dcV(nb)
                raw.coerceIn(-2.0, 0.85 * vbeScale)
              } else 0.68 * vbeScale
            val ic = (isCur * (exp((vJ / nVt).coerceAtMost(28.0)) - 1.0)).coerceIn(1e-5, 0.2)
            val gm = ic / nVt
            val gPi = gm / beta
            stampY(nb, ne, Complex(gPi, 0.0))
            stampY(nc, ne, Complex(1e-5, 0.0))
            if (nc > 0 && nb > 0) y[nc - 1][nb - 1] = y[nc - 1][nb - 1] + Complex(gm, 0.0)
            if (nc > 0 && ne > 0) y[nc - 1][ne - 1] = y[nc - 1][ne - 1] - Complex(gm, 0.0)
            if (ne > 0 && nb > 0) y[ne - 1][nb - 1] = y[ne - 1][nb - 1] - Complex(gm, 0.0)
            if (ne > 0 && ne > 0) y[ne - 1][ne - 1] = y[ne - 1][ne - 1] + Complex(gm, 0.0)
          }
          "pjfet" -> {
            val ng = net(c.id, "g")
            val nd = net(c.id, "d")
            val ns = net(c.id, "s")
            val idss = UnitFormatter.getDouble(def, c.params, "idss").coerceAtLeast(1e-5)
            val vp = UnitFormatter.getDouble(def, c.params, "vp").coerceAtLeast(0.2)
            val vGs = dcV(ng) - dcV(ns)
            if (vGs >= vp) {
              stampY(ns, nd, Complex(1e-7, 0.0))
            } else {
              val ratio = (1.0 - vGs / vp).coerceIn(0.0, 2.0)
              val gm = (2.0 * idss / vp) * ratio
              stampY(ns, nd, Complex(1e-4, 0.0))
              if (nd > 0 && ng > 0) y[nd - 1][ng - 1] = y[nd - 1][ng - 1] + Complex(gm, 0.0)
              if (nd > 0 && ns > 0) y[nd - 1][ns - 1] = y[nd - 1][ns - 1] - Complex(gm, 0.0)
              if (ns > 0 && ng > 0) y[ns - 1][ng - 1] = y[ns - 1][ng - 1] - Complex(gm, 0.0)
              if (ns > 0 && ns > 0) y[ns - 1][ns - 1] = y[ns - 1][ns - 1] + Complex(gm, 0.0)
            }
          }
          "nmos", "pmos", "igbt" -> {
            val isP = c.typeId == "pmos"
            val isIgbt = c.typeId == "igbt"
            val ng = net(c.id, "g")
            val nd = net(c.id, if (isIgbt) "c" else "d")
            val ns = net(c.id, if (isIgbt) "e" else "s")
            val vth = UnitFormatter.getDouble(def, c.params, "vth")
            val kp = if (isIgbt) 0.8 else UnitFormatter.getDouble(def, c.params, "kp")
            val vceKnee =
              if (isIgbt) (UnitFormatter.getDouble(def, c.params, "vceSat") * 0.5).coerceIn(0.0, 2.5)
              else 0.0
            val rdsMin =
              if (!isIgbt) UnitFormatter.getDouble(def, c.params, "rdsOn")
              else max(0.2, vceKnee * 0.3)
            val vCtrl = if (isP) dcV(ns) - dcV(ng) else dcV(ng) - dcV(ns)
            val vChan = if (isP) dcV(ns) - dcV(nd) else dcV(nd) - dcV(ns)
            val vChanEff = if (!isP && vChan >= 0.0) max(0.0, vChan - vceKnee) else vChan
            if (vCtrl <= vth) {
              stampY(nd, ns, Complex(1e-7, 0.0))
            } else if (isIgbt && vChan >= 0.0 && vChan < vceKnee) {
              stampY(nd, ns, Complex(1e-3, 0.0))
            } else {
              val vOv = vCtrl - vth
              val gm = if (vChanEff >= vOv) kp * vOv else kp * max(vChanEff, 0.0)
              val gds = if (vChanEff >= vOv) 1e-4 else max(kp * (vOv - max(vChanEff, 0.0)), 1e-5).coerceAtMost(1.0 / rdsMin)
              stampY(nd, ns, Complex(gds, 0.0))
              if (nd > 0 && ng > 0) y[nd - 1][ng - 1] = y[nd - 1][ng - 1] + Complex(gm, 0.0)
              if (nd > 0 && ns > 0) y[nd - 1][ns - 1] = y[nd - 1][ns - 1] - Complex(gm, 0.0)
              if (ns > 0 && ng > 0) y[ns - 1][ng - 1] = y[ns - 1][ng - 1] - Complex(gm, 0.0)
              if (ns > 0 && ns > 0) y[ns - 1][ns - 1] = y[ns - 1][ns - 1] + Complex(gm, 0.0)
            }
          }
          "custom_subcircuit_2pin" -> {
            val beh = UnitFormatter.getString(def, c.params, "behavior")
            val n1 = net(c.id, "p1")
            val n2 = net(c.id, "p2")
            val g =
              when (beh) {
                "VOLTAGE_SOURCE" -> 10.0
                "DIODE_DROP" -> {
                  val vf = UnitFormatter.getDouble(def, c.params, "forwardDropVolts")
                  if (dcV(n1) - dcV(n2) > vf - 0.1) 2.0 else 1e-7
                }
                else -> 1.0 / UnitFormatter.getDouble(def, c.params, "resistanceOhms").coerceAtLeast(0.1)
              }
            stampY(n1, n2, Complex(g, 0.0))
          }
          "custom_subcircuit_3pin" -> {
            val rTot = UnitFormatter.getDouble(def, c.params, "resistanceOhms").coerceAtLeast(10.0)
            val ratio = UnitFormatter.getDouble(def, c.params, "dividerRatio").coerceIn(0.05, 0.95)
            val nIn = net(c.id, "in")
            val nOut = net(c.id, "out")
            val nGnd = net(c.id, "gnd").coerceAtLeast(0)
            stampY(nIn, nOut, Complex(1.0 / (rTot * (1.0 - ratio)).coerceAtLeast(1.0), 0.0))
            stampY(nOut, nGnd, Complex(1.0 / (rTot * ratio).coerceAtLeast(1.0), 0.0))
          }
          "voltmeter", "oscilloscope", "voltage_probe" -> {
            if (c.typeId == "voltmeter") stampY(net(c.id, "pos"), net(c.id, "neg"), Complex(1e-7, 0.0))
          }
          "ammeter", "current_probe" -> {
            val n1 = if (c.typeId == "ammeter") net(c.id, "pos") else net(c.id, "p1")
            val n2 = if (c.typeId == "ammeter") net(c.id, "neg") else net(c.id, "p2")
            stampY(n1, n2, Complex(200.0, 0.0))
          }
        }
      }

      return LinearSystemSolver.solveComplex(y, rhs)
  }

  private val capTypes =
    setOf("capacitor", "capacitor_electrolytic", "capacitor_ceramic", "capacitor_film", "capacitor_variable")
  private val indTypes = setOf("inductor", "ferrite_bead")
  private val mcuTypes = setOf("arduino_uno", "arduino_nano", "arduino_mega", "esp32", "rpi_pico", "generic_mcu")
  private val sourceTypes =
    setOf(
      "dc_voltage_source",
      "battery",
      "battery_pack",
      "ac_voltage_source",
      "dc_current_source",
      "ac_current_source",
      "function_generator",
      "clock_generator",
      "pulse_generator",
      "power_rail",
      "solar_cell",
    )
  private val nonlinearTypes =
    setOf(
      "diode",
      "rectifier_diode",
      "schottky_diode",
      "zener_diode",
      "led",
      "photodiode",
      "diac",
      "scr",
      "triac",
      "bridge_rectifier",
      "optocoupler",
      "npn_bjt",
      "pnp_bjt",
      "nmos",
      "pmos",
      "jfet_n",
      "igbt",
      "opamp",
      "comparator",
      "vreg_7805",
      "vreg_lm317",
      "timer_555",
      "seven_segment",
      "led_array",
      "relay_spdt",
      "gate_and",
      "gate_or",
      "gate_not",
      "gate_nand",
      "gate_nor",
      "gate_xor",
      "gate_xnor",
      "gate_buffer",
      "gate_tristate",
      "latch_sr",
      "mux_2to1",
      "demux_1to2",
      "decoder_2to4",
      "encoder_4to2",
      "hbridge_driver",
      "adc_ic",
      "dac_ic",
      "pwm_controller",
      "servo_motor",
      "stepper_motor",
      "custom_subcircuit_2pin",
      "tvs_diode",
      "varistor",
      "polyfuse",
      "rgb_led",
      "varactor_diode",
      "darlington_npn",
      "phototransistor",
      "solar_cell",
      "pjfet",
      "ina_amp",
      "vreg_7905",
      "tl431",
      "ssr_relay",
      "schmitt_inverter",
    ) + mcuTypes

  private fun resolveInaAmpGain(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
    allComponents: List<PlacedComponent>,
    net: (String, String) -> Int,
    ambientTempC: Double,
  ): Double {
    val nRg1 = net(c.id, "rg1")
    val nRg2 = net(c.id, "rg2")
    val fallback = UnitFormatter.getDouble(def, c.params, "gain").coerceIn(1.0, 10000.0)
    if (nRg1 <= 0 || nRg2 <= 0) return fallback
    if (nRg1 == nRg2) return 10000.0
    val rScale = UnitFormatter.getDouble(def, c.params, "rGainScale").coerceAtLeast(100.0)
    val gainResistors =
      allComponents.filter { other ->
        other.id != c.id &&
          other.typeId in setOf("resistor", "variable_resistor", "thermistor_ntc", "thermistor_ptc", "ldr") &&
          let {
            val a = net(other.id, "p1")
            val b = net(other.id, "p2")
            (a == nRg1 && b == nRg2) || (a == nRg2 && b == nRg1)
          }
      }
    if (gainResistors.isEmpty()) return fallback
    val gParallel =
      gainResistors.sumOf { other ->
        val oDef = ComponentCatalog.find(other.typeId) ?: return@sumOf 0.0
        val r = computeEffectiveResistanceOhms(other.typeId, oDef, other.params, ambientTempC).coerceAtLeast(0.1)
        1.0 / r
      }
    if (gParallel <= 0.0) return fallback
    val rEff = 1.0 / gParallel
    return (1.0 + rScale / rEff).coerceIn(1.0, 10000.0)
  }

  private fun resolveDiodeIs(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
    nId: Double,
  ): Double {
    val isParam = UnitFormatter.getDouble(def, c.params, "saturationCurrent").coerceAtLeast(1e-18)
    val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage").coerceIn(0.05, 5.0)
    val isDef = def.params.firstOrNull { it.key == "saturationCurrent" }?.defaultValue?.toDoubleOrNull()
    val vfDef = def.params.firstOrNull { it.key == "forwardVoltage" }?.defaultValue?.toDoubleOrNull()
    val isAtDefault = isDef != null && abs(isParam - isDef) / max(isDef, 1e-18) < 1e-5
    val vfEdited = vfDef != null && abs(vf - vfDef) > 1e-6
    return if (vfEdited && isAtDefault) {
      (0.010 / exp((vf / (nId * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
    } else {
      isParam
    }
  }

  private fun resolveZenerFwdIs(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
  ): Double {
    val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage").coerceIn(0.2, 2.0)
    return (0.010 / exp((vf / (1.7 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-45, 1e-4)
  }

  private fun computeEffectiveResistanceOhms(
    typeId: String,
    def: com.example.model.ComponentDefinition,
    params: Map<String, String>,
    ambientTempC: Double,
  ): Double =
    when (typeId) {
      "resistor" -> {
        val r = UnitFormatter.getDouble(def, params, "resistance")
        val tc = UnitFormatter.getDouble(def, params, "tempCoeff")
        max(r * (1.0 + tc * 1e-6 * (ambientTempC - 25.0)), 1e-3)
      }
      "variable_resistor" -> {
        val rMax = UnitFormatter.getDouble(def, params, "maxResistance")
        val pos = UnitFormatter.getDouble(def, params, "wiperPos").coerceIn(0.01, 1.0)
        max(rMax * pos, 0.1)
      }
      "thermistor_ntc" -> {
        val r25 = UnitFormatter.getDouble(def, params, "r25")
        val beta = UnitFormatter.getDouble(def, params, "beta")
        val tempK = UnitFormatter.getDouble(def, params, "temperatureC") + 273.15
        max(r25 * exp(beta * (1.0 / tempK - 1.0 / 298.15)), 1.0)
      }
      "thermistor_ptc" -> {
        val r25 = UnitFormatter.getDouble(def, params, "r25")
        val alpha = UnitFormatter.getDouble(def, params, "alpha")
        val tempC = UnitFormatter.getDouble(def, params, "temperatureC")
        max(r25 * (1.0 + alpha * (tempC - 25.0)), 0.5)
      }
      "ldr" -> {
        val lux = UnitFormatter.getDouble(def, params, "lux").coerceAtLeast(0.1)
        val r10 = UnitFormatter.getDouble(def, params, "r10Lux")
        val gamma = UnitFormatter.getDouble(def, params, "gamma")
        (r10 * (10.0 / lux).pow(gamma)).coerceIn(20.0, 5e6)
      }
      "lamp" -> {
        val vr = UnitFormatter.getDouble(def, params, "ratedV")
        val wr = UnitFormatter.getDouble(def, params, "ratedW").coerceAtLeast(0.05)
        (vr * vr / wr).coerceIn(1.0, 50000.0)
      }
      else -> 1e3
    }

  private fun resolveBjtIs(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
  ): Double {
    val isParam = UnitFormatter.getDouble(def, c.params, "isCurrent").coerceAtLeast(1e-18)
    val vbeOn = UnitFormatter.getDouble(def, c.params, "vbeOn").coerceIn(0.3, 1.2)
    val isDef = def.params.firstOrNull { it.key == "isCurrent" }?.defaultValue?.toDoubleOrNull()
    val vbeDef = def.params.firstOrNull { it.key == "vbeOn" }?.defaultValue?.toDoubleOrNull()
    val isAtDefault = isDef != null && abs(isParam - isDef) / max(isDef, 1e-18) < 1e-5
    val vbeEdited = vbeDef != null && abs(vbeOn - vbeDef) > 1e-6
    return if (vbeEdited && isAtDefault) {
      (0.005 / exp((vbeOn / VT).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-18, 1e-6)
    } else {
      isParam
    }
  }
}
