package com.example.simulation

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.LocalizedCatalogBundle
import com.example.model.OscilloscopeSample
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin high-level electrical simulator controller.
 * Supports single-shot DC OP, synchronous batch Transient runs (great for unit tests),
 * live step-by-step streaming simulation, and Small-Signal AC sweeps.
 */
class CircuitSimulator {
  private val transientState = MnaTransientState()
  private var lastSolution: DoubleArray? = null
  private var simTimeSec: Double = 0.0
  private val scopeHistory = ArrayDeque<OscilloscopeSample>(MAX_SCOPE_SAMPLES)

  fun reset() {
    transientState.reset()
    lastSolution = null
    simTimeSec = 0.0
    scopeHistory.clear()
  }

  fun solveDcOperatingPoint(
    project: CircuitProject,
    localization: LocalizedCatalogBundle? = null,
  ): SimulationSnapshot {
    val expanded = SubcircuitExpander.expand(project)
    if (expanded.expansionErrors.isNotEmpty()) {
      return SimulationSnapshot(
        status = SimulationStatus.ERROR,
        analysisMode = AnalysisMode.DC_OP,
        warnings = expanded.expansionErrors,
        errorMessage = expanded.expansionErrors.first().message,
      )
    }
    val flatProj = expanded.flatProject
    val strings = localization?.ui
    val connectivity = ConnectivityAnalyzer.analyze(flatProj.components, flatProj.wires, strings, localization)
    val (snap, sol) =
      MnaEngine.solveStep(
        components = flatProj.components,
        connectivity = connectivity,
        state = MnaTransientState(),
        timeSec = 0.0,
        dtSec = 0.0,
        isTransient = false,
        ambientTempC = flatProj.simulationSettings.ambientTempC,
        prevSolution = null,
        strings = strings,
      )
    lastSolution = sol
    val normalized =
      snap.copy(
        status = if (snap.status == SimulationStatus.ERROR || !snap.converged) SimulationStatus.ERROR else SimulationStatus.RUNNING,
        analysisMode = AnalysisMode.DC_OP,
      )
    return SubcircuitExpander.projectSnapshotBack(expanded, normalized)
  }

  fun runAcAnalysis(
    project: CircuitProject,
    localization: LocalizedCatalogBundle? = null,
    probeNetIdOverride: Int? = null,
    checkActive: () -> Unit = {},
  ): SimulationSnapshot {
    checkActive()
    val expanded = SubcircuitExpander.expand(project)
    if (expanded.expansionErrors.isNotEmpty()) {
      return SimulationSnapshot(
        status = SimulationStatus.ERROR,
        analysisMode = AnalysisMode.AC_SWEEP,
        warnings = expanded.expansionErrors,
        errorMessage = expanded.expansionErrors.first().message,
      )
    }
    val flatProj = expanded.flatProject
    val strings = localization?.ui
    val connectivity = ConnectivityAnalyzer.analyze(flatProj.components, flatProj.wires, strings, localization)
    val (dcSnap, dcSol) =
      MnaEngine.solveStep(
        components = flatProj.components,
        connectivity = connectivity,
        state = MnaTransientState(),
        timeSec = 0.0,
        dtSec = 0.0,
        isTransient = false,
        ambientTempC = flatProj.simulationSettings.ambientTempC,
        strings = strings,
      )
    if (dcSnap.status == SimulationStatus.ERROR || !dcSnap.converged) {
      return SubcircuitExpander.projectSnapshotBack(
        expanded,
        dcSnap.copy(status = SimulationStatus.ERROR, analysisMode = AnalysisMode.AC_SWEEP),
      )
    }
    val sweep =
      MnaEngine.runAcSweep(
        components = flatProj.components,
        connectivity = connectivity,
        dcSolution = dcSol,
        startHz = flatProj.simulationSettings.acStartHz,
        stopHz = flatProj.simulationSettings.acStopHz,
        pointsPerDecade = flatProj.simulationSettings.acPointsPerDecade,
        probeNetIdOverride = probeNetIdOverride,
        checkActive = checkActive,
      )
    return SubcircuitExpander.projectSnapshotBack(
      expanded,
      dcSnap.copy(
        status = SimulationStatus.RUNNING,
        analysisMode = AnalysisMode.AC_SWEEP,
        acSweepPoints = sweep,
      ),
    )
  }

