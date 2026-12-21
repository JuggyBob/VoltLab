package com.example.ui.screens.physics

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalStrings
import com.example.physics.PhysicsFormula
import com.example.physics.PhysicsLesson
import com.example.physics.PhysicsProgressRepository
import com.example.physics.PhysicsProgressState
import com.example.physics.PhysicsRepository
import com.example.ui.components.VoltLabDisplayFormula
import com.example.ui.components.VoltLabEmptyState
import com.example.ui.components.VoltLabMotion
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabRichMathText
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.components.physics.PhysicsDemoCard
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.launch

private enum class PhysicsLessonTab(val labelKey: String) {
  THEORY("physics_tab_theory"),
  FORMULAS("physics_tab_formulas"),
  LAB("physics_tab_lab"),
  SUMMARY("physics_tab_summary"),
  QUIZ("physics_tab_quiz"),
}

@Composable
fun PhysicsLessonScreen(
  lessonId: String,
  progressRepository: PhysicsProgressRepository,
  onOpenLesson: (String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val lang = LocalAppLanguage.current
  val scope = rememberCoroutineScope()

  val index = remember(lang) { PhysicsRepository.loadIndex(context, lang) }
  val lesson = remember(lessonId, lang) { PhysicsRepository.loadLesson(context, lessonId, lang) }
  val progress by progressRepository.progress.collectAsStateWithLifecycle(initialValue = PhysicsProgressState())

  LaunchedEffect(lesson?.id) {
    lesson?.let { progressRepository.recordLessonOpened(it.moduleId, it.id) }
  }

  if (lesson == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      VoltLabEmptyState(
        icon = Icons.Rounded.ErrorOutline,
        title = strings["nav_item_not_found_title"],
        subtitle = strings["nav_item_not_found_sub"],
        action = { Button(onClick = onNavigateBack) { Text(strings["common_back"]) } },
      )
    }
    return
  }

  val prevLesson = remember(index, lesson.id) { index.prevLessonBefore(lesson.id) }
  val nextLesson = remember(index, lesson.id) { index.nextLessonAfter(lesson.id) }
  val isCompleted = progress.isCompleted(lesson.id)
  var activeTabIdx by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
  val activeTab = PhysicsLessonTab.entries[activeTabIdx.coerceIn(0, PhysicsLessonTab.entries.lastIndex)]

  Column(
    modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Top Navigation Bar
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      VoltLabToolbarIconButton(
        icon = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = strings["common_back"],
        onClick = onNavigateBack,
        modifier = Modifier.testTag("physics_lesson_back_btn"),
      )
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = "M${lesson.moduleNumber} · #${lesson.globalNumber}/${index.lessons.size.coerceAtLeast(100)}",
          style = MaterialTheme.typography.labelSmall,
          color = if (isCompleted) SuccessGreenColor else InfoCyanColor,
        )
        Text(
          text = lesson.title,
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (isCompleted) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = strings["lesson_cd_done"], tint = SuccessGreenColor, modifier = Modifier.size(22.dp))
      }
    }

    // Progressive Disclosure Tab Bar
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      PhysicsLessonTab.entries.forEachIndexed { idx, tab ->
        val selected = idx == activeTabIdx
        Surface(
          onClick = { activeTabIdx = idx },
          shape = RoundedCornerShape(999.dp),
          color = if (selected) tokens.accentSoftFill else tokens.surfaceCard,
          border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
          modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 40.dp).testTag("physics_tab_${tab.name.lowercase()}"),
        ) {
          Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
              text = strings[tab.labelKey],
              style = MaterialTheme.typography.labelMedium,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color = if (selected) MaterialTheme.colorScheme.primary else tokens.textSecondary,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }

    // Animated Section Content
    AnimatedContent(
      targetState = activeTab,
      transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
      label = "physics_lesson_tab_content",
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) { tab ->
      when (tab) {
        PhysicsLessonTab.THEORY -> TheoryTabContent(lesson)
        PhysicsLessonTab.FORMULAS -> FormulasTabContent(lesson)
        PhysicsLessonTab.LAB -> LabTabContent(lesson)
        PhysicsLessonTab.SUMMARY -> SummaryTabContent(
          lesson = lesson,
          isCompleted = isCompleted,
          onToggleComplete = {
            scope.launch { progressRepository.setLessonCompleted(lesson.id, !isCompleted) }
          },
          onGoToQuiz = { activeTabIdx = PhysicsLessonTab.QUIZ.ordinal },
        )
        PhysicsLessonTab.QUIZ -> PhysicsQuizPager(
          lesson = lesson,
          bestScore = progress.bestScore(lesson.id),
          attempts = progress.attempts(lesson.id),
          hasNextLesson = nextLesson != null,
          onSubmitAttempt = { score, total ->
            scope.launch { progressRepository.recordQuizAttempt(lesson.id, score, total) }
          },
          onOpenNextLesson = { nextLesson?.let { onOpenLesson(it.id) } ?: onNavigateBack() },
        )
      }
    }

    // Compact Prev / Next Lesson Footer (hidden during full-screen Quiz so only one Prev/Next bar appears)
    if (activeTab != PhysicsLessonTab.QUIZ) {
      HorizontalDivider(color = tokens.borderSubtle)
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp, top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = { prevLesson?.let { onOpenLesson(it.id) } },
          enabled = prevLesson != null,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("physics_prev_lesson_btn"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings["physics_prev_lesson"], maxLines = 1, softWrap = false)
        }
        Button(
          onClick = { if (nextLesson != null) onOpenLesson(nextLesson.id) else onNavigateBack() },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("physics_next_lesson_btn"),
        ) {
          Text(if (nextLesson != null) strings["physics_next_lesson"] else strings["common_done"], maxLines = 1, softWrap = false)
          Spacer(Modifier.width(4.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
        }
      }
    }
  }
}

