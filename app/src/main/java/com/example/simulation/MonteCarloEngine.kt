package com.example.simulation

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ComponentToleranceSpec
import com.example.model.LocalizedCatalogBundle
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Random
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

enum class MonteCarloTarget(val label: String) {
  NODE_VOLTAGE("Node Voltage"),
  COMPONENT_CURRENT("Component Current"),
  COMPONENT_POWER("Component Power"),
}

data class MonteCarloConfig(
  val trialCount: Int = 50,
  val seed: Long = 42L,
  val analysisMode: AnalysisMode = AnalysisMode.DC_OP,
  val target: MonteCarloTarget = MonteCarloTarget.NODE_VOLTAGE,
  val targetNetId: Int? = null,
  val targetComponentId: String? = null,
  val activeComponentIds: Set<String> = emptySet(),
  val globalToleranceOverridePercent: Double? = null,
)

data class MonteCarloHistogramBin(
  val low: Double,
  val high: Double,
  val count: Int,
)

data class MonteCarloEnvelopePoint(
  val xValue: Double,
  val minY: Double,
  val medianY: Double,
  val maxY: Double,
)

data class MonteCarloResult(
  val config: MonteCarloConfig,
  val targetDescription: String,
  val unit: String,
  val nominalValue: Double,
  val samples: List<Double>,
  val succeededTrials: Int,
  val failedTrials: Int,
  val minValue: Double,
  val maxValue: Double,
  val meanValue: Double,
  val stdDevValue: Double,
  val p5Value: Double,
  val p50Value: Double,
  val p95Value: Double,
  val worstCaseLow: Double,
  val worstCaseHigh: Double,
  val histogram: List<MonteCarloHistogramBin>,
  val envelopePoints: List<MonteCarloEnvelopePoint> = emptyList(),
  val activePartsSummary: List<String> = emptyList(),
  val cancelled: Boolean = false,
  val note: String = "",
)