  /**
   * Runs a real MNA Parameter Sweep on a cloned circuit copy (never mutates [project]).
   */
  fun runParameterSweep(
    project: CircuitProject,
    componentId: String,
    paramKey: String,
    startVal: Double,
    stopVal: Double,
    steps: Int,
    logarithmic: Boolean,
    probeNetId: Int? = null,
    localization: LocalizedCatalogBundle? = null,
    checkActive: () -> Unit = {},
  ): List<com.example.model.ParameterSweepPoint> {
    val count = steps.coerceIn(2, 60)
    val results = mutableListOf<com.example.model.ParameterSweepPoint>()
    val minV = if (logarithmic) startVal.coerceAtLeast(1e-9) else startVal
    val maxV = if (logarithmic) stopVal.coerceAtLeast(minV * 1.01) else stopVal

    for (i in 0 until count) {
      checkActive()
      val frac = if (count <= 1) 0.0 else i.toDouble() / (count - 1)
      val valStep =
        if (logarithmic) {
          minV * (maxV / minV).pow(frac)
        } else {
          minV + frac * (maxV - minV)
        }

      val mutated =
        project.copy(
          components =
            project.components.map { c ->
              if (c.id == componentId) c.copy(params = c.params + (paramKey to valStep.toString()))
              else c
            }
        )
      val snap = solveDcOperatingPoint(mutated, localization)
      val targetNet =
        probeNetId
          ?: mutated.components.firstOrNull { it.typeId == "voltage_probe" }
            ?.let { snap.netByTerminal[it.id to "p"] }
            ?.takeIf { it > 0 }
          ?: mutated.components.firstOrNull { it.typeId == "oscilloscope" }
            ?.let { snap.netByTerminal[it.id to "ch1"] }
            ?.takeIf { it > 0 }
          ?: mutated.components.firstOrNull { it.typeId == "opamp" }
            ?.let { snap.netByTerminal[it.id to "out"] }
            ?.takeIf { it > 0 }
          ?: mutated.netLabels.keys.mapNotNull { it.toIntOrNull() }.firstOrNull { it > 0 && snap.nodeVoltages.containsKey(it) }
          ?: snap.nodeVoltages.keys.filter { it > 0 }.maxOrNull()
          ?: 0
      val vOut = snap.nodeVoltages[targetNet] ?: 0.0
      val iOut = snap.componentStates[componentId]?.branchCurrentAmps ?: 0.0
      results.add(
        com.example.model.ParameterSweepPoint(
          paramValue = valStep,
          outputVoltage = vOut,
          outputCurrent = iOut,
          totalPowerWatts = snap.totalPowerWatts,
          converged = snap.converged && snap.status != SimulationStatus.ERROR,
        )
      )
    }
    return results
  }

  /**
   * Advances transient simulation by [steps] increments of [dtSec] and returns the latest snapshot
   * with full oscilloscope sample history.
   */
  fun stepTransient(
    project: CircuitProject,
    steps: Int = 1,
    dtSec: Double = project.simulationSettings.timeStepSec,
    localization: LocalizedCatalogBundle? = null,
    checkActive: () -> Unit = {},
  ): SimulationSnapshot {
    checkActive()
    if (!dtSec.isFinite() || dtSec <= 0.0) {
      return SimulationSnapshot(
        status = SimulationStatus.ERROR,
        analysisMode = AnalysisMode.TRANSIENT,
        errorMessage = "Invalid transient time step ($dtSec s); must be finite and positive.",
        oscilloscopeHistory = scopeHistory.toList(),
      )
    }
    val expanded = SubcircuitExpander.expand(project)
    if (expanded.expansionErrors.isNotEmpty()) {
      return SimulationSnapshot(
        status = SimulationStatus.ERROR,
        analysisMode = AnalysisMode.TRANSIENT,
        warnings = expanded.expansionErrors,
        errorMessage = expanded.expansionErrors.first().message,
        oscilloscopeHistory = scopeHistory.toList(),
      )
    }
    val flatProj = expanded.flatProject
    val strings = localization?.ui
    val connectivity = ConnectivityAnalyzer.analyze(flatProj.components, flatProj.wires, strings, localization)
    var latestSnap = SimulationSnapshot(warnings = connectivity.warnings)
    val safeDt = dtSec.coerceIn(1e-6, 0.05)
    val safeSteps = steps.coerceIn(1, 2000)

    for (i in 0 until safeSteps) {
      checkActive()
      val (snap, sol) =
        MnaEngine.solveStep(
          components = flatProj.components,
          connectivity = connectivity,
          state = transientState,
          timeSec = simTimeSec,
          dtSec = safeDt,
          isTransient = true,
          ambientTempC = flatProj.simulationSettings.ambientTempC,
          prevSolution = lastSolution,
          strings = strings,
        )
      lastSolution = sol
      latestSnap = SubcircuitExpander.projectSnapshotBack(expanded, snap)
      if (snap.status == SimulationStatus.ERROR) {
        return latestSnap.copy(oscilloscopeHistory = scopeHistory.toList())
      }

      recordScopeSample(flatProj, snap, simTimeSec)
      simTimeSec += safeDt
    }

    return latestSnap.copy(oscilloscopeHistory = scopeHistory.toList())
  }

