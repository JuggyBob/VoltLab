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
  val indCurrents = mutableMapOf<String, Double>()
  val latchStates = mutableMapOf<String, Boolean>()
  val counterValues = mutableMapOf<String, Int>()
  val prevClkHigh = mutableMapOf<String, Boolean>()
  val blownFuses = mutableSetOf<String>()
  val scrLatched = mutableMapOf<String, Boolean>()
  val relayEnergized = mutableMapOf<String, Boolean>()
  val stepperAngle = mutableMapOf<String, Float>()
  val servoAngle = mutableMapOf<String, Float>()
  val prevCoilSigns = mutableMapOf<String, Pair<Int, Int>>()
  val freqCrossings = mutableMapOf<String, MutableList<Double>>()
  val prevFreqInputHigh = mutableMapOf<String, Boolean>()

  fun reset() {
    capVoltages.clear()
    indCurrents.clear()
    latchStates.clear()
    counterValues.clear()
    prevClkHigh.clear()
    blownFuses.clear()
    scrLatched.clear()
    relayEnergized.clear()
    stepperAngle.clear()
    servoAngle.clear()
    prevCoilSigns.clear()
    freqCrossings.clear()
    prevFreqInputHigh.clear()
  }
}

object MnaEngine {
  private const val VT = 0.02585 // Thermal voltage kT/q at 300K
  private const val G_MIN = 1e-11
  private const val MAX_EXP_ARG = 44.0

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
    if (connectivity.groundNetId == null || connectivity.netCount == 0 && components.none { it.typeId == "power_rail" }) {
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

    // Identify extra MNA branch current rows (independent voltage sources, batteries, transformers, power rails)
    val vSourceComponents = mutableListOf<PlacedComponent>()
    val transformerComponents = mutableListOf<PlacedComponent>()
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
      }
    }

    val vBranchBase = nNets
    val txBranchBase = nNets + vSourceComponents.size
    val totalUnknowns = nNets + vSourceComponents.size + transformerComponents.size * 2

    if (totalUnknowns == 0) {
      return SimulationSnapshot(
        status = SimulationStatus.STOPPED,
        warnings = connectivity.warnings,
      ) to DoubleArray(0)
    }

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
        val vKnee = (nVt * ln((maxG * nVt / max(isCurrent, 1e-22)).coerceAtLeast(1.0))).coerceAtMost(maxForwardV)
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

      // 2. Stamp transformers & coupled inductors
      for ((idx, c) in transformerComponents.withIndex()) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val ratio = UnitFormatter.getDouble(def, c.params, "ratio").coerceAtLeast(0.05) // N1 / N2
        val rw = UnitFormatter.getDouble(def, c.params, "windingR").coerceAtLeast(0.05)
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
        // Transformer voltage relation: Vp - Ip*Rw - ratio*Vs = 0
        if (p1 > 0) a[bP][p1 - 1] += 1.0
        if (p2 > 0) a[bP][p2 - 1] -= 1.0
        if (s1 > 0) a[bP][s1 - 1] -= ratio
        if (s2 > 0) a[bP][s2 - 1] += ratio
        a[bP][bP] -= rw
        // Current ratio relation: Ip + Is/ratio = 0 -> ratio*Ip + Is = 0
        a[bS][bP] += ratio
        a[bS][bS] += 1.0
        // Soft return path on secondary if floating relative to primary ground
        if (s2 > 0) a[s2 - 1][s2 - 1] += 1e-6
        // Magnetizing shunt across primary for DC stability
        stampConductance(p1, p2, 1e-4)
      }

      // 3. Stamp all remaining passive, semiconductor, IC, digital, electro, MCU, instrument elements
      for (c in components) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        when (c.typeId) {
          "resistor" -> {
            val r = UnitFormatter.getDouble(def, c.params, "resistance")
            val tc = UnitFormatter.getDouble(def, c.params, "tempCoeff")
            val rTemp = r * (1.0 + tc * 1e-6 * (ambientTempC - 25.0))
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / max(rTemp, 1e-3))
          }
          "variable_resistor" -> {
            val rMax = UnitFormatter.getDouble(def, c.params, "maxResistance")
            val pos = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 1.0)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / max(rMax * pos, 0.1))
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
          "thermistor_ntc" -> {
            val r25 = UnitFormatter.getDouble(def, c.params, "r25")
            val beta = UnitFormatter.getDouble(def, c.params, "beta")
            val tempC = UnitFormatter.getDouble(def, c.params, "temperatureC")
            val tempK = tempC + 273.15
            val r = r25 * exp(beta * (1.0 / tempK - 1.0 / 298.15))
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / max(r, 1.0))
          }
          "thermistor_ptc" -> {
            val r25 = UnitFormatter.getDouble(def, c.params, "r25")
            val alpha = UnitFormatter.getDouble(def, c.params, "alpha")
            val tempC = UnitFormatter.getDouble(def, c.params, "temperatureC")
            val r = max(r25 * (1.0 + alpha * (tempC - 25.0)), 0.5)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          "ldr" -> {
            val lux = UnitFormatter.getDouble(def, c.params, "lux").coerceAtLeast(0.1)
            val r10 = UnitFormatter.getDouble(def, c.params, "r10Lux")
            val gamma = UnitFormatter.getDouble(def, c.params, "gamma")
            val r = (r10 * (10.0 / lux).pow(gamma)).coerceIn(20.0, 5e6)
            stampConductance(net(c.id, "p1"), net(c.id, "p2"), 1.0 / r)
          }
          "fuse", "circuit_breaker" -> {
            val paramBlown = UnitFormatter.getBool(def, c.params, "blown")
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
            val isCur = UnitFormatter.getDouble(def, c.params, "saturationCurrent")
            val nId = UnitFormatter.getDouble(def, c.params, "ideality")
            val vPrev = (vNet(na, x) - vNet(nk, x)).coerceIn(-50.0, 1.1)
            stampLinearizedDiode(na, nk, vPrev, isCur, nId, 0.5)
          }
          "led" -> {
            val na = net(c.id, "anode")
            val nk = net(c.id, "cathode")
            val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage")
            // Scale Is so knee aligns accurately with specified Vf at ~10 mA
            val nId = 2.0
            val isCur = (0.010 / exp((vf / (nId * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-20, 1e-4)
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
            val vD = vNet(na, x) - vNet(nk, x)
            // Forward conduction (Vf ~0.7V)
            stampLinearizedDiode(na, nk, vD, 1e-9, 1.7, 0.8)
            // Reverse Zener breakdown when V(K) - V(A) > vz  <=>  -vD > vz
            val vRev = -vD
            if (vRev > vz - 0.1) {
              val gZ = 1.0 / rz
              stampConductance(nk, na, gZ)
              stampCurrentSource(na, nk, vz * gZ)
            }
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
            val isCur = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-18, 1e-4)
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
            val isLed = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-18, 1e-4)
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
            val isCur = UnitFormatter.getDouble(def, c.params, "isCurrent").coerceAtLeast(1e-18)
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
          "pnp_bjt" -> {
            val nb = net(c.id, "b")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val betaF = UnitFormatter.getDouble(def, c.params, "beta").coerceAtLeast(1.0)
            val betaR = 4.0
            val isCur = UnitFormatter.getDouble(def, c.params, "isCurrent").coerceAtLeast(1e-18)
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
            val ng = net(c.id, "g")
            val nd = if (c.typeId == "nmos") net(c.id, "d") else net(c.id, "c")
            val ns = if (c.typeId == "nmos") net(c.id, "s") else net(c.id, "e")
            val vth = UnitFormatter.getDouble(def, c.params, "vth")
            val kp = if (c.typeId == "nmos") UnitFormatter.getDouble(def, c.params, "kp") else 0.8
            val rdsMin = if (c.typeId == "nmos") UnitFormatter.getDouble(def, c.params, "rdsOn") else 0.2
            stampConductance(ng, ns, 1e-9)
            val vGs = vNet(ng, x) - vNet(ns, x)
            val vDs = vNet(nd, x) - vNet(ns, x)
            if (vGs <= vth) {
              stampConductance(nd, ns, 1e-7)
            } else {
              val vOv = vGs - vth
              val idRaw: Double
              val gm: Double
              val gds: Double
              if (vDs >= vOv) {
                // Saturation
                idRaw = 0.5 * kp * vOv * vOv * (1.0 + 0.01 * max(vDs, 0.0))
                gm = kp * vOv
                gds = 0.005 * kp * vOv * vOv + 1e-5
              } else if (vDs >= 0.0) {
                // Triode
                idRaw = kp * (vOv * vDs - 0.5 * vDs * vDs)
                gm = kp * vDs
                gds = max(kp * (vOv - vDs), 1e-5).coerceAtMost(1.0 / rdsMin)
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
            val nVcc = net(c.id, "vcc")
            val nGnd = if (isConn(c.id, "gnd")) net(c.id, "gnd").coerceAtLeast(0) else 0
            val vHigh = if (isConn(c.id, "vcc")) vNet(nVcc, x) else UnitFormatter.getDouble(def, c.params, "vHigh")
            val vLow = if (nGnd > 0) vNet(nGnd, x) else 0.0
            val hyst = UnitFormatter.getDouble(def, c.params, "hysteresis")
            stampConductance(np, nn, 1e-7)
            val diff = vNet(np, x) - vNet(nn, x)
            val prevHigh = state.latchStates[c.id] ?: (diff > 0.0)
            val high = if (prevHigh) diff > -hyst else diff > hyst
            stampNorton(nOut, nGnd, if (high) vHigh else vLow, 25.0)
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
            val vTarget = min(vAdj + vRef, max(0.0, vIn - drop))
            stampNorton(nOut, 0, vTarget, 0.2)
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
              when {
                vRst < 0.7 -> false
                vThresh >= vCtrl -> false
                vTrig <= vTrigThreshold -> true
                else -> prevQ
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
            val isLed = (0.01 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-20, 1e-4)
            for (seg in listOf("a", "b", "c", "d", "e", "f", "g")) {
              val ns = net(c.id, seg)
              stampLinearizedDiode(ns, com, vNet(ns, x) - vNet(com, x), isLed, 2.0, 2.5, vf + 0.4)
            }
          }
          "led_array" -> {
            val com = if (isConn(c.id, "com")) net(c.id, "com").coerceAtLeast(0) else 0
            val vf = UnitFormatter.getDouble(def, c.params, "vf")
            val isLed = (0.01 / exp((vf / (2.0 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-20, 1e-4)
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
            val testI = UnitFormatter.getDouble(def, c.params, "testCurrent")
            val np = net(c.id, "pos")
            val nn = net(c.id, "neg")
            stampCurrentSource(nn, np, testI)
            stampConductance(np, nn, 1e-8)
          }
          "multimeter" -> {
            val mode = UnitFormatter.getString(def, c.params, "mode")
            val np = net(c.id, "pos")
            val nn = net(c.id, "neg")
            when (mode) {
              "Current" -> stampConductance(np, nn, 1.0 / 0.005)
              "Resistance", "Continuity", "Diode" -> {
                stampCurrentSource(nn, np, 0.001)
                stampConductance(np, nn, 1e-8)
              }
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
                val isCur = (0.01 / exp((vf / (1.8 * VT)).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-20, 1e-4)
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
    if (isTransient && dtSec > 0.0) {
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

    for (c in components) {
      val def = ComponentCatalog.find(c.typeId) ?: continue
      val runtime = computeRuntimeState(c, def, state, timeSec, vSourceIndexByCompId, ::net, x, ::vNet, warnings, strings)
      compStates[c.id] = runtime
      if (c.typeId !in sourceTypes && !runtime.powerWatts.isNaN()) {
        totalPower += abs(runtime.powerWatts)
      }
      // Populate directional pin currents for primary 2-terminal components
      if (def.pins.size >= 2 && abs(runtime.branchCurrentAmps) > 1e-12) {
        val p0 = def.pins[0].id
        val p1 = def.pins[1].id
        val i = runtime.branchCurrentAmps
        if (c.typeId in vSourceIndexByCompId) {
          // For vSource, x[bIdx] leaves pos when negative; currentIntoPin(+) = x[bIdx]
          pinStates[c.id to p0]?.let { pinStates[c.id to p0] = it.copy(currentIntoPin = i) }
          pinStates[c.id to p1]?.let { pinStates[c.id to p1] = it.copy(currentIntoPin = -i) }
        } else {
          pinStates[c.id to p0]?.let { pinStates[c.id to p0] = it.copy(currentIntoPin = i) }
          pinStates[c.id to p1]?.let { pinStates[c.id to p1] = it.copy(currentIntoPin = -i) }
        }
      }
    }

    return SimulationSnapshot(
      status = SimulationStatus.RUNNING,
      analysisMode = if (isTransient) AnalysisMode.TRANSIENT else AnalysisMode.DC_OP,
      simTimeSec = timeSec,
      iterationCount = iters,
      converged = converged,
      nodeVoltages = nodeVoltages,
      pinStates = pinStates,
      netByTerminal = netOf,
      componentStates = compStates,
      warnings = warnings.distinctBy { it.title + it.componentId },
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
        vD9 = vLogic * (0.05 + 0.05 * sweep) // 5%..10% equivalent duty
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
          val rated = UnitFormatter.getDouble(def, c.params, "ratedCurrent")
          val dv = abs(vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x))
          val i = if (c.id in state.blownFuses) 0.0 else dv / 0.05
          if (i > rated) state.blownFuses.add(c.id)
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
          val sig = vNet(net(c.id, "sig"), x) - vNet(net(c.id, "gnd").coerceAtLeast(0), x)
          val targetDeg = ((sig / 5.0) * 180.0).toFloat().coerceIn(0f, 180f)
          val prev = state.servoAngle[c.id] ?: 90f
          state.servoAngle[c.id] = prev + (targetDeg - prev) * 0.25f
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

  private fun computeRuntimeState(
    c: PlacedComponent,
    def: com.example.model.ComponentDefinition,
    state: MnaTransientState,
    timeSec: Double,
    vSourceIndex: Map<String, Int>,
    net: (String, String) -> Int,
    x: DoubleArray,
    vNet: (Int, DoubleArray) -> Double,
    warnings: MutableList<SimulationWarning>,
    strings: UiStrings? = null,
  ): ComponentRuntimeState {
    if (c.typeId in vSourceIndex) {
      val bIdx = vSourceIndex.getValue(c.id)
      val iBranch = x[bIdx]
      val p1 = if (c.typeId == "power_rail") net(c.id, "vcc") else net(c.id, "pos")
      val p2 = if (c.typeId == "power_rail") 0 else net(c.id, "neg")
      val dv = vNet(p1, x) - vNet(p2, x)
      return ComponentRuntimeState(
        componentId = c.id,
        branchCurrentAmps = iBranch,
        voltageDropVolts = dv,
        powerWatts = dv * iBranch,
        meterReading = UnitFormatter.formatSI(dv, "V"),
      )
    }

    return when (c.typeId) {
      "resistor", "variable_resistor", "thermistor_ntc", "thermistor_ptc", "ldr" -> {
        val v1 = vNet(net(c.id, "p1"), x)
        val v2 = vNet(net(c.id, "p2"), x)
        val dv = v1 - v2
        val r =
          when (c.typeId) {
            "resistor" -> UnitFormatter.getDouble(def, c.params, "resistance")
            "variable_resistor" -> UnitFormatter.getDouble(def, c.params, "maxResistance") * UnitFormatter.getDouble(def, c.params, "wiperPos")
            "thermistor_ntc" -> {
              val r25 = UnitFormatter.getDouble(def, c.params, "r25")
              val beta = UnitFormatter.getDouble(def, c.params, "beta")
              val tempK = UnitFormatter.getDouble(def, c.params, "temperatureC") + 273.15
              r25 * exp(beta * (1.0 / tempK - 1.0 / 298.15))
            }
            "thermistor_ptc" -> UnitFormatter.getDouble(def, c.params, "r25") * (1.0 + UnitFormatter.getDouble(def, c.params, "alpha") * (UnitFormatter.getDouble(def, c.params, "temperatureC") - 25.0))
            else -> UnitFormatter.getDouble(def, c.params, "r10Lux") * (10.0 / UnitFormatter.getDouble(def, c.params, "lux").coerceAtLeast(0.1)).pow(UnitFormatter.getDouble(def, c.params, "gamma"))
          }.coerceAtLeast(0.01)
        val i = dv / r
        val p = dv * i
        if (c.typeId == "resistor") {
          val maxP = UnitFormatter.getDouble(def, c.params, "powerRating")
          if (p > maxP * 1.2) {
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
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val vCap = state.capVoltages[c.id] ?: dv
        val energyJ = 0.5 * cap * vCap * vCap
        ComponentRuntimeState(
          componentId = c.id,
          voltageDropVolts = vCap,
          storedEnergyJoules = energyJ,
          operatingRegion = "Reactive E=${UnitFormatter.formatSI(energyJ, "J", 2)}",
          meterReading = UnitFormatter.formatSI(vCap, "V"),
        )
      }
      in indTypes -> {
        val ind = UnitFormatter.getDouble(def, c.params, "inductance")
        val dv = vNet(net(c.id, "p1"), x) - vNet(net(c.id, "p2"), x)
        val iL = state.indCurrents[c.id] ?: (dv / UnitFormatter.getDouble(def, c.params, "seriesResistance").coerceAtLeast(0.01))
        val energyJ = 0.5 * ind * iL * iL
        ComponentRuntimeState(
          componentId = c.id,
          branchCurrentAmps = iL,
          voltageDropVolts = dv,
          powerWatts = abs(dv * iL),
          storedEnergyJoules = energyJ,
          operatingRegion = "Magnetic E=${UnitFormatter.formatSI(energyJ, "J", 2)}",
          meterReading = UnitFormatter.formatSI(iL, "A"),
        )
      }
      "led" -> {
        val dv = vNet(net(c.id, "anode"), x) - vNet(net(c.id, "cathode"), x)
        val vf = UnitFormatter.getDouble(def, c.params, "forwardVoltage")
        val ratedI = UnitFormatter.getDouble(def, c.params, "ratedCurrent")
        val nVt = 2.0 * VT
        val maxG = 1.0 / 2.0
        val isCur = (0.010 / exp((vf / nVt).coerceAtMost(MAX_EXP_ARG))).coerceIn(1e-20, 1e-4)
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
          energized = true,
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
        val testI = UnitFormatter.getDouble(def, c.params, "testCurrent")
        val dv = vNet(net(c.id, "pos"), x) - vNet(net(c.id, "neg"), x)
        val r = dv / max(testI, 1e-6)
        val reading = if (r > 1e7) (strings?.get("meter_open") ?: "OPEN") else UnitFormatter.formatSI(r, "Ω", 2)
        ComponentRuntimeState(
          componentId = c.id,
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
              val r = dv / 0.001
              if (r > 1e7) (strings?.get("meter_dmm_ol") ?: "OL (Open)") else UnitFormatter.formatSI(r, "Ω", 2)
            }
            "Continuity" -> {
              val r = dv / 0.001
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
  ): List<AcFrequencyPoint> {
    val nNets = connectivity.netCount
    if (nNets == 0 || connectivity.groundNetId == null) return emptyList()
    val netOf = connectivity.netByTerminal
    fun net(compId: String, pinId: String): Int = netOf[compId to pinId] ?: -1

    val acSource =
      components.firstOrNull {
        it.typeId in setOf("ac_voltage_source", "function_generator", "ac_current_source")
      } ?: components.firstOrNull {
        it.typeId in setOf("dc_voltage_source", "battery", "pulse_generator")
      } ?: return emptyList()

    val vSources =
      components.filter {
        it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "ac_voltage_source", "function_generator", "pulse_generator", "clock_generator", "power_rail")
      }
    val total = nNets + vSources.size

    // Pick output measurement node: first voltage_probe, oscilloscope ch1, or highest-indexed non-source net
    val probeNode =
      components.firstOrNull { it.typeId == "voltage_probe" }?.let { net(it.id, "p") }
        ?: components.firstOrNull { it.typeId == "oscilloscope" }?.let { net(it.id, "ch1") }
        ?: components.firstOrNull { it.typeId == "opamp" }?.let { net(it.id, "out") }
        ?: nNets
    if (probeNode <= 0 || probeNode > nNets) return emptyList()

    val fMin = startHz.coerceAtLeast(0.1)
    val fMax = stopHz.coerceAtLeast(fMin * 10.0)
    val decades = log10(fMax / fMin)
    val totalPts = (decades * pointsPerDecade).roundToInt().coerceIn(10, 240)
    val results = mutableListOf<AcFrequencyPoint>()

    for (k in 0..totalPts) {
      val frac = k.toDouble() / totalPts
      val freq = fMin * 10.0.pow(frac * decades)
      val omega = 2.0 * PI * freq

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
        val nP = if (vs.typeId == "power_rail") net(vs.id, "vcc") else net(vs.id, "pos")
        val nN = if (vs.typeId == "power_rail") 0 else net(vs.id, "neg")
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
          rhs[bIdx] = Complex.ONE // 1V ∠ 0° small-signal AC excitation
        }
      }

      if (acSource.typeId == "ac_current_source") {
        val nOut = net(acSource.id, "out")
        val nIn = net(acSource.id, "in")
        if (nOut > 0) rhs[nOut - 1] = rhs[nOut - 1] + Complex.ONE
        if (nIn > 0) rhs[nIn - 1] = rhs[nIn - 1] - Complex.ONE
      }

      for (c in components) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        when (c.typeId) {
          "resistor", "lamp" -> {
            val r =
              if (c.typeId == "resistor") UnitFormatter.getDouble(def, c.params, "resistance")
              else {
                val vr = UnitFormatter.getDouble(def, c.params, "ratedV")
                val wr = UnitFormatter.getDouble(def, c.params, "ratedW").coerceAtLeast(0.05)
                vr * vr / wr
              }
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(1.0 / max(r, 1e-3), 0.0))
          }
          "potentiometer", "trimmer" -> {
            val rTot = UnitFormatter.getDouble(def, c.params, "resistance")
            val pos = UnitFormatter.getDouble(def, c.params, "wiperPos").coerceIn(0.01, 0.99)
            stampY(net(c.id, "p1"), net(c.id, "wiper"), Complex(1.0 / (rTot * pos), 0.0))
            stampY(net(c.id, "wiper"), net(c.id, "p2"), Complex(1.0 / (rTot * (1.0 - pos)), 0.0))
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
          "speaker" -> {
            val r = UnitFormatter.getDouble(def, c.params, "impedance")
            stampY(net(c.id, "p1"), net(c.id, "p2"), Complex(1.0 / r, 0.0))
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
          "npn_bjt" -> {
            // Linearized small-signal hybrid-pi around DC operating point
            val nb = net(c.id, "b")
            val nc = net(c.id, "c")
            val ne = net(c.id, "e")
            val beta = UnitFormatter.getDouble(def, c.params, "beta")
            val isCur = UnitFormatter.getDouble(def, c.params, "isCurrent")
            val vBe = if (dcSolution != null) {
              val vb = if (nb > 0) dcSolution[nb - 1] else 0.0
              val ve = if (ne > 0) dcSolution[ne - 1] else 0.0
              (vb - ve).coerceIn(-2.0, 0.85)
            } else 0.68
            val ic = (isCur * (exp((vBe / VT).coerceAtMost(28.0)) - 1.0)).coerceIn(1e-5, 0.1)
            val gm = ic / VT
            val gPi = gm / beta
            stampY(nb, ne, Complex(gPi, 0.0))
            stampY(nc, ne, Complex(1e-5, 0.0))
            if (nc > 0 && nb > 0) y[nc - 1][nb - 1] = y[nc - 1][nb - 1] + Complex(gm, 0.0)
            if (nc > 0 && ne > 0) y[nc - 1][ne - 1] = y[nc - 1][ne - 1] - Complex(gm, 0.0)
            if (ne > 0 && nb > 0) y[ne - 1][nb - 1] = y[ne - 1][nb - 1] - Complex(gm, 0.0)
            if (ne > 0 && ne > 0) y[ne - 1][ne - 1] = y[ne - 1][ne - 1] + Complex(gm, 0.0)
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

      val sol = LinearSystemSolver.solveComplex(y, rhs) ?: continue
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
      "custom_subcircuit_2pin",
    )
}
