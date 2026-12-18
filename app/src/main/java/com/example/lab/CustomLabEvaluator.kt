package com.example.lab

import com.example.model.CircuitProject
import com.example.model.LabVerificationRule
import com.example.model.PlacedComponent
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.StressLevel
import kotlin.math.abs
import kotlin.math.ln

data class RuleEvaluationOutcome(
  val rule: LabVerificationRule,
  val passed: Boolean,
  val label: String,
  val detail: String,
)

data class CustomLabEvaluationResult(
  val passed: Boolean,
  val summary: String,
  val outcomes: List<RuleEvaluationOutcome>,
) {
  val passedCount: Int get() = outcomes.count { it.passed }
  val totalCount: Int get() = outcomes.size
}

/**
 * Deterministic declarative verification harness for AI-generated custom laboratories.
 * Evaluates simulation convergence, node voltages, branch currents, power, transient trajectories,
 * AC sweep magnitudes, component parameter constraints, and overstress ratings.
 */
object CustomLabEvaluator {

  fun evaluate(
    rules: List<LabVerificationRule>,
    project: CircuitProject,
    snapshot: SimulationSnapshot,
    overstressSummary: CircuitOverstressSummary? = null,
  ): CustomLabEvaluationResult {
    if (rules.isEmpty()) {
      val ok = snapshot.converged && snapshot.status != SimulationStatus.ERROR
      return CustomLabEvaluationResult(
        passed = ok,
        summary = if (ok) "Simulation converged." else (snapshot.errorMessage ?: "Simulation did not converge."),
        outcomes = listOf(
          RuleEvaluationOutcome(
            rule = LabVerificationRule.SimulationConverged(),
            passed = ok,
            label = "Convergence",
            detail = snapshot.errorMessage ?: if (ok) "Converged" else "Solver error",
          )
        ),
      )
    }

    val compById = project.components.associateBy { it.id }
    val compByLabel = project.components.associateBy { it.label.lowercase() }
    val stress = overstressSummary ?: OverstressAnalyzer.analyze(project, snapshot)

    fun resolveComp(idOrLabel: String): PlacedComponent? =
      compById[idOrLabel] ?: compByLabel[idOrLabel.lowercase()]

    fun pinNetId(compIdOrLabel: String, pinId: String): Int? {
      val comp = resolveComp(compIdOrLabel) ?: return null
      return snapshot.netByTerminal[comp.id to pinId]
    }

    fun pinVoltage(compIdOrLabel: String, pinId: String): Double? {
      val comp = resolveComp(compIdOrLabel) ?: return null
      snapshot.pinStates[comp.id to pinId]?.voltage?.let { return it }
      val netId = snapshot.netByTerminal[comp.id to pinId] ?: return null
      return snapshot.nodeVoltages[netId]
    }

    val simHealthy = snapshot.converged && snapshot.status != SimulationStatus.ERROR
    val outcomes = mutableListOf<RuleEvaluationOutcome>()

    for (rule in rules) {
      when (rule) {
        is LabVerificationRule.SimulationConverged -> {
          val detail =
            if (simHealthy) "Converged (${snapshot.analysisMode.label})"
            else snapshot.errorMessage ?: "Circuit has open/short or solver error."
          outcomes += RuleEvaluationOutcome(
            rule = rule,
            passed = simHealthy,
            label = rule.description.ifBlank { "Solver convergence" },
            detail = detail,
          )
        }

        is LabVerificationRule.NoOverstressErrors -> {
          val exceeding = stress.rankedAlerts.filter { it.overallStatus == StressLevel.EXCEEDING }
          val ok = simHealthy && exceeding.isEmpty()
          val detail =
            if (!simHealthy) "Requires valid simulation."
            else if (exceeding.isEmpty()) "Zero overstressed components."
            else "Exceeding limits on: ${exceeding.joinToString { it.componentLabel }}"
          outcomes += RuleEvaluationOutcome(
            rule = rule,
            passed = ok,
            label = rule.description.ifBlank { "Component safety limits" },
            detail = detail,
          )
        }

        is LabVerificationRule.NodeVoltageRange -> {
          val v = if (simHealthy) pinVoltage(rule.componentId, rule.pinId) else null
          val ok = v != null && v.isFinite() && v in rule.minVolts..rule.maxVolts
          val label = rule.description.ifBlank { "${rule.componentId}.${rule.pinId} voltage" }
          val detail =
            if (v == null) "Node unavailable (${rule.componentId}.${rule.pinId})."
            else "Measured ${UnitFormatter.formatSI(v, "V")} (target ${UnitFormatter.formatSI(rule.minVolts, "V")}..${UnitFormatter.formatSI(rule.maxVolts, "V")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.DifferentialVoltageRange -> {
          val va = if (simHealthy) pinVoltage(rule.componentIdA, rule.pinIdA) else null
          val vb = if (simHealthy) pinVoltage(rule.componentIdB, rule.pinIdB) else null
          val diff = if (va != null && vb != null) va - vb else null
          val ok = diff != null && diff.isFinite() && diff in rule.minVolts..rule.maxVolts
          val label = rule.description.ifBlank { "V(${rule.componentIdA}.${rule.pinIdA} - ${rule.componentIdB}.${rule.pinIdB})" }
          val detail =
            if (diff == null) "Nodes unavailable."
            else "Measured ${UnitFormatter.formatSI(diff, "V")} (target ${UnitFormatter.formatSI(rule.minVolts, "V")}..${UnitFormatter.formatSI(rule.maxVolts, "V")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.ComponentCurrentRange -> {
          val comp = resolveComp(rule.componentId)
          val rawI = if (simHealthy && comp != null) snapshot.componentStates[comp.id]?.branchCurrentAmps else null
          val iVal = rawI?.let { if (rule.useAbsolute) abs(it) else it }
          val ok = iVal != null && iVal.isFinite() && iVal in rule.minAmps..rule.maxAmps
          val label = rule.description.ifBlank { "${comp?.label ?: rule.componentId} current" }
          val detail =
            if (iVal == null) "Current unavailable for ${rule.componentId}."
            else "Measured ${UnitFormatter.formatSI(iVal, "A")} (target ${UnitFormatter.formatSI(rule.minAmps, "A")}..${UnitFormatter.formatSI(rule.maxAmps, "A")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.ComponentVoltageDropRange -> {
          val comp = resolveComp(rule.componentId)
          val rawV = if (simHealthy && comp != null) snapshot.componentStates[comp.id]?.voltageDropVolts else null
          val vDrop = rawV?.let { if (rule.useAbsolute) abs(it) else it }
          val ok = vDrop != null && vDrop.isFinite() && vDrop in rule.minVolts..rule.maxVolts
          val label = rule.description.ifBlank { "${comp?.label ?: rule.componentId} voltage drop" }
          val detail =
            if (vDrop == null) "Voltage drop unavailable for ${rule.componentId}."
            else "Measured ${UnitFormatter.formatSI(vDrop, "V")} (target ${UnitFormatter.formatSI(rule.minVolts, "V")}..${UnitFormatter.formatSI(rule.maxVolts, "V")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.ComponentPowerRange -> {
          val comp = resolveComp(rule.componentId)
          val p = if (simHealthy && comp != null) snapshot.componentStates[comp.id]?.powerWatts else null
          val ok = p != null && p.isFinite() && p in rule.minWatts..rule.maxWatts
          val label = rule.description.ifBlank { "${comp?.label ?: rule.componentId} power" }
          val detail =
            if (p == null) "Power unavailable for ${rule.componentId}."
            else "Measured ${UnitFormatter.formatSI(p, "W")} (target ${UnitFormatter.formatSI(rule.minWatts, "W")}..${UnitFormatter.formatSI(rule.maxWatts, "W")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.TransientFinalVoltageRange -> {
          val netId = if (simHealthy) pinNetId(rule.componentId, rule.pinId) else null
          val vFinal =
            if (netId != null && snapshot.oscilloscopeHistory.isNotEmpty()) {
              snapshot.oscilloscopeHistory.last().netVoltages[netId]
            } else if (simHealthy) {
              pinVoltage(rule.componentId, rule.pinId)
            } else null
          val ok = vFinal != null && vFinal.isFinite() && vFinal in rule.minVolts..rule.maxVolts
          val label = rule.description.ifBlank { "${rule.componentId}.${rule.pinId} final transient voltage" }
          val detail =
            if (vFinal == null) "Transient final sample unavailable."
            else "Final ${UnitFormatter.formatSI(vFinal, "V")} (target ${UnitFormatter.formatSI(rule.minVolts, "V")}..${UnitFormatter.formatSI(rule.maxVolts, "V")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.TransientPeakVoltageRange -> {
          val netId = if (simHealthy) pinNetId(rule.componentId, rule.pinId) else null
          val samples =
            if (netId != null && snapshot.oscilloscopeHistory.isNotEmpty()) {
              snapshot.oscilloscopeHistory.mapNotNull { it.netVoltages[netId] }
            } else emptyList()
          val peak = samples.maxOrNull() ?: if (simHealthy) pinVoltage(rule.componentId, rule.pinId) else null
          val ok = peak != null && peak.isFinite() && peak in rule.minVolts..rule.maxVolts
          val label = rule.description.ifBlank { "${rule.componentId}.${rule.pinId} peak transient voltage" }
          val detail =
            if (peak == null) "Transient peak sample unavailable."
            else "Peak ${UnitFormatter.formatSI(peak, "V")} (target ${UnitFormatter.formatSI(rule.minVolts, "V")}..${UnitFormatter.formatSI(rule.maxVolts, "V")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.TransientVoltageSpanMin -> {
          val netId = if (simHealthy) pinNetId(rule.componentId, rule.pinId) else null
          val samples =
            if (netId != null) snapshot.oscilloscopeHistory.mapNotNull { it.netVoltages[netId] }
            else emptyList()
          val span =
            if (samples.size >= 2) (samples.maxOrNull()!! - samples.minOrNull()!!)
            else null
          val ok = span != null && span.isFinite() && span >= rule.minSwingVolts
          val label = rule.description.ifBlank { "${rule.componentId}.${rule.pinId} transient swing" }
          val detail =
            if (span == null) "Insufficient transient waveform samples."
            else "Measured swing ${UnitFormatter.formatSI(span, "V")} (min ${UnitFormatter.formatSI(rule.minSwingVolts, "V")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.AcMagnitudeAtFreqRange -> {
          val sweep = snapshot.acSweepPoints
          val point =
            if (simHealthy && sweep.isNotEmpty() && rule.targetHz > 0.0) {
              val targetLog = ln(rule.targetHz)
              sweep.minByOrNull { abs(ln(it.frequencyHz.coerceAtLeast(1e-6)) - targetLog) }
            } else null
          val magDb = point?.magnitudeDb
          val ok = magDb != null && magDb.isFinite() && magDb in rule.minDb..rule.maxDb
          val label = rule.description.ifBlank { "AC gain @ ${UnitFormatter.formatSI(rule.targetHz, "Hz")}" }
          val detail =
            if (point == null) "AC sweep data unavailable."
            else String.format(java.util.Locale.ROOT, "%.2f dB @ %s (target %.2f..%.2f dB)", point.magnitudeDb, UnitFormatter.formatSI(point.frequencyHz, "Hz"), rule.minDb, rule.maxDb)
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }

        is LabVerificationRule.ComponentParamRange -> {
          val comp = resolveComp(rule.componentId)
          val rawStr = comp?.params?.get(rule.paramKey)
          val numeric = rawStr?.let { UnitFormatter.parseSI(it) }
          val ok = numeric != null && numeric.isFinite() && numeric in rule.minValue..rule.maxValue
          val label = rule.description.ifBlank { "${comp?.label ?: rule.componentId}.${rule.paramKey}" }
          val detail =
            if (numeric == null) "Parameter ${rule.componentId}.${rule.paramKey} missing or non-numeric."
            else "Current $rawStr (target ${UnitFormatter.formatSI(rule.minValue, "")}..${UnitFormatter.formatSI(rule.maxValue, "")})"
          outcomes += RuleEvaluationOutcome(rule, ok, label, detail)
        }
      }
    }

    val allPassed = simHealthy && outcomes.all { it.passed }
    val summary =
      if (allPassed) {
        "All ${outcomes.size} verification checks passed."
      } else {
        val firstFail = outcomes.firstOrNull { !it.passed }
        if (!simHealthy) {
          snapshot.errorMessage ?: "Simulation failed to converge. Check connections and ground reference."
        } else {
          "${outcomes.count { it.passed }}/${outcomes.size} checks passed — ${firstFail?.label}: ${firstFail?.detail}"
        }
      }
    return CustomLabEvaluationResult(
      passed = allPassed,
      summary = summary,
      outcomes = outcomes,
    )
  }
}
