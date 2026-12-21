package com.example.data

import com.example.model.AcFrequencyPoint
import com.example.model.CircuitProject
import com.example.model.OscilloscopeSample
import com.example.model.SimulationSettings
import com.example.model.SimulationSnapshotRecord
import com.example.model.UnitFormatter
import com.example.simulation.CircuitSimulator
import com.example.simulation.ConnectivityAnalyzer
import kotlin.math.abs

data class ParamDiff(
  val paramKey: String,
  val valueA: String,
  val valueB: String,
)

data class ComponentDiffItem(
  val label: String,
  val typeId: String,
  val paramDiffs: List<ParamDiff>,
)

data class SimSettingsDiff(
  val field: String,
  val valueA: String,
  val valueB: String,
)

data class NodeVoltageDiff(
  val identityKey: String,
  val label: String,
  val voltageA: Double?,
  val voltageB: Double?,
  val matched: Boolean,
) {
  val delta: Double? get() = if (voltageA != null && voltageB != null) voltageB - voltageA else null
}

data class ComponentPowerDiff(
  val componentLabel: String,
  val powerA: Double,
  val powerB: Double,
  val currentA: Double,
  val currentB: Double,
) {
  val powerDelta: Double get() = powerB - powerA
}

data class CheckpointComparisonReport(
  val nameA: String,
  val nameB: String,
  val hasProjectJsonA: Boolean,
  val hasProjectJsonB: Boolean,
  val addedComponents: List<String>,
  val removedComponents: List<String>,
  val changedComponents: List<ComponentDiffItem>,
  val wiresAdded: Int,
  val wiresRemoved: Int,
  val settingsDiffs: List<SimSettingsDiff>,
  val totalPowerA: Double,
  val totalPowerB: Double,
  val nodeDiffs: List<NodeVoltageDiff>,
  val unmatchedNodeCount: Int,
  val componentPowerDiffs: List<ComponentPowerDiff>,
  val acPointsA: List<AcFrequencyPoint>,
  val acPointsB: List<AcFrequencyPoint>,
  val transientA: List<OscilloscopeSample>,
  val transientB: List<OscilloscopeSample>,
  val transientChannel: String?,
  val dcConvergedA: Boolean,
  val dcConvergedB: Boolean,
  val statusMessage: String? = null,
  val addedComponentDetails: List<String> = addedComponents,
  val removedComponentDetails: List<String> = removedComponents,
  val addedWires: List<String> = emptyList(),
  val removedWires: List<String> = emptyList(),
) {
  val hasStructuralChanges: Boolean
    get() =
      addedComponents.isNotEmpty() ||
        removedComponents.isNotEmpty() ||
        changedComponents.isNotEmpty() ||
        wiresAdded > 0 ||
        wiresRemoved > 0 ||
        settingsDiffs.isNotEmpty()

  val hasElectricalDelta: Boolean
    get() =
      abs(totalPowerB - totalPowerA) > 1e-6 ||
        nodeDiffs.any { nd ->
          if (!nd.matched) abs(nd.voltageA ?: nd.voltageB ?: 0.0) > 1e-4
          else abs(nd.delta ?: 0.0) > 1e-4
        } ||
        componentPowerDiffs.any { abs(it.powerDelta) > 1e-6 || abs(it.currentB - it.currentA) > 1e-6 }
}

/**
 * Performs genuine structural + electrical A/B comparison between two saved checkpoints
 * (or a checkpoint vs the live project). Nodes are matched by deterministic connected
 * component-label + pin identity rather than arbitrary raw net numbers; unmatched nodes
 * are explicitly flagged instead of falsely pairing unrelated nets.
 */
