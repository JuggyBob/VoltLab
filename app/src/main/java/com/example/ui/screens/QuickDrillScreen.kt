package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ReviewRepository
import com.example.i18n.LocalStrings
import com.example.learning.DrillCard
import com.example.learning.ResistorSpec
import com.example.model.CustomLabRecord
import com.example.model.EditorPreferences
import com.example.ui.components.VoltLabMetricTile
import com.example.ui.components.VoltLabMotion
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.rememberVoltLabHaptic
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.launch

@Composable
fun QuickDrillScreen(
  reviewRepository: ReviewRepository,
  preferences: EditorPreferences,
  customLabs: List<CustomLabRecord>,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  completedLessonIds: Set<String> = emptySet(),
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val scope = rememberCoroutineScope()
  val animEnabled = preferences.animationsEnabled && tokens.animationsEnabled
  val haptic = rememberVoltLabHaptic(preferences.hapticFeedbackEnabled)
  val conceptMastery by reviewRepository.conceptMastery.collectAsStateWithLifecycle()

  var deck by remember { mutableStateOf<List<DrillCard>>(emptyList()) }
  var loaded by remember { mutableStateOf(false) }
  var practiceRound by rememberSaveable { mutableIntStateOf(0) }
  var currentIndex by rememberSaveable { mutableIntStateOf(0) }
  var selectedChoice by rememberSaveable { mutableStateOf<String?>(null) }
  var correctCount by rememberSaveable { mutableIntStateOf(0) }
  var finished by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    reviewRepository.ensureSeeded(preferences, customLabs)
    deck = reviewRepository.getSessionDeck(
      maxCards = 6,
      preferences = preferences,
      customLabs = customLabs,
      strings = strings,
      completedLessonIds = completedLessonIds,
    )
    loaded = true
  }

  fun startFreshPractice(focusTopic: String? = null) {
    haptic.tap()
    scope.launch {
      loaded = false
      deck =
        reviewRepository.getFreshPracticeDeck(
          count = 6,
          preferences = preferences,
          customLabs = customLabs,
          focusTopic = focusTopic,
          strings = strings,
          completedLessonIds = completedLessonIds,
        )
      practiceRound++
      currentIndex = 0
      selectedChoice = null
      correctCount = 0
      finished = false
      loaded = true
    }
  }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("drill_back_btn")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings["common_back"], tint = tokens.textPrimary)
      }
      Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
      Column(Modifier.weight(1f)) {
        Text(strings["drill_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(strings["drill_subtitle"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      IconButton(
        onClick = { startFreshPractice() },
        modifier = Modifier.testTag("drill_fresh_btn"),
      ) {
        Icon(Icons.Rounded.Refresh, contentDescription = strings["drill_practice_more"], tint = MaterialTheme.colorScheme.primary)
      }
    }

    if (!loaded) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(strings["common_loading"], color = tokens.textSecondary)
      }
      return@Column
    }

    if (deck.isEmpty()) {
      VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.School, contentDescription = null, tint = SuccessGreenColor, modifier = Modifier.size(40.dp))
          Text(strings["drill_all_caught_up"], style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
          Text(strings["drill_all_caught_up_sub"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onBack,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(strings["common_done"]) }
            Button(
              onClick = { startFreshPractice() },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drill_practice_more_empty_btn"),
            ) { Text(strings["drill_practice_more"]) }
          }
        }
      }
      return@Column
    }

    if (finished || currentIndex >= deck.size) {
      VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth().testTag("drill_summary_card")) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(strings["drill_summary_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoltLabMetricTile(strings["drill_metric_score"], "$correctCount / ${deck.size}", SuccessGreenColor, Modifier.weight(1f))
            val acc = if (deck.isNotEmpty()) (correctCount * 100 / deck.size) else 0
            VoltLabMetricTile(strings["drill_metric_accuracy"], "$acc%", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
          }
          if (conceptMastery.isNotEmpty()) {
            Text(strings["drill_mastery_heading"], style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              conceptMastery.values.sortedBy { it.masteryScore }.take(6).forEach { stat ->
                val pct = (stat.accuracy * 100).toInt()
                val accent = when {
                  pct >= 80 -> SuccessGreenColor
                  pct >= 50 -> WarningAmberColor
                  else -> ErrorRedColor
                }
                Surface(
                  onClick = { startFreshPractice(focusTopic = stat.topicKey) },
                  shape = RoundedCornerShape(10.dp),
                  color = accent.copy(alpha = 0.12f),
                  border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Center,
                  ) {
                    val topicLabel = strings.getOrNull("drill_topic_${stat.topicKey}") ?: stat.topicKey.replace('_', ' ')
                    Text(topicLabel, style = MaterialTheme.typography.labelSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$pct% (${stat.correct}/${stat.attempts})", style = TabularMonoMedium, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
          Text(strings["drill_summary_note"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onBack,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drill_finish_btn"),
            ) { Text(strings["common_done"]) }
            Button(
              onClick = { startFreshPractice() },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drill_practice_more_btn"),
            ) {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(6.dp))
              Text(strings["drill_practice_more"], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
      return@Column
    }

    val targetProgress = ((currentIndex + (if (selectedChoice != null) 1 else 0)).toFloat() / deck.size).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
      targetValue = targetProgress,
      animationSpec = VoltLabMotion.spec(animEnabled, 280),
      label = "drill_progress",
    )
    LinearProgressIndicator(
      progress = { animatedProgress },
      modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
      color = MaterialTheme.colorScheme.primary,
      trackColor = tokens.surfaceMuted,
    )

    AnimatedContent(
      targetState = practiceRound to currentIndex,
      transitionSpec = VoltLabMotion.stepTransform(animEnabled),
      modifier = Modifier.weight(1f),
      label = "drill_card_step",
    ) { (_, cardIdx) ->
      val card = deck[cardIdx.coerceIn(0, deck.lastIndex)]
      val isValueToBands = card.cardType == "resistor_value_to_bands"
      Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        VoltLabPanelCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
          Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = strings.format("drill_progress_label", cardIdx + 1, deck.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = tokens.surfaceMuted,
              ) {
                val sourceLabel = strings.getOrNull("drill_source_${card.sourceType}") ?: card.sourceType.replace('_', ' ').uppercase()
                Text(
                  text = sourceLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
            Text(card.prompt, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)

            if (card.cardType == "resistor_color" && card.metaJson.isNotBlank()) {
              ResistorColorBandsVisual(meta = card.metaJson, height = 80.dp)
            }
          }
        }

        card.choices.forEachIndexed { idx, choice ->
          val isAnswered = selectedChoice != null
          val isSelected = selectedChoice == choice
          val isCorrect = choice == card.correctAnswer
          val targetBorder =
            when {
              isAnswered && isCorrect -> SuccessGreenColor
              isAnswered && isSelected && !isCorrect -> ErrorRedColor
              else -> tokens.borderSubtle
            }
          val borderColor by animateColorAsState(
            targetValue = targetBorder,
            animationSpec = VoltLabMotion.spec(animEnabled, 180),
            label = "choiceBorder_$idx",
          )
          val targetBg =
            when {
              isAnswered && isCorrect -> SuccessGreenColor.copy(alpha = 0.14f)
              isAnswered && isSelected && !isCorrect -> ErrorRedColor.copy(alpha = 0.14f)
              else -> tokens.surfaceCard
            }
          val bg by animateColorAsState(
            targetValue = targetBg,
            animationSpec = VoltLabMotion.spec(animEnabled, 180),
            label = "choiceBg_$idx",
          )
          val choiceScale by animateFloatAsState(
            targetValue = if (isAnswered && isSelected) 1.015f else 1f,
            animationSpec = VoltLabMotion.snappySpring(animEnabled),
            label = "choiceScale_$idx",
          )

          val bandSpec = if (isValueToBands) ResistorSpec.parseMeta(choice) else null
          val accessibilityLabel =
            if (bandSpec != null) {
              val digits = bandSpec.digits.joinToString(" ") { ResistorSpec.digitColorName(it, strings) }
              "$digits ${ResistorSpec.multColorName(bandSpec.multExp, strings)} ${ResistorSpec.toleranceColorName(bandSpec.tolCode, strings)}"
            } else choice

          Surface(
            onClick = {
              if (!isAnswered) {
                selectedChoice = choice
                val ok = choice == card.correctAnswer
                if (ok) {
                  correctCount++
                  haptic.confirm()
                } else {
                  haptic.reject()
                }
                scope.launch {
                  reviewRepository.recordReview(
                    cardId = card.id,
                    quality = if (ok) 4 else 1,
                    topicKeyOverride = card.topicKey,
                    correctOverride = ok,
                  )
                }
              }
            },
            shape = RoundedCornerShape(12.dp),
            color = bg,
            border = BorderStroke(if (isAnswered && (isCorrect || isSelected)) 1.5.dp else 1.dp, borderColor),
            modifier =
              Modifier
                .fillMaxWidth()
                .scale(choiceScale)
                .heightIn(min = 52.dp)
                .semantics { contentDescription = accessibilityLabel }
                .testTag("drill_choice_$idx"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = if (bandSpec != null) 8.dp else 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (bandSpec != null) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  ResistorColorBandsVisual(meta = choice, height = 46.dp)
                  Text(
                    text = if (isAnswered) "$accessibilityLabel · ${bandSpec.formatWithTolerance()}" else accessibilityLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              } else {
                Text(choice, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary, modifier = Modifier.weight(1f))
              }
              if (isAnswered && isCorrect) Icon(Icons.Rounded.CheckCircle, null, tint = SuccessGreenColor)
              if (isAnswered && isSelected && !isCorrect) Icon(Icons.Rounded.Close, null, tint = ErrorRedColor)
            }
          }
        }

        AnimatedVisibility(
          visible = selectedChoice != null,
          enter = VoltLabMotion.expandEnter(animEnabled, 200),
          exit = VoltLabMotion.shrinkExit(animEnabled, 120),
        ) {
          val ok = selectedChoice == card.correctAnswer
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VoltLabPanelCard(
              cornerRadius = 12.dp,
              containerColor = (if (ok) SuccessGreenColor else WarningAmberColor).copy(alpha = 0.1f),
              modifier = Modifier.fillMaxWidth().testTag("drill_explanation_card"),
            ) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = if (ok) strings["drill_correct"] else strings["drill_incorrect"],
                  style = MaterialTheme.typography.labelLarge,
                  color = if (ok) SuccessGreenColor else WarningAmberColor,
                )
                Text(card.explanation, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
              }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (!ok && card.sourceType != "procedural") {
                OutlinedButton(
                  onClick = {
                    haptic.tick()
                    scope.launch {
                      reviewRepository.recordReview(card.id, quality = 2, topicKeyOverride = card.topicKey, correctOverride = false)
                    }
                    if (currentIndex < deck.lastIndex) {
                      currentIndex++
                      selectedChoice = null
                    } else {
                      finished = true
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(strings["drill_rating_hard"]) }
              }
              Button(
                onClick = {
                  haptic.tap()
                  if (currentIndex < deck.lastIndex) {
                    currentIndex++
                    selectedChoice = null
                  } else {
                    finished = true
                  }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("drill_next_btn"),
              ) { Text(if (currentIndex < deck.lastIndex) strings["common_next"] else strings["drill_see_results"]) }
            }
          }
        }
        Spacer(Modifier.height(16.dp))
      }
    }
  }
}

@Composable
internal fun ResistorColorBandsVisual(
  meta: String,
  height: Dp = 78.dp,
) {
  val parts = meta.split(",").mapNotNull { it.trim().toIntOrNull() }
  if (parts.size < 4) return
  val isFiveBand = parts.size >= 5
  val digitColors =
    listOf(
      Color(0xFF1A1A1A), // 0 black
      Color(0xFF6B3E26), // 1 brown
      Color(0xFFD32F2F), // 2 red
      Color(0xFFF57C00), // 3 orange
      Color(0xFFFBC02D), // 4 yellow
      Color(0xFF388E3C), // 5 green
      Color(0xFF1976D2), // 6 blue
      Color(0xFF7B1FA2), // 7 violet
      Color(0xFF757575), // 8 grey
      Color(0xFFF5F5F5), // 9 white
    )
  fun multColor(exp: Int): Color =
    when (exp) {
      -2 -> Color(0xFFB0BEC5) // silver x0.01
      -1 -> Color(0xFFD4AF37) // gold x0.1
      else -> digitColors.getOrElse(exp) { Color.Red }
    }
  fun tolColor(code: Int): Color =
    when (code) {
      101 -> Color(0xFF7B1FA2) // violet ±0.1%
      25 -> Color(0xFF1976D2) // blue ±0.25%
      50 -> Color(0xFF388E3C) // green ±0.5%
      1 -> Color(0xFF6B3E26) // brown ±1%
      2 -> Color(0xFFD32F2F) // red ±2%
      10 -> Color(0xFFB0BEC5) // silver ±10%
      else -> Color(0xFFD4AF37) // gold ±5%
    }

  val bodyColor = if (isFiveBand) Color(0xFF7DA8C4) else Color(0xFFE0C097)
  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(height)
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0xFF10151C)),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().height((height * 0.78f).coerceAtLeast(32.dp)).padding(horizontal = 20.dp)) {
      val w = size.width
      val h = size.height
      drawLine(Color(0xFFB0BEC5), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 6f)
      val bodyLeft = w * 0.14f
      val bodyWidth = w * 0.72f
      val bodyTop = h * 0.12f
      val bodyH = h * 0.76f
      drawRoundRect(
        color = bodyColor,
        topLeft = Offset(bodyLeft, bodyTop),
        size = Size(bodyWidth, bodyH),
        cornerRadius = CornerRadius(20f, 20f),
      )
      if (isFiveBand) {
        val bandW = bodyWidth * 0.072f
        val positions = listOf(0.11f, 0.25f, 0.39f, 0.54f, 0.80f)
        val colors =
          listOf(
            digitColors.getOrElse(parts[0]) { Color.Black },
            digitColors.getOrElse(parts[1]) { Color.Black },
            digitColors.getOrElse(parts[2]) { Color.Black },
            multColor(parts[3]),
            tolColor(parts[4]),
          )
        positions.forEachIndexed { idx, frac ->
          drawRect(
            color = colors[idx],
            topLeft = Offset(bodyLeft + bodyWidth * frac, bodyTop),
            size = Size(bandW, bodyH),
          )
        }
      } else {
        val bandW = bodyWidth * 0.085f
        val positions = listOf(0.16f, 0.34f, 0.52f, 0.78f)
        val colors =
          listOf(
            digitColors.getOrElse(parts[0]) { Color.Black },
            digitColors.getOrElse(parts[1]) { Color.Black },
            multColor(parts[2]),
            tolColor(parts[3]),
          )
        positions.forEachIndexed { idx, frac ->
          drawRect(
            color = colors[idx],
            topLeft = Offset(bodyLeft + bodyWidth * frac, bodyTop),
            size = Size(bandW, bodyH),
          )
        }
      }
    }
  }
}
