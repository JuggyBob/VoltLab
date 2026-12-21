package com.example.exam

data class ExamConfig(
  val durationMinutes: Int = 10,
  val lockHints: Boolean = true,
  val hintPenaltyPoints: Int = 10,
  val attemptPenaltyPoints: Int = 5,
  val maxScore: Int = 100,
)

data class ExamSessionState(
  val active: Boolean = false,
  val sourceType: String = "challenge", // "challenge" or "custom_lab"
  val sourceId: String = "",
  val title: String = "",
  val config: ExamConfig = ExamConfig(),
  val startedAtMillis: Long = 0L,
  val elapsedSec: Int = 0,
  val remainingSec: Int = 600,
  val hintsUsedInExam: Int = 0,
  val attemptsInExam: Int = 0,
  val timedOut: Boolean = false,
  val abandoned: Boolean = false,
  val submitted: Boolean = false,
)

data class ExamResultSummary(
  val title: String,
  val sourceType: String,
  val sourceId: String,
  val electricallyPassed: Boolean,
  val examPassed: Boolean,
  val examScore: Int,
  val maxScore: Int,
  val elapsedSec: Int,
  val durationLimitSec: Int,
  val timedOut: Boolean,
  val hintsUsed: Int,
  val hintPenalty: Int,
  val attempts: Int,
  val attemptPenalty: Int,
  val electricalMessage: String,
  val weakTopicTag: String,
)
