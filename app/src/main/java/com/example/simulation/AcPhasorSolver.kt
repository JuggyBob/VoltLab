package com.example.simulation

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.UnitFormatter
import com.example.model.WarningSeverity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class PhasorConvention {
  RMS,
  PEAK,
}

data class PhasorQuantity(
  val re: Double,
  val im: Double,
) {
  val mag: Double get() = hypot(re, im)
  val angleDeg: Double get() = if (mag < 1e-18) 0.0 else Math.toDegrees(atan2(im, re))

  fun conjugate(): PhasorQuantity = PhasorQuantity(re, -im)

  operator fun times(other: PhasorQuantity): PhasorQuantity =
    PhasorQuantity(re * other.re - im * other.im, re * other.im + im * other.re)

  fun formatRect(unit: String, decimals: Int = 3): String {
    val reStr = UnitFormatter.formatNumber(re, decimals)
    val imAbs = abs(im)
    val imStr = UnitFormatter.formatNumber(imAbs, decimals)
    val sign = if (im >= 0.0) "+" else "−"
    return if (unit.isNotBlank()) "$reStr $sign j$imStr $unit" else "$reStr $sign j$imStr"
  }

  fun formatPolar(unit: String, decimals: Int = 3): String {
    val magStr = if (unit.isNotBlank()) UnitFormatter.formatSI(mag, unit, decimals) else UnitFormatter.formatNumber(mag, decimals)
    val angStr = UnitFormatter.formatNumber(angleDeg, 1)
    return "$magStr ∠ $angStr°"
  }
}

data class NodePhasorEntry(
  val netId: Int,
  val netName: String,
  val voltagePhasor: PhasorQuantity,
)

enum class ReactiveBehavior {
  RESISTIVE,
  CAPACITIVE,
  INDUCTIVE,
  SOURCE,
  LINEARIZED,
}

data class ComponentImpedanceEntry(
  val componentId: String,
  val label: String,
  val typeId: String,
  val impedance: PhasorQuantity,
  val voltagePhasor: PhasorQuantity,
  val currentPhasor: PhasorQuantity,
  val realPowerWatts: Double,
  val reactivePowerVar: Double,
  val behavior: ReactiveBehavior,
) {
  val impedanceMag: Double get() = impedance.mag
  val impedanceAngleDeg: Double get() = impedance.angleDeg
}

data class ResonanceInsight(
  val resonantFreqHz: Double,
  val effectiveInductanceH: Double,
  val effectiveCapacitanceF: Double,
  val qualityFactor: Double?,
  val relationToSelectedFreq: String,
)

data class AcPhasorResult(
  val frequencyHz: Double,
  val omegaRadPerSec: Double,
  val convention: PhasorConvention,
  val sourceComponentId: String?,
  val sourceLabel: String?,
  val excitationPhasor: PhasorQuantity,
  val nodePhasors: List<NodePhasorEntry>,
  val componentImpedances: List<ComponentImpedanceEntry>,
  val resonance: ResonanceInsight?,
  val dominantPhaseCharacter: ReactiveBehavior,
  val totalRealPowerWatts: Double,
  val totalReactivePowerVar: Double,
  val powerFactor: Double?,
  val limitations: List<String>,
  val converged: Boolean,
  val errorMessage: String? = null,
)

object AcPhasorSolver {
  private val capTypes =
    setOf("capacitor", "capacitor_electrolytic", "capacitor_ceramic", "capacitor_film", "capacitor_variable")
  private val indTypes = setOf("inductor", "ferrite_bead")
  private val acPreferredSources = setOf("ac_voltage_source", "function_generator", "ac_current_source")
  private val fallbackVoltageSources =
    setOf("dc_voltage_source", "battery", "battery_pack", "pulse_generator", "clock_generator", "power_rail")
  private val nonlinearTypes =
    setOf(
      "diode", "rectifier_diode", "schottky_diode", "zener_diode", "led",
      "varactor_diode", "tvs_diode", "varistor", "polyfuse", "rgb_led", "solar_cell",
      "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor", "nmos", "pmos", "igbt", "jfet_n", "pjfet",
      "opamp", "comparator", "ina_amp", "vreg_7805", "vreg_7905", "vreg_lm317", "tl431", "timer_555",
      "ssr_relay", "schmitt_inverter",
    )

