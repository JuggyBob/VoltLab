package com.example.lab

import com.example.catalog.ComponentCatalog
import com.example.layout.AutoLayoutEngine
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.CustomLabSpec
import com.example.model.LabVerificationRule
import com.example.model.SimulationSnapshot
import com.example.model.SimulationStatus
import com.example.simulation.CircuitSimulator
import com.example.simulation.OverstressAnalyzer

data class CustomLabValidationReport(
  val isValid: Boolean,
  val normalizedSpec: CustomLabSpec?,
  val issues: List<String>,
  val repairedEvaluation: CustomLabEvaluationResult? = null,
  val faultedEvaluation: CustomLabEvaluationResult? = null,
)

/**
 * Pre-flight validation & simulation harness for AI-generated custom labs.
 * Rejects any lab with unsupported VoltLab component types, invalid pin IDs, missing grounds,
 * non-converging reference solution, failing target verification rules on the repaired circuit,
 * or a faulted circuit that already passes verification (unbroken lab).
 */
object CustomLabValidator {

  fun validateAndNormalize(spec: CustomLabSpec): CustomLabValidationReport {
    val issues = mutableListOf<String>()

    if (spec.title.isBlank()) issues += "Lab title is blank."
    if (spec.symptomSummary.isBlank()) issues += "Lab symptom summary is blank."
    if (spec.expectedBehavior.isBlank()) issues += "Lab expected behavior is blank."
    if (spec.studySections.isEmpty()) issues += "Introductory study phase requires at least 1 study section."
    if (spec.verificationRules.isEmpty()) issues += "At least 1 verification rule is required."

    val repaired = normalizeProject(spec.repairedProject, defaultName = "${spec.title} (Reference)")
    val faulted = normalizeProject(spec.faultedProject, defaultName = spec.title.ifBlank { "Custom Lab" })

    validateProjectTopology(repaired, "repairedProject", issues)
    validateProjectTopology(faulted, "faultedProject", issues)

    // Ensure rule references resolve to components/pins in repairedProject
    val repCompById = repaired.components.associateBy { it.id }
    val repCompByLabel = repaired.components.associateBy { it.label.lowercase() }
    for (rule in spec.verificationRules) {
      when (rule) {
        is LabVerificationRule.NodeVoltageRange ->
          checkPinRef(rule.componentId, rule.pinId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.DifferentialVoltageRange -> {
          checkPinRef(rule.componentIdA, rule.pinIdA, repCompById, repCompByLabel, issues)
          checkPinRef(rule.componentIdB, rule.pinIdB, repCompById, repCompByLabel, issues)
        }
        is LabVerificationRule.TransientFinalVoltageRange ->
          checkPinRef(rule.componentId, rule.pinId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.TransientPeakVoltageRange ->
          checkPinRef(rule.componentId, rule.pinId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.TransientVoltageSpanMin ->
          checkPinRef(rule.componentId, rule.pinId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.ComponentCurrentRange ->
          checkCompRef(rule.componentId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.ComponentVoltageDropRange ->
          checkCompRef(rule.componentId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.ComponentPowerRange ->
          checkCompRef(rule.componentId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.ComponentParamRange ->
          checkCompRef(rule.componentId, repCompById, repCompByLabel, issues)
        is LabVerificationRule.SimulationConverged,
        is LabVerificationRule.NoOverstressErrors,
        is LabVerificationRule.AcMagnitudeAtFreqRange -> Unit
      }
    }

    if (issues.isNotEmpty()) {
      return CustomLabValidationReport(isValid = false, normalizedSpec = null, issues = issues.distinct())
    }

    // Run actual simulation on repairedProject
    val repairedSimSnap = runDeterministicSimulation(repaired)
    val repairedStress = OverstressAnalyzer.analyze(repaired, repairedSimSnap)
    val repairedEval = CustomLabEvaluator.evaluate(spec.verificationRules, repaired, repairedSimSnap, repairedStress)

    if (!repairedSimSnap.converged || repairedSimSnap.status == SimulationStatus.ERROR) {
      issues += "repairedProject failed to simulate cleanly: ${repairedSimSnap.errorMessage ?: "non-convergent circuit"}."
    } else if (!repairedEval.passed) {
      val failedDesc = repairedEval.outcomes.filterNot { it.passed }.joinToString("; ") { "${it.label}: ${it.detail}" }
      issues += "repairedProject failed its own target verification rules: $failedDesc"
    }

    // Run actual simulation on faultedProject — MUST NOT start already solved!
    val faultedSimSnap = runDeterministicSimulation(faulted)
    val faultedStress = OverstressAnalyzer.analyze(faulted, faultedSimSnap)
    val faultedEval = CustomLabEvaluator.evaluate(spec.verificationRules, faulted, faultedSimSnap, faultedStress)
    if (faultedEval.passed) {
      issues += "faultedProject already passes all verification rules before the student makes any changes."
    }

    if (issues.isNotEmpty()) {
      return CustomLabValidationReport(
        isValid = false,
        normalizedSpec = null,
        issues = issues.distinct(),
        repairedEvaluation = repairedEval,
        faultedEvaluation = faultedEval,
      )
    }

    // Synchronize simulationSettings between faulted and repaired so verification uses the intended mode
    val alignedFaulted = faulted.copy(simulationSettings = repaired.simulationSettings)
    val arrangedFaulted = autoArrangeIfCrowded(alignedFaulted)
    val arrangedRepaired = autoArrangeIfCrowded(repaired)

    val normalized =
      spec.copy(
        faultedProject = arrangedFaulted,
        repairedProject = arrangedRepaired,
      )

    return CustomLabValidationReport(
      isValid = true,
      normalizedSpec = normalized,
      issues = emptyList(),
      repairedEvaluation = repairedEval,
      faultedEvaluation = faultedEval,
    )
  }

  fun runDeterministicSimulation(project: CircuitProject): SimulationSnapshot {
    val sim = CircuitSimulator()
    val settings = project.simulationSettings
    return when (settings.analysisMode) {
      AnalysisMode.DC_OP -> sim.solveDcOperatingPoint(project)
      AnalysisMode.AC_SWEEP -> sim.runAcAnalysis(project)
      AnalysisMode.TRANSIENT -> {
        val dur = settings.durationSec.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(1e-5, 2.0) ?: 0.05
        val dt = settings.timeStepSec.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(1e-6, dur / 5.0) ?: (dur / 100.0)
        sim.runTransientBatch(project, durationSec = dur, dtSec = dt)
      }
    }
  }

  private fun normalizeProject(project: CircuitProject, defaultName: String): CircuitProject {
    val settings = project.simulationSettings
    val safeDur = if (settings.durationSec.isFinite() && settings.durationSec > 0.0) settings.durationSec.coerceIn(1e-5, 2.0) else 0.05
    val safeDt = if (settings.timeStepSec.isFinite() && settings.timeStepSec > 0.0) settings.timeStepSec.coerceIn(1e-6, safeDur / 5.0) else (safeDur / 100.0)
    val safeAcStart = if (settings.acStartHz.isFinite() && settings.acStartHz > 0.0) settings.acStartHz else 1.0
    val safeAcStop = if (settings.acStopHz.isFinite() && settings.acStopHz > safeAcStart) settings.acStopHz else 1_000_000.0

    // Fill missing default params from ComponentCatalog definitions so components always behave deterministically
    val normalizedComps =
      project.components.map { comp ->
        val def = ComponentCatalog.find(comp.typeId)
        if (def == null) comp
        else {
          val defaults = def.params.associate { it.key to it.defaultValue }
          comp.copy(params = defaults + comp.params)
        }
      }

    return project.copy(
      name = project.name.ifBlank { defaultName },
      isDemo = false,
      components = normalizedComps,
      simulationSettings =
        settings.copy(
          durationSec = safeDur,
          timeStepSec = safeDt,
          acStartHz = safeAcStart,
          acStopHz = safeAcStop,
          acPointsPerDecade = settings.acPointsPerDecade.coerceIn(5, 24),
        ),
    )
  }

  private fun autoArrangeIfCrowded(project: CircuitProject): CircuitProject {
    val plan = AutoLayoutEngine.plan(project)
    return if (plan.overlapsBefore > 0 || project.components.all { it.x == 0f && it.y == 0f }) {
      plan.updatedProject
    } else {
      project
    }
  }

  private fun validateProjectTopology(
    project: CircuitProject,
    tag: String,
    issues: MutableList<String>,
  ) {
    if (project.components.size < 2) {
      issues += "$tag must contain at least 2 components."
      return
    }
    if (project.wires.isEmpty()) {
      issues += "$tag must contain wires connecting components."
    }
    val compById = project.components.associateBy { it.id }
    if (compById.size != project.components.size) {
      issues += "$tag contains duplicate component IDs."
    }

    var hasGround = false
    for (comp in project.components) {
      if (comp.typeId == "ground") hasGround = true
      val def = ComponentCatalog.find(comp.typeId)
      if (def == null) {
        issues += "$tag uses unsupported VoltLab component typeId '${comp.typeId}' (on ${comp.label})."
      }
    }
    if (!hasGround && tag == "repairedProject") {
      issues += "repairedProject must include at least one 'ground' component."
    }

    for (w in project.wires) {
      val fromComp = compById[w.fromComponentId]
      val toComp = compById[w.toComponentId]
      if (fromComp == null) {
        issues += "$tag wire '${w.id}' references missing fromComponentId '${w.fromComponentId}'."
      } else {
        val def = ComponentCatalog.find(fromComp.typeId)
        if (def != null && def.pins.none { it.id == w.fromPinId }) {
          issues += "$tag wire '${w.id}' references invalid pin '${w.fromPinId}' on ${fromComp.typeId} (${def.pins.joinToString { it.id }})."
        }
      }
      if (toComp == null) {
        issues += "$tag wire '${w.id}' references missing toComponentId '${w.toComponentId}'."
      } else {
        val def = ComponentCatalog.find(toComp.typeId)
        if (def != null && def.pins.none { it.id == w.toPinId }) {
          issues += "$tag wire '${w.id}' references invalid pin '${w.toPinId}' on ${toComp.typeId} (${def.pins.joinToString { it.id }})."
        }
      }
    }
  }

  private fun checkCompRef(
    idOrLabel: String,
    byId: Map<String, com.example.model.PlacedComponent>,
    byLabel: Map<String, com.example.model.PlacedComponent>,
    issues: MutableList<String>,
  ) {
    if (byId[idOrLabel] == null && byLabel[idOrLabel.lowercase()] == null) {
      issues += "Verification rule references unknown component '$idOrLabel'."
    }
  }

  private fun checkPinRef(
    idOrLabel: String,
    pinId: String,
    byId: Map<String, com.example.model.PlacedComponent>,
    byLabel: Map<String, com.example.model.PlacedComponent>,
    issues: MutableList<String>,
  ) {
    val comp = byId[idOrLabel] ?: byLabel[idOrLabel.lowercase()]
    if (comp == null) {
      issues += "Verification rule references unknown component '$idOrLabel'."
      return
    }
    val def = ComponentCatalog.find(comp.typeId)
    if (def != null && def.pins.none { it.id == pinId }) {
      issues += "Verification rule references invalid pin '$pinId' on component '${comp.label}' (${comp.typeId})."
    }
  }
}