object MonteCarloEngine {
  suspend fun run(
    project: CircuitProject,
    config: MonteCarloConfig,
    localization: LocalizedCatalogBundle? = null,
    onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
  ): MonteCarloResult {
    val expanded = SubcircuitExpander.expand(project)
    val baseProj = expanded.flatProject
    val sim = CircuitSimulator()

    // Determine active tolerable components (all if config.activeComponentIds is empty)
    val candidateComps =
      baseProj.components.filter { comp ->
        val topId = expanded.virtualToTopParentId[comp.id] ?: comp.id
        (config.activeComponentIds.isEmpty() || comp.id in config.activeComponentIds || topId in config.activeComponentIds) &&
          ComponentToleranceEngine.tolerableParamFor(comp) != null
      }

    val specByCompId =
      candidateComps.mapNotNull { comp ->
        val info = ComponentToleranceEngine.tolerableParamFor(comp) ?: return@mapNotNull null
        val baseSpec =
          ComponentToleranceEngine.effectiveToleranceSpec(comp, baseProj)
            ?: return@mapNotNull null
        val effectivePct = config.globalToleranceOverridePercent ?: baseSpec.percentTolerance
        comp.id to (info to baseSpec.copy(percentTolerance = effectivePct))
      }.toMap()

    // Resolve target output net or component automatically if unspecified
    val strings = localization?.ui
    val nominalSnap = SubcircuitExpander.projectSnapshotBack(expanded, solveWithMode(sim, baseProj, config.analysisMode, localization, config.targetNetId))
    var autoNetNote = ""
    val resolvedNet =
      if (config.targetNetId != null) {
        config.targetNetId
      } else {
        val probeNet =
          project.components.firstOrNull { it.typeId == "voltage_probe" }
            ?.let { nominalSnap.netByTerminal[it.id to "p"] }
            ?.takeIf { it > 0 }
        val scopeNet =
          project.components.firstOrNull { it.typeId == "oscilloscope" }
            ?.let { nominalSnap.netByTerminal[it.id to "ch1"] }
            ?.takeIf { it > 0 }
        val labeledNet =
          project.netLabels.keys
            .mapNotNull { it.toIntOrNull() }
            .firstOrNull { it > 0 && nominalSnap.nodeVoltages.containsKey(it) }
        val highestNet = nominalSnap.nodeVoltages.keys.filter { it > 0 }.maxOrNull()
        val chosen = probeNet ?: scopeNet ?: labeledNet ?: highestNet ?: 0
        if (probeNet == null && scopeNet == null && config.target == MonteCarloTarget.NODE_VOLTAGE && chosen > 0) {
          autoNetNote = strings?.format("mc_auto_probe_note", chosen)
            ?: "Auto-selected Net $chosen (place a Voltage Probe or choose a target net to pin it)."
        }
        chosen
      }
    val resolvedCompId =
      config.targetComponentId
        ?: project.components.firstOrNull { c ->
          c.typeId !in setOf("ground", "junction") && nominalSnap.componentStates.containsKey(c.id)
        }?.id

    val nominalChannelKey =
      resolvePreferredChannelKey(nominalSnap, resolvedNet)

    val useAcCutoffMetric =
      config.analysisMode == AnalysisMode.AC_SWEEP &&
        config.target == MonteCarloTarget.NODE_VOLTAGE &&
        findMinus3DbCutoffHz(nominalSnap.acSweepPoints) != null
    val useAcMidbandDbMetric =
      config.analysisMode == AnalysisMode.AC_SWEEP &&
        config.target == MonteCarloTarget.NODE_VOLTAGE &&
        !useAcCutoffMetric &&
        nominalSnap.acSweepPoints.isNotEmpty()

    val unit =
      when {
        useAcCutoffMetric -> "Hz"
        useAcMidbandDbMetric -> "dB"
        config.target == MonteCarloTarget.NODE_VOLTAGE -> "V"
        config.target == MonteCarloTarget.COMPONENT_CURRENT -> "A"
        else -> "W"
      }
    val targetDesc =
      when {
        useAcCutoffMetric -> strings?.format("mc_desc_ac_cutoff", resolvedNet) ?: "Net $resolvedNet -3dB Cutoff Frequency"
        useAcMidbandDbMetric -> strings?.format("mc_desc_ac_gain", resolvedNet) ?: "Net $resolvedNet Midband Gain"
        config.target == MonteCarloTarget.NODE_VOLTAGE -> strings?.format("mc_desc_net_v", resolvedNet) ?: "Net $resolvedNet Voltage"
        config.target == MonteCarloTarget.COMPONENT_CURRENT -> {
          val lbl = project.components.firstOrNull { it.id == resolvedCompId }?.label ?: (strings?.get("editor_part_fallback") ?: "Part")
          strings?.format("mc_desc_comp_i", lbl) ?: "$lbl Current"
        }
        else -> {
          val lbl = project.components.firstOrNull { it.id == resolvedCompId }?.label ?: (strings?.get("editor_part_fallback") ?: "Part")
          strings?.format("mc_desc_comp_p", lbl) ?: "$lbl Power"
        }
      }

    val nominalVal = extractScalar(nominalSnap, config.target, resolvedNet, resolvedCompId, useAcCutoffMetric, useAcMidbandDbMetric)
    val activeSummary =
      candidateComps.map { comp ->
        val spec = specByCompId[comp.id]?.second
        if (spec == null) {
          "${comp.label} (?)"
        } else {
          "${comp.label} (±${UnitFormatter.formatNumber(spec.percentTolerance, 1)}% ${spec.distribution.name})"
        }
      }

    val trialTotal = config.trialCount.coerceIn(5, 500)
    val effectiveConfig = config.copy(trialCount = trialTotal)
    if (specByCompId.isEmpty()) {
      return MonteCarloResult(
        config = effectiveConfig,
        targetDescription = targetDesc,
        unit = unit,
        nominalValue = nominalVal,
        samples = emptyList(),
        succeededTrials = 0,
        failedTrials = 0,
        minValue = nominalVal,
        maxValue = nominalVal,
        meanValue = nominalVal,
        stdDevValue = 0.0,
        p5Value = nominalVal,
        p50Value = nominalVal,
        p95Value = nominalVal,
        worstCaseLow = nominalVal,
        worstCaseHigh = nominalVal,
        histogram = emptyList(),
        activePartsSummary = emptyList(),
        note = strings?.get("mc_note_no_parts") ?: "No active components with physical tolerances were selected.",
      )
    }

    val activeList = specByCompId.keys.toList()
    val cornerCount = if (activeList.size in 1..6) 1 shl activeList.size else 0
    val totalProgressSteps = trialTotal + cornerCount

    val rng = Random(config.seed)
    val trialValues = ArrayList<Double>(trialTotal)
    val trialTraces = mutableListOf<List<Pair<Double, Double>>>()
    var failed = 0

    for (t in 0 until trialTotal) {
      currentCoroutineContext().ensureActive()
      val perturbedComps =
        baseProj.components.map { comp ->
          val pair = specByCompId[comp.id] ?: return@map comp
          val (info, spec) = pair
          val nom = ComponentToleranceEngine.nominalDouble(comp, info.paramKey) ?: return@map comp
          val sampled =
            ComponentToleranceEngine.samplePerturbedValue(
              nominal = nom,
              spec = spec,
              random = rng,
              hardMin = info.hardMin,
              hardMax = info.hardMax,
            )
          comp.copy(params = comp.params + (info.paramKey to sampled.toString()))
        }

      val perturbedProj = baseProj.copy(components = perturbedComps)
      val snap = SubcircuitExpander.projectSnapshotBack(expanded, solveWithMode(sim, perturbedProj, config.analysisMode, localization, resolvedNet))
      if (snap.status == SimulationStatus.ERROR || !snap.converged) {
        failed++
      } else {
        val v = extractScalar(snap, config.target, resolvedNet, resolvedCompId, useAcCutoffMetric, useAcMidbandDbMetric)
        if (!v.isNaN() && !v.isInfinite()) {
          trialValues.add(v)
          extractTrace(snap, config.analysisMode, resolvedNet, nominalChannelKey)?.let { trialTraces.add(it) }
        } else {
          failed++
        }
      }
      if ((t + 1) % 5 == 0 || t + 1 == trialTotal) {
        onProgress(t + 1, totalProgressSteps)
      }
    }

    // Also evaluate corner worst-case extremes (only when tractable: <= 6 active parts = max 64 corners)
    var wcLow = trialValues.minOrNull() ?: nominalVal
    var wcHigh = trialValues.maxOrNull() ?: nominalVal
    if (cornerCount > 0) {
      for (mask in 0 until cornerCount) {
        currentCoroutineContext().ensureActive()
        val cornerMap = mutableMapOf<String, Pair<Double, String>>()
        activeList.forEachIndexed { idx, cid ->
          val comp = baseProj.components.firstOrNull { it.id == cid } ?: return@forEachIndexed
          val (info, spec) = specByCompId[cid] ?: return@forEachIndexed
          val nom = ComponentToleranceEngine.nominalDouble(comp, info.paramKey) ?: return@forEachIndexed
          val frac = spec.percentTolerance / 100.0
          val highBit = ((mask shr idx) and 1) == 1
          val bound =
            if (highBit) minOf(info.hardMax, spec.maxLimit ?: (nom * (1.0 + frac)))
            else maxOf(info.hardMin, spec.minLimit ?: (nom * (1.0 - frac)))
          cornerMap[cid] = bound to info.paramKey
        }
        val cornerComps =
          baseProj.components.map { c ->
            val p = cornerMap[c.id]
            if (p != null) c.copy(params = c.params + (p.second to p.first.toString())) else c
          }
        val snap = SubcircuitExpander.projectSnapshotBack(expanded, solveWithMode(sim, baseProj.copy(components = cornerComps), config.analysisMode, localization, resolvedNet))
        if (snap.status != SimulationStatus.ERROR && snap.converged) {
          val v = extractScalar(snap, config.target, resolvedNet, resolvedCompId, useAcCutoffMetric, useAcMidbandDbMetric)
          if (!v.isNaN() && !v.isInfinite()) {
            wcLow = minOf(wcLow, v)
            wcHigh = maxOf(wcHigh, v)
          }
        }
        if ((mask + 1) % 4 == 0 || mask + 1 == cornerCount) {
          onProgress(trialTotal + mask + 1, totalProgressSteps)
        }
      }
    }

    if (trialValues.isEmpty()) {
      return MonteCarloResult(
        config = effectiveConfig,
        targetDescription = targetDesc,
        unit = unit,
        nominalValue = nominalVal,
        samples = emptyList(),
        succeededTrials = 0,
        failedTrials = failed,
        minValue = nominalVal,
        maxValue = nominalVal,
        meanValue = nominalVal,
        stdDevValue = 0.0,
        p5Value = nominalVal,
        p50Value = nominalVal,
        p95Value = nominalVal,
        worstCaseLow = wcLow,
        worstCaseHigh = wcHigh,
        histogram = emptyList(),
        activePartsSummary = activeSummary,
        note = strings?.get("mc_note_all_failed") ?: "All Monte Carlo trials failed to converge.",
      )
    }

    val sorted = trialValues.sorted()
    val mean = trialValues.average()
    val variance =
      if (trialValues.size > 1) trialValues.sumOf { (it - mean).pow(2) } / (trialValues.size - 1)
      else 0.0
    val stdDev = sqrt(variance)

    val envelope = buildEnvelope(trialTraces)
    val baseNote =
      if (activeList.size > 6) {
        strings?.get("mc_note_sampled_wc") ?: "Worst-case estimate sampled from trials (>6 active parts)."
      } else {
        strings?.get("mc_note_exact_wc") ?: "Estimated worst-case corners + random trials."
      }
    val combinedNote = if (autoNetNote.isNotEmpty()) "$baseNote $autoNetNote" else baseNote

    return MonteCarloResult(
      config = effectiveConfig,
      targetDescription = targetDesc,
      unit = unit,
      nominalValue = nominalVal,
      samples = trialValues,
      succeededTrials = trialValues.size,
      failedTrials = failed,
      minValue = sorted.first(),
      maxValue = sorted.last(),
      meanValue = mean,
      stdDevValue = stdDev,
      p5Value = percentile(sorted, 0.05),
      p50Value = percentile(sorted, 0.50),
      p95Value = percentile(sorted, 0.95),
      worstCaseLow = wcLow,
      worstCaseHigh = wcHigh,
      histogram = buildHistogram(sorted, bins = 10),
      envelopePoints = envelope,
      activePartsSummary = activeSummary,
      note = combinedNote,
    )
  }

