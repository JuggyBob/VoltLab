package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class LearningLevel(
  val number: Int,
  val title: String,
  val shortTitle: String,
  val subtitle: String,
  val badge: String,
) {
  LEVEL_1_BEGINNER(
    number = 1,
    title = "Level 1: Foundations & DC Basics",
    shortTitle = "Beginner",
    subtitle = "Charge, voltage, current, Ohm's law, switches, LEDs, and series/parallel intuition.",
    badge = "L1 • Beginner",
  ),
  LEVEL_2_ELEMENTARY(
    number = 2,
    title = "Level 2: Circuit Laws & Passive Reactance",
    shortTitle = "Elementary",
    subtitle = "KVL, KCL, dividers, capacitors, inductors, RC time constants, and diodes.",
    badge = "L2 • Elementary",
  ),
  LEVEL_3_INTERMEDIATE(
    number = 3,
    title = "Level 3: Analog, Transistors & Filters",
    shortTitle = "Intermediate",
    subtitle = "Zener regulation, BJT/MOSFET switching, op-amp amplifiers, comparators, and active filters.",
    badge = "L3 • Intermediate",
  ),
  LEVEL_4_ADVANCED(
    number = 4,
    title = "Level 4: Oscillators, Digital Logic & Mixed Signal",
    shortTitle = "Advanced",
    subtitle = "555 timers, RLC resonance, logic gates, flip-flops, counters, and power control.",
    badge = "L4 • Advanced",
  ),
  LEVEL_5_PRACTICAL(
    number = 5,
    title = "Level 5: Practical Engineering Projects",
    shortTitle = "Practical",
    subtitle = "Complete real-world labs: DC supplies, automated night lamps, motor drivers, and MCU systems.",
    badge = "L5 • Practical",
  ),
}

data class LessonQuizQuestion(
  val id: String,
  val prompt: String,
  val options: List<String>,
  val correctIndex: Int,
  val explanation: String,
)

data class GuidedStep(
  val stepNumber: Int,
  val title: String,
  val instruction: String,
  val hint: String,
  val highlightComponentIds: List<String> = emptyList(),
  val highlightPinPairs: List<Pair<String, String>> = emptyList(),
  val requiresSimulationRun: Boolean = false,
  val verificationPrompt: String = "",
)

data class GuidedLesson(
  val id: String,
  val level: LearningLevel,
  val orderInLevel: Int,
  val title: String,
  val durationMinutes: Int,
  val summary: String,
  val objectives: List<String>,
  val introduction: String,
  val theory: String,
  val equations: List<FormulaEntry>,
  val circuitProject: CircuitProject,
  val starterProject: CircuitProject? = null,
  val steps: List<GuidedStep>,
  val experimentPrompts: List<String>,
  val quizQuestions: List<LessonQuizQuestion>,
  val conclusion: String,
  val relatedTypeIds: List<String> = emptyList(),
)

@Serializable
data class LearningProgress(
  val completedLessonIds: Set<String> = emptySet(),
  val currentLessonId: String? = null,
  val lessonStepIndices: Map<String, Int> = emptyMap(),
  val quizScores: Map<String, Int> = emptyMap(),
  val quizTotals: Map<String, Int> = emptyMap(),
) {
  fun isLessonCompleted(lessonId: String): Boolean = lessonId in completedLessonIds
  fun stepFor(lessonId: String): Int = lessonStepIndices[lessonId] ?: 0
}
