package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catalog.GuidedLearningCatalog
import com.example.data.PreferencesRepository
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.EditorPreferences
import com.example.model.GuidedLesson
import com.example.model.LearningLevel
import com.example.model.LearningProgress
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabPageHeader
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSearchField
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.VoltLabThemeTokens
import java.util.Locale

@Composable
fun GuidedCurriculumScreen(
  preferences: EditorPreferences,
  preferencesRepository: PreferencesRepository,
  onOpenLesson: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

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

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedLevelFilter by rememberSaveable { mutableIntStateOf(0) } // 0 = All
  var incompleteOnly by rememberSaveable { mutableStateOf(false) }
  var expandedLevelNumber by rememberSaveable(preferences.preferredLearningLevel) {
    mutableIntStateOf(preferences.preferredLearningLevel.coerceIn(1, 5))
  }

  val cleanQuery = searchQuery.trim().lowercase(Locale.ROOT)
  val isFiltering = cleanQuery.isNotEmpty() || selectedLevelFilter != 0 || incompleteOnly

  val visibleLevels =
    remember(selectedLevelFilter, cleanQuery, incompleteOnly, progress, catalog) {
      LearningLevel.entries
        .filter { selectedLevelFilter == 0 || it.number == selectedLevelFilter }
        .mapNotNull { level ->
          val matching =
            GuidedLearningCatalog.lessonsForLevel(level).filter { lesson ->
              val loc = catalog.lesson(lesson)
              val statusOk = !incompleteOnly || !progress.isLessonCompleted(lesson.id)
              val queryOk =
                cleanQuery.isEmpty() ||
                  lesson.title.lowercase(Locale.ROOT).contains(cleanQuery) ||
                  lesson.summary.lowercase(Locale.ROOT).contains(cleanQuery) ||
                  loc.title.lowercase(Locale.ROOT).contains(cleanQuery) ||
                  loc.summary.lowercase(Locale.ROOT).contains(cleanQuery)
              statusOk && queryOk
            }
          if (matching.isEmpty()) null else level to matching
        }
    }

  val shownLessonCount = visibleLevels.sumOf { it.second.size }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    VoltLabPageHeader(
      icon = Icons.Rounded.School,
      title = strings["learn_title"],
      subtitle = strings.format("learn_subtitle_progress", completedCount, allLessons.size),
      leading = {
        VoltLabToolbarIconButton(
          icon = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = strings["common_back"],
          onClick = onNavigateBack,
          modifier = Modifier.testTag("curriculum_back_btn"),
        )
      },
    )

    VoltLabSearchField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = strings["curriculum_search_placeholder"],
      testTag = "curriculum_search_input",
    )

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      VoltLabFilterChip(
        selected = selectedLevelFilter == 0 && !incompleteOnly,
        label = strings.format("trouble_tab_all", allLessons.size),
        onClick = {
          selectedLevelFilter = 0
          incompleteOnly = false
        },
        modifier = Modifier.testTag("curriculum_filter_all"),
      )
      VoltLabFilterChip(
        selected = incompleteOnly,
        label = strings.format("curriculum_filter_todo", allLessons.size - completedCount),
        leadingColor = MaterialTheme.colorScheme.primary,
        onClick = { incompleteOnly = !incompleteOnly },
        modifier = Modifier.testTag("curriculum_filter_todo"),
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LearningLevel.entries.forEach { level ->
          val isSelected = selectedLevelFilter == level.number
          Box(
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) tokens.accentSoftFill else tokens.surfaceMuted)
                .border(
                  width = if (isSelected) 1.5.dp else 1.dp,
                  color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable {
                  selectedLevelFilter = if (selectedLevelFilter == level.number) 0 else level.number
                }
                .testTag("curriculum_filter_l${level.number}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "L${level.number}",
              style = MaterialTheme.typography.labelMedium,
              color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.textPrimary,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }

    VoltLabSectionHeader(
      title = strings["learn_levels_header"],
      trailing = strings.format("projects_shown_count", shownLessonCount),
    )

    if (visibleLevels.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        VoltLabEmptyState(
          icon = Icons.Rounded.School,
          title = strings["curriculum_empty_title"],
          subtitle = strings["curriculum_empty_sub"],
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(visibleLevels, key = { it.first.name }) { (level, levelLessons) ->
          val fullLevelLessons = remember(level) { GuidedLearningCatalog.lessonsForLevel(level) }
          val doneInLevel = fullLevelLessons.count { progress.isLessonCompleted(it.id) }
          val levelComplete = fullLevelLessons.isNotEmpty() && doneInLevel == fullLevelLessons.size
          val isExpanded = isFiltering || expandedLevelNumber == level.number

          VoltLabPanelCard(
            cornerRadius = 12.dp,
            modifier = Modifier.fillMaxWidth().testTag("level_card_${level.number}"),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              Surface(
                onClick = {
                  if (!isFiltering) {
                    expandedLevelNumber = if (isExpanded) -1 else level.number
                  }
                },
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
                      progress = { (doneInLevel.toFloat() / fullLevelLessons.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                      modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                      color = if (levelComplete) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                      trackColor = tokens.surfaceMuted,
                    )
                    Text(
                      text = "$doneInLevel/${fullLevelLessons.size}",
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
                    CurriculumLessonRow(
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
}

@Composable
private fun CurriculumLessonRow(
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
    color = Color.Transparent,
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