  private fun solveWithMode(
    sim: CircuitSimulator,
    flatProject: CircuitProject,
    mode: AnalysisMode,
    localization: LocalizedCatalogBundle?,
    probeNetId: Int? = null,
  ) = when (mode) {
    AnalysisMode.DC_OP -> sim.solveDcOperatingPoint(flatProject, localization)
    AnalysisMode.TRANSIENT -> sim.runTransientBatch(flatProject, durationSec = flatProject.simulationSettings.durationSec.coerceAtMost(0.05), dtSec = flatProject.simulationSettings.timeStepSec.coerceAtLeast(0.0005), localization = localization)
    AnalysisMode.AC_SWEEP -> sim.runAcAnalysis(flatProject, localization, probeNetIdOverride = probeNetId?.takeIf { it > 0 })
  }

  private fun resolvePreferredChannelKey(
    snap: com.example.model.SimulationSnapshot,
    netId: Int,
  ): String? {
    val firstSample = snap.oscilloscopeHistory.firstOrNull() ?: return null
    val netKey = "Net $netId"
    if (firstSample.channelVoltages.containsKey(netKey)) return netKey
    // Match the net against connected pins
    val netPin = snap.netByTerminal.entries.firstOrNull { it.value == netId }?.key
    if (netPin != null && firstSample.channelVoltages.isNotEmpty()) {
      val vExpected = snap.nodeVoltages[netId]
      if (vExpected != null) {
        val lastSample = snap.oscilloscopeHistory.last()
        val matchingKey =
          lastSample.channelVoltages.entries.minByOrNull { (_, v) -> abs(v - vExpected) }?.key
        if (matchingKey != null) return matchingKey
      }
    }
    return null
  }

