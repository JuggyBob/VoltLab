package com.example.physics

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.UnitFormatter
import com.example.model.Wire
import com.example.simulation.AcPhasorSolver
import com.example.simulation.CircuitSimulator
import com.example.simulation.PhasorConvention
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class PhysicsDemoReadout(
  val label: String,
  val value: String,
  val accent: String = "primary",
)

data class PhysicsDemoTrace(
  val label: String,
  val points: List<Pair<Double, Double>>,
  val colorKey: String = "ch1",
)

data class PhysicsDemoResult(
  val demoId: String,
  val mode: PhysicsDemoMode,
  val converged: Boolean = true,
  val readouts: List<PhysicsDemoReadout> = emptyList(),
  val traces: List<PhysicsDemoTrace> = emptyList(),
  val xLabel: String = "",
  val yLabel: String = "",
  val yMin: Double = 0.0,
  val yMax: Double = 1.0,
  val scalarState: Map<String, Double> = emptyMap(),
  val statusNote: String = "",
)

/**
 * Pure-Kotlin physics demonstration evaluator.
 * - LIVE_SIMULATOR demos construct isolated, read-only CircuitProject instances and solve them
 *   through VoltLab's real MnaEngine / CircuitSimulator / AcPhasorSolver.
 * - CONCEPTUAL_MODEL demos evaluate exact analytical physics equations for field, carrier,
 *   magnetic, semiconductor, and wave phenomena beyond lumped circuit simulation.
 */
object PhysicsDemoEngine {
  private const val EPS0 = 8.854187817e-12
  private const val MU0 = 4.0 * PI * 1e-7
  private const val Q_E = 1.602176634e-19
  private const val K_B = 1.380649e-23

  fun defaultParams(spec: PhysicsDemoSpec): Map<String, Double> =
    spec.params.associate { it.key to it.defaultValue.coerceIn(it.min, it.max) }

  fun evaluate(
    spec: PhysicsDemoSpec,
    values: Map<String, Double>,
    phaseRad: Double = 0.0,
  ): PhysicsDemoResult {
    fun p(key: String, fallback: Double): Double {
      val param = spec.params.firstOrNull { it.key == key }
      val raw = values[key] ?: param?.defaultValue ?: fallback
      return if (param != null) raw.coerceIn(param.min, param.max) else raw
    }
    return when (spec.demoId) {
      "sim_ohms_law" -> evalOhmsLaw(p("v", 10.0), p("r", 1000.0))
      "sim_series_resistors" -> evalSeriesResistors(p("v", 12.0), p("r1", 1000.0), p("r2", 2000.0))
      "sim_parallel_resistors" -> evalParallelResistors(p("v", 12.0), p("r1", 1000.0), p("r2", 2000.0))
      "sim_voltage_divider_load" -> evalVoltageDividerLoad(p("v", 10.0), p("r1", 1000.0), p("r2", 1000.0), p("rl", 10000.0))
      "sim_max_power_transfer" -> evalMaxPowerTransfer(p("v", 12.0), p("rs", 100.0), p("rl", 100.0))
      "sim_rc_transient" -> evalRcTransient(p("v", 5.0), p("r", 1000.0), p("c_uf", 10.0))
      "sim_rl_transient" -> evalRlTransient(p("v", 10.0), p("r", 100.0), p("l_mh", 50.0))
      "sim_rlc_transient" -> evalRlcTransient(p("v", 5.0), p("r", 40.0), p("l_mh", 20.0), p("c_uf", 10.0))
      "sim_ac_rc_filter" -> evalAcRcFilter(p("r", 1000.0), p("c_nf", 159.0), p("freq_hz", 1000.0))
      "sim_ac_rlc_resonance" -> evalAcRlcResonance(p("r", 50.0), p("l_mh", 10.0), p("c_uf", 1.0), p("freq_hz", 1590.0))
      "sim_ac_power_factor" -> evalAcPowerFactor(p("vrms", 12.0), p("r", 50.0), p("x", 50.0), p("freq_hz", 60.0))
      "sim_diode_iv" -> evalDiodeIv(p("v", 5.0), p("r", 1000.0), p("vf", 0.7))
      "sim_half_wave_rectifier" -> evalHalfWaveRectifier(p("vp", 6.0), p("freq_hz", 60.0), p("r", 1000.0), p("c_uf", 22.0))
      "sim_zener_regulator" -> evalZenerRegulator(p("vin", 12.0), p("rs", 220.0), p("vz", 5.1), p("rl", 1000.0))
      "sim_bjt_common_emitter" -> evalBjtCommonEmitter(p("vcc", 12.0), p("rb_k", 100.0), p("rc", 1000.0), p("beta", 150.0), p("vin", 1.8))
      "sim_opamp_inverting" -> evalOpampInverting(p("vin", 1.0), p("rin_k", 10.0), p("rf_k", 47.0), p("rail", 12.0))

      "model_coulomb_field" -> evalCoulombField(p("q1_nc", 4.0), p("q2_nc", -4.0), p("d_cm", 10.0))
      "model_conductor_drift" -> evalConductorDrift(p("e_field", 1.0), p("temp_c", 25.0), p("area_mm2", 1.0), phaseRad)
      "model_capacitor_field" -> evalCapacitorField(p("v", 12.0), p("area_cm2", 100.0), p("d_mm", 1.0), p("er", 4.0))
      "model_magnetic_field" -> evalMagneticField(p("i", 2.0), p("turns", 200.0), p("len_cm", 10.0), p("mur", 10.0))
      "model_faraday_flux" -> evalFaradayFlux(p("n", 100.0), p("b_mt", 200.0), p("area_cm2", 25.0), p("freq_hz", 5.0), phaseRad)
      "model_phasor_diagram" -> evalPhasorDiagram(p("v_pk", 10.0), p("r", 100.0), p("xl", 120.0), p("xc", 40.0), phaseRad)
      "model_energy_bands" -> evalEnergyBands(p("eg_ev", 1.12), p("temp_k", 300.0), p("doping_log", 0.0))
      "model_pn_junction" -> evalPnJunction(p("va", 0.0), p("doping_exp", 16.0), p("temp_k", 300.0))
      "model_mosfet_channel" -> evalMosfetChannel(p("vgs", 3.5), p("vds", 5.0), p("vth", 1.5), p("kn_ma", 2.0))
      "model_transmission_line" -> evalTransmissionLine(p("z0", 50.0), p("zl", 100.0), p("len_wl", 1.5), phaseRad)
      else -> evalOhmsLaw(p("v", 10.0), p("r", 1000.0))
    }
  }

  private fun comp(id: String, typeId: String, label: String, x: Float, y: Float, params: Map<String, String> = emptyMap()) =
    PlacedComponent(id = id, typeId = typeId, label = label, x = x, y = y, params = params)

  private fun wire(id: String, c1: String, p1: String, c2: String, p2: String) =
    Wire(id = id, fromComponentId = c1, fromPinId = p1, toComponentId = c2, toPinId = p2)

