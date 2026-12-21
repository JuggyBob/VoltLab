package com.example.math

import com.example.catalog.ComponentCatalog
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.simulation.ConnectivityAnalyzer
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.LinearSystemSolver
import com.example.simulation.SubcircuitExpander
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

enum class MathAnalysisTopic {
  AUTO_OVERVIEW,
  OHMS_LAW,
  SERIES_PARALLEL,
  VOLTAGE_DIVIDER,
  KCL_NODAL,
  KVL_LOOPS,
  THEVENIN_NORTON,
  RC_RL_FILTERS,
}

data class MathDerivationStep(
  val stepNumber: Int,
  val title: String,
  val equationLatex: String,
  val substitutionText: String,
  val resultSummary: String,
  val relatedComponentIds: List<String> = emptyList(),
  val relatedNetIds: List<Int> = emptyList(),
)

data class TheoreticalVsSimulatedRow(
  val quantityLabel: String,
  val targetComponentId: String? = null,
  val targetNetId: Int? = null,
  val theoreticalValue: Double,
  val simulatedValue: Double,
  val unit: String,
  val absoluteDifference: Double,
  /** Null when theoretical denominator is near zero while simulated is non-zero (avoids divide-by-zero). */
  val percentError: Double?,
)

data class MathSolverResult(
  val topic: MathAnalysisTopic,
  val summary: String,
  val steps: List<MathDerivationStep>,
  val comparisons: List<TheoreticalVsSimulatedRow>,
  val limitations: List<String>,
  val availableTopics: List<MathAnalysisTopic>,
)

/**
 * Analytical "Show Your Work" mathematical circuit solver operating directly on VoltLab's real
 * schematic topology, component values, MNA nodal matrices, and [SimulationSnapshot] results.
 */
object CircuitMathSolver {
  private val resistivePassives = setOf("resistor")
  private val dcSourceTypes = setOf("dc_voltage_source", "battery", "battery_pack", "power_rail")
  private val capTypes = setOf("capacitor", "capacitor_ceramic", "capacitor_film", "capacitor_electrolytic", "capacitor_variable")
  private val indTypes = setOf("inductor", "ferrite_bead")
  private val ignoreTypes = setOf("ground", "junction", "test_point", "voltage_probe", "voltmeter", "oscilloscope")
  private val nonlinearOrComplexTypes =
    setOf(
      "diode", "rectifier_diode", "schottky_diode", "zener_diode", "led", "photodiode",
      "varactor_diode", "tvs_diode", "varistor", "polyfuse", "rgb_led", "solar_cell",
      "npn_bjt", "pnp_bjt", "darlington_npn", "phototransistor", "nmos", "pmos", "jfet_n", "pjfet", "igbt",
      "opamp", "comparator", "ina_amp", "timer_555", "vreg_7805", "vreg_7905", "vreg_lm317", "tl431",
      "vcvs", "vccs", "ccvs", "cccs", "crystal", "transformer_ct",
      "scr", "triac", "diac", "bridge_rectifier", "relay_spdt", "ssr_relay", "schmitt_inverter",
      "dip_switch_4", "rotary_switch",
      "gate_and", "gate_or", "gate_not", "gate_nand", "gate_nor", "gate_xor",
      "gate_xnor", "gate_buffer", "arduino_uno", "arduino_nano", "arduino_mega", "esp32",
    )

