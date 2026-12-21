package com.example.physics

import kotlinx.serialization.Serializable

@Serializable
enum class PhysicsDemoMode {
  LIVE_SIMULATOR,
  CONCEPTUAL_MODEL,
}

@Serializable
enum class PhysicsQuizType {
  MCQ,
  NUMERIC,
  FORMULA,
  PREDICT,
}

@Serializable
data class PhysicsModuleInfo(
  val id: String,
  val number: Int,
  val iconKey: String = "bolt",
  val accentKey: String = "cyan",
  val title: String,
  val subtitle: String,
  val description: String,
  val prerequisites: String = "",
  val lessonIds: List<String> = emptyList(),
)

@Serializable
data class PhysicsLessonSummary(
  val id: String,
  val moduleId: String,
  val moduleNumber: Int,
  val orderInModule: Int,
  val globalNumber: Int,
  val title: String,
  val summary: String,
  val durationMinutes: Int = 10,
  val demoId: String,
  val demoMode: PhysicsDemoMode,
)

@Serializable
data class PhysicsIndexBundle(
  val language: String = "en",
  val modules: List<PhysicsModuleInfo> = emptyList(),
  val lessons: List<PhysicsLessonSummary> = emptyList(),
) {
  fun moduleById(id: String): PhysicsModuleInfo? = modules.firstOrNull { it.id == id }
  fun moduleByNumber(number: Int): PhysicsModuleInfo? = modules.firstOrNull { it.number == number }
  fun lessonSummary(id: String): PhysicsLessonSummary? = lessons.firstOrNull { it.id == id }
  fun lessonsForModule(moduleId: String): List<PhysicsLessonSummary> =
    lessons.filter { it.moduleId == moduleId }.sortedBy { it.orderInModule }
  fun nextLessonAfter(lessonId: String): PhysicsLessonSummary? {
    val idx = lessons.indexOfFirst { it.id == lessonId }
    return if (idx >= 0 && idx + 1 < lessons.size) lessons[idx + 1] else null
  }
  fun prevLessonBefore(lessonId: String): PhysicsLessonSummary? {
    val idx = lessons.indexOfFirst { it.id == lessonId }
    return if (idx > 0) lessons[idx - 1] else null
  }
}

@Serializable
data class PhysicsVariable(
  val symbol: String,
  val meaning: String,
  val unit: String = "",
)

@Serializable
data class PhysicsFormula(
  val title: String,
  val latex: String,
  val explanation: String,
  val variables: List<PhysicsVariable> = emptyList(),
  val derivation: List<String> = emptyList(),
)

@Serializable
data class PhysicsWorkedExample(
  val title: String,
  val problem: String,
  val steps: List<String> = emptyList(),
  val result: String,
  val interpretation: String = "",
)

@Serializable
data class PhysicsDemoParam(
  val key: String,
  val label: String,
  val unit: String = "",
  val min: Double,
  val max: Double,
  val defaultValue: Double,
  val step: Double = 0.0,
  val isLogScale: Boolean = false,
  val options: List<String> = emptyList(),
)

@Serializable
data class PhysicsDemoSpec(
  val demoId: String,
  val mode: PhysicsDemoMode,
  val title: String,
  val caption: String,
  val assumptionNote: String = "",
  val params: List<PhysicsDemoParam> = emptyList(),
)

@Serializable
data class PhysicsQuizQuestion(
  val id: String,
  val type: PhysicsQuizType = PhysicsQuizType.MCQ,
  val prompt: String,
  val options: List<String> = emptyList(),
  val correctIndex: Int = -1,
  val numericAnswer: Double? = null,
  val numericUnit: String = "",
  val numericTolerancePct: Double = 2.0,
  val numericToleranceAbs: Double = 0.0,
  val explanation: String,
)

@Serializable
data class PhysicsLesson(
  val id: String,
  val moduleId: String,
  val moduleNumber: Int,
  val orderInModule: Int,
  val globalNumber: Int,
  val title: String,
  val summary: String,
  val durationMinutes: Int = 10,
  val objectives: List<String> = emptyList(),
  val physicalExplanation: List<String> = emptyList(),
  val assumptions: List<String> = emptyList(),
  val realWorldExamples: List<String> = emptyList(),
  val formulas: List<PhysicsFormula> = emptyList(),
  val workedExample: PhysicsWorkedExample,
  val misconceptions: List<String> = emptyList(),
  val takeaways: List<String> = emptyList(),
  val demo: PhysicsDemoSpec,
  val quiz: List<PhysicsQuizQuestion> = emptyList(),
)

@Serializable
data class PhysicsModuleBundle(
  val language: String = "en",
  val moduleId: String,
  val moduleNumber: Int,
  val lessons: List<PhysicsLesson> = emptyList(),
)

@Serializable
data class PhysicsProgressState(
  val completedLessonIds: Set<String> = emptySet(),
  val visitedLessonIds: List<String> = emptyList(),
  val lastLessonId: String? = null,
  val lastModuleId: String? = null,
  val quizBestScores: Map<String, Int> = emptyMap(),
  val quizTotals: Map<String, Int> = emptyMap(),
  val quizAttempts: Map<String, Int> = emptyMap(),
) {
  fun isCompleted(lessonId: String): Boolean = lessonId in completedLessonIds
  fun bestScore(lessonId: String): Int? = quizBestScores[lessonId]
  fun totalQuestions(lessonId: String): Int? = quizTotals[lessonId]
  fun attempts(lessonId: String): Int = quizAttempts[lessonId] ?: 0
  fun completedInModule(lessonIds: List<String>): Int = lessonIds.count { it in completedLessonIds }
  fun overallFraction(totalLessons: Int): Float =
    if (totalLessons <= 0) 0f else (completedLessonIds.size.toFloat() / totalLessons).coerceIn(0f, 1f)
}