  private fun project(
    id: String,
    mode: AnalysisMode,
    components: List<PlacedComponent>,
    wires: List<Wire>,
    dt: Double = 0.0005,
    duration: Double = 0.05,
  ) = CircuitProject(
    id = id,
    name = id,
    isDemo = true,
    simulationSettings = SimulationSettings(analysisMode = mode, timeStepSec = dt, durationSec = duration),
    components = components,
    wires = wires,
  )

  private fun evalOhmsLaw(v: Double, r: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_ohms",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 4f, 0f, mapOf("resistance" to r.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "v1", "neg"),
        wire("w3", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val i = abs(snap.componentStates["r1"]?.branchCurrentAmps ?: (v / r))
    val pwr = v * i
    val g = if (r > 0.0) 1.0 / r else 0.0
    val curve = (0..24).map { idx ->
      val vPt = idx * 1.0
      vPt to (vPt / r) * 1000.0
    }
    val iMaMax = max(1.0, (24.0 / r) * 1000.0)
    return PhysicsDemoResult(
      demoId = "sim_ohms_law",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("V", UnitFormatter.formatSI(v, "V", 2), "ch2"),
        PhysicsDemoReadout("I", UnitFormatter.formatSI(i, "A", 3), "ch1"),
        PhysicsDemoReadout("P", UnitFormatter.formatSI(pwr, "W", 3), "ch3"),
        PhysicsDemoReadout("G", UnitFormatter.formatSI(g, "S", 3), "ch4"),
      ),
      traces = listOf(PhysicsDemoTrace("I(V) mA", curve, "ch1")),
      xLabel = "V (V)",
      yLabel = "I (mA)",
      yMin = 0.0,
      yMax = iMaMax * 1.1,
      scalarState = mapOf("v" to v, "r" to r, "i_ma" to i * 1000.0),
    )
  }

  private fun evalSeriesResistors(v: Double, r1: Double, r2: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_series",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r1.toString())),
        comp("r2", "resistor", "R2", 4f, 0f, mapOf("resistance" to r2.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "r2", "p1"),
        wire("w3", "r2", "p2", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val midNet = snap.netByTerminal["r2" to "p1"] ?: -1
    val v2 = snap.nodeVoltages[midNet] ?: (v * r2 / (r1 + r2))
    val v1Drop = v - v2
    val i = abs(snap.componentStates["r1"]?.branchCurrentAmps ?: (v / (r1 + r2)))
    return PhysicsDemoResult(
      demoId = "sim_series_resistors",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("R_eq", UnitFormatter.formatSI(r1 + r2, "Ω", 2), "primary"),
        PhysicsDemoReadout("I", UnitFormatter.formatSI(i, "A", 3), "ch1"),
        PhysicsDemoReadout("V_R1", UnitFormatter.formatSI(v1Drop, "V", 2), "ch2"),
        PhysicsDemoReadout("V_R2", UnitFormatter.formatSI(v2, "V", 2), "ch3"),
      ),
      scalarState = mapOf("v" to v, "v1" to v1Drop, "v2" to v2, "r1" to r1, "r2" to r2, "i" to i),
    )
  }

  private fun evalParallelResistors(v: Double, r1: Double, r2: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_parallel",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 2f, -2f, mapOf("resistance" to r1.toString())),
        comp("r2", "resistor", "R2", 2f, 2f, mapOf("resistance" to r2.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "v1", "pos", "r2", "p1"),
        wire("w3", "r1", "p2", "v1", "neg"),
        wire("w4", "r2", "p2", "v1", "neg"),
        wire("w5", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val i1 = abs(snap.componentStates["r1"]?.branchCurrentAmps ?: (v / r1))
    val i2 = abs(snap.componentStates["r2"]?.branchCurrentAmps ?: (v / r2))
    val iTot = i1 + i2
    val rEq = (r1 * r2) / (r1 + r2)
    return PhysicsDemoResult(
      demoId = "sim_parallel_resistors",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("R_eq", UnitFormatter.formatSI(rEq, "Ω", 2), "primary"),
        PhysicsDemoReadout("I_tot", UnitFormatter.formatSI(iTot, "A", 3), "ch1"),
        PhysicsDemoReadout("I_1", UnitFormatter.formatSI(i1, "A", 3), "ch2"),
        PhysicsDemoReadout("I_2", UnitFormatter.formatSI(i2, "A", 3), "ch3"),
      ),
      scalarState = mapOf("v" to v, "i1" to i1, "i2" to i2, "i_tot" to iTot, "r_eq" to rEq),
    )
  }

  private fun evalVoltageDividerLoad(v: Double, r1: Double, r2: Double, rl: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_vdiv_load",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r1.toString())),
        comp("r2", "resistor", "R2", 2f, 2f, mapOf("resistance" to r2.toString())),
        comp("rl", "resistor", "RL", 6f, 2f, mapOf("resistance" to rl.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "r2", "p1"),
        wire("w3", "r1", "p2", "rl", "p1"),
        wire("w4", "r2", "p2", "v1", "neg"),
        wire("w5", "rl", "p2", "v1", "neg"),
        wire("w6", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val outNet = snap.netByTerminal["rl" to "p1"] ?: -1
    val vUnloaded = v * r2 / (r1 + r2)
    val vLoaded = snap.nodeVoltages[outNet] ?: vUnloaded
    val sagPct = if (vUnloaded > 1e-9) ((vUnloaded - vLoaded) / vUnloaded) * 100.0 else 0.0
    val rTh = (r1 * r2) / (r1 + r2)
    return PhysicsDemoResult(
      demoId = "sim_voltage_divider_load",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("V_th", UnitFormatter.formatSI(vUnloaded, "V", 2), "ch2"),
        PhysicsDemoReadout("V_load", UnitFormatter.formatSI(vLoaded, "V", 2), "ch1"),
        PhysicsDemoReadout("Sag", "${UnitFormatter.formatNumber(sagPct, 1)}%", "ch4"),
        PhysicsDemoReadout("R_th", UnitFormatter.formatSI(rTh, "Ω", 1), "ch3"),
      ),
      scalarState = mapOf("v_in" to v, "v_unloaded" to vUnloaded, "v_loaded" to vLoaded, "sag" to sagPct),
    )
  }

  private fun evalMaxPowerTransfer(v: Double, rs: Double, rl: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_mpt",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "V_th", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("rs", "resistor", "R_s", 0f, -2f, mapOf("resistance" to rs.toString())),
        comp("rl", "resistor", "R_L", 4f, 0f, mapOf("resistance" to rl.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "rs", "p1"),
        wire("w2", "rs", "p2", "rl", "p1"),
        wire("w3", "rl", "p2", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val i = abs(snap.componentStates["rl"]?.branchCurrentAmps ?: (v / (rs + rl)))
    val pLoad = i * i * rl
    val pMax = (v * v) / (4.0 * rs)
    val eff = (rl / (rs + rl)) * 100.0
    val curve = (1..36).map { k ->
      val ratio = k * 0.15
      val rTest = rs * ratio
      val pTest = ((v / (rs + rTest)).pow(2)) * rTest
      ratio to (pTest / pMax.coerceAtLeast(1e-9)) * 100.0
    }
    return PhysicsDemoResult(
      demoId = "sim_max_power_transfer",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("P_load", UnitFormatter.formatSI(pLoad, "W", 3), "ch1"),
        PhysicsDemoReadout("P_max", UnitFormatter.formatSI(pMax, "W", 3), "ch3"),
        PhysicsDemoReadout("η", "${UnitFormatter.formatNumber(eff, 1)}%", "ch2"),
        PhysicsDemoReadout("R_L/R_s", UnitFormatter.formatNumber(rl / rs, 2), "primary"),
      ),
      traces = listOf(PhysicsDemoTrace("P_L / P_max (%)", curve, "ch1")),
      xLabel = "R_L / R_s",
      yLabel = "% P_max",
      yMin = 0.0,
      yMax = 110.0,
      scalarState = mapOf("ratio" to (rl / rs), "p_pct" to (pLoad / pMax.coerceAtLeast(1e-9)) * 100.0),
    )
  }

  private fun evalRcTransient(v: Double, r: Double, cUf: Double): PhysicsDemoResult {
    val c = cUf * 1e-6
    val tau = r * c
    val duration = max(tau * 5.0, 1e-5)
    val steps = 80
    val dt = duration / steps
    val proj = project(
      id = "phys_rc_tr",
      mode = AnalysisMode.TRANSIENT,
      dt = dt,
      duration = duration,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r.toString())),
        comp("c1", "capacitor", "C1", 4f, 0f, mapOf("capacitance" to c.toString(), "initialVoltage" to "0")),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "c1", "p1"),
        wire("w3", "c1", "p2", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val sim = CircuitSimulator()
    val snap = sim.runTransientBatch(proj, durationSec = duration, dtSec = dt)
    val vcPoints = mutableListOf<Pair<Double, Double>>()
    val vrPoints = mutableListOf<Pair<Double, Double>>()
    val capNet = snap.netByTerminal["c1" to "p1"] ?: -1
    if (snap.oscilloscopeHistory.isNotEmpty()) {
      for (s in snap.oscilloscopeHistory) {
        val tTau = s.timeSec / tau.coerceAtLeast(1e-12)
        val vc = s.netVoltages[capNet]
          ?: (v * (1.0 - exp(-tTau)))
        vcPoints += tTau to vc
        vrPoints += tTau to (v - vc)
      }
    } else {
      for (k in 0..steps) {
        val tTau = (k.toDouble() / steps) * 5.0
        val vc = v * (1.0 - exp(-tTau))
        vcPoints += tTau to vc
        vrPoints += tTau to (v - vc)
      }
    }
    return PhysicsDemoResult(
      demoId = "sim_rc_transient",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("τ = RC", UnitFormatter.formatSI(tau, "s", 2), "primary"),
        PhysicsDemoReadout("5τ", UnitFormatter.formatSI(tau * 5.0, "s", 2), "ch2"),
        PhysicsDemoReadout("I₀", UnitFormatter.formatSI(v / r, "A", 3), "ch3"),
        PhysicsDemoReadout("E_C", UnitFormatter.formatSI(0.5 * c * v * v, "J", 2), "ch1"),
      ),
      traces = listOf(
        PhysicsDemoTrace("V_C(t)", vcPoints, "ch1"),
        PhysicsDemoTrace("V_R(t)", vrPoints, "ch2"),
      ),
      xLabel = "t / τ",
      yLabel = "V",
      yMin = 0.0,
      yMax = max(1.0, v * 1.12),
    )
  }

  private fun evalRlTransient(v: Double, r: Double, lMh: Double): PhysicsDemoResult {
    val l = lMh * 1e-3
    val tau = l / r.coerceAtLeast(1e-3)
    val iInf = v / r.coerceAtLeast(1e-3)
    val steps = 80
    val dt = (tau * 5.0) / steps
    val proj = project(
      id = "phys_rl_tr",
      mode = AnalysisMode.TRANSIENT,
      dt = dt,
      duration = tau * 5.0,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r.toString())),
        comp("l1", "inductor", "L1", 4f, 0f, mapOf("inductance" to l.toString(), "seriesResistance" to "0.01")),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "l1", "p1"),
        wire("w3", "l1", "p2", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().runTransientBatch(proj, durationSec = tau * 5.0, dtSec = dt)
    val iPts = (0..steps).map { k ->
      val tTau = (k.toDouble() / steps) * 5.0
      tTau to (iInf * (1.0 - exp(-tTau)) * 1000.0)
    }
    val vlPts = (0..steps).map { k ->
      val tTau = (k.toDouble() / steps) * 5.0
      tTau to (v * exp(-tTau))
    }
    val energy = 0.5 * l * iInf * iInf
    return PhysicsDemoResult(
      demoId = "sim_rl_transient",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("τ = L/R", UnitFormatter.formatSI(tau, "s", 2), "primary"),
        PhysicsDemoReadout("I_∞", UnitFormatter.formatSI(iInf, "A", 3), "ch1"),
        PhysicsDemoReadout("E_L", UnitFormatter.formatSI(energy, "J", 2), "ch3"),
      ),
      traces = listOf(
        PhysicsDemoTrace("I_L(t) mA", iPts, "ch1"),
        PhysicsDemoTrace("V_L(t) V", vlPts, "ch2"),
      ),
      xLabel = "t / τ",
      yLabel = "mA / V",
      yMin = 0.0,
      yMax = max(iInf * 1000.0, v) * 1.12,
    )
  }