  fun solve(
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    topic: MathAnalysisTopic = MathAnalysisTopic.AUTO_OVERVIEW,
  ): MathSolverResult {
    val expanded = SubcircuitExpander.expand(project)
    val flat = expanded.flatProject
    val conn = ConnectivityAnalyzer.analyze(flat.components, flat.wires)
    val netOf = conn.netByTerminal

    if (flat.components.none { it.typeId !in ignoreTypes }) {
      return MathSolverResult(
        topic = topic,
        summary = "Add components and ground to generate step-by-step derivations.",
        steps = emptyList(),
        comparisons = emptyList(),
        limitations = listOf("Circuit does not contain solvable electrical branches yet."),
        availableTopics = listOf(MathAnalysisTopic.AUTO_OVERVIEW),
      )
    }

    val limitations = mutableListOf<String>()
    val nonlinearParts = flat.components.filter { it.typeId in nonlinearOrComplexTypes }
    if (nonlinearParts.isNotEmpty()) {
      limitations.add(
        "Non-linear/active devices present (${nonlinearParts.joinToString(", ") { it.label }}). " +
          "Closed-form linear nodal/series equations apply strictly to linear branches; non-linear operating points are solved numerically by VoltLab's Newton-Raphson MNA engine.",
      )
    }
    if (conn.groundNetId == null) {
      limitations.add("No explicit Ground (0 V reference) detected; nodal potentials are unreferenced.")
    }

    val steps = mutableListOf<MathDerivationStep>()
    val comparisons = mutableListOf<TheoreticalVsSimulatedRow>()
    val availableTopics = linkedSetOf(MathAnalysisTopic.AUTO_OVERVIEW)

    fun resistorOhms(c: PlacedComponent): Double? {
      if (c.typeId !in resistivePassives) return null
      val def = ComponentCatalog.find(c.typeId) ?: return null
      return UnitFormatter.getDouble(def, c.params, "resistance").takeIf { it.isFinite() && it > 0.0 }
    }

    fun sourceVolts(c: PlacedComponent): Double? {
      if (c.typeId !in dcSourceTypes) return null
      val def = ComponentCatalog.find(c.typeId) ?: return null
      return UnitFormatter.getDouble(def, c.params, "voltage").takeIf { it.isFinite() }
    }

    fun addComparison(
      label: String,
      compId: String? = null,
      netId: Int? = null,
      theory: Double,
      sim: Double,
      unit: String,
    ) {
      if (!theory.isFinite() || !sim.isFinite()) return
      val diff = abs(theory - sim)
      val pct =
        when {
          abs(theory) > 1e-9 -> (diff / abs(theory)) * 100.0
          abs(sim) <= 1e-9 -> 0.0
          else -> null
        }
      comparisons.add(
        TheoreticalVsSimulatedRow(
          quantityLabel = label,
          targetComponentId = compId,
          targetNetId = netId,
          theoreticalValue = theory,
          simulatedValue = sim,
          unit = unit,
          absoluteDifference = diff,
          percentError = pct,
        ),
      )
    }

    // Detect candidate features in the circuit
    val resistors = flat.components.filter { it.typeId in resistivePassives }
    val dcSources = flat.components.filter { it.typeId in dcSourceTypes }
    val capacitors = flat.components.filter { it.typeId in capTypes }
    val inductors = flat.components.filter { it.typeId in indTypes }

    if (resistors.isNotEmpty()) availableTopics.add(MathAnalysisTopic.OHMS_LAW)
    if (resistors.size >= 2) availableTopics.add(MathAnalysisTopic.SERIES_PARALLEL)
    if (resistors.size >= 2 && dcSources.isNotEmpty()) availableTopics.add(MathAnalysisTopic.VOLTAGE_DIVIDER)
    if (conn.groundNetId != null && conn.netCount >= 2 && nonlinearParts.isEmpty() && resistors.isNotEmpty() && dcSources.isNotEmpty()) {
      availableTopics.add(MathAnalysisTopic.KCL_NODAL)
    }
    if (resistors.isNotEmpty() && dcSources.size == 1 && nonlinearParts.isEmpty()) {
      availableTopics.add(MathAnalysisTopic.KVL_LOOPS)
    }
    if (conn.groundNetId != null && conn.netCount >= 2) {
      availableTopics.add(MathAnalysisTopic.THEVENIN_NORTON)
    }
    if (resistors.isNotEmpty() && (capacitors.isNotEmpty() || inductors.isNotEmpty())) {
      availableTopics.add(MathAnalysisTopic.RC_RL_FILTERS)
    }

    fun wants(t: MathAnalysisTopic): Boolean =
      topic == MathAnalysisTopic.AUTO_OVERVIEW || topic == t

    var stepCounter = 1

    // 1. Series / Parallel Reduction
    if (wants(MathAnalysisTopic.SERIES_PARALLEL) && resistors.size >= 2) {
      // Parallel resistor groups sharing the exact same unordered pair of nets
      val byNetPair =
        resistors.groupBy { r ->
          val a = netOf[r.id to "p1"] ?: -1
          val b = netOf[r.id to "p2"] ?: -1
          if (a <= b) a to b else b to a
        }.filterKeys { it.first >= 0 && it.second >= 0 && it.first != it.second }

      for ((nets, group) in byNetPair) {
        if (group.size >= 2) {
          val vals = group.mapNotNull { r -> resistorOhms(r)?.let { r to it } }
          if (vals.size >= 2) {
            val req = EquivalentCircuitSolver.parallelResistors(vals.map { it.second })
            val symFormula = vals.joinToString(" + ") { "\\frac{1}{${it.first.label}}" }
            val numSub = vals.joinToString(" + ") { "1/${UnitFormatter.formatSI(it.second, "Ω")}" }
            steps.add(
              MathDerivationStep(
                stepNumber = stepCounter++,
                title = "Parallel Resistor Combination (${vals.joinToString(" || ") { it.first.label }})",
                equationLatex = "\\frac{1}{R_{eq}} = $symFormula",
                substitutionText = "1/R_eq = $numSub between Net ${nets.first} and Net ${nets.second}",
                resultSummary = "R_eq = ${UnitFormatter.formatSI(req, "Ω", 3)}",
                relatedComponentIds = vals.map { it.first.id },
                relatedNetIds = listOf(nets.first, nets.second),
              ),
            )
          }
        }
      }

      // Series resistor pairs meeting at a degree-2 junction (only those 2 pins touch that net)
      val netDegree = mutableMapOf<Int, MutableList<Pair<PlacedComponent, String>>>()
      for (c in flat.components) {
        if (c.typeId in ignoreTypes) continue
        val def = ComponentCatalog.find(c.typeId) ?: continue
        for (p in def.pins) {
          val nId = netOf[c.id to p.id] ?: continue
          netDegree.getOrPut(nId) { mutableListOf() }.add(c to p.id)
        }
      }
      val seenSeriesPairs = mutableSetOf<Set<String>>()
      for ((netId, members) in netDegree) {
        if (netId == 0 || members.size != 2) continue
        val c1 = members[0].first
        val c2 = members[1].first
        if (c1.id == c2.id) continue
        if (c1.typeId in resistivePassives && c2.typeId in resistivePassives && seenSeriesPairs.add(setOf(c1.id, c2.id))) {
          val r1 = resistorOhms(c1) ?: continue
          val r2 = resistorOhms(c2) ?: continue
          val req = r1 + r2
          steps.add(
            MathDerivationStep(
              stepNumber = stepCounter++,
              title = "Series Resistor Combination (${c1.label} + ${c2.label})",
              equationLatex = "R_{eq} = ${c1.label} + ${c2.label}",
              substitutionText = "Shared Net $netId carries identical current: ${UnitFormatter.formatSI(r1, "Ω")} + ${UnitFormatter.formatSI(r2, "Ω")}",
              resultSummary = "R_eq = ${UnitFormatter.formatSI(req, "Ω", 3)}",
              relatedComponentIds = listOf(c1.id, c2.id),
              relatedNetIds = listOf(netId),
            ),
          )
        }
      }
    }

    // 2. Voltage Divider Recognition (DC source -> R1 -> Vout -> R2 -> GND)
    if (wants(MathAnalysisTopic.VOLTAGE_DIVIDER) && resistors.size >= 2 && dcSources.isNotEmpty() && conn.groundNetId != null) {
      for (src in dcSources) {
        val vin = sourceVolts(src) ?: continue
        val srcPosPin = if (src.typeId == "power_rail") "vcc" else "pos"
        val srcNegNet = if (src.typeId == "power_rail") 0 else (netOf[src.id to "neg"] ?: -1)
        val srcPosNet = netOf[src.id to srcPosPin] ?: -1
        if (srcPosNet <= 0 || srcNegNet != 0) continue

        for (r1 in resistors) {
          val r1A = netOf[r1.id to "p1"] ?: continue
          val r1B = netOf[r1.id to "p2"] ?: continue
          val midNet =
            when {
              r1A == srcPosNet && r1B != srcPosNet && r1B != 0 -> r1B
              r1B == srcPosNet && r1A != srcPosNet && r1A != 0 -> r1A
              else -> continue
            }
          val r2 =
            resistors.firstOrNull { cand ->
              if (cand.id == r1.id) return@firstOrNull false
              val cA = netOf[cand.id to "p1"]
              val cB = netOf[cand.id to "p2"]
              (cA == midNet && cB == 0) || (cB == midNet && cA == 0)
            } ?: continue
          val r1Val = resistorOhms(r1) ?: continue
          val r2Val = resistorOhms(r2) ?: continue
          val divRes = EquivalentCircuitSolver.solveVoltageDivider(vin, r1Val, r2Val)
          val vSim = snapshot.nodeVoltages[midNet]
          steps.add(
            MathDerivationStep(
              stepNumber = stepCounter++,
              title = "Voltage Divider (${r1.label} & ${r2.label} at Net $midNet)",
              equationLatex = "V_{out} = V_{in} \\cdot \\frac{${r2.label}}{${r1.label} + ${r2.label}}",
              substitutionText =
                "V(Net $midNet) = ${fmt(vin, "V")} · ${UnitFormatter.formatSI(r2Val, "Ω")} / (${UnitFormatter.formatSI(r1Val, "Ω")} + ${UnitFormatter.formatSI(r2Val, "Ω")})" +
                  " (unloaded ideal divider)",
              resultSummary = "V_out (theoretical unloaded) = ${UnitFormatter.formatSI(divRes.vOutVolts, "V", 3)}",
              relatedComponentIds = listOf(src.id, r1.id, r2.id),
              relatedNetIds = listOf(midNet),
            ),
          )
          if (vSim != null) {
            addComparison(
              label = "Divider V(Net $midNet)",
              netId = midNet,
              theory = divRes.vOutVolts,
              sim = vSim,
              unit = "V",
            )
          }
          break
        }
      }
    }

    // 3. KCL & Linear Nodal Analysis Matrix (pure linear resistive + DC source network)
    if (wants(MathAnalysisTopic.KCL_NODAL) && conn.groundNetId != null && conn.netCount >= 2 && nonlinearParts.isEmpty() && resistors.isNotEmpty() && dcSources.isNotEmpty()) {
      solveLinearNodalSteps(
        components = flat.components,
        netOf = netOf,
        nNets = conn.netCount,
        snapshot = snapshot,
        startStep = stepCounter,
        onAddComparison = { lbl, netId, th, sm -> addComparison(lbl, netId = netId, theory = th, sim = sm, unit = "V") },
      )?.let { (nodalSteps, nextCounter) ->
        steps.addAll(nodalSteps)
        stepCounter = nextCounter
      }
    } else if (topic == MathAnalysisTopic.KCL_NODAL && nonlinearParts.isNotEmpty()) {
      limitations.add("Full symbolic linear KCL matrix skipped because circuit contains non-linear/active elements.")
    }

    // 4. KVL Single-Loop Equation (when circuit is a clean single DC loop)
    if (wants(MathAnalysisTopic.KVL_LOOPS) && dcSources.size == 1 && nonlinearParts.isEmpty() && resistors.isNotEmpty()) {
      val src = dcSources.first()
      val vSrc = sourceVolts(src)
      val allPassives = resistors.mapNotNull { r -> resistorOhms(r)?.let { r to it } }
      val allSeriesNetDegreesOk =
        (1..conn.netCount).all { nid ->
          val count =
            flat.components.filter { it.typeId !in ignoreTypes }.sumOf { c ->
              val def = ComponentCatalog.find(c.typeId) ?: return@sumOf 0
              def.pins.count { p -> netOf[c.id to p.id] == nid }
            }
          count == 2 || nid == 0
        }
      if (vSrc != null && allSeriesNetDegreesOk && allPassives.isNotEmpty()) {
        val rSum = allPassives.sumOf { it.second }
        val iLoop = vSrc / rSum
        val rExpr = allPassives.joinToString(" + ") { it.first.label }
        steps.add(
          MathDerivationStep(
            stepNumber = stepCounter++,
            title = "Kirchhoff's Voltage Law (Single Loop)",
            equationLatex = "\\Sigma V = ${src.label} - I \\cdot ($rExpr) = 0",
            substitutionText = "I = ${fmt(vSrc, "V")} / (${allPassives.joinToString(" + ") { UnitFormatter.formatSI(it.second, "Ω") }}) = ${fmt(vSrc, "V")} / ${UnitFormatter.formatSI(rSum, "Ω")}",
            resultSummary = "I_loop = ${UnitFormatter.formatSI(iLoop, "A", 3)}",
            relatedComponentIds = listOf(src.id) + allPassives.map { it.first.id },
          ),
        )
        val firstR = allPassives.first().first
        snapshot.componentStates[firstR.id]?.branchCurrentAmps?.let { simI ->
          addComparison(
            label = "Loop Current I(${firstR.label})",
            compId = firstR.id,
            theory = iLoop,
            sim = abs(simI),
            unit = "A",
          )
        }
      } else if (topic == MathAnalysisTopic.KVL_LOOPS) {
        limitations.add("Circuit has multiple meshes or branches; use KCL Nodal Analysis for multi-node networks.")
      }
    }

    // 5. Ohm's Law per Resistor (using node potentials from snapshot or analytical KCL)
    if (wants(MathAnalysisTopic.OHMS_LAW) && resistors.isNotEmpty()) {
      for (r in resistors.take(8)) {
        val rVal = resistorOhms(r) ?: continue
        val n1 = netOf[r.id to "p1"] ?: continue
        val n2 = netOf[r.id to "p2"] ?: continue
        val v1 = snapshot.nodeVoltages[n1] ?: continue
        val v2 = snapshot.nodeVoltages[n2] ?: continue
        val vDrop = abs(v1 - v2)
        val iCalc = vDrop / rVal
        val pCalc = vDrop * iCalc
        steps.add(
          MathDerivationStep(
            stepNumber = stepCounter++,
            title = "Ohm's Law & Power on ${r.label}",
            equationLatex = "I_{${r.label}} = \\frac{|V_{N$n1} - V_{N$n2}|}{R}, \\quad P = V \\cdot I",
            substitutionText = "I = |${fmt(v1, "V")} - ${fmt(v2, "V")}| / ${UnitFormatter.formatSI(rVal, "Ω")} = ${fmt(vDrop, "V")} / ${UnitFormatter.formatSI(rVal, "Ω")}",
            resultSummary = "I = ${UnitFormatter.formatSI(iCalc, "A", 3)} • P = ${UnitFormatter.formatSI(pCalc, "W", 3)}",
            relatedComponentIds = listOf(r.id),
            relatedNetIds = listOf(n1, n2),
          ),
        )
        snapshot.componentStates[r.id]?.let { st ->
          addComparison(
            label = "Current I(${r.label})",
            compId = r.id,
            theory = iCalc,
            sim = abs(st.branchCurrentAmps),
            unit = "A",
          )
        }
      }
    }

    // 6. Thevenin & Norton Equivalent
    if (wants(MathAnalysisTopic.THEVENIN_NORTON) && conn.groundNetId != null && conn.netCount >= 2) {
      val targetNet =
        flat.components.firstOrNull { it.typeId == "voltage_probe" }?.let { netOf[it.id to "p"] }?.takeIf { it > 0 }
          ?: flat.components.firstOrNull { it.typeId == "opamp" }?.let { netOf[it.id to "out"] }?.takeIf { it > 0 }
          ?: (1..conn.netCount).lastOrNull { it != conn.groundNetId }
      if (targetNet != null && targetNet > 0) {
        val th = EquivalentCircuitSolver.computeTheveninNorton(project, targetNet, 0)
        if (!th.isOpenCircuit) {
          steps.add(
            MathDerivationStep(
              stepNumber = stepCounter++,
              title = "Thevenin & Norton Equivalent at Net $targetNet vs GND",
              equationLatex = "R_{th} = \\frac{V_{test}}{I_{test}}, \\quad I_N = \\frac{V_{th}}{R_{th}}",
              substitutionText = "Open-circuit V_th = ${UnitFormatter.formatSI(th.vThVolts, "V", 3)}; deactivating independent sources gives R_th = ${UnitFormatter.formatSI(th.rThOhms, "Ω", 3)}",
              resultSummary = "V_th = ${UnitFormatter.formatSI(th.vThVolts, "V", 3)}, R_th = ${UnitFormatter.formatSI(th.rThOhms, "Ω", 3)}, I_N = ${UnitFormatter.formatSI(th.iNortonAmps, "A", 3)}",
              relatedNetIds = listOf(targetNet),
            ),
          )
        }
      }
    }

    // 7. RC / RL Time Constant & -3 dB Cutoff
    if (wants(MathAnalysisTopic.RC_RL_FILTERS) && resistors.isNotEmpty() && (capacitors.isNotEmpty() || inductors.isNotEmpty())) {
      for (c in capacitors.take(4)) {
        val capDef = ComponentCatalog.find(c.typeId) ?: continue
        val cVal = UnitFormatter.getDouble(capDef, c.params, "capacitance").takeIf { it > 0.0 } ?: continue
        val cNets = setOf(netOf[c.id to "p1"], netOf[c.id to "p2"]).filterNotNull()
        val coupledR =
          resistors.firstOrNull { r ->
            val rNets = setOf(netOf[r.id to "p1"], netOf[r.id to "p2"])
            cNets.any { it > 0 && it in rNets }
          } ?: resistors.firstOrNull()
        val rVal = coupledR?.let { resistorOhms(it) } ?: continue
        val rc = EquivalentCircuitSolver.solveRcFilter(rVal, cVal)
        steps.add(
          MathDerivationStep(
            stepNumber = stepCounter++,
            title = "RC Time Constant & Cutoff (${coupledR.label} · ${c.label})",
            equationLatex = "\\tau = R \\cdot C, \\quad f_c = \\frac{1}{2\\pi R C}",
            substitutionText = "τ = ${UnitFormatter.formatSI(rVal, "Ω")} × ${UnitFormatter.formatSI(cVal, "F")}",
            resultSummary = "τ = ${UnitFormatter.formatSI(rc.tauSec, "s", 3)} • f_c = ${UnitFormatter.formatSI(rc.cutoffHz, "Hz", 3)}",
            relatedComponentIds = listOf(coupledR.id, c.id),
          ),
        )
      }
      for (l in inductors.take(4)) {
        val indDef = ComponentCatalog.find(l.typeId) ?: continue
        val lVal = UnitFormatter.getDouble(indDef, l.params, "inductance").takeIf { it > 0.0 } ?: continue
        val lNets = setOf(netOf[l.id to "p1"], netOf[l.id to "p2"]).filterNotNull()
        val coupledR =
          resistors.firstOrNull { r ->
            val rNets = setOf(netOf[r.id to "p1"], netOf[r.id to "p2"])
            lNets.any { it > 0 && it in rNets }
          } ?: resistors.firstOrNull()
        val rVal = coupledR?.let { resistorOhms(it) } ?: continue
        val tau = lVal / rVal
        val fc = rVal / (2.0 * PI * lVal)
        steps.add(
          MathDerivationStep(
            stepNumber = stepCounter++,
            title = "RL Time Constant & Cutoff (${l.label} / ${coupledR.label})",
            equationLatex = "\\tau = \\frac{L}{R}, \\quad f_c = \\frac{R}{2\\pi L}",
            substitutionText = "τ = ${UnitFormatter.formatSI(lVal, "H")} / ${UnitFormatter.formatSI(rVal, "Ω")}",
            resultSummary = "τ = ${UnitFormatter.formatSI(tau, "s", 3)} • f_c = ${UnitFormatter.formatSI(fc, "Hz", 3)}",
            relatedComponentIds = listOf(coupledR.id, l.id),
          ),
        )
      }
    }

    val summaryText =
      if (steps.isEmpty()) {
        "No closed-form analytical equations apply cleanly to the selected topic for this topology."
      } else {
        "Generated ${steps.size} analytical derivation step(s) and ${comparisons.size} theory-vs-simulation check(s)."
      }

    return MathSolverResult(
      topic = topic,
      summary = summaryText,
      steps = steps,
      comparisons = comparisons.distinctBy { it.quantityLabel },
      limitations = limitations,
      availableTopics = availableTopics.toList(),
    )
  }