@Composable
private fun TheoryTabContent(lesson: PhysicsLesson) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      VoltLabPanelCard(cornerRadius = 14.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(strings["physics_objectives_title"], style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
          lesson.objectives.forEach { obj ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
              Text("•", color = InfoCyanColor, style = MaterialTheme.typography.bodyMedium)
              VoltLabRichMathText(obj, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
            }
          }
        }
      }
    }
    item { VoltLabSectionHeader(strings["physics_explanation_title"]) }
    itemsIndexed(lesson.physicalExplanation) { _, para ->
      VoltLabPanelCard(cornerRadius = 12.dp) {
        VoltLabRichMathText(
          text = para,
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textPrimary,
          modifier = Modifier.padding(14.dp),
        )
      }
    }
    if (lesson.assumptions.isNotEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = WarningAmberColor.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
              Text(strings["physics_assumptions_title"], style = MaterialTheme.typography.titleSmall, color = WarningAmberColor)
            }
            lesson.assumptions.forEach { item ->
              VoltLabRichMathText("• $item", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
            }
          }
        }
      }
    }
    if (lesson.realWorldExamples.isNotEmpty()) {
      item { VoltLabSectionHeader(strings["physics_examples_title"]) }
      item {
        VoltLabPanelCard(cornerRadius = 12.dp) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lesson.realWorldExamples.forEach { ex ->
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = SuccessGreenColor, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                VoltLabRichMathText(ex, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FormulasTabContent(lesson: PhysicsLesson) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    itemsIndexed(lesson.formulas) { _, formula ->
      PhysicsFormulaDetailCard(formula)
    }
    item {
      VoltLabSectionHeader(strings["physics_worked_example_title"])
    }
    item {
      val ex = lesson.workedExample
      VoltLabPanelCard(cornerRadius = 14.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(ex.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
          VoltLabRichMathText(ex.problem, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
          HorizontalDivider(color = tokens.borderSubtle)
          ex.steps.forEachIndexed { idx, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
              Surface(shape = RoundedCornerShape(6.dp), color = tokens.surfaceMuted) {
                Text("${idx + 1}", style = TabularMonoMedium, color = tokens.textSecondary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
              VoltLabRichMathText(step, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary, modifier = Modifier.weight(1f))
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = SuccessGreenColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, SuccessGreenColor.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            VoltLabRichMathText(ex.result, style = MaterialTheme.typography.titleSmall, color = SuccessGreenColor, modifier = Modifier.padding(10.dp))
          }
          if (ex.interpretation.isNotBlank()) {
            VoltLabRichMathText(ex.interpretation, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
        }
      }
    }
  }
}

@Composable
private fun PhysicsFormulaDetailCard(formula: PhysicsFormula) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  VoltLabPanelCard(cornerRadius = 14.dp) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Functions, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(formula.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
      }
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.canvasBg)
            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        VoltLabDisplayFormula(latex = formula.latex, color = tokens.textPrimary)
      }
      VoltLabRichMathText(formula.explanation, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
      if (formula.variables.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          formula.variables.forEach { v ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(v.symbol, style = TabularMonoMedium, color = InfoCyanColor)
              Text("— ${v.meaning}${if (v.unit.isNotBlank()) " (${v.unit})" else ""}", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            }
          }
        }
      }
      if (formula.derivation.isNotEmpty()) {
        HorizontalDivider(color = tokens.borderSubtle)
        Text(strings["physics_derivation_title"], style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
        formula.derivation.forEach { line ->
          VoltLabRichMathText(line, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
      }
    }
  }
}

@Composable
private fun LabTabContent(lesson: PhysicsLesson) {
  LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      PhysicsDemoCard(spec = lesson.demo)
    }
  }
}

@Composable
private fun SummaryTabContent(
  lesson: PhysicsLesson,
  isCompleted: Boolean,
  onToggleComplete: () -> Unit,
  onGoToQuiz: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (lesson.misconceptions.isNotEmpty()) {
      item { VoltLabSectionHeader(strings["physics_misconceptions_title"]) }
      item {
        VoltLabPanelCard(cornerRadius = 12.dp) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lesson.misconceptions.forEach { m ->
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                VoltLabRichMathText(m, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
              }
            }
          }
        }
      }
    }
    item { VoltLabSectionHeader(strings["physics_takeaways_title"]) }
    item {
      VoltLabPanelCard(cornerRadius = 12.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          lesson.takeaways.forEach { tk ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreenColor, modifier = Modifier.size(16.dp).padding(top = 2.dp))
              VoltLabRichMathText(tk, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
            }
          }
        }
      }
    }
    item {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = onToggleComplete,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_mark_complete_btn"),
        ) {
          Text(if (isCompleted) strings["physics_completed_badge"] else strings["physics_mark_complete"])
        }
        Button(
          onClick = onGoToQuiz,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("physics_go_to_quiz_btn"),
        ) {
          Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["physics_tab_quiz"])
        }
      }
    }
  }
}