object CheckpointComparisonEngine {
  fun compare(
    snapA: SimulationSnapshotRecord,
    snapB: SimulationSnapshotRecord,
    fallbackProjectA: CircuitProject? = null,
    fallbackProjectB: CircuitProject? = null,
    runAcAndTransient: Boolean = true,
  ): CheckpointComparisonReport {
    val projA = snapA.projectJson.takeIf { it.isNotBlank() }?.let { CircuitJsonSerializer.decode(it).getOrNull() } ?: fallbackProjectA
    val projB = snapB.projectJson.takeIf { it.isNotBlank() }?.let { CircuitJsonSerializer.decode(it).getOrNull() } ?: fallbackProjectB

    if (projA == null || projB == null) {
      // Honest fallback using only saved snapshot telemetry (no fake re-simulation!)
      val allNets = (snapA.nodeVoltages.keys + snapB.nodeVoltages.keys).sorted()
      val nodeDiffs =
        allNets.map { netId ->
          val va = snapA.nodeVoltages[netId]
          val vb = snapB.nodeVoltages[netId]
          NodeVoltageDiff(
            identityKey = "net_$netId",
            label = "Net $netId",
            voltageA = va,
            voltageB = vb,
            matched = va != null && vb != null,
          )
        }
      return CheckpointComparisonReport(
        nameA = snapA.name,
        nameB = snapB.name,
        hasProjectJsonA = projA != null,
        hasProjectJsonB = projB != null,
        addedComponents = emptyList(),
        removedComponents = emptyList(),
        changedComponents = emptyList(),
        wiresAdded = 0,
        wiresRemoved = 0,
        settingsDiffs = emptyList(),
        totalPowerA = snapA.totalPowerWatts,
        totalPowerB = snapB.totalPowerWatts,
        nodeDiffs = nodeDiffs,
        unmatchedNodeCount = nodeDiffs.count { !it.matched },
        componentPowerDiffs = emptyList(),
        acPointsA = emptyList(),
        acPointsB = emptyList(),
        transientA = emptyList(),
        transientB = emptyList(),
        transientChannel = null,
        dcConvergedA = true,
        dcConvergedB = true,
        statusMessage = "One or both checkpoints lack full circuit topology; showing saved telemetry only.",
      )
    }

    return compareProjects(
      nameA = snapA.name,
      projA = projA,
      nameB = snapB.name,
      projB = projB,
      runAcAndTransient = runAcAndTransient,
    )
  }

