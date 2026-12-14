package com.example.catalog

import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.FormulaEntry
import com.example.model.GuidedLesson
import com.example.model.GuidedStep
import com.example.model.LearningLevel
import com.example.model.LessonQuizQuestion
import com.example.model.PlacedComponent
import com.example.model.SimulationSettings
import com.example.model.VisualizationMode
import com.example.model.Wire

internal fun lComp(
  id: String,
  typeId: String,
  label: String,
  x: Float,
  y: Float,
  rot: Int = 0,
  params: Map<String, String> = emptyMap(),
): PlacedComponent =
  PlacedComponent(id = id, typeId = typeId, label = label, x = x, y = y, rotationDeg = rot, params = params)

internal fun lWire(
  id: String,
  c1: String,
  p1: String,
  c2: String,
  p2: String,
): Wire = Wire(id = id, fromComponentId = c1, fromPinId = p1, toComponentId = c2, toPinId = p2)

internal fun lEq(name: String, expr: String, desc: String): FormulaEntry =
  FormulaEntry(title = name, formula = expr, explanation = desc)

internal fun lStep(
  num: Int,
  title: String,
  instruction: String,
  hint: String,
  comps: List<String> = emptyList(),
  pins: List<Pair<String, String>> = emptyList(),
  requireSim: Boolean = false,
): GuidedStep =
  GuidedStep(
    stepNumber = num,
    title = title,
    instruction = instruction,
    hint = hint,
    highlightComponentIds = comps,
    highlightPinPairs = pins,
    requiresSimulationRun = requireSim,
  )

internal fun lQuiz(
  id: String,
  prompt: String,
  options: List<String>,
  correctIndex: Int,
  explanation: String,
): LessonQuizQuestion =
  LessonQuizQuestion(
    id = id,
    prompt = prompt,
    options = options,
    correctIndex = correctIndex,
    explanation = explanation,
  )

internal fun lProject(
  id: String,
  name: String,
  desc: String,
  mode: AnalysisMode = AnalysisMode.DC_OP,
  dt: Double = 0.0005,
  dur: Double = 0.1,
  vis: VisualizationMode = VisualizationMode.SCHEMATIC,
  acStart: Double = 10.0,
  acStop: Double = 100000.0,
  components: List<PlacedComponent>,
  wires: List<Wire>,
): CircuitProject =
  CircuitProject(
    id = id,
    name = name,
    description = desc,
    isDemo = true,
    preferredVisualization = vis,
    simulationSettings =
      SimulationSettings(
        analysisMode = mode,
        timeStepSec = dt,
        durationSec = dur,
        acStartHz = acStart,
        acStopHz = acStop,
      ),
    components = components,
    wires = wires,
  )

internal fun buildLesson(
  id: String,
  level: LearningLevel,
  order: Int,
  title: String,
  minutes: Int,
  summary: String,
  objectives: List<String>,
  intro: String,
  theory: String,
  equations: List<FormulaEntry>,
  project: CircuitProject,
  starter: CircuitProject? = null,
  steps: List<GuidedStep>,
  experiments: List<String>,
  quiz: List<LessonQuizQuestion>,
  conclusion: String,
  relatedTypes: List<String> = emptyList(),
): GuidedLesson =
  GuidedLesson(
    id = id,
    level = level,
    orderInLevel = order,
    title = title,
    durationMinutes = minutes,
    summary = summary,
    objectives = objectives,
    introduction = intro,
    theory = theory,
    equations = equations,
    circuitProject = project,
    starterProject = starter,
    steps = steps,
    experimentPrompts = experiments,
    quizQuestions = quiz,
    conclusion = conclusion,
    relatedTypeIds = relatedTypes,
  )

internal fun validateLessonCatalog(lessons: List<GuidedLesson>): List<String> {
  val errors = mutableListOf<String>()
  val seenIds = mutableSetOf<String>()
  for (lesson in lessons) {
    if (!seenIds.add(lesson.id)) {
      errors += "Duplicate lesson id '${lesson.id}'"
    }
    val projects = listOfNotNull(lesson.circuitProject, lesson.starterProject)
    for (proj in projects) {
      val compById = proj.components.associateBy { it.id }
      for (comp in proj.components) {
        val def = ComponentCatalog.find(comp.typeId)
        if (def == null) {
          errors += "${lesson.id}/${proj.id}: unknown typeId '${comp.typeId}' on '${comp.id}'"
          continue
        }
        val validParamKeys = def.params.map { it.key }.toSet()
        for ((k, v) in comp.params) {
          val pDef = def.params.firstOrNull { it.key == k }
          if (pDef == null) {
            errors += "${lesson.id}/${proj.id}: unknown param '$k' on '${comp.id}' (${comp.typeId})"
          } else if (pDef.choices.isNotEmpty() && v !in pDef.choices) {
            errors += "${lesson.id}/${proj.id}: choice '$v' invalid for '${comp.id}.$k'"
          }
        }
      }
      for (wire in proj.wires) {
        val fromComp = compById[wire.fromComponentId]
        val toComp = compById[wire.toComponentId]
        if (fromComp == null || toComp == null) {
          errors += "${lesson.id}/${proj.id}: wire '${wire.id}' references missing component"
          continue
        }
        val fromPins = ComponentCatalog.find(fromComp.typeId)?.pins?.map { it.id }.orEmpty().toSet()
        val toPins = ComponentCatalog.find(toComp.typeId)?.pins?.map { it.id }.orEmpty().toSet()
        if (wire.fromPinId !in fromPins) {
          errors += "${lesson.id}/${proj.id}: wire '${wire.id}' invalid pin '${wire.fromComponentId}.${wire.fromPinId}'"
        }
        if (wire.toPinId !in toPins) {
          errors += "${lesson.id}/${proj.id}: wire '${wire.id}' invalid pin '${wire.toComponentId}.${wire.toPinId}'"
        }
      }
    }
    for (quiz in lesson.quizQuestions) {
      if (quiz.correctIndex !in quiz.options.indices) {
        errors += "${lesson.id}: quiz '${quiz.id}' correctIndex=${quiz.correctIndex} out of bounds"
      }
    }
  }
  return errors
}
