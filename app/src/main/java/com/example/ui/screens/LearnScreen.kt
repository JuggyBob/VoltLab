package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catalog.GuidedLearningCatalog
import com.example.catalog.TroubleshootingCatalog
import com.example.data.PreferencesRepository
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.EditorPreferences
import com.example.model.GuidedLesson
import com.example.model.LearningLevel
import com.example.model.LearningProgress
import com.example.model.TroubleDifficulty
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun LearnScreen(
  preferences: EditorPreferences,
  preferencesRepository: PreferencesRepository,
  onOpenLesson: (String) -> Unit,
  onOpenTroubleshoot: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val loadedProgress by preferencesRepository.learningProgress.collectAsStateWithLifecycle(initialValue = null)
  if (loadedProgress == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }
  val progress = loadedProgress ?: LearningProgress()
  val allLessons = GuidedLearningCatalog.allLessons
  val completedCount = allLessons.count { progress.isLessonCompleted(it.id) }
  val allCompleted = allLessons.isNotEmpty() && completedCount == allLessons.size

  var expandedLevelNumber by rememberSaveable(preferences.preferredLearningLevel) {
    mutableIntStateOf(preferences.preferredLearningLevel.coerceIn(1, 5))
  }

  val resumeLesson =
    remember(progress, allLessons) {
      if (allLessons.isEmpty()) null
      else {
        GuidedLearningCatalog.findLesson(progress.currentLessonId ?: "")
          ?: allLessons.firstOrNull { !progress.isLessonCompleted(it.id) }
          ?: allLessons.firstOrNull()
      }
    }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.Rounded.School,
      title = strings["learn_title"],
      subtitle = strings.format("learn_subtitle_progress", completedCount, allLessons.size),
    )

    // Overall Progress & Continue Card
    if (resumeLesson != null) {
      val locResumeLesson = remember(resumeLesson, catalog) { catalog.lesson(resumeLesson) }
      VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
              Text(
                text =
                  when {
                    allCompleted -> strings["learn_all_complete_badge"]
                    completedCount == 0 -> strings.format("learn_next_up_badge", strings.learningLevelBadge(resumeLesson.level))
                    else -> strings.format("learn_resume_badge", strings.learningLevelBadge(resumeLesson.level))
                  },
                style = MaterialTheme.typography.labelSmall,
                color = if (allCompleted) SuccessGreenColor else MaterialTheme.colorScheme.primary,
              )
              Text(
                text = locResumeLesson.title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.width(8.dp))
            Button(
              onClick = { onOpenLesson(resumeLesson.id) },
              shape = RoundedCornerShape(9.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("learn_resume_btn"),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(
                text =
                  when {
                    allCompleted -> strings["learn_review_btn"]
                    completedCount == 0 -> strings["learn_start_btn"]
                    else -> strings["lesson_btn_resume"]
                  },
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
          LinearProgressIndicator(
            progress = { (completedCount.toFloat() / allLessons.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = if (allCompleted) SuccessGreenColor else MaterialTheme.colorScheme.primary,
            trackColor = tokens.surfaceMuted,
          )
        }
      }
    }

    val allTroubles = TroubleshootingCatalog.all
    val solvedTroubles = allTroubles.count { it.id in preferences.troubleSolvedIds }
    val multiFaultCount = allTroubles.count { it.faultCount > 1 }
    VoltLabPanelCard(
      onClick = onOpenTroubleshoot,
      cornerRadius = 12.dp,
      modifier = Modifier.fillMaxWidth().testTag("learn_open_troubleshoot_btn"),
    ) {
      Column(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(WarningAmberColor.copy(alpha = 0.14f))
                .border(1.dp, WarningAmberColor.copy(alpha = 0.4f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.Build, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
          }
          Column(Modifier.weight(1f)) {
            Text(strings["learn_trouble_card_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            Text(
              strings.format("learn_trouble_summary", solvedTroubles, allTroubles.size, multiFaultCount),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
          Text(strings["learn_open_lab"], style = MaterialTheme.typography.labelLarge, color = WarningAmberColor)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TroubleDifficulty.entries.forEach { diff ->
            val count = TroubleshootingCatalog.byDifficulty(diff).size
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = tokens.surfaceMuted,
              border = BorderStroke(1.dp, tokens.borderSubtle),
            ) {
              Text(
                text = "${strings.troubleDifficultyShort(diff)} $count",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
          }
        }
      }
    }

    VoltLabSectionHeader(title = strings["learn_levels_header"], trailing = strings["learn_levels_trailing"])

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(LearningLevel.entries, key = { it.name }) { level ->
        val levelLessons = remember(level) { GuidedLearningCatalog.lessonsForLevel(level) }
        val doneInLevel = levelLessons.count { progress.isLessonCompleted(it.id) }
        val levelComplete = levelLessons.isNotEmpty() && doneInLevel == levelLessons.size
        val isExpanded = expandedLevelNumber == level.number

        VoltLabPanelCard(
          cornerRadius = 12.dp,
          modifier = Modifier.fillMaxWidth().testTag("level_card_${level.number}"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
              onClick = { expandedLevelNumber = if (isExpanded) -1 else level.number },
              color = tokens.surfaceCard,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Box(
                    modifier =
                      Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (levelComplete) SuccessGreenColor.copy(alpha = 0.16f) else tokens.accentSoftFill)
                        .border(
                          1.dp,
                          if (levelComplete) SuccessGreenColor.copy(alpha = 0.45f)
                          else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                          RoundedCornerShape(8.dp),
                        ),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = "L${level.number}",
                      style = MaterialTheme.typography.titleSmall,
                      color = if (levelComplete) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                    )
                  }
                  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(strings.learningLevelTitle(level), style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    Text(strings.learningLevelSubtitle(level), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                  }
                  Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) strings["common_collapse"] else strings["common_expand"],
                    tint = tokens.textSecondary,
                  )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  LinearProgressIndicator(
                    progress = { (doneInLevel.toFloat() / levelLessons.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = if (levelComplete) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                    trackColor = tokens.surfaceMuted,
                  )
                  Text(
                    text = "$doneInLevel/${levelLessons.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                  )
                }
              }
            }

            val expandDur = if (tokens.animationsEnabled) 180 else 0
            AnimatedVisibility(
              visible = isExpanded,
              enter = fadeIn(tween(expandDur)) + expandVertically(tween(expandDur)),
              exit = fadeOut(tween(expandDur)) + shrinkVertically(tween(expandDur)),
            ) {
              Column(modifier = Modifier.fillMaxWidth().background(tokens.surfaceMuted.copy(alpha = 0.4f))) {
                HorizontalDivider(color = tokens.borderSubtle)
                levelLessons.forEachIndexed { idx, lesson ->
                  LessonListRow(
                    lesson = lesson,
                    completed = progress.isLessonCompleted(lesson.id),
                    quizScore = progress.quizScores[lesson.id],
                    quizTotal = progress.quizTotals[lesson.id],
                    onClick = { onOpenLesson(lesson.id) },
                  )
                  if (idx < levelLessons.lastIndex) {
                    HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 14.dp))
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LessonListRow(
  lesson: GuidedLesson,
  completed: Boolean,
  quizScore: Int?,
  quizTotal: Int?,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val locLesson = remember(lesson, catalog) { catalog.lesson(lesson) }
  Surface(
    onClick = onClick,
    color = androidx.compose.ui.graphics.Color.Transparent,
    modifier = Modifier.fillMaxWidth().testTag("lesson_card_${lesson.id}"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (completed) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = strings["lesson_cd_done"], tint = SuccessGreenColor, modifier = Modifier.size(22.dp))
      } else {
        Box(
          modifier =
            Modifier
              .size(22.dp)
              .clip(CircleShape)
              .background(tokens.surfaceCard)
              .border(1.dp, tokens.borderStrong, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Text("${lesson.orderInLevel}", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
        }
      }

      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(locLesson.title, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Text(locLesson.summary, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }

      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
          Icon(Icons.Rounded.Schedule, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(12.dp))
          Text(strings.format("learn_duration_short", lesson.durationMinutes), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
        }
        if (quizScore != null && quizTotal != null && quizTotal > 0) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = tokens.accentSoftFill,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
          ) {
            Text(
              text = strings.format("learn_quiz_score_summary", quizScore, quizTotal),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
    }
  }
}