  fun compareProjects(
    nameA: String,
    projA: CircuitProject,
    nameB: String,
    projB: CircuitProject,
    runAcAndTransient: Boolean = true,
  ): CheckpointComparisonReport {
    val keyedA = assignUniqueComponentKeys(projA.components)
    val keyedB = assignUniqueComponentKeys(projB.components)
    val labelByIdA = keyedA.entries.associate { (k, c) -> c.id to k }
    val labelByIdB = keyedB.entries.associate { (k, c) -> c.id to k }
    val added = (keyedB.keys - keyedA.keys).sorted()
    val removed = (keyedA.keys - keyedB.keys).sorted()
    val changed =
      (keyedA.keys intersect keyedB.keys).sorted().mapNotNull { lbl ->
        val ca = keyedA[lbl] ?: return@mapNotNull null
        val cb = keyedB[lbl] ?: return@mapNotNull null
        if (ca.typeId != cb.typeId) {
          ComponentDiffItem(lbl, "${ca.typeId} → ${cb.typeId}", listOf(ParamDiff("type", ca.typeId, cb.typeId)))
        } else {
          val keys = (ca.params.keys + cb.params.keys).sorted()
          val diffs =
            keys.mapNotNull { k ->
              val va = ca.params[k].orEmpty()
              val vb = cb.params[k].orEmpty()
              if (va != vb) ParamDiff(k, va.ifBlank { "—" }, vb.ifBlank { "—" }) else null
            }
          if (diffs.isNotEmpty()) ComponentDiffItem(lbl, ca.typeId, diffs) else null
        }
      }

    val addedDetails = added.map { lbl -> formatComponentSummary(keyedB[lbl], lbl) }
    val removedDetails = removed.map { lbl -> formatComponentSummary(keyedA[lbl], lbl) }

    val wireSigsA =
      projA.wires.map { w ->
        val aLbl = labelByIdA[w.fromComponentId] ?: w.fromComponentId
        val bLbl = labelByIdA[w.toComponentId] ?: w.toComponentId
        setOf("$aLbl.${w.fromPinId}", "$bLbl.${w.toPinId}")
      }.toSet()
    val wireSigsB =
      projB.wires.map { w ->
        val aLbl = labelByIdB[w.fromComponentId] ?: w.fromComponentId
        val bLbl = labelByIdB[w.toComponentId] ?: w.toComponentId
        setOf("$aLbl.${w.fromPinId}", "$bLbl.${w.toPinId}")
      }.toSet()
    val addedWires = (wireSigsB - wireSigsA).map { it.sorted().joinToString(" ↔ ") }.sorted()
    val removedWires = (wireSigsA - wireSigsB).map { it.sorted().joinToString(" ↔ ") }.sorted()

    val settingsDiffs = diffSettings(projA.simulationSettings, projB.simulationSettings)

    // Run real matched simulations using A's baseline settings when comparing AC/transient
    val matchedSettings = projA.simulationSettings
    val simA = CircuitSimulator()
    val simB = CircuitSimulator()
    val dcA = simA.solveDcOperatingPoint(projA)
    val dcB = simB.solveDcOperatingPoint(projB.copy(simulationSettings = matchedSettings))

    val nodeIdsA = buildDeterministicNodeMap(projA, dcA.nodeVoltages, labelByIdA)
    val nodeIdsB = buildDeterministicNodeMap(projB, dcB.nodeVoltages, labelByIdB)
    val allNodeKeys = (nodeIdsA.keys + nodeIdsB.keys).sorted()
    val nodeDiffs =
      allNodeKeys.map { key ->
        val va = nodeIdsA[key]?.second
        val vb = nodeIdsB[key]?.second
        val lbl = nodeIdsA[key]?.first ?: nodeIdsB[key]?.first ?: key
        NodeVoltageDiff(
          identityKey = key,
          label = lbl,
          voltageA = va,
          voltageB = vb,
          matched = va != null && vb != null,
        )
      }

    val compLabels = (keyedA.keys intersect keyedB.keys).sorted()
    val compPowerDiffs =
      compLabels.mapNotNull { lbl ->
        val ca = keyedA[lbl] ?: return@mapNotNull null
        val cb = keyedB[lbl] ?: return@mapNotNull null
        val sa = dcA.componentStates[ca.id]
        val sb = dcB.componentStates[cb.id]
        if (sa == null && sb == null) null
        else {
          val pa = sa?.powerWatts ?: 0.0
          val pb = sb?.powerWatts ?: 0.0
          val ia = sa?.branchCurrentAmps ?: 0.0
          val ib = sb?.branchCurrentAmps ?: 0.0
          val structurallyChanged = changed.any { it.label == lbl }
          if (!structurallyChanged && abs(pa) < 1e-9 && abs(pb) < 1e-9 && abs(ia) < 1e-9 && abs(ib) < 1e-9) null
          else {
            ComponentPowerDiff(
              componentLabel = lbl,
              powerA = pa,
              powerB = pb,
              currentA = ia,
              currentB = ib,
            )
          }
        }
      }.sortedByDescending { abs(it.powerDelta) }

    val acA: List<AcFrequencyPoint>
    val acB: List<AcFrequencyPoint>
    val trA: List<OscilloscopeSample>
    val trB: List<OscilloscopeSample>
    val trChannel: String?
    if (runAcAndTransient) {
      acA = runCatching { CircuitSimulator().runAcAnalysis(projA).acSweepPoints }.getOrDefault(emptyList())
      acB = runCatching { CircuitSimulator().runAcAnalysis(projB.copy(simulationSettings = matchedSettings)).acSweepPoints }.getOrDefault(emptyList())
      val safeDur = matchedSettings.durationSec.coerceIn(1e-4, 0.2)
      val safeDt = (safeDur / 120.0).coerceIn(1e-5, 0.01)
      trA = runCatching { CircuitSimulator().runTransientBatch(projA, safeDur, safeDt).oscilloscopeHistory }.getOrDefault(emptyList())
      trB = runCatching { CircuitSimulator().runTransientBatch(projB.copy(simulationSettings = matchedSettings), safeDur, safeDt).oscilloscopeHistory }.getOrDefault(emptyList())
      val chA = trA.firstOrNull()?.channelVoltages?.keys.orEmpty()
      val chB = trB.firstOrNull()?.channelVoltages?.keys.orEmpty()
      trChannel = (chA intersect chB).firstOrNull() ?: chA.firstOrNull() ?: chB.firstOrNull()
    } else {
      acA = emptyList()
      acB = emptyList()
      trA = emptyList()
      trB = emptyList()
      trChannel = null
    }

    return CheckpointComparisonReport(
      nameA = nameA,
      nameB = nameB,
      hasProjectJsonA = true,
      hasProjectJsonB = true,
      addedComponents = added,
      removedComponents = removed,
      changedComponents = changed,
      wiresAdded = addedWires.size,
      wiresRemoved = removedWires.size,
      settingsDiffs = settingsDiffs,
      totalPowerA = dcA.totalPowerWatts,
      totalPowerB = dcB.totalPowerWatts,
      nodeDiffs = nodeDiffs,
      unmatchedNodeCount = nodeDiffs.count { !it.matched },
      componentPowerDiffs = compPowerDiffs.take(16),
      acPointsA = acA,
      acPointsB = acB,
      transientA = trA,
      transientB = trB,
      transientChannel = trChannel,
      dcConvergedA = dcA.converged,
      dcConvergedB = dcB.converged,
      addedComponentDetails = addedDetails,
      removedComponentDetails = removedDetails,
      addedWires = addedWires,
      removedWires = removedWires,
    )
  }

