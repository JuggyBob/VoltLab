package com.example.ui.screens.physics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.physics.PhysicsLesson
import com.example.physics.PhysicsQuizEvaluator
import com.example.physics.PhysicsQuizQuestion
import com.example.physics.PhysicsQuizType
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabRichMathText
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

/**
 * Full-screen, one-question-at-a-time paged quiz with smooth directional slide/fade
 * transitions, tappable progress steps, optional instant per-question checking,
 * anchored Previous/Next/Finish controls, and an animated Results Summary page.
 */
@Composable
fun PhysicsQuizPager(
  lesson: PhysicsLesson,
  bestScore: Int?,
  attempts: Int,
  hasNextLesson: Boolean,
  onSubmitAttempt: (Int, Int) -> Unit,
  onOpenNextLesson: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val focusManager = LocalFocusManager.current
  val questions = lesson.quiz
  val total = questions.size

  val selectedChoices = remember(lesson.id) { mutableStateMapOf<String, Int>() }
  val numericInputs = remember(lesson.id) { mutableStateMapOf<String, String>() }
  val checkedMap = remember(lesson.id) { mutableStateMapOf<String, Boolean>() }

  var currentIndex by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
  var submitted by rememberSaveable(lesson.id) { mutableStateOf(false) }
  var showingResults by rememberSaveable(lesson.id) { mutableStateOf(false) }

  if (total == 0) return

  fun isQuestionAnswered(q: PhysicsQuizQuestion): Boolean =
    if (q.type == PhysicsQuizType.NUMERIC) !numericInputs[q.id].isNullOrBlank()
    else selectedChoices.containsKey(q.id)

  fun isQuestionChecked(q: PhysicsQuizQuestion): Boolean = submitted || checkedMap[q.id] == true

  fun isQuestionCorrect(q: PhysicsQuizQuestion): Boolean =
    PhysicsQuizEvaluator.isCorrect(q, selectedChoices[q.id], numericInputs[q.id].orEmpty())

  val answeredCount = questions.count(::isQuestionAnswered)
  val allAnswered = answeredCount == total
  val score = if (submitted) questions.count(::isQuestionCorrect) else 0
  val safeIndex = currentIndex.coerceIn(0, total - 1)
  val pageKey = if (showingResults) total else safeIndex

  val targetProgress = if (showingResults) 1f else (safeIndex + 1).toFloat() / total.toFloat()
  val animatedProgress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = tween(durationMillis = if (tokens.animationsEnabled) 260 else 0, easing = FastOutSlowInEasing),
    label = "physics_quiz_progress",
  )

  fun submitAllAndShowResults() {
    focusManager.clearFocus()
    if (!submitted) {
      submitted = true
      questions.forEach { checkedMap[it.id] = true }
      val finalScore = questions.count(::isQuestionCorrect)
      onSubmitAttempt(finalScore, total)
    }
    showingResults = true
  }

  fun retryQuiz() {
    focusManager.clearFocus()
    selectedChoices.clear()
    numericInputs.clear()
    checkedMap.clear()
    submitted = false
    showingResults = false
    currentIndex = 0
  }

  Column(
    modifier = modifier.fillMaxSize().imePadding(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Top Progress Header + Tappable Step Chips
    Column(
      modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            if (showingResults) strings["physics_quiz_results_title"]
            else strings.format("physics_quiz_progress", safeIndex + 1, total),
          style = MaterialTheme.typography.titleSmall,
          color = tokens.textPrimary,
          modifier = Modifier.testTag("physics_quiz_progress_label"),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (bestScore != null && attempts > 0) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = tokens.accentSoftFill,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            ) {
              Text(
                text = strings.format("physics_quiz_best_score", bestScore, total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = tokens.surfaceMuted,
            border = BorderStroke(1.dp, tokens.borderSubtle),
          ) {
            Text(
              text = "$answeredCount/$total",
              style = TabularMonoMedium,
              color = if (allAnswered) SuccessGreenColor else tokens.textSecondary,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
          }
        }
      }

      LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
        color =
          when {
            showingResults && score.toFloat() / total >= 0.65f -> SuccessGreenColor
            showingResults -> WarningAmberColor
            else -> MaterialTheme.colorScheme.primary
          },
        trackColor = tokens.surfaceMuted,
      )

      // Tappable Step Dots / Pills
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        questions.forEachIndexed { idx, q ->
          val active = !showingResults && idx == safeIndex
          val checked = isQuestionChecked(q)
          val right = checked && isQuestionCorrect(q)
          val answered = isQuestionAnswered(q)
          val targetBg =
            when {
              active -> MaterialTheme.colorScheme.primary
              checked && right -> SuccessGreenColor.copy(alpha = 0.16f)
              checked && !right -> ErrorRedColor.copy(alpha = 0.16f)
              answered -> tokens.accentSoftFill
              else -> tokens.surfaceMuted
            }
          val targetBorder =
            when {
              active -> MaterialTheme.colorScheme.primary
              checked && right -> SuccessGreenColor
              checked && !right -> ErrorRedColor
              answered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
              else -> tokens.borderSubtle
            }
          val targetFg =
            when {
              active -> MaterialTheme.colorScheme.onPrimary
              checked && right -> SuccessGreenColor
              checked && !right -> ErrorRedColor
              answered -> MaterialTheme.colorScheme.primary
              else -> tokens.textSecondary
            }
          val bg by animateColorAsState(
            targetValue = targetBg,
            animationSpec = tween(if (tokens.animationsEnabled) 200 else 0),
            label = "step_bg_$idx",
          )
          val fg by animateColorAsState(
            targetValue = targetFg,
            animationSpec = tween(if (tokens.animationsEnabled) 200 else 0),
            label = "step_fg_$idx",
          )
          Surface(
            onClick = {
              focusManager.clearFocus()
              showingResults = false
              currentIndex = idx
            },
            shape = CircleShape,
            color = bg,
            border = BorderStroke(1.dp, targetBorder),
            modifier = Modifier.minimumInteractiveComponentSize().size(34.dp).testTag("physics_quiz_step_$idx"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "${idx + 1}",
                style = TabularMonoMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fg,
              )
            }
          }
        }
      }
    }

    // Main Full-Screen Animated Content Area
    AnimatedContent(
      targetState = pageKey,
      transitionSpec = {
        if (!tokens.animationsEnabled) {
          fadeIn(tween(0)) togetherWith fadeOut(tween(0))
        } else {
          val forward = targetState > initialState
          val inOffset: (Int) -> Int = { full -> if (forward) full / 2 else -full / 2 }
          val outOffset: (Int) -> Int = { full -> if (forward) -full / 2 else full / 2 }
          (slideInHorizontally(tween(260, easing = FastOutSlowInEasing), inOffset) + fadeIn(tween(220)))
            .togetherWith(slideOutHorizontally(tween(220, easing = FastOutSlowInEasing), outOffset) + fadeOut(tween(160)))
        }
      },
      label = "physics_quiz_page_transition",
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) { targetKey ->
      if (targetKey >= total) {
        QuizResultsPage(
          questions = questions,
          score = score,
          bestScore = bestScore,
          attempts = attempts,
          isCorrectAt = ::isQuestionCorrect,
          onReviewQuestion = { idx ->
            showingResults = false
            currentIndex = idx
          },
          hasNextLesson = hasNextLesson,
          onOpenNextLesson = onOpenNextLesson,
        )
      } else {
        val q = questions[targetKey.coerceIn(0, total - 1)]
        FullScreenQuizQuestionPage(
          index = targetKey,
          total = total,
          question = q,
          selectedOption = selectedChoices[q.id],
          numericText = numericInputs[q.id].orEmpty(),
          checked = isQuestionChecked(q),
          onSelectOption = { optIdx ->
            if (!isQuestionChecked(q)) selectedChoices[q.id] = optIdx
          },
          onNumericChange = { txt ->
            if (!isQuestionChecked(q)) numericInputs[q.id] = txt
          },
          onCheckSingle = {
            if (isQuestionAnswered(q)) {
              focusManager.clearFocus()
              checkedMap[q.id] = true
            }
          },
        )
      }
    }

    // Anchored Bottom Navigation Footer (Previous / Next / Finish or Review / Retry)
    HorizontalDivider(color = tokens.borderSubtle)
    if (showingResults) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp, top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = {
            showingResults = false
            currentIndex = 0
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_quiz_review_btn"),
        ) {
          Text(strings["physics_quiz_review_answers"], maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        Button(
          onClick = ::retryQuiz,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_quiz_retry_btn"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["physics_quiz_retry"], maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
      }
    } else {
      val isLast = safeIndex == total - 1
      Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (isLast && !submitted && !allAnswered) {
          Text(
            text = strings.format("physics_quiz_unanswered_hint", answeredCount, total),
            style = MaterialTheme.typography.labelSmall,
            color = WarningAmberColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = {
              focusManager.clearFocus()
              if (safeIndex > 0) currentIndex = safeIndex - 1
            },
            enabled = safeIndex > 0,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_quiz_prev_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings["physics_prev_lesson"], maxLines = 1, softWrap = false)
          }

          if (!isLast) {
            Button(
              onClick = {
                focusManager.clearFocus()
                currentIndex = safeIndex + 1
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_quiz_next_btn"),
            ) {
              Text(strings["physics_next_lesson"], maxLines = 1, softWrap = false)
              Spacer(Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
          } else {
            Button(
              onClick = ::submitAllAndShowResults,
              enabled = submitted || allAnswered,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_quiz_submit_btn"),
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (submitted) strings["physics_quiz_results_title"] else strings["physics_quiz_finish"],
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FullScreenQuizQuestionPage(
  index: Int,
  total: Int,
  question: PhysicsQuizQuestion,
  selectedOption: Int?,
  numericText: String,
  checked: Boolean,
  onSelectOption: (Int) -> Unit,
  onNumericChange: (String) -> Unit,
  onCheckSingle: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val focusManager = LocalFocusManager.current
  val answered =
    if (question.type == PhysicsQuizType.NUMERIC) numericText.isNotBlank()
    else selectedOption != null
  val correct = checked && PhysicsQuizEvaluator.isCorrect(question, selectedOption, numericText)

  val typeIcon =
    when (question.type) {
      PhysicsQuizType.FORMULA -> Icons.Rounded.Functions
      PhysicsQuizType.PREDICT -> Icons.Rounded.Science
      PhysicsQuizType.NUMERIC -> Icons.Rounded.Lightbulb
      PhysicsQuizType.MCQ -> Icons.Rounded.Quiz
    }
  val typeLabel =
    when (question.type) {
      PhysicsQuizType.FORMULA -> "FORMULA"
      PhysicsQuizType.PREDICT -> "PREDICT"
      PhysicsQuizType.NUMERIC -> "NUMERIC"
      PhysicsQuizType.MCQ -> "CONCEPT"
    }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(vertical = 4.dp)
        .testTag("physics_quiz_q_${question.id}"),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Question Header Card occupying the top generously
    VoltLabPanelCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = InfoCyanColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, InfoCyanColor.copy(alpha = 0.35f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(typeIcon, contentDescription = null, tint = InfoCyanColor, modifier = Modifier.size(14.dp))
              Text("Q${index + 1}/$total · $typeLabel", style = MaterialTheme.typography.labelSmall, color = InfoCyanColor)
            }
          }
          if (checked) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = (if (correct) SuccessGreenColor else ErrorRedColor).copy(alpha = 0.14f),
              border = BorderStroke(1.dp, if (correct) SuccessGreenColor else ErrorRedColor),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = if (correct) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                  contentDescription = null,
                  tint = if (correct) SuccessGreenColor else ErrorRedColor,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = if (correct) strings["physics_quiz_correct"] else strings["physics_quiz_incorrect"],
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = if (correct) SuccessGreenColor else ErrorRedColor,
                )
              }
            }
          }
        }

        VoltLabRichMathText(
          text = question.prompt,
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
        )
      }
    }

    // Response Area (Spacious full-width options or numeric input)
    if (question.type == PhysicsQuizType.NUMERIC) {
      VoltLabPanelCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = numericText,
            onValueChange = onNumericChange,
            enabled = !checked,
            singleLine = true,
            label = {
              Text(
                if (question.numericUnit.isNotBlank()) "${strings["physics_quiz_numeric_hint"]} (${question.numericUnit})"
                else strings["physics_quiz_numeric_hint"],
              )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("physics_quiz_num_${question.id}"),
          )
          if (question.numericUnit.isNotBlank() && question.numericTolerancePct > 0.0) {
            Text(
              text = "±${question.numericTolerancePct}% tolerance · ${question.numericUnit}",
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        question.options.forEachIndexed { optIdx, optText ->
          val letter = ('A' + optIdx).toString()
          val isSelected = selectedOption == optIdx
          val isRightOpt = optIdx == question.correctIndex
          val targetBg =
            when {
              checked && isRightOpt -> SuccessGreenColor.copy(alpha = 0.14f)
              checked && isSelected && !isRightOpt -> ErrorRedColor.copy(alpha = 0.14f)
              isSelected -> tokens.accentSoftFill
              else -> tokens.surfaceCard
            }
          val targetBorder =
            when {
              checked && isRightOpt -> SuccessGreenColor
              checked && isSelected && !isRightOpt -> ErrorRedColor
              isSelected -> MaterialTheme.colorScheme.primary
              else -> tokens.borderSubtle
            }
          val bg by animateColorAsState(
            targetValue = targetBg,
            animationSpec = tween(if (tokens.animationsEnabled) 180 else 0),
            label = "opt_bg_${question.id}_$optIdx",
          )
          val border by animateColorAsState(
            targetValue = targetBorder,
            animationSpec = tween(if (tokens.animationsEnabled) 180 else 0),
            label = "opt_border_${question.id}_$optIdx",
          )
          Surface(
            onClick = { onSelectOption(optIdx) },
            enabled = !checked,
            shape = RoundedCornerShape(14.dp),
            color = bg,
            border = BorderStroke(if (isSelected || (checked && isRightOpt)) 1.5.dp else 1.dp, border),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("physics_quiz_opt_${question.id}_$optIdx"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                      when {
                        checked && isRightOpt -> SuccessGreenColor
                        checked && isSelected && !isRightOpt -> ErrorRedColor
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> tokens.surfaceMuted
                      },
                    ),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = letter,
                  style = TabularMonoMedium,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (isSelected || (checked && isRightOpt)) Color.White
                    else tokens.textSecondary,
                )
              }
              VoltLabRichMathText(
                text = optText,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
              )
              if (checked && isRightOpt) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = strings["physics_quiz_correct"], tint = SuccessGreenColor, modifier = Modifier.size(20.dp))
              } else if (checked && isSelected && !isRightOpt) {
                Icon(Icons.Rounded.Cancel, contentDescription = strings["physics_quiz_incorrect"], tint = ErrorRedColor, modifier = Modifier.size(20.dp))
              }
            }
          }
        }
      }
    }

    // Optional instant Check button before advancing
    if (!checked && answered) {
      OutlinedButton(
        onClick = onCheckSingle,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("physics_quiz_check_one_btn"),
      ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(strings["physics_quiz_check_one"])
      }
    }

    // Smooth Explanation Feedback Reveal
    AnimatedVisibility(
      visible = checked,
      enter = if (tokens.animationsEnabled) expandVertically(tween(240)) + fadeIn(tween(240)) else fadeIn(tween(0)),
      exit = if (tokens.animationsEnabled) shrinkVertically(tween(180)) + fadeOut(tween(140)) else fadeOut(tween(0)),
    ) {
      val accent = if (correct) SuccessGreenColor else ErrorRedColor
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("physics_quiz_feedback_${question.id}"),
      ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = if (correct) strings["physics_quiz_correct"] else strings["physics_quiz_incorrect"],
            style = MaterialTheme.typography.titleSmall,
            color = accent,
          )
          VoltLabRichMathText(
            text = question.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
          )
        }
      }
    }

    Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun QuizResultsPage(
  questions: List<PhysicsQuizQuestion>,
  score: Int,
  bestScore: Int?,
  attempts: Int,
  isCorrectAt: (PhysicsQuizQuestion) -> Boolean,
  onReviewQuestion: (Int) -> Unit,
  hasNextLesson: Boolean,
  onOpenNextLesson: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val total = questions.size.coerceAtLeast(1)
  val ratio = (score.toFloat() / total).coerceIn(0f, 1f)
  val passed = ratio >= 0.65f
  val accent = if (passed) SuccessGreenColor else WarningAmberColor
  val animRatio by animateFloatAsState(
    targetValue = ratio,
    animationSpec = tween(durationMillis = if (tokens.animationsEnabled) 520 else 0, easing = FastOutSlowInEasing),
    label = "quiz_result_ring",
  )

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(vertical = 8.dp)
        .testTag("physics_quiz_results_page"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    VoltLabPanelCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(112.dp)) {
          CircularProgressIndicator(
            progress = { 1f },
            strokeWidth = 9.dp,
            color = tokens.surfaceMuted,
            modifier = Modifier.fillMaxSize(),
          )
          CircularProgressIndicator(
            progress = { animRatio },
            strokeWidth = 9.dp,
            color = accent,
            modifier = Modifier.fillMaxSize(),
          )
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = "${(ratio * 100).toInt()}%",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
              color = accent,
            )
            Text(
              text = "$score/$total",
              style = TabularMonoMedium,
              color = tokens.textSecondary,
            )
          }
        }

        Text(
          text = strings.format("learn_quiz_score_summary", score, total),
          style = MaterialTheme.typography.titleLarge,
          color = tokens.textPrimary,
          textAlign = TextAlign.Center,
        )
        Text(
          text = if (passed) strings["physics_quiz_pass_msg"] else strings["physics_quiz_retry_msg"],
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textSecondary,
          textAlign = TextAlign.Center,
        )
        if (bestScore != null && attempts > 0) {
          Text(
            text = "${strings.format("physics_quiz_best_score", bestScore, total)} · ${strings.format("physics_quiz_attempts", attempts)}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
          )
        }
      }
    }

    // Per-Question Quick Jump Breakdown
    VoltLabPanelCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        questions.forEachIndexed { idx, q ->
          val right = isCorrectAt(q)
          val color = if (right) SuccessGreenColor else ErrorRedColor
          Surface(
            onClick = { onReviewQuestion(idx) },
            shape = RoundedCornerShape(10.dp),
            color = color.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("physics_quiz_summary_q_$idx"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (right) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Q${idx + 1}",
                style = TabularMonoMedium,
                fontWeight = FontWeight.SemiBold,
                color = color,
              )
              Text(
                text = q.prompt.replace("$", ""),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }

    if (passed && hasNextLesson) {
      Button(
        onClick = onOpenNextLesson,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("physics_quiz_next_lesson_btn"),
      ) {
        Text(strings["physics_next_lesson"])
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
      }
    }
  }
}