  private fun findMinus3DbCutoffHz(points: List<com.example.model.AcFrequencyPoint>): Double? {
    if (points.size < 2) return null
    val peakDb = points.maxOf { it.magnitudeDb }
    val targetDb = peakDb - 3.0
    for (i in 0 until points.lastIndex) {
      val p0 = points[i]
      val p1 = points[i + 1]
      val d0 = p0.magnitudeDb - targetDb
      val d1 = p1.magnitudeDb - targetDb
      if ((d0 >= 0.0 && d1 <= 0.0) || (d0 <= 0.0 && d1 >= 0.0)) {
        val span = p1.magnitudeDb - p0.magnitudeDb
        val frac = if (abs(span) > 1e-12) ((targetDb - p0.magnitudeDb) / span).coerceIn(0.0, 1.0) else 0.5
        val logF = kotlin.math.ln(p0.frequencyHz.coerceAtLeast(1e-6)) +
          frac * (kotlin.math.ln(p1.frequencyHz.coerceAtLeast(1e-6)) - kotlin.math.ln(p0.frequencyHz.coerceAtLeast(1e-6)))
        return kotlin.math.exp(logF)
      }
    }
    return null
  }

  private fun extractScalar(
    snap: com.example.model.SimulationSnapshot,
    target: MonteCarloTarget,
    netId: Int,
    compId: String?,
    useAcCutoffMetric: Boolean,
    useAcMidbandDbMetric: Boolean,
  ): Double {
    return when (target) {
      MonteCarloTarget.NODE_VOLTAGE -> {
        when {
          useAcCutoffMetric -> findMinus3DbCutoffHz(snap.acSweepPoints) ?: Double.NaN
          useAcMidbandDbMetric -> {
            val pts = snap.acSweepPoints
            if (pts.isEmpty()) Double.NaN else pts[pts.size / 2].magnitudeDb
          }
          else -> snap.nodeVoltages[netId] ?: 0.0
        }
      }
      MonteCarloTarget.COMPONENT_CURRENT -> compId?.let { snap.componentStates[it]?.branchCurrentAmps } ?: 0.0
      MonteCarloTarget.COMPONENT_POWER -> compId?.let { snap.componentStates[it]?.powerWatts } ?: 0.0
    }
  }