  /**
   * Deterministic offline batch transient run (ideal for unit tests & instant waveform previews).
   */
  fun runTransientBatch(
    project: CircuitProject,
    durationSec: Double = project.simulationSettings.durationSec,
    dtSec: Double = project.simulationSettings.timeStepSec,
    localization: LocalizedCatalogBundle? = null,
    checkActive: () -> Unit = {},
  ): SimulationSnapshot {
    reset()
    if (!durationSec.isFinite() || durationSec <= 0.0 || !dtSec.isFinite() || dtSec <= 0.0) {
      return SimulationSnapshot(
        status = SimulationStatus.ERROR,
        analysisMode = AnalysisMode.TRANSIENT,
        errorMessage = "Invalid transient settings (duration=$durationSec s, dt=$dtSec s); values must be finite and positive.",
      )
    }
    val safeDuration = durationSec.coerceAtLeast(1e-6)
    val safeDt = dtSec.coerceIn(1e-6, 0.05)
    val rawSteps = safeDuration / safeDt
    val steps = if (rawSteps.isFinite()) rawSteps.roundToInt().coerceIn(1, 2000) else 2000
    val effectiveDt = if (rawSteps > 2000.0 || !rawSteps.isFinite()) (safeDuration / 2000.0).coerceIn(1e-6, 0.05) else safeDt
    return stepTransient(project, steps = steps, dtSec = effectiveDt, localization = localization, checkActive = checkActive)
  }

  private fun recordScopeSample(
    project: CircuitProject,
    snap: SimulationSnapshot,
    timeSec: Double,
  ) {
    val chVoltages = linkedMapOf<String, Double>()
    val chCurrents = linkedMapOf<String, Double>()

    // Prioritize dedicated Oscilloscope, Logic Analyzer, and Voltage/Current Probes
    for (c in project.components) {
      when (c.typeId) {
        "oscilloscope" -> {
          val gndV = snap.pinStates[c.id to "gnd"]?.voltage ?: 0.0
          snap.pinStates[c.id to "ch1"]?.let { chVoltages["${c.label}.CH1"] = it.voltage - gndV }
          snap.pinStates[c.id to "ch2"]?.let { chVoltages["${c.label}.CH2"] = it.voltage - gndV }
        }
        "voltage_probe" -> {
          snap.pinStates[c.id to "p"]?.let { chVoltages[c.label] = it.voltage }
        }
        "current_probe", "ammeter" -> {
          snap.componentStates[c.id]?.let { chCurrents[c.label] = it.branchCurrentAmps }
        }
        "logic_analyzer" -> {
          for (ch in listOf("d0", "d1", "d2", "d3")) {
            snap.pinStates[c.id to ch]?.let { chVoltages["${c.label}.$ch"] = it.voltage }
          }
        }
      }
    }

    // Fallback: automatically monitor first interesting active nodes so Scope is always useful!
    if (chVoltages.isEmpty()) {
      val preferred =
        project.components.filter {
          it.typeId in setOf(
            "capacitor",
            "capacitor_electrolytic",
            "opamp",
            "timer_555",
            "function_generator",
            "ac_voltage_source",
            "clock_generator",
            "pulse_generator",
            "led",
            "resistor",
          )
        }
      for (c in preferred.take(4)) {
        val pinId =
          when (c.typeId) {
            "opamp", "timer_555", "clock_generator" -> "out"
            "function_generator", "ac_voltage_source", "pulse_generator" -> "pos"
            "led" -> "anode"
            else -> "p1"
          }
        snap.pinStates[c.id to pinId]?.let { chVoltages["${c.label}.$pinId"] = it.voltage }
      }
      if (chVoltages.isEmpty()) {
        for ((netId, v) in snap.nodeVoltages) {
          if (netId > 0 && chVoltages.size < 4) {
            chVoltages["Net $netId"] = v
          }
        }
      }
    }

    if (chCurrents.isEmpty()) {
      for (c in project.components.take(3)) {
        val st = snap.componentStates[c.id] ?: continue
        if (kotlin.math.abs(st.branchCurrentAmps) > 1e-9) {
          chCurrents[c.label] = st.branchCurrentAmps
        }
      }
    }

    if (scopeHistory.size >= MAX_SCOPE_SAMPLES) {
      scopeHistory.removeFirst()
    }
    scopeHistory.addLast(
      OscilloscopeSample(
        timeSec = timeSec,
        channelVoltages = chVoltages,
        channelCurrents = chCurrents,
        netVoltages = snap.nodeVoltages,
      )
    )
  }

  companion object {
    const val MAX_SCOPE_SAMPLES = 1024
  }
}
