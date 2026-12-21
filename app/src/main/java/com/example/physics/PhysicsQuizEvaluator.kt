package com.example.physics

import kotlin.math.abs

/**
 * Evaluates user quiz responses including numeric answers with locale-friendly decimal
 * parsing (comma or dot), optional trailing unit stripping, and relative/absolute tolerance.
 */
object PhysicsQuizEvaluator {
  fun parseNumericInput(raw: String): Double? {
    val cleaned =
      raw.trim()
        .replace('−', '-')
        .replace('–', '-')
        .replace(",", ".")
    if (cleaned.isEmpty()) return null
    val match = Regex("""^([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)(?:\s*[a-zA-ZµμΩ°%·/\^0-9]*)?$""").matchEntire(cleaned)
      ?: return null
    return match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() }
  }

  fun isCorrect(
    question: PhysicsQuizQuestion,
    selectedIndex: Int?,
    numericText: String,
  ): Boolean {
    return when (question.type) {
      PhysicsQuizType.NUMERIC -> {
        val target = question.numericAnswer ?: return false
        val entered = parseNumericInput(numericText) ?: return false
        val relTol = abs(target) * (question.numericTolerancePct / 100.0)
        val tol = maxOf(relTol, question.numericToleranceAbs, 1e-9)
        abs(entered - target) <= tol
      }
      PhysicsQuizType.MCQ, PhysicsQuizType.FORMULA, PhysicsQuizType.PREDICT -> {
        selectedIndex != null && selectedIndex == question.correctIndex
      }
    }
  }
}