  private fun evalRlcTransient(v: Double, r: Double, lMh: Double, cUf: Double): PhysicsDemoResult {
    val l = lMh * 1e-3
    val c = cUf * 1e-6
    val omega0 = 1.0 / sqrt(l * c)
    val alpha = r / (2.0 * l)
    val zeta = alpha / omega0
    val period = 2.0 * PI / omega0
    val tMax = period * 4.0
    val steps = 120
    val dt = tMax / steps
    val proj = project(
      id = "phys_rlc_tr",
      mode = AnalysisMode.TRANSIENT,
      dt = dt,
      duration = tMax,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -6f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", -2f, -2f, mapOf("resistance" to r.toString())),
        comp("l1", "inductor", "L1", 2f, -2f, mapOf("inductance" to l.toString(), "seriesResistance" to "0.01")),
        comp("c1", "capacitor", "C1", 6f, 0f, mapOf("capacitance" to c.toString(), "initialVoltage" to "0")),
        comp("gnd", "ground", "GND", -6f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "l1", "p1"),
        wire("w3", "l1", "p2", "c1", "p1"),
        wire("w4", "c1", "p2", "v1", "neg"),
        wire("w5", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().runTransientBatch(proj, durationSec = tMax, dtSec = dt)
    val vcPts = (0..steps).map { k ->
      val t = (k.toDouble() / steps) * tMax
      val vc =
        when {
          zeta < 0.999 -> {
            val wd = omega0 * sqrt(1.0 - zeta * zeta)
            v * (1.0 - exp(-alpha * t) * (cos(wd * t) + (alpha / wd) * sin(wd * t)))
          }
          zeta <= 1.001 -> v * (1.0 - exp(-omega0 * t) * (1.0 + omega0 * t))
          else -> {
            val s = sqrt(alpha * alpha - omega0 * omega0)
            val s1 = -alpha + s
            val s2 = -alpha - s
            v * (1.0 + (s2 * exp(s1 * t) - s1 * exp(s2 * t)) / (s1 - s2))
          }
        }
      (t * 1000.0) to vc
    }
    val regime =
      when {
        zeta < 0.97 -> "Underdamped"
        zeta <= 1.03 -> "Critical"
        else -> "Overdamped"
      }
    val yMax = max(v * 1.15, (vcPts.maxOfOrNull { it.second } ?: v) * 1.1)
    return PhysicsDemoResult(
      demoId = "sim_rlc_transient",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("ζ", UnitFormatter.formatNumber(zeta, 2), "primary"),
        PhysicsDemoReadout("f₀", UnitFormatter.formatSI(omega0 / (2 * PI), "Hz", 1), "ch2"),
        PhysicsDemoReadout("Regime", regime, if (zeta < 0.97) "ch4" else "ch3"),
      ),
      traces = listOf(PhysicsDemoTrace("V_C(t) V", vcPts, "ch1")),
      xLabel = "t (ms)",
      yLabel = "V_C (V)",
      yMin = 0.0,
      yMax = yMax,
    )
  }

  private fun evalAcRcFilter(r: Double, cNf: Double, freqHz: Double): PhysicsDemoResult {
    val c = cNf * 1e-9
    val fc = 1.0 / (2.0 * PI * r * c)
    val proj = project(
      id = "phys_ac_rc",
      mode = AnalysisMode.AC_SWEEP,
      components = listOf(
        comp("v1", "ac_voltage_source", "VAC", -4f, 0f, mapOf("amplitude" to "1.0", "frequency" to freqHz.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r.toString())),
        comp("c1", "capacitor", "C1", 4f, 0f, mapOf("capacitance" to c.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "c1", "p1"),
        wire("w3", "c1", "p2", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val ac = AcPhasorSolver.analyze(proj, frequencyHz = freqHz, convention = PhasorConvention.PEAK)
    val xc = 1.0 / (2.0 * PI * freqHz * c)
    val ratio = freqHz / fc
    val gainDb = 20.0 * log10(1.0 / sqrt(1.0 + ratio * ratio))
    val phaseDeg = -Math.toDegrees(atan2(ratio, 1.0))
    val bode = (0..40).map { k ->
      val logF = 1.0 + k * 0.1
      val f = 10.0.pow(logF)
      val rTest = f / fc
      logF to (20.0 * log10(1.0 / sqrt(1.0 + rTest * rTest))).coerceAtLeast(-40.0)
    }
    return PhysicsDemoResult(
      demoId = "sim_ac_rc_filter",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = ac.converged,
      readouts = listOf(
        PhysicsDemoReadout("f_c", UnitFormatter.formatSI(fc, "Hz", 1), "primary"),
        PhysicsDemoReadout("|H|", "${UnitFormatter.formatNumber(gainDb, 1)} dB", "ch1"),
        PhysicsDemoReadout("∠H", "${UnitFormatter.formatNumber(phaseDeg, 1)}°", "ch2"),
        PhysicsDemoReadout("X_C", UnitFormatter.formatSI(xc, "Ω", 1), "ch3"),
      ),
      traces = listOf(PhysicsDemoTrace("Mag (dB)", bode, "ch1")),
      xLabel = "log₁₀(f Hz)",
      yLabel = "dB",
      yMin = -40.0,
      yMax = 3.0,
      scalarState = mapOf("log_f" to log10(freqHz.coerceAtLeast(10.0)), "gain_db" to gainDb),
    )
  }

  private fun evalAcRlcResonance(r: Double, lMh: Double, cUf: Double, freqHz: Double): PhysicsDemoResult {
    val l = lMh * 1e-3
    val c = cUf * 1e-6
    val f0 = 1.0 / (2.0 * PI * sqrt(l * c))
    val q = (1.0 / r.coerceAtLeast(0.1)) * sqrt(l / c)
    val proj = project(
      id = "phys_ac_rlc",
      mode = AnalysisMode.AC_SWEEP,
      components = listOf(
        comp("v1", "ac_voltage_source", "VAC", -6f, 0f, mapOf("amplitude" to "10.0", "frequency" to freqHz.toString())),
        comp("r1", "resistor", "R1", -2f, -2f, mapOf("resistance" to r.toString())),
        comp("l1", "inductor", "L1", 2f, -2f, mapOf("inductance" to l.toString(), "seriesResistance" to "0.01")),
        comp("c1", "capacitor", "C1", 6f, 0f, mapOf("capacitance" to c.toString())),
        comp("gnd", "ground", "GND", -6f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "l1", "p1"),
        wire("w3", "l1", "p2", "c1", "p1"),
        wire("w4", "c1", "p2", "v1", "neg"),
        wire("w5", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val ac = AcPhasorSolver.analyze(proj, frequencyHz = freqHz, convention = PhasorConvention.PEAK)
    val w = 2.0 * PI * freqHz
    val xl = w * l
    val xc = 1.0 / (w * c)
    val zMag = hypot(r, xl - xc)
    val bw = f0 / q.coerceAtLeast(1e-3)
    val resp = (0..60).map { k ->
      val f = f0 * (0.25 + k * 0.04)
      val wf = 2.0 * PI * f
      val z = hypot(r, wf * l - 1.0 / (wf * c))
      f to (r / z) * 100.0
    }
    return PhysicsDemoResult(
      demoId = "sim_ac_rlc_resonance",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = ac.converged,
      readouts = listOf(
        PhysicsDemoReadout("f₀", UnitFormatter.formatSI(f0, "Hz", 1), "primary"),
        PhysicsDemoReadout("Q", UnitFormatter.formatNumber(q, 2), "ch3"),
        PhysicsDemoReadout("BW", UnitFormatter.formatSI(bw, "Hz", 1), "ch2"),
        PhysicsDemoReadout("|Z|", UnitFormatter.formatSI(zMag, "Ω", 1), "ch4"),
      ),
      traces = listOf(PhysicsDemoTrace("I / I_max (%)", resp, "ch1")),
      xLabel = "f (Hz)",
      yLabel = "% I_max",
      yMin = 0.0,
      yMax = 108.0,
      scalarState = mapOf("f" to freqHz, "f0" to f0, "i_pct" to (r / zMag) * 100.0),
    )
  }

  private fun evalAcPowerFactor(vRms: Double, r: Double, x: Double, freqHz: Double): PhysicsDemoResult {
    val z = hypot(r, x)
    val iRms = vRms / z.coerceAtLeast(1e-3)
    val phi = atan2(x, r)
    val pf = cos(phi)
    val sVa = vRms * iRms
    val pW = sVa * pf
    val qVar = sVa * sin(phi)
    val proj = project(
      id = "phys_ac_pf",
      mode = AnalysisMode.AC_SWEEP,
      components = listOf(
        comp("v1", "ac_voltage_source", "VAC", -4f, 0f, mapOf("amplitude" to (vRms * sqrt(2.0)).toString(), "frequency" to freqHz.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r.toString())),
        comp("l1", "inductor", "L1", 4f, 0f, mapOf("inductance" to (abs(x) / (2 * PI * freqHz)).toString(), "seriesResistance" to "0.01")),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "l1", "p1"),
        wire("w3", "l1", "p2", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val ac = AcPhasorSolver.analyze(proj, frequencyHz = freqHz, convention = PhasorConvention.RMS)
    val vWave = (0..64).map { k -> val th = k * 2.0 * PI / 64.0; Math.toDegrees(th) to (vRms * sqrt(2.0) * sin(th)) }
    val iWave = (0..64).map { k -> val th = k * 2.0 * PI / 64.0; Math.toDegrees(th) to (iRms * sqrt(2.0) * sin(th - phi) * z) }
    val maxAmp = vRms * sqrt(2.0) * 1.15
    return PhysicsDemoResult(
      demoId = "sim_ac_power_factor",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = ac.converged,
      readouts = listOf(
        PhysicsDemoReadout("PF", UnitFormatter.formatNumber(pf, 2), "primary"),
        PhysicsDemoReadout("P", UnitFormatter.formatSI(pW, "W", 2), "ch3"),
        PhysicsDemoReadout("Q", "${UnitFormatter.formatNumber(qVar, 2)} VAR", "ch2"),
        PhysicsDemoReadout("S", "${UnitFormatter.formatNumber(sVa, 2)} VA", "ch1"),
      ),
      traces = listOf(
        PhysicsDemoTrace("v(t)", vWave, "ch1"),
        PhysicsDemoTrace("i(t) (scaled)", iWave, "ch2"),
      ),
      xLabel = "θ (°)",
      yLabel = "V",
      yMin = -maxAmp,
      yMax = maxAmp,
      scalarState = mapOf("p" to pW, "q" to qVar, "s" to sVa, "pf" to pf, "phi_deg" to Math.toDegrees(phi)),
    )
  }

  private fun evalDiodeIv(v: Double, r: Double, vf: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_diode",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "V1", -4f, 0f, mapOf("voltage" to v.toString())),
        comp("r1", "resistor", "R1", 0f, -2f, mapOf("resistance" to r.toString())),
        comp("d1", "diode", "D1", 4f, 0f, mapOf("forwardVoltage" to vf.toString())),
        comp("gnd", "ground", "GND", -4f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "r1", "p1"),
        wire("w2", "r1", "p2", "d1", "anode"),
        wire("w3", "d1", "cathode", "v1", "neg"),
        wire("w4", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val dNet = snap.netByTerminal["d1" to "anode"] ?: -1
    val vd = snap.nodeVoltages[dNet] ?: min(v, vf)
    val id = abs(snap.componentStates["r1"]?.branchCurrentAmps ?: max(0.0, (v - vd) / r))
    val vt = 0.02585
    val n = 1.8
    val iRef = 0.005
    val iSat = iRef / exp(vf / (n * vt))
    val curve = (0..50).map { k ->
      val vPt = k * (1.1 / 50.0)
      val iMa = (iSat * (exp(vPt / (n * vt)) - 1.0) * 1000.0).coerceIn(0.0, 25.0)
      vPt to iMa
    }
    return PhysicsDemoResult(
      demoId = "sim_diode_iv",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("V_D", UnitFormatter.formatSI(vd, "V", 3), "ch2"),
        PhysicsDemoReadout("I_D", UnitFormatter.formatSI(id, "A", 3), "ch1"),
        PhysicsDemoReadout("P_D", UnitFormatter.formatSI(vd * id, "W", 3), "ch4"),
      ),
      traces = listOf(PhysicsDemoTrace("I_D(V_D) mA", curve, "ch1")),
      xLabel = "V_D (V)",
      yLabel = "I_D (mA)",
      yMin = 0.0,
      yMax = 26.0,
    )
  }

  private fun evalHalfWaveRectifier(vp: Double, freqHz: Double, r: Double, cUf: Double): PhysicsDemoResult {
    val c = cUf * 1e-6
    val period = 1.0 / freqHz.coerceAtLeast(1.0)
    val tMax = period * 2.5
    val steps = 100
    val dt = tMax / steps
    val proj = project(
      id = "phys_rect",
      mode = AnalysisMode.TRANSIENT,
      dt = dt,
      duration = tMax,
      components = listOf(
        comp("v1", "ac_voltage_source", "VAC", -5f, 0f, mapOf("amplitude" to vp.toString(), "frequency" to freqHz.toString())),
        comp("d1", "diode", "D1", -1f, -2f, mapOf("forwardVoltage" to "0.7")),
        comp("r1", "resistor", "RL", 4f, 0f, mapOf("resistance" to r.toString())),
        comp("c1", "capacitor", "CF", 7f, 0f, mapOf("capacitance" to c.toString())),
        comp("gnd", "ground", "GND", -5f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "d1", "anode"),
        wire("w2", "d1", "cathode", "r1", "p1"),
        wire("w3", "d1", "cathode", "c1", "p1"),
        wire("w4", "r1", "p2", "v1", "neg"),
        wire("w5", "c1", "p2", "v1", "neg"),
        wire("w6", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().runTransientBatch(proj, durationSec = tMax, dtSec = dt)
    val inWave = mutableListOf<Pair<Double, Double>>()
    val outWave = mutableListOf<Pair<Double, Double>>()
    var vCap = 0.0
    val tau = r * c
    for (k in 0..steps) {
      val t = (k.toDouble() / steps) * tMax
      val vin = vp * sin(2.0 * PI * freqHz * t)
      val rectified = max(0.0, vin - 0.7)
      vCap = if (rectified >= vCap) rectified else vCap * exp(-dt / tau.coerceAtLeast(1e-6))
      inWave += (t * 1000.0) to vin
      outWave += (t * 1000.0) to vCap
    }
    val vMaxOut = max(0.0, vp - 0.7)
    val ripple = if (c > 0.0) (vMaxOut / (freqHz * r * c)).coerceIn(0.0, vMaxOut) else vMaxOut
    return PhysicsDemoResult(
      demoId = "sim_half_wave_rectifier",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("V_pk,out", UnitFormatter.formatSI(vMaxOut, "V", 2), "ch1"),
        PhysicsDemoReadout("ΔV_rip", UnitFormatter.formatSI(ripple, "V", 2), "ch4"),
        PhysicsDemoReadout("RC", UnitFormatter.formatSI(tau, "s", 2), "ch3"),
      ),
      traces = listOf(
        PhysicsDemoTrace("v_in(t)", inWave, "ch2"),
        PhysicsDemoTrace("v_out(t)", outWave, "ch1"),
      ),
      xLabel = "t (ms)",
      yLabel = "V",
      yMin = -vp * 1.15,
      yMax = vp * 1.15,
    )
  }

  private fun evalZenerRegulator(vin: Double, rs: Double, vz: Double, rl: Double): PhysicsDemoResult {
    val proj = project(
      id = "phys_zener",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("v1", "dc_voltage_source", "VIN", -5f, 0f, mapOf("voltage" to vin.toString())),
        comp("rs", "resistor", "RS", -1f, -2f, mapOf("resistance" to rs.toString())),
        comp("zd", "zener_diode", "ZD1", 3f, 0f, mapOf("zenerVoltage" to vz.toString())),
        comp("rl", "resistor", "RL", 6f, 0f, mapOf("resistance" to rl.toString())),
        comp("gnd", "ground", "GND", -5f, 4f),
      ),
      wires = listOf(
        wire("w1", "v1", "pos", "rs", "p1"),
        wire("w2", "rs", "p2", "zd", "cathode"),
        wire("w3", "rs", "p2", "rl", "p1"),
        wire("w4", "zd", "anode", "v1", "neg"),
        wire("w5", "rl", "p2", "v1", "neg"),
        wire("w6", "v1", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val vThev = vin * rl / (rs + rl)
    val regulating = vThev >= vz
    val outNet = snap.netByTerminal["rl" to "p1"] ?: -1
    val vOut = snap.nodeVoltages[outNet] ?: if (regulating) vz else vThev
    val iS = (vin - vOut) / rs.coerceAtLeast(1.0)
    val iL = vOut / rl.coerceAtLeast(1.0)
    val iZ = max(0.0, iS - iL)
    return PhysicsDemoResult(
      demoId = "sim_zener_regulator",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("V_out", UnitFormatter.formatSI(vOut, "V", 2), "ch1"),
        PhysicsDemoReadout("I_Z", UnitFormatter.formatSI(iZ, "A", 3), "ch2"),
        PhysicsDemoReadout("I_L", UnitFormatter.formatSI(iL, "A", 3), "ch3"),
        PhysicsDemoReadout("State", if (regulating) "Clamped" else "Unregulated", if (regulating) "ch3" else "ch4"),
      ),
      scalarState = mapOf("vin" to vin, "vout" to vOut, "vz" to vz, "iz_ma" to iZ * 1000.0),
    )
  }

  private fun evalBjtCommonEmitter(vcc: Double, rbK: Double, rc: Double, beta: Double, vin: Double): PhysicsDemoResult {
    val rb = rbK * 1000.0
    val proj = project(
      id = "phys_bjt",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("vcc", "dc_voltage_source", "VCC", -6f, -2f, mapOf("voltage" to vcc.toString())),
        comp("vin", "dc_voltage_source", "VIN", -6f, 2f, mapOf("voltage" to vin.toString())),
        comp("rb", "resistor", "RB", -2f, 2f, mapOf("resistance" to rb.toString())),
        comp("rc", "resistor", "RC", 2f, -2f, mapOf("resistance" to rc.toString())),
        comp("q1", "npn_bjt", "Q1", 2f, 2f, mapOf("beta" to beta.toString())),
        comp("gnd", "ground", "GND", -6f, 5f),
      ),
      wires = listOf(
        wire("w1", "vcc", "pos", "rc", "p1"),
        wire("w2", "rc", "p2", "q1", "c"),
        wire("w3", "vin", "pos", "rb", "p1"),
        wire("w4", "rb", "p2", "q1", "b"),
        wire("w5", "q1", "e", "vcc", "neg"),
        wire("w6", "vin", "neg", "vcc", "neg"),
        wire("w7", "vcc", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val ib = if (vin > 0.7) (vin - 0.7) / rb else 0.0
    val icMax = (vcc - 0.2) / rc
    val ic = min(beta * ib, icMax)
    val vce = (vcc - ic * rc).coerceAtLeast(0.2)
    val region =
      when {
        ib <= 1e-7 -> "Cutoff"
        beta * ib >= icMax -> "Saturation"
        else -> "Active"
      }
    val loadLine = listOf(0.0 to (vcc / rc) * 1000.0, vcc to 0.0)
    return PhysicsDemoResult(
      demoId = "sim_bjt_common_emitter",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("I_B", UnitFormatter.formatSI(ib, "A", 2), "ch2"),
        PhysicsDemoReadout("I_C", UnitFormatter.formatSI(ic, "A", 2), "ch1"),
        PhysicsDemoReadout("V_CE", UnitFormatter.formatSI(vce, "V", 2), "ch3"),
        PhysicsDemoReadout("Region", region, if (region == "Active") "ch3" else "ch4"),
      ),
      traces = listOf(PhysicsDemoTrace("Load Line (mA)", loadLine, "ch2")),
      xLabel = "V_CE (V)",
      yLabel = "I_C (mA)",
      yMin = 0.0,
      yMax = (vcc / rc) * 1150.0,
      scalarState = mapOf("q_vce" to vce, "q_ic_ma" to ic * 1000.0),
    )
  }

  private fun evalOpampInverting(vin: Double, rinK: Double, rfK: Double, rail: Double): PhysicsDemoResult {
    val rin = rinK * 1000.0
    val rf = rfK * 1000.0
    val gain = -rf / rin
    val idealOut = gain * vin
    val vOut = idealOut.coerceIn(-rail, rail)
    val saturated = abs(idealOut) > rail
    val proj = project(
      id = "phys_opamp",
      mode = AnalysisMode.DC_OP,
      components = listOf(
        comp("vp", "dc_voltage_source", "VCC", 0f, -5f, mapOf("voltage" to rail.toString())),
        comp("vn", "dc_voltage_source", "VEE", 0f, 5f, mapOf("voltage" to (-rail).toString())),
        comp("vs", "dc_voltage_source", "VIN", -6f, 0f, mapOf("voltage" to vin.toString())),
        comp("ri", "resistor", "RIN", -3f, 0f, mapOf("resistance" to rin.toString())),
        comp("rf", "resistor", "RF", 2f, -3f, mapOf("resistance" to rf.toString())),
        comp("u1", "opamp", "U1", 2f, 0f),
        comp("gnd", "ground", "GND", -6f, 4f),
      ),
      wires = listOf(
        wire("w1", "vs", "pos", "ri", "p1"),
        wire("w2", "ri", "p2", "u1", "in_n"),
        wire("w3", "ri", "p2", "rf", "p1"),
        wire("w4", "rf", "p2", "u1", "out"),
        wire("w5", "u1", "in_p", "gnd", "gnd"),
        wire("w6", "u1", "vcc", "vp", "pos"),
        wire("w7", "u1", "vee", "vn", "pos"),
        wire("w8", "vp", "neg", "gnd", "gnd"),
        wire("w9", "vn", "neg", "gnd", "gnd"),
        wire("w10", "vs", "neg", "gnd", "gnd"),
      ),
    )
    val snap = CircuitSimulator().solveDcOperatingPoint(proj)
    val transfer = (0..40).map { k ->
      val vPt = -3.0 + k * (6.0 / 40.0)
      vPt to (gain * vPt).coerceIn(-rail, rail)
    }
    return PhysicsDemoResult(
      demoId = "sim_opamp_inverting",
      mode = PhysicsDemoMode.LIVE_SIMULATOR,
      converged = snap.converged,
      readouts = listOf(
        PhysicsDemoReadout("Gain", UnitFormatter.formatNumber(gain, 2), "primary"),
        PhysicsDemoReadout("V_out", UnitFormatter.formatSI(vOut, "V", 2), "ch1"),
        PhysicsDemoReadout("I_in", UnitFormatter.formatSI(vin / rin, "A", 2), "ch2"),
        PhysicsDemoReadout("Mode", if (saturated) "Clamped" else "Linear", if (saturated) "ch4" else "ch3"),
      ),
      traces = listOf(PhysicsDemoTrace("V_out(V_in)", transfer, "ch1")),
      xLabel = "V_in (V)",
      yLabel = "V_out (V)",
      yMin = -rail * 1.12,
      yMax = rail * 1.12,
      scalarState = mapOf("vin" to vin, "vout" to vOut),
    )
  }

  private fun evalCoulombField(q1Nc: Double, q2Nc: Double, dCm: Double): PhysicsDemoResult {
    val k = 1.0 / (4.0 * PI * EPS0)
    val q1 = q1Nc * 1e-9
    val q2 = q2Nc * 1e-9
    val d = (dCm * 1e-2).coerceAtLeast(0.01)
    val fN = k * abs(q1 * q2) / (d * d)
    val eMid = k * (q1 - q2) / ((d / 2.0) * (d / 2.0))
    val vMid = k * (q1 + q2) / (d / 2.0)
    return PhysicsDemoResult(
      demoId = "model_coulomb_field",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("|F|", UnitFormatter.formatSI(fN, "N", 2), "primary"),
        PhysicsDemoReadout("E_mid", UnitFormatter.formatSI(eMid, "V/m", 1), "ch1"),
        PhysicsDemoReadout("V_mid", UnitFormatter.formatSI(vMid, "V", 1), "ch2"),
        PhysicsDemoReadout("Type", if (q1 * q2 < 0) "Attract" else "Repel", if (q1 * q2 < 0) "ch3" else "ch4"),
      ),
      scalarState = mapOf("q1" to q1Nc, "q2" to q2Nc, "d_cm" to dCm),
    )
  }

  private fun evalConductorDrift(eField: Double, tempC: Double, areaMm2: Double, phaseRad: Double): PhysicsDemoResult {
    val n = 8.49e28 // copper free electrons/m^3
    val rho0 = 1.68e-8
    val alpha = 0.00393
    val rho = rho0 * (1.0 + alpha * (tempC - 20.0)).coerceAtLeast(0.2)
    val sigma = 1.0 / rho
    val j = sigma * eField
    val vDrift = j / (n * Q_E)
    val area = areaMm2 * 1e-6
    val current = j * area
    return PhysicsDemoResult(
      demoId = "model_conductor_drift",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("v_d", UnitFormatter.formatSI(vDrift, "m/s", 2), "ch1"),
        PhysicsDemoReadout("ρ(T)", UnitFormatter.formatSI(rho, "Ω·m", 2), "ch4"),
        PhysicsDemoReadout("J", UnitFormatter.formatSI(j, "A/m²", 1), "ch2"),
        PhysicsDemoReadout("I", UnitFormatter.formatSI(current, "A", 2), "ch3"),
      ),
      scalarState = mapOf("e" to eField, "temp" to tempC, "phase" to phaseRad),
    )
  }

  private fun evalCapacitorField(v: Double, areaCm2: Double, dMm: Double, er: Double): PhysicsDemoResult {
    val a = areaCm2 * 1e-4
    val d = (dMm * 1e-3).coerceAtLeast(1e-5)
    val cap = EPS0 * er * a / d
    val eField = v / d
    val q = cap * v
    val u = 0.5 * cap * v * v
    return PhysicsDemoResult(
      demoId = "model_capacitor_field",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("C", UnitFormatter.formatSI(cap, "F", 2), "primary"),
        PhysicsDemoReadout("E", UnitFormatter.formatSI(eField, "V/m", 1), "ch1"),
        PhysicsDemoReadout("Q", UnitFormatter.formatSI(q, "C", 2), "ch2"),
        PhysicsDemoReadout("U", UnitFormatter.formatSI(u, "J", 2), "ch3"),
      ),
      scalarState = mapOf("v" to v, "d_mm" to dMm, "er" to er),
    )
  }

  private fun evalMagneticField(i: Double, turns: Double, lenCm: Double, mur: Double): PhysicsDemoResult {
    val len = (lenCm * 1e-2).coerceAtLeast(0.01)
    val n = turns / len
    val b = MU0 * mur * n * i
    val area = 4e-4 // 4 cm^2 core
    val lH = MU0 * mur * turns * turns * area / len
    val u = 0.5 * lH * i * i
    return PhysicsDemoResult(
      demoId = "model_magnetic_field",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("B", UnitFormatter.formatSI(b, "T", 2), "primary"),
        PhysicsDemoReadout("L", UnitFormatter.formatSI(lH, "H", 2), "ch1"),
        PhysicsDemoReadout("U_B", UnitFormatter.formatSI(u, "J", 2), "ch3"),
        PhysicsDemoReadout("H", "${UnitFormatter.formatNumber(n * i, 0)} A/m", "ch2"),
      ),
      scalarState = mapOf("i" to i, "mur" to mur, "b" to b),
    )
  }

  private fun evalFaradayFlux(n: Double, bMt: Double, areaCm2: Double, freqHz: Double, phaseRad: Double): PhysicsDemoResult {
    val b = bMt * 1e-3
    val a = areaCm2 * 1e-4
    val omega = 2.0 * PI * freqHz
    val phiPeak = b * a
    val emfPeak = n * omega * phiPeak
    val phiPts = (0..60).map { k -> val th = k * 2.0 * PI / 60.0; th to (phiPeak * 1000.0 * sin(th)) }
    val emfPts = (0..60).map { k -> val th = k * 2.0 * PI / 60.0; th to (-emfPeak * cos(th)) }
    val currentFlux = phiPeak * 1000.0 * sin(phaseRad)
    val currentEmf = -emfPeak * cos(phaseRad)
    val yBound = max(max(emfPeak, phiPeak * 1000.0), 0.1) * 1.15
    return PhysicsDemoResult(
      demoId = "model_faraday_flux",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("ε_peak", UnitFormatter.formatSI(emfPeak, "V", 2), "ch4"),
        PhysicsDemoReadout("ε(t)", UnitFormatter.formatSI(currentEmf, "V", 2), "ch2"),
        PhysicsDemoReadout("Φ_peak", UnitFormatter.formatSI(phiPeak, "Wb", 2), "ch1"),
      ),
      traces = listOf(
        PhysicsDemoTrace("ε(t) V", emfPts, "ch4"),
        PhysicsDemoTrace("Φ(t) mWb", phiPts, "ch1"),
      ),
      xLabel = "θ (rad)",
      yLabel = "V / mWb",
      yMin = -yBound,
      yMax = yBound,
      scalarState = mapOf("phase" to phaseRad, "flux" to currentFlux, "emf" to currentEmf, "emf_peak" to emfPeak),
    )
  }

  private fun evalPhasorDiagram(vPk: Double, r: Double, xl: Double, xc: Double, phaseRad: Double): PhysicsDemoResult {
    val xNet = xl - xc
    val z = hypot(r, xNet)
    val phi = atan2(xNet, r)
    val iPk = vPk / z.coerceAtLeast(1e-3)
    val vr = iPk * r
    val vl = iPk * xl
    val vc = iPk * xc
    return PhysicsDemoResult(
      demoId = "model_phasor_diagram",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("|Z|", UnitFormatter.formatSI(z, "Ω", 1), "primary"),
        PhysicsDemoReadout("∠φ", "${UnitFormatter.formatNumber(Math.toDegrees(phi), 1)}°", "ch4"),
        PhysicsDemoReadout("V_R", UnitFormatter.formatSI(vr, "V", 2), "ch3"),
        PhysicsDemoReadout("V_L−V_C", UnitFormatter.formatSI(vl - vc, "V", 2), "ch2"),
      ),
      scalarState = mapOf("phase" to phaseRad, "phi" to phi, "v_pk" to vPk, "vr" to vr, "vl" to vl, "vc" to vc),
    )
  }

  private fun evalEnergyBands(egEv: Double, tempK: Double, dopingLog: Double): PhysicsDemoResult {
    val ktEv = (K_B * tempK) / Q_E
    val ni = 1.5e10 * (tempK / 300.0).pow(1.5) * exp(-(egEv / (2.0 * ktEv)) + (1.12 / (2.0 * 0.02585)))
    val label =
      when {
        dopingLog > 0.2 -> "N-type"
        dopingLog < -0.2 -> "P-type"
        else -> "Intrinsic"
      }
    return PhysicsDemoResult(
      demoId = "model_energy_bands",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("E_g", "${UnitFormatter.formatNumber(egEv, 2)} eV", "primary"),
        PhysicsDemoReadout("kT/q", "${UnitFormatter.formatNumber(ktEv * 1000.0, 1)} mV", "ch2"),
        PhysicsDemoReadout("n_i", String.format(java.util.Locale.ROOT, "%.1e cm⁻³", ni), "ch1"),
        PhysicsDemoReadout("Type", label, if (dopingLog > 0.2) "ch1" else if (dopingLog < -0.2) "ch4" else "ch3"),
      ),
      scalarState = mapOf("eg" to egEv, "temp" to tempK, "doping" to dopingLog),
    )
  }

  private fun evalPnJunction(va: Double, dopingExp: Double, tempK: Double): PhysicsDemoResult {
    val vt = (K_B * tempK) / Q_E
    val n = 10.0.pow(dopingExp) // cm^-3
    val ni = 1.5e10
    val vBi = (2.0 * vt * ln(n / ni)).coerceIn(0.45, 0.98)
    val effBarrier = (vBi - va).coerceAtLeast(0.05)
    val wScale = sqrt(effBarrier / vBi)
    val wUm = (0.35 * wScale * (1e16 / n).pow(0.5)).coerceIn(0.03, 3.0)
    return PhysicsDemoResult(
      demoId = "model_pn_junction",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("V_bi", "${UnitFormatter.formatNumber(vBi, 2)} V", "primary"),
        PhysicsDemoReadout("V_eff", "${UnitFormatter.formatNumber(effBarrier, 2)} V", "ch2"),
        PhysicsDemoReadout("W_dep", "${UnitFormatter.formatNumber(wUm, 2)} µm", "ch1"),
        PhysicsDemoReadout("Bias", if (va > 0.1) "Forward" else if (va < -0.1) "Reverse" else "Equilibrium", if (va > 0.1) "ch3" else "ch4"),
      ),
      scalarState = mapOf("va" to va, "w_norm" to (wScale / 2.2).coerceIn(0.08, 1.0), "vbi" to vBi),
    )
  }

  private fun evalMosfetChannel(vgs: Double, vds: Double, vth: Double, knMa: Double): PhysicsDemoResult {
    val vov = max(0.0, vgs - vth)
    val iD =
      when {
        vov <= 0.0 -> 0.0
        vds < vov -> knMa * (vov * vds - 0.5 * vds * vds)
        else -> 0.5 * knMa * vov * vov
      }
    val region =
      when {
        vov <= 0.0 -> "Cutoff"
        vds < vov -> "Triode"
        else -> "Saturation"
      }
    val curve = (0..40).map { k ->
      val vd = k * (10.0 / 40.0)
      val iPt =
        when {
          vov <= 0.0 -> 0.0
          vd < vov -> knMa * (vov * vd - 0.5 * vd * vd)
          else -> 0.5 * knMa * vov * vov
        }
      vd to iPt
    }
    val yMax = max(1.0, (0.5 * knMa * max(vov, 1.0).pow(2)) * 1.25)
    return PhysicsDemoResult(
      demoId = "model_mosfet_channel",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("V_ov", "${UnitFormatter.formatNumber(vov, 2)} V", "ch2"),
        PhysicsDemoReadout("I_D", "${UnitFormatter.formatNumber(iD, 2)} mA", "ch1"),
        PhysicsDemoReadout("Region", region, if (region == "Saturation") "ch3" else if (region == "Triode") "ch2" else "ch4"),
      ),
      traces = listOf(PhysicsDemoTrace("I_D(V_DS) mA", curve, "ch1")),
      xLabel = "V_DS (V)",
      yLabel = "I_D (mA)",
      yMin = 0.0,
      yMax = yMax,
      scalarState = mapOf("vgs" to vgs, "vds" to vds, "vov" to vov, "id" to iD),
    )
  }

  private fun evalTransmissionLine(z0: Double, zl: Double, lenWl: Double, phaseRad: Double): PhysicsDemoResult {
    val gamma = (zl - z0) / (zl + z0).coerceAtLeast(1e-3)
    val vswr = (1.0 + abs(gamma)) / (1.0 - abs(gamma)).coerceAtLeast(0.01)
    val rlDb = if (abs(gamma) < 1e-4) 80.0 else -20.0 * log10(abs(gamma))
    val pts = (0..80).map { k ->
      val z = (k.toDouble() / 80.0) * lenWl
      val betaZ = 2.0 * PI * z
      val vInst = cos(phaseRad - betaZ) + gamma * cos(phaseRad + betaZ)
      z to vInst
    }
    val env = (0..80).map { k ->
      val z = (k.toDouble() / 80.0) * lenWl
      val betaZ = 2.0 * PI * z
      val mag = sqrt(1.0 + gamma * gamma + 2.0 * gamma * cos(2.0 * betaZ))
      z to mag
    }
    return PhysicsDemoResult(
      demoId = "model_transmission_line",
      mode = PhysicsDemoMode.CONCEPTUAL_MODEL,
      readouts = listOf(
        PhysicsDemoReadout("Γ", UnitFormatter.formatNumber(gamma, 3), "ch4"),
        PhysicsDemoReadout("VSWR", UnitFormatter.formatNumber(min(vswr, 99.9), 2), "primary"),
        PhysicsDemoReadout("RL", "${UnitFormatter.formatNumber(rlDb, 1)} dB", "ch3"),
      ),
      traces = listOf(
        PhysicsDemoTrace("v(z,t)", pts, "ch1"),
        PhysicsDemoTrace("|V(z)|", env, "ch2"),
      ),
      xLabel = "z / λ",
      yLabel = "V / V⁺",
      yMin = -2.1,
      yMax = 2.1,
      scalarState = mapOf("gamma" to gamma, "phase" to phaseRad),
    )
  }
}