  private fun solveLinearNodalSteps(
    components: List<PlacedComponent>,
    netOf: Map<Pair<String, String>, Int>,
    nNets: Int,
    snapshot: SimulationSnapshot,
    startStep: Int,
    onAddComparison: (String, Int, Double, Double) -> Unit,
  ): Pair<List<MathDerivationStep>, Int>? {
    if (nNets <= 0 || nNets > 8) return null
    val knownVoltages = mutableMapOf<Int, Double>(0 to 0.0)
    // Assign fixed node voltages for ground-referenced ideal DC voltage sources so pure KCL stays clean
    val floatSources = mutableListOf<PlacedComponent>()
    for (c in components) {
      if (c.typeId !in dcSourceTypes) continue
      val def = ComponentCatalog.find(c.typeId) ?: continue
      val v = UnitFormatter.getDouble(def, c.params, "voltage")
      val pPin = if (c.typeId == "power_rail") "vcc" else "pos"
      val nP = netOf[c.id to pPin] ?: -1
      val nN = if (c.typeId == "power_rail") 0 else (netOf[c.id to "neg"] ?: -1)
      if (nP > 0 && nN == 0) {
        knownVoltages[nP] = v
      } else if (nN > 0 && nP == 0) {
        knownVoltages[nN] = -v
      } else {
        floatSources.add(c)
      }
    }
    if (floatSources.isNotEmpty()) return null // Use full MNA for ungrounded/floating sources

    val unknownNets = (1..nNets).filter { it !in knownVoltages }
    if (unknownNets.isEmpty()) return null

    val m = unknownNets.size
    val idxOfNet = unknownNets.withIndex().associate { (i, n) -> n to i }
    val gMat = Array(m) { DoubleArray(m) }
    val iVec = DoubleArray(m)
    val kclTerms = Array(m) { mutableListOf<String>() }

    for (c in components) {
      if (c.typeId in resistivePassives) {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val r = UnitFormatter.getDouble(def, c.params, "resistance").coerceAtLeast(1e-3)
        val g = 1.0 / r
        val n1 = netOf[c.id to "p1"] ?: -1
        val n2 = netOf[c.id to "p2"] ?: -1
        if (n1 < 0 || n2 < 0 || n1 == n2) continue
        val i1 = idxOfNet[n1]
        val i2 = idxOfNet[n2]
        if (i1 != null) {
          val rhsTerm = if (n2 in knownVoltages) knownVoltages[n2]!! * g else 0.0
          gMat[i1][i1] += g
          if (i2 != null) gMat[i1][i2] -= g
          iVec[i1] += rhsTerm
          val vOther = if (n2 == 0) "0" else if (n2 in knownVoltages) fmt(knownVoltages[n2]!!, "V") else "V_{$n2}"
          kclTerms[i1].add("\\frac{V_{$n1} - $vOther}{${c.label}}")
        }
        if (i2 != null) {
          val rhsTerm = if (n1 in knownVoltages) knownVoltages[n1]!! * g else 0.0
          gMat[i2][i2] += g
          if (i1 != null) gMat[i2][i1] -= g
          iVec[i2] += rhsTerm
          val vOther = if (n1 == 0) "0" else if (n1 in knownVoltages) fmt(knownVoltages[n1]!!, "V") else "V_{$n1}"
          kclTerms[i2].add("\\frac{V_{$n2} - $vOther}{${c.label}}")
        }
      } else if (c.typeId == "dc_current_source") {
        val def = ComponentCatalog.find(c.typeId) ?: continue
        val iSrc = UnitFormatter.getDouble(def, c.params, "current")
        val nOut = netOf[c.id to "out"] ?: -1
        val nIn = netOf[c.id to "in"] ?: -1
        idxOfNet[nOut]?.let { i ->
          iVec[i] += iSrc
          kclTerms[i].add("-${c.label}")
        }
        idxOfNet[nIn]?.let { i ->
          iVec[i] -= iSrc
          kclTerms[i].add("+${c.label}")
        }
      }
    }

    val sol = LinearSystemSolver.solveReal(gMat, iVec) ?: return null
    val steps = mutableListOf<MathDerivationStep>()
    var counter = startStep

    unknownNets.forEachIndexed { idx, nid ->
      val eq = kclTerms[idx].joinToString(" + ").ifEmpty { "0" }
      val vTheory = sol[idx]
      steps.add(
        MathDerivationStep(
          stepNumber = counter++,
          title = "KCL Nodal Equation at Net $nid",
          equationLatex = "$eq = 0",
          substitutionText =
            "Conductance row G[$idx]: " +
              (0 until m).joinToString(", ") { j -> "V${unknownNets[j]}·${fmtSci(gMat[idx][j])}" } +
              " = ${fmtSci(iVec[idx])} A",
          resultSummary = "V(Net $nid) = ${UnitFormatter.formatSI(vTheory, "V", 4)}",
          relatedNetIds = listOf(nid),
        ),
      )
      snapshot.nodeVoltages[nid]?.let { vSim ->
        onAddComparison("KCL V(Net $nid)", nid, vTheory, vSim)
      }
    }

    return steps to counter
  }

  private fun fmt(v: Double, unit: String): String = UnitFormatter.formatSI(v, unit, 3)

  private fun fmtSci(v: Double): String =
    if (abs(v) < 1e-12) "0" else String.format(Locale.US, "%.4g", v)
}