  /**
   * Computes a full steady-state AC phasor & complex impedance solution at [frequencyHz].
   */
  fun analyze(
    project: CircuitProject,
    frequencyHz: Double = defaultFrequencyFor(project),
    convention: PhasorConvention = PhasorConvention.RMS,
  ): AcPhasorResult {
    val safeFreq = frequencyHz.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(1e-3, 1e9) ?: 1000.0
    val omega = 2.0 * PI * safeFreq
    val expanded = SubcircuitExpander.expand(project)
    if (expanded.expansionErrors.isNotEmpty()) {
      return AcPhasorResult(
        frequencyHz = safeFreq,
        omegaRadPerSec = omega,
        convention = convention,
        sourceComponentId = null,
        sourceLabel = null,
        excitationPhasor = PhasorQuantity(0.0, 0.0),
        nodePhasors = emptyList(),
        componentImpedances = emptyList(),
        resonance = null,
        dominantPhaseCharacter = ReactiveBehavior.RESISTIVE,
        totalRealPowerWatts = 0.0,
        totalReactivePowerVar = 0.0,
        powerFactor = null,
        limitations = expanded.expansionErrors.map { it.message },
        converged = false,
        errorMessage = expanded.expansionErrors.first().message,
      )
    }

    val flat = expanded.flatProject
    val connectivity = ConnectivityAnalyzer.analyze(flat.components, flat.wires)
    val groundErr = connectivity.warnings.firstOrNull { it.severity == WarningSeverity.ERROR }
    if (connectivity.groundNetId == null || connectivity.netCount == 0) {
      return AcPhasorResult(
        frequencyHz = safeFreq,
        omegaRadPerSec = omega,
        convention = convention,
        sourceComponentId = null,
        sourceLabel = null,
        excitationPhasor = PhasorQuantity(0.0, 0.0),
        nodePhasors = emptyList(),
        componentImpedances = emptyList(),
        resonance = null,
        dominantPhaseCharacter = ReactiveBehavior.RESISTIVE,
        totalRealPowerWatts = 0.0,
        totalReactivePowerVar = 0.0,
        powerFactor = null,
        limitations = connectivity.warnings.map { it.message },
        converged = false,
        errorMessage = groundErr?.message ?: "Circuit must have at least one ground reference and active nets.",
      )
    }

    val (dcSnap, dcSol) =
      MnaEngine.solveStep(
        components = flat.components,
        connectivity = connectivity,
        state = MnaTransientState(),
        timeSec = 0.0,
        dtSec = 0.0,
        isTransient = false,
        ambientTempC = flat.simulationSettings.ambientTempC,
      )

    val limitations = mutableListOf<String>()
    if (flat.components.any { it.typeId in nonlinearTypes }) {
      limitations += "Nonlinear semiconductors/ICs are evaluated via small-signal linearization around the DC operating point."
    }

    val acSource =
      flat.components.firstOrNull { it.typeId in acPreferredSources }
        ?: flat.components.firstOrNull { it.typeId in fallbackVoltageSources }

    if (acSource == null) {
      return AcPhasorResult(
        frequencyHz = safeFreq,
        omegaRadPerSec = omega,
        convention = convention,
        sourceComponentId = null,
        sourceLabel = null,
        excitationPhasor = PhasorQuantity(0.0, 0.0),
        nodePhasors = emptyList(),
        componentImpedances = emptyList(),
        resonance = computeResonanceInsight(flat.components, safeFreq),
        dominantPhaseCharacter = ReactiveBehavior.RESISTIVE,
        totalRealPowerWatts = 0.0,
        totalReactivePowerVar = 0.0,
        powerFactor = null,
        limitations = limitations,
        converged = false,
        errorMessage = "Add an AC source (or DC voltage source for small-signal AC test) to solve phasors.",
      )
    }

    val isFallbackSource = acSource.typeId !in acPreferredSources
    if (isFallbackSource) {
      limitations += "No AC source present; injecting a 1 V ∠ 0° small-signal AC stimulus on ${acSource.label}."
    }

    val sourceDef = ComponentCatalog.find(acSource.typeId)
    val peakAmp =
      if (isFallbackSource || sourceDef == null) {
        1.0
      } else {
        UnitFormatter.getDouble(sourceDef, acSource.params, "amplitude").takeIf { it.isFinite() && it > 0.0 } ?: 1.0
      }
    val phaseDeg =
      if (isFallbackSource || sourceDef == null) {
        0.0
      } else {
        if (sourceDef.params.any { it.key == "phase" }) UnitFormatter.getDouble(sourceDef, acSource.params, "phase") else 0.0
      }
    val scale = if (convention == PhasorConvention.RMS) 1.0 / sqrt(2.0) else 1.0
    val phaseRad = Math.toRadians(phaseDeg)
    val excitation = Complex(peakAmp * scale * cos(phaseRad), peakAmp * scale * sin(phaseRad))
    val excitationPhasor = PhasorQuantity(excitation.re, excitation.im)

    val complexSol =
      MnaEngine.solveAcFrequencyPoint(
        components = flat.components,
        connectivity = connectivity,
        dcSolution = dcSol,
        frequencyHz = safeFreq,
        acSourceId = acSource.id,
        excitation = excitation,
      )

    if (complexSol == null) {
      return AcPhasorResult(
        frequencyHz = safeFreq,
        omegaRadPerSec = omega,
        convention = convention,
        sourceComponentId = acSource.id,
        sourceLabel = acSource.label,
        excitationPhasor = excitationPhasor,
        nodePhasors = emptyList(),
        componentImpedances = emptyList(),
        resonance = computeResonanceInsight(flat.components, safeFreq),
        dominantPhaseCharacter = ReactiveBehavior.RESISTIVE,
        totalRealPowerWatts = 0.0,
        totalReactivePowerVar = 0.0,
        powerFactor = null,
        limitations = limitations,
        converged = false,
        errorMessage = "AC admittance matrix Y(jω) is singular at ${UnitFormatter.formatSI(safeFreq, "Hz", 2)}. Check ground and return paths.",
      )
    }

    val nNets = connectivity.netCount
    val netByTerminal = connectivity.netByTerminal
    fun netOf(compId: String, pinId: String): Int = netByTerminal[compId to pinId] ?: -1
    fun nodePhasor(netId: Int): Complex =
      if (netId > 0 && netId <= nNets && netId - 1 < complexSol.size) complexSol[netId - 1] else Complex.ZERO

    val nodePhasors =
      (1..nNets).mapNotNull { netId ->
        if (netId == connectivity.groundNetId) return@mapNotNull null
        val customLabel = project.netLabels[netId.toString()] ?: flat.netLabels[netId.toString()]
        val name = if (customLabel != null) "$customLabel (Net $netId)" else "Net $netId"
        val v = nodePhasor(netId)
        NodePhasorEntry(
          netId = netId,
          netName = name,
          voltagePhasor = PhasorQuantity(v.re, v.im),
        )
      }

    // Track MNA branch current rows for voltage sources so source current phasors are exact.
    val vSources =
      flat.components.filter {
        it.typeId in setOf("dc_voltage_source", "battery", "battery_pack", "ac_voltage_source", "function_generator", "pulse_generator", "clock_generator", "power_rail")
      }
    val vSourceBranchIdx = vSources.withIndex().associate { (idx, c) -> c.id to (nNets + idx) }

    val powerScale = if (convention == PhasorConvention.RMS) 1.0 else 0.5
    val componentEntries = mutableListOf<ComponentImpedanceEntry>()
    var totalRealLoadPower = 0.0
    var totalReactivePower = 0.0

    for (comp in project.components) {
      val def = ComponentCatalog.resolve(comp, project.subcircuitDefinitions) ?: continue
      if (comp.typeId in setOf("ground", "junction", "test_point", "voltage_probe")) continue

      // Lookup pins in flat coordinates (or directly if non-subcircuit)
      when {
        comp.typeId == "resistor" || comp.typeId == "lamp" || comp.typeId == "variable_resistor" ||
          comp.typeId == "thermistor_ntc" || comp.typeId == "thermistor_ptc" || comp.typeId == "ldr" -> {
          val n1 = netOf(comp.id, "p1")
          val n2 = netOf(comp.id, "p2")
          if (n1 < 0 || n2 < 0) continue
          val r =
            when (comp.typeId) {
              "resistor" -> UnitFormatter.getDouble(def, comp.params, "resistance").coerceAtLeast(1e-3)
              "variable_resistor" -> (UnitFormatter.getDouble(def, comp.params, "maxResistance") * UnitFormatter.getDouble(def, comp.params, "wiperPos").coerceIn(0.01, 1.0)).coerceAtLeast(0.1)
              "lamp" -> {
                val vr = UnitFormatter.getDouble(def, comp.params, "ratedV")
                val wr = UnitFormatter.getDouble(def, comp.params, "ratedW").coerceAtLeast(0.05)
                (vr * vr / wr).coerceIn(1.0, 50000.0)
              }
              else -> UnitFormatter.getDouble(def, comp.params, def.params.first().key).coerceAtLeast(1.0)
            }
          val z = Complex(r, 0.0)
          val vDrop = nodePhasor(n1) - nodePhasor(n2)
          val iBranch = vDrop / z
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(iBranch.re, iBranch.im)
          val sComplex = (vQ * iQ.conjugate())
          val pReal = sComplex.re * powerScale
          val qVar = sComplex.im * powerScale
          totalRealLoadPower += pReal
          totalReactivePower += qVar
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(r, 0.0),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = pReal,
              reactivePowerVar = qVar,
              behavior = ReactiveBehavior.RESISTIVE,
            )
        }
        comp.typeId in capTypes -> {
          val n1 = netOf(comp.id, "p1")
          val n2 = netOf(comp.id, "p2")
          if (n1 < 0 || n2 < 0) continue
          val cap = UnitFormatter.getDouble(def, comp.params, "capacitance").coerceAtLeast(1e-15)
          val esr = if (def.params.any { it.key == "esr" }) UnitFormatter.getDouble(def, comp.params, "esr") else 0.01
          val xc = -1.0 / max(omega * cap, 1e-18)
          val z = Complex(esr, xc)
          val vDrop = nodePhasor(n1) - nodePhasor(n2)
          val iBranch = vDrop / z
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(iBranch.re, iBranch.im)
          val sComplex = (vQ * iQ.conjugate())
          val pReal = sComplex.re * powerScale
          val qVar = sComplex.im * powerScale
          totalRealLoadPower += pReal
          totalReactivePower += qVar
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(esr, xc),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = pReal,
              reactivePowerVar = qVar,
              behavior = ReactiveBehavior.CAPACITIVE,
            )
        }
        comp.typeId in indTypes -> {
          val n1 = netOf(comp.id, "p1")
          val n2 = netOf(comp.id, "p2")
          if (n1 < 0 || n2 < 0) continue
          val ind = UnitFormatter.getDouble(def, comp.params, "inductance").coerceAtLeast(1e-12)
          val rs = UnitFormatter.getDouble(def, comp.params, "seriesResistance").coerceAtLeast(0.01)
          val xl = omega * ind
          val z = Complex(rs, xl)
          val vDrop = nodePhasor(n1) - nodePhasor(n2)
          val iBranch = vDrop / z
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(iBranch.re, iBranch.im)
          val sComplex = (vQ * iQ.conjugate())
          val pReal = sComplex.re * powerScale
          val qVar = sComplex.im * powerScale
          totalRealLoadPower += pReal
          totalReactivePower += qVar
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(rs, xl),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = pReal,
              reactivePowerVar = qVar,
              behavior = ReactiveBehavior.INDUCTIVE,
            )
        }
        comp.typeId == "crystal" -> {
          val n1 = netOf(comp.id, "p1")
          val n2 = netOf(comp.id, "p2")
          if (n1 < 0 || n2 < 0) continue
          val fs = UnitFormatter.getDouble(def, comp.params, "frequency").coerceAtLeast(1e3)
          val rs = UnitFormatter.getDouble(def, comp.params, "esr").coerceAtLeast(1.0)
          val cm = UnitFormatter.getDouble(def, comp.params, "motionalC").coerceAtLeast(1e-16)
          val cp = UnitFormatter.getDouble(def, comp.params, "shuntC").coerceAtLeast(1e-13)
          val lm = 1.0 / ((2.0 * PI * fs).let { it * it } * cm)
          val zMotional = Complex(rs, omega * lm - 1.0 / max(omega * cm, 1e-18))
          val yTot = (Complex.ONE / zMotional) + Complex(1e-9, omega * cp)
          val z = Complex.ONE / yTot
          val vDrop = nodePhasor(n1) - nodePhasor(n2)
          val iBranch = vDrop * yTot
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(iBranch.re, iBranch.im)
          val sComplex = vQ * iQ.conjugate()
          val pReal = sComplex.re * powerScale
          val qVar = sComplex.im * powerScale
          totalRealLoadPower += pReal
          totalReactivePower += qVar
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(z.re, z.im),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = pReal,
              reactivePowerVar = qVar,
              behavior = when {
                abs(z.im) <= max(1e-6, abs(z.re) * 0.05) -> ReactiveBehavior.RESISTIVE
                z.im < 0.0 -> ReactiveBehavior.CAPACITIVE
                else -> ReactiveBehavior.INDUCTIVE
              },
            )
        }
        comp.typeId == "polyfuse" -> {
          val n1 = netOf(comp.id, "p1")
          val n2 = netOf(comp.id, "p2")
          if (n1 < 0 || n2 < 0) continue
          val rCold = UnitFormatter.getDouble(def, comp.params, "coldResistance").coerceAtLeast(0.01)
          val vDrop = nodePhasor(n1) - nodePhasor(n2)
          val iBranch = vDrop / Complex(rCold, 0.0)
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(iBranch.re, iBranch.im)
          val sComplex = vQ * iQ.conjugate()
          val pReal = sComplex.re * powerScale
          totalRealLoadPower += pReal
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(rCold, 0.0),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = pReal,
              reactivePowerVar = 0.0,
              behavior = ReactiveBehavior.RESISTIVE,
            )
        }
        comp.typeId == "varactor_diode" -> {
          val n1 = netOf(comp.id, "anode")
          val n2 = netOf(comp.id, "cathode")
          if (n1 < 0 || n2 < 0) continue
          val dcVd = (if (dcSol != null && n1 > 0 && n1 <= dcSol.size) dcSol[n1 - 1] else 0.0) -
            (if (dcSol != null && n2 > 0 && n2 <= dcSol.size) dcSol[n2 - 1] else 0.0)
          val c0 = UnitFormatter.getDouble(def, comp.params, "capacitanceZero").coerceAtLeast(1e-13)
          val vj = UnitFormatter.getDouble(def, comp.params, "junctionPotential").coerceAtLeast(0.2)
          val m = UnitFormatter.getDouble(def, comp.params, "gradingCoeff").coerceIn(0.2, 2.5)
          val cj = c0 / (1.0 + max(0.0, -dcVd) / vj).pow(m)
          val xc = -1.0 / max(omega * cj, 1e-18)
          val z = Complex(0.5, xc)
          val vDrop = nodePhasor(n1) - nodePhasor(n2)
          val iBranch = vDrop / z
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(iBranch.re, iBranch.im)
          val sComplex = vQ * iQ.conjugate()
          val pReal = sComplex.re * powerScale
          val qVar = sComplex.im * powerScale
          totalRealLoadPower += pReal
          totalReactivePower += qVar
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(0.5, xc),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = pReal,
              reactivePowerVar = qVar,
              behavior = ReactiveBehavior.CAPACITIVE,
            )
        }
        comp.id in vSourceBranchIdx -> {
          val bIdx = vSourceBranchIdx[comp.id] ?: continue
          if (bIdx >= complexSol.size) continue
          val (pPin, nPin) = if (comp.typeId == "power_rail") "out" to null else "pos" to "neg"
          val nP = netOf(comp.id, pPin)
          val nN = if (nPin != null) netOf(comp.id, nPin) else 0
          val vDrop = nodePhasor(nP) - nodePhasor(nN)
          val iBranch = complexSol[bIdx]
          val vQ = PhasorQuantity(vDrop.re, vDrop.im)
          val iQ = PhasorQuantity(-iBranch.re, -iBranch.im) // outgoing current from + terminal
          val sComplex = vQ * iQ.conjugate()
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = if (iQ.mag > 1e-12) {
                val zEq = Complex(vDrop.re, vDrop.im) / Complex(iQ.re, iQ.im)
                PhasorQuantity(zEq.re, zEq.im)
              } else {
                PhasorQuantity(0.0, 0.0)
              },
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = -(sComplex.re * powerScale), // supplied is negative passive sign
              reactivePowerVar = -(sComplex.im * powerScale),
              behavior = ReactiveBehavior.SOURCE,
            )
        }
        comp.typeId == "potentiometer" || comp.typeId == "trimmer" -> {
          val n1 = netOf(comp.id, "p1")
          val nW = netOf(comp.id, "wiper")
          val n2 = netOf(comp.id, "p2")
          if (n1 < 0 || n2 < 0 || nW < 0) continue
          val rTot = UnitFormatter.getDouble(def, comp.params, "resistance").coerceAtLeast(1.0)
          val pos = UnitFormatter.getDouble(def, comp.params, "wiperPos").coerceIn(0.01, 0.99)
          val rA = max(rTot * pos, 0.5)
          val vA = nodePhasor(n1) - nodePhasor(nW)
          val iA = vA / Complex(rA, 0.0)
          val vQ = PhasorQuantity(vA.re, vA.im)
          val iQ = PhasorQuantity(iA.re, iA.im)
          componentEntries +=
            ComponentImpedanceEntry(
              componentId = comp.id,
              label = comp.label,
              typeId = comp.typeId,
              impedance = PhasorQuantity(rTot, 0.0),
              voltagePhasor = vQ,
              currentPhasor = iQ,
              realPowerWatts = (vQ * iQ.conjugate()).re * powerScale,
              reactivePowerVar = 0.0,
              behavior = ReactiveBehavior.RESISTIVE,
            )
        }
      }
    }

    val apparentS = hypot(totalRealLoadPower, totalReactivePower)
    val pf = if (apparentS > 1e-12) (totalRealLoadPower / apparentS).coerceIn(0.0, 1.0) else null
    val dominantBehavior =
      when {
        abs(totalReactivePower) <= max(1e-12, abs(totalRealLoadPower) * 0.02) -> ReactiveBehavior.RESISTIVE
        totalReactivePower < 0.0 -> ReactiveBehavior.CAPACITIVE
        else -> ReactiveBehavior.INDUCTIVE
      }

    // Also include linearized notes if DC snapshot had non-zero node diagnostics
    if (!dcSnap.converged) {
      limitations += "DC operating point did not fully converge; small-signal bias may be approximate."
    }

    return AcPhasorResult(
      frequencyHz = safeFreq,
      omegaRadPerSec = omega,
      convention = convention,
      sourceComponentId = acSource.id,
      sourceLabel = acSource.label,
      excitationPhasor = excitationPhasor,
      nodePhasors = nodePhasors,
      componentImpedances = componentEntries,
      resonance = computeResonanceInsight(flat.components, safeFreq),
      dominantPhaseCharacter = dominantBehavior,
      totalRealPowerWatts = totalRealLoadPower,
      totalReactivePowerVar = totalReactivePower,
      powerFactor = pf,
      limitations = limitations.distinct(),
      converged = true,
    )
  }

  fun defaultFrequencyFor(project: CircuitProject): Double {
    for (c in project.components) {
      if (c.typeId in acPreferredSources) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        if (def.params.any { it.key == "frequency" }) {
          val f = UnitFormatter.getDouble(def, c.params, "frequency")
          if (f.isFinite() && f > 0.0) return f
        }
      }
    }
    return 1000.0
  }

  private fun computeResonanceInsight(components: List<PlacedComponent>, selectedFreqHz: Double): ResonanceInsight? {
    val crystal = components.firstOrNull { it.typeId == "crystal" }
    if (crystal != null) {
      val def = ComponentCatalog.find("crystal")
      if (def != null) {
        val fs = UnitFormatter.getDouble(def, crystal.params, "frequency").coerceAtLeast(1e3)
        val rs = UnitFormatter.getDouble(def, crystal.params, "esr").coerceAtLeast(1.0)
        val cm = UnitFormatter.getDouble(def, crystal.params, "motionalC").coerceAtLeast(1e-16)
        val lm = 1.0 / ((2.0 * PI * fs).let { it * it } * cm)
        val q = (sqrt(lm / cm) / rs).takeIf { it.isFinite() }
        val rel =
          when {
            abs(selectedFreqHz - fs) / fs <= 0.01 -> "NEAR CRYSTAL SERIES RESONANCE (f ≈ fs)"
            selectedFreqHz < fs -> "BELOW SERIES RESONANCE (f < fs)"
            else -> "ABOVE SERIES RESONANCE (f > fs)"
          }
        return ResonanceInsight(
          resonantFreqHz = fs,
          effectiveInductanceH = lm,
          effectiveCapacitanceF = cm,
          qualityFactor = q,
          relationToSelectedFreq = rel,
        )
      }
    }
    val caps =
      components.filter { it.typeId in capTypes }.mapNotNull { c ->
        val def = ComponentCatalog.find(c.typeId) ?: return@mapNotNull null
        UnitFormatter.getDouble(def, c.params, "capacitance").takeIf { it.isFinite() && it > 0.0 }
      }
    val inds =
      components.filter { it.typeId in indTypes }.mapNotNull { c ->
        val def = ComponentCatalog.find(c.typeId) ?: return@mapNotNull null
        UnitFormatter.getDouble(def, c.params, "inductance").takeIf { it.isFinite() && it > 0.0 }
      }
    if (caps.isEmpty() || inds.isEmpty()) return null

    // Use dominant L and dominant C (or sum when single branch) as resonance indicator
    val lEff = inds.maxOrNull() ?: return null
    val cEff = caps.maxOrNull() ?: return null
    val f0 = 1.0 / (2.0 * PI * sqrt(lEff * cEff))
    val totalR =
      components.filter { it.typeId == "resistor" }.sumOf { c ->
        val def = ComponentCatalog.find(c.typeId) ?: return@sumOf 0.0
        UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(0.0)
      }
    val z0 = sqrt(lEff / cEff)
    val q = if (totalR > 1e-6) (z0 / totalR).takeIf { it.isFinite() } else null
    val rel =
      when {
        abs(selectedFreqHz - f0) / f0 <= 0.05 -> "NEAR RESONANCE (X_L ≈ |X_C|, unity reactive balance)"
        selectedFreqHz < f0 -> "BELOW RESONANCE (f < f₀)"
        else -> "ABOVE RESONANCE (f > f₀)"
      }
    return ResonanceInsight(
      resonantFreqHz = f0,
      effectiveInductanceH = lEff,
      effectiveCapacitanceF = cEff,
      qualityFactor = q,
      relationToSelectedFreq = rel,
    )
  }
}
