package com.example.exam

/**
 * Pure, honest exam scoring engine that strictly distinguishes electrical circuit correctness
 * from exam policy score (time limit, hints used, extra verification attempts).
 */
object ExamScoringEngine {
  const val PASS_THRESHOLD_SCORE = 60

  fun startSession(
    sourceType: String,
    sourceId: String,
    title: String,
    config: ExamConfig,
    nowMillis: Long = System.currentTimeMillis(),
  ): ExamSessionState {
    val limitSec = (config.durationMinutes.coerceIn(1, 180)) * 60
    return ExamSessionState(
      active = true,
      sourceType = sourceType,
      sourceId = sourceId,
      title = title,
      config = config,
      startedAtMillis = nowMillis,
      elapsedSec = 0,
      remainingSec = limitSec,
    )
  }

  fun tick(session: ExamSessionState, deltaSec: Int = 1): ExamSessionState {
    if (!session.active || session.submitted || session.abandoned || session.timedOut) return session
    val limitSec = session.config.durationMinutes.coerceIn(1, 180) * 60
    val nextElapsed = (session.elapsedSec + deltaSec.coerceAtLeast(0)).coerceAtMost(limitSec)
    val nextRem = (limitSec - nextElapsed).coerceAtLeast(0)
    return session.copy(
      elapsedSec = nextElapsed,
      remainingSec = nextRem,
      timedOut = nextRem == 0,
    )
  }

  fun recordHintUsed(session: ExamSessionState): ExamSessionState {
    if (!session.active || session.submitted || session.config.lockHints) return session
    return session.copy(hintsUsedInExam = session.hintsUsedInExam + 1)
  }

  fun recordAttempt(session: ExamSessionState): ExamSessionState {
    if (!session.active || session.submitted) return session
    return session.copy(attemptsInExam = session.attemptsInExam + 1)
  }

  fun evaluate(
    session: ExamSessionState,
    electricallyPassed: Boolean,
    electricalMessage: String,
    weakTopicTag: String = session.title,
  ): ExamResultSummary {
    val limitSec = session.config.durationMinutes.coerceIn(1, 180) * 60
    val hintPenalty = if (session.config.lockHints) 0 else session.hintsUsedInExam * session.config.hintPenaltyPoints
    val extraAttempts = (session.attemptsInExam - 1).coerceAtLeast(0)
    val attemptPenalty = extraAttempts * session.config.attemptPenaltyPoints
    val rawScore = if (electricallyPassed) session.config.maxScore - hintPenalty - attemptPenalty else 0
    val finalScore = rawScore.coerceIn(0, session.config.maxScore)
    val examPassed = electricallyPassed && !session.timedOut && finalScore >= PASS_THRESHOLD_SCORE
    return ExamResultSummary(
      title = session.title,
      sourceType = session.sourceType,
      sourceId = session.sourceId,
      electricallyPassed = electricallyPassed,
      examPassed = examPassed,
      examScore = finalScore,
      maxScore = session.config.maxScore,
      elapsedSec = session.elapsedSec,
      durationLimitSec = limitSec,
      timedOut = session.timedOut,
      hintsUsed = session.hintsUsedInExam,
      hintPenalty = hintPenalty,
      attempts = session.attemptsInExam,
      attemptPenalty = attemptPenalty,
      electricalMessage = electricalMessage,
      weakTopicTag = weakTopicTag,
    )
  }

  fun formatClock(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val mins = s / 60
    val rem = s % 60
    return String.format(java.util.Locale.US, "%02d:%02d", mins, rem)
  }

  fun formatSummaryMarkdown(result: ExamResultSummary): String =
    buildString {
      appendLine("# VoltLab Practical Exam Summary")
      appendLine()
      appendLine("- **Lab / Challenge:** ${result.title}")
      appendLine("- **Electrical Result:** ${if (result.electricallyPassed) "PASS" else "FAIL"}")
      appendLine("- **Exam Policy Result:** ${if (result.examPassed) "PASS" else "NOT PASSED"}")
      appendLine("- **Score:** ${result.examScore} / ${result.maxScore}")
      appendLine("- **Time Used:** ${formatClock(result.elapsedSec)} / ${formatClock(result.durationLimitSec)}${if (result.timedOut) " (TIME EXPIRED)" else ""}")
      appendLine("- **Verification Attempts:** ${result.attempts} (Penalty: -${result.attemptPenalty})")
      appendLine("- **Hints Used:** ${result.hintsUsed} (Penalty: -${result.hintPenalty})")
      appendLine()
      appendLine("## Verification Feedback")
      appendLine(result.electricalMessage)
    }
}