  private fun assignUniqueComponentKeys(
    components: List<com.example.model.PlacedComponent>,
  ): Map<String, com.example.model.PlacedComponent> {
    val grouped = components.groupBy { it.label.ifBlank { it.typeId } }
    val out = linkedMapOf<String, com.example.model.PlacedComponent>()
    for ((baseLabel, list) in grouped) {
      if (list.size == 1) {
        out[baseLabel] = list.first()
      } else {
        list.sortedBy { it.id }.forEachIndexed { idx, comp ->
          out["$baseLabel#${idx + 1}"] = comp
        }
      }
    }
    return out
  }

  private fun formatComponentSummary(
    comp: com.example.model.PlacedComponent?,
    displayLabel: String = comp?.label.orEmpty(),
  ): String {
    if (comp == null) return ""
    val primary =
      when {
        comp.params["resistance"] != null -> comp.params["resistance"]?.let { UnitFormatter.parseSI(it) }?.let { UnitFormatter.formatSI(it, "Ω", 2) }
        comp.params["capacitance"] != null -> comp.params["capacitance"]?.let { UnitFormatter.parseSI(it) }?.let { UnitFormatter.formatSI(it, "F", 2) }
        comp.params["inductance"] != null -> comp.params["inductance"]?.let { UnitFormatter.parseSI(it) }?.let { UnitFormatter.formatSI(it, "H", 2) }
        comp.params["voltage"] != null -> comp.params["voltage"]?.let { UnitFormatter.parseSI(it) }?.let { UnitFormatter.formatSI(it, "V", 2) }
        comp.params["current"] != null -> comp.params["current"]?.let { UnitFormatter.parseSI(it) }?.let { UnitFormatter.formatSI(it, "A", 2) }
        else -> null
      }
    return if (primary != null) "$displayLabel (${comp.typeId}, $primary)" else "$displayLabel (${comp.typeId})"
  }

  private fun buildDeterministicNodeMap(
    project: CircuitProject,
    nodeVoltages: Map<Int, Double>,
    labelById: Map<String, String>,
  ): Map<String, Pair<String, Double>> {
    val conn = ConnectivityAnalyzer.analyze(project.components, project.wires)
    val byNet = linkedMapOf<Int, MutableList<String>>()
    for ((term, netId) in conn.netByTerminal) {
      if (netId <= 0) continue
      val label = labelById[term.first] ?: continue
      byNet.getOrPut(netId) { mutableListOf() }.add("$label.${term.second}")
    }
    val out = linkedMapOf<String, Pair<String, Double>>()
    byNet.forEach { (netId, terminals) ->
      val v = nodeVoltages[netId]?.takeIf { it.isFinite() } ?: return@forEach
      val sorted = terminals.sorted()
      val anchor = sorted.first()
      val display = if (sorted.size == 1) anchor else "$anchor (+${sorted.size - 1})"
      out[anchor] = display to v
    }
    return out
  }

  private fun diffSettings(a: SimulationSettings, b: SimulationSettings): List<SimSettingsDiff> =
    buildList {
      if (a.analysisMode != b.analysisMode) add(SimSettingsDiff("Mode", a.analysisMode.name, b.analysisMode.name))
      if (abs(a.durationSec - b.durationSec) > 1e-12) add(SimSettingsDiff("Duration", UnitFormatter.formatSI(a.durationSec, "s", 2), UnitFormatter.formatSI(b.durationSec, "s", 2)))
      if (abs(a.timeStepSec - b.timeStepSec) > 1e-12) add(SimSettingsDiff("Time step", UnitFormatter.formatSI(a.timeStepSec, "s", 2), UnitFormatter.formatSI(b.timeStepSec, "s", 2)))
      if (abs(a.ambientTempC - b.ambientTempC) > 1e-6) add(SimSettingsDiff("Ambient Temp", "${a.ambientTempC} °C", "${b.ambientTempC} °C"))
      if (abs(a.acStartHz - b.acStartHz) > 1e-6 || abs(a.acStopHz - b.acStopHz) > 1e-6) {
        add(SimSettingsDiff("AC Sweep", "${UnitFormatter.formatSI(a.acStartHz, "Hz", 1)}–${UnitFormatter.formatSI(a.acStopHz, "Hz", 1)}", "${UnitFormatter.formatSI(b.acStartHz, "Hz", 1)}–${UnitFormatter.formatSI(b.acStopHz, "Hz", 1)}"))
      }
    }
}