  private fun extractTrace(
    snap: com.example.model.SimulationSnapshot,
    mode: AnalysisMode,
    netId: Int,
    fixedChannelKey: String?,
  ): List<Pair<Double, Double>>? {
    return when (mode) {
      AnalysisMode.AC_SWEEP ->
        if (snap.acSweepPoints.isEmpty()) null
        else snap.acSweepPoints.map { it.frequencyHz to it.magnitudeDb }
      AnalysisMode.TRANSIENT ->
        if (snap.oscilloscopeHistory.isEmpty()) null
        else {
          snap.oscilloscopeHistory.steppedDown(60).mapNotNull { sample ->
            val y =
              sample.netVoltages[netId]
                ?: fixedChannelKey?.let { sample.channelVoltages[it] }
                ?: return@mapNotNull null
            sample.timeSec to y
          }.takeIf { it.isNotEmpty() }
        }
      AnalysisMode.DC_OP -> null
    }
  }

  private fun <T> List<T>.steppedDown(maxPts: Int): List<T> {
    if (size <= maxPts) return this
    val stride = (size.toDouble() / maxPts).coerceAtLeast(1.0)
    val out = ArrayList<T>(maxPts)
    var idx = 0.0
    while (idx.toInt() < size) {
      out.add(this[idx.toInt()])
      idx += stride
    }
    return out
  }

  private fun interpolateYAt(trace: List<Pair<Double, Double>>, xTarget: Double): Double {
    if (trace.isEmpty()) return 0.0
    if (xTarget <= trace.first().first) return trace.first().second
    if (xTarget >= trace.last().first) return trace.last().second
    var lo = 0
    var hi = trace.lastIndex
    while (hi - lo > 1) {
      val mid = (lo + hi) ushr 1
      if (trace[mid].first <= xTarget) lo = mid else hi = mid
    }
    val (x0, y0) = trace[lo]
    val (x1, y1) = trace[hi]
    val dx = x1 - x0
    return if (abs(dx) > 1e-18) y0 + ((xTarget - x0) / dx) * (y1 - y0) else y0
  }

  private fun buildEnvelope(traces: List<List<Pair<Double, Double>>>): List<MonteCarloEnvelopePoint> {
    if (traces.isEmpty()) return emptyList()
    val refTrace = traces.maxByOrNull { it.size } ?: return emptyList()
    if (refTrace.isEmpty()) return emptyList()
    val out = ArrayList<MonteCarloEnvelopePoint>(refTrace.size)
    for (pt in refTrace) {
      val x = pt.first
      val ys = traces.map { interpolateYAt(it, x) }.sorted()
      out.add(
        MonteCarloEnvelopePoint(
          xValue = x,
          minY = ys.first(),
          medianY = ys[ys.size / 2],
          maxY = ys.last(),
        )
      )
    }
    return out
  }

  private fun percentile(sorted: List<Double>, q: Double): Double {
    if (sorted.isEmpty()) return 0.0
    if (sorted.size == 1) return sorted.first()
    val pos = q.coerceIn(0.0, 1.0) * (sorted.size - 1)
    val lo = pos.toInt()
    val hi = (lo + 1).coerceAtMost(sorted.lastIndex)
    val frac = pos - lo
    return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
  }

  private fun buildHistogram(sorted: List<Double>, bins: Int): List<MonteCarloHistogramBin> {
    if (sorted.isEmpty()) return emptyList()
    val lo = sorted.first()
    val hi = sorted.last()
    val span = (hi - lo)
    if (span <= 1e-12) {
      return listOf(MonteCarloHistogramBin(lo - 0.5, lo + 0.5, sorted.size))
    }
    val step = span / bins
    val counts = IntArray(bins)
    for (v in sorted) {
      val idx = ((v - lo) / step).toInt().coerceIn(0, bins - 1)
      counts[idx]++
    }
    return List(bins) { i ->
      MonteCarloHistogramBin(
        low = lo + i * step,
        high = lo + (i + 1) * step,
        count = counts[i],
      )
    }
  }
}
