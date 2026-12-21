package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.catalog.ComponentCatalog
import com.example.catalog.GuidedLearningCatalog
import com.example.data.PreferencesRepository
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.AnalysisMode
import com.example.model.EditorPreferences
import com.example.model.EngineeringValueHelper
import com.example.model.GuidedLesson
import com.example.model.LearningProgress
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.ui.components.ComponentContextMenuDialog
import com.example.ui.components.ComponentInfoSheet
import com.example.ui.components.ComponentPaletteSheet
import com.example.ui.components.MultimeterDiagnosticsSheet
import com.example.ui.components.OscilloscopeSheet
import com.example.ui.components.PropertyInspectorSheet
import com.example.ui.components.QuickValueEditDialog
import com.example.ui.components.VoltLabBulletRow
import com.example.ui.components.VoltLabDialog
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabMotion
import com.example.ui.components.VoltLabFormulaCard
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabRichMathText
import com.example.ui.components.VoltLabSectionHeader
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabStatusPill
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.render.CircuitCanvas
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import com.example.ui.theme.contrastingContentColor
import kotlinx.coroutines.launch

private const val QUIZ_PASS_PERCENT = 70

private enum class LessonTab(val label: String) {
  GUIDE("Guide"),
  THEORY("Theory"),
  FULL_CANVAS("Canvas"),
  QUIZ("Quiz"),
}

@Composable
fun GuidedLessonScreen(
  lesson: GuidedLesson,
  viewModel: EditorViewModel,
  preferences: EditorPreferences,
  preferencesRepository: PreferencesRepository,
  onNavigateBack: () -> Unit,
  onOpenNextLesson: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val locLesson = remember(lesson, catalog) { catalog.lesson(lesson) }
  val scope = rememberCoroutineScope()
  val view = LocalView.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val loadedProgress by preferencesRepository.learningProgress.collectAsStateWithLifecycle(initialValue = null)

  var activeTab by rememberSaveable(lesson.id) { mutableStateOf(LessonTab.GUIDE) }
  var stepIndex by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
  var appliedSavedStep by rememberSaveable(lesson.id) { mutableStateOf(false) }
  var hasManualStepChange by rememberSaveable(lesson.id) { mutableStateOf(false) }
  var showHint by rememberSaveable(lesson.id) { mutableStateOf(false) }
  var usingStarter by rememberSaveable(lesson.id) { mutableStateOf(false) }
  var guideExpanded by rememberSaveable(lesson.id) { mutableStateOf(true) }
  var pendingDiscardAction by rememberSaveable(lesson.id) { mutableStateOf<String?>(null) }

  // Quiz state (one question at a time + persistent selections + submission results)
  val selectedQuizAnswers =
    rememberSaveable(
      lesson.id,
      saver =
        mapSaver(
          save = { it.toMap() },
          restore = { saved ->
            mutableStateMapOf<String, Int>().apply {
              saved.forEach { (k, v) ->
                val intVal = (v as? Number)?.toInt()
                if (intVal != null) put(k, intVal)
              }
            }
          },
        ),
    ) { mutableStateMapOf<String, Int>() }
  var quizQuestionIndex by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
  var quizSubmitted by rememberSaveable(lesson.id) { mutableStateOf(false) }

  val hasAnySheetOpen =
    uiState.showOscilloscopeSheet ||
      uiState.showAcPlotSheet ||
      uiState.showMultimeterSheet ||
      uiState.showPaletteSheet ||
      uiState.showInspectorSheet ||
      uiState.showQuickValueDialog ||
      uiState.longPressMenuComponentId != null ||
      uiState.infoComponentDef != null

  LaunchedEffect(lesson.id, loadedProgress) {
    val lp = loadedProgress
    if (lp != null && !appliedSavedStep && !hasManualStepChange) {
      stepIndex = lp.stepFor(lesson.id).coerceIn(0, (locLesson.steps.size - 1).coerceAtLeast(0))
      appliedSavedStep = true
    }
  }

  LaunchedEffect(lesson.id) {
    viewModel.loadSandboxProjectIfNeeded(lesson.circuitProject, sandboxKey = "lesson:${lesson.id}")
    preferencesRepository.updateLearningProgress { it.copy(currentLessonId = lesson.id) }
  }

  BackHandler(enabled = !hasAnySheetOpen && pendingDiscardAction == null) {
    if (activeTab == LessonTab.FULL_CANVAS) {
      activeTab = LessonTab.GUIDE
    } else {
      viewModel.stopSimulation()
      onNavigateBack()
    }
  }

  if (loadedProgress == null) {
    Box(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
    return
  }
  val progress = loadedProgress ?: LearningProgress()

  fun haptic() {
    if (preferences.hapticFeedbackEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
  }

  fun updateStep(newIdx: Int) {
    val clamped = newIdx.coerceIn(0, (locLesson.steps.size - 1).coerceAtLeast(0))
    hasManualStepChange = true
    stepIndex = clamped
    showHint = false
    scope.launch {
      preferencesRepository.updateLearningProgress {
        it.copy(lessonStepIndices = it.lessonStepIndices + (lesson.id to clamped))
      }
    }
  }

  fun runDiscardAction(action: String) {
    when (action) {
      "toggle_starter" -> {
        usingStarter = !usingStarter
        val target = if (usingStarter) (lesson.starterProject ?: lesson.circuitProject) else lesson.circuitProject
        viewModel.loadSandboxProject(target, sandboxKey = "lesson:${lesson.id}")
      }
      "reset" -> {
        usingStarter = false
        viewModel.loadSandboxProject(lesson.circuitProject, sandboxKey = "lesson:${lesson.id}")
      }
    }
  }

  val currentStep = locLesson.steps.getOrNull(stepIndex)
  val upcomingStep = locLesson.steps.getOrNull(stepIndex + 1)
  val highlightComps = currentStep?.highlightComponentIds?.toSet() ?: emptySet()
  val highlightPins = currentStep?.highlightPinPairs?.toSet() ?: emptySet()
  val nextLesson = remember(lesson.id) { GuidedLearningCatalog.nextLessonAfter(lesson.id) }
  val isCompleted = progress.isLessonCompleted(lesson.id)

  if (activeTab == LessonTab.FULL_CANVAS) {
    EditorScreen(
      viewModel = viewModel,
      preferences = preferences,
      onNavigateBack = { activeTab = LessonTab.GUIDE },
      highlightedComponentIds = highlightComps,
      highlightedPinPairs = highlightPins,
    )
    return
  }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding(),
  ) {
    // Top Lesson Header
    Surface(color = tokens.surfaceCard, modifier = Modifier.fillMaxWidth()) {
      Column {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          VoltLabToolbarIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = strings["lesson_cd_back"],
            onClick = {
              viewModel.stopSimulation()
              onNavigateBack()
            },
            modifier = Modifier.testTag("lesson_back_btn"),
          )
          Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = strings.format("lesson_meta_badge", strings.learningLevelBadge(lesson.level), lesson.orderInLevel),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              if (isCompleted) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = strings["lesson_cd_done"], tint = SuccessGreenColor, modifier = Modifier.size(14.dp))
              }
            }
            Text(
              text = locLesson.title,
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          VoltLabToolbarIconButton(
            icon = Icons.Rounded.BookmarkAdd,
            contentDescription = strings["lesson_cd_save_copy"],
            onClick = { haptic(); viewModel.saveNow() },
            modifier = Modifier.testTag("lesson_save_copy_btn"),
          )
        }
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
          VoltLabSegmentedControl(
            items = LessonTab.entries,
            selected = activeTab,
            labelProvider = { tab ->
              when (tab) {
                LessonTab.GUIDE -> strings["lesson_tab_guide"]
                LessonTab.THEORY -> strings["lesson_tab_theory"]
                LessonTab.FULL_CANVAS -> strings["lesson_tab_canvas"]
                LessonTab.QUIZ -> strings["lesson_tab_quiz"]
              }
            },
            tagProvider = { "lesson_tab_${it.name.lowercase()}" },
            onSelect = { activeTab = it },
          )
        }
        HorizontalDivider(color = tokens.borderSubtle)
      }
    }

    AnimatedContent(
      targetState = activeTab,
      transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
      label = "lesson_tab_content",
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) { tab ->
    when (tab) {
      LessonTab.GUIDE -> {
        Column(modifier = Modifier.fillMaxSize()) {
          // Collapsible Step Progress + Instruction + Unified Transport Bar
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(tokens.surfaceCard)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (locLesson.steps.isNotEmpty() && currentStep != null) {
              // Step pill bar + counter + smooth Guide collapse/expand toggle
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (guideExpanded) {
                  Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    locLesson.steps.forEachIndexed { idx, step ->
                      val done = idx < stepIndex
                      val active = idx == stepIndex
                      val pillColor =
                        when {
                          active -> MaterialTheme.colorScheme.primary
                          done -> SuccessGreenColor.copy(alpha = 0.16f)
                          else -> tokens.surfaceMuted
                        }
                      val pillBorder =
                        when {
                          active -> MaterialTheme.colorScheme.primary
                          done -> SuccessGreenColor.copy(alpha = 0.45f)
                          else -> tokens.borderSubtle
                        }
                      val pillText =
                        when {
                          active -> MaterialTheme.colorScheme.onPrimary
                          done -> SuccessGreenColor
                          else -> tokens.textSecondary
                        }
                      Box(
                        modifier =
                          Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { updateStep(idx) }
                            .testTag("lesson_step_pill_${step.stepNumber}"),
                        contentAlignment = Alignment.Center,
                      ) {
                        Surface(
                          shape = RoundedCornerShape(10.dp),
                          color = pillColor,
                          border = BorderStroke(if (active) 1.5.dp else 1.dp, pillBorder),
                          modifier = Modifier.size(36.dp),
                        ) {
                          Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                          ) {
                            if (done) {
                              Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = pillText,
                                modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(9.dp),
                              )
                            }
                            Text(
                              text = "${step.stepNumber}",
                              style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                              ),
                              color = pillText,
                              textAlign = TextAlign.Center,
                            )
                          }
                        }
                      }
                    }
                  }
                } else {
                  Text(
                    text = currentStep.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                }

                Text(
                  text = strings.format("lesson_step_counter", stepIndex + 1, locLesson.steps.size),
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                )

                Box(
                  modifier =
                    Modifier
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { guideExpanded = !guideExpanded }
                      .testTag("lesson_guide_toggle_btn"),
                  contentAlignment = Alignment.Center,
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tokens.surfaceMuted,
                    border = BorderStroke(1.dp, tokens.borderSubtle),
                    modifier = Modifier.size(36.dp),
                  ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = if (guideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (guideExpanded) strings["lesson_guide_collapse"] else strings["lesson_guide_expand"],
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                }
              }

              AnimatedVisibility(visible = guideExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  val guideProgress by animateFloatAsState(
                    targetValue = ((stepIndex + 1).toFloat() / locLesson.steps.size.coerceAtLeast(1)).coerceIn(0f, 1f),
                    animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 240),
                    label = "lesson_guide_progress",
                  )
                  LinearProgressIndicator(
                    progress = { guideProgress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = tokens.surfaceMuted,
                  )

                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = currentStep.title,
                      style = MaterialTheme.typography.titleSmall,
                      color = tokens.textPrimary,
                      modifier = Modifier.weight(1f),
                    )
                    if (preferences.showTutorialHints) {
                      TextButton(onClick = { showHint = !showHint }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(if (showHint) strings["lesson_hide_hint"] else strings["lesson_hint"], style = MaterialTheme.typography.labelSmall)
                      }
                    }
                  }

                  Text(currentStep.instruction, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)

                  AnimatedVisibility(visible = showHint && preferences.showTutorialHints) {
                    Surface(
                      color = tokens.accentSoftFill,
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Text(
                        text = strings.format("lesson_hint_body", currentStep.hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (stepIndex > 0) {
                      OutlinedButton(
                        onClick = { updateStep(stepIndex - 1) },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                      ) {
                        Text(
                          text = strings["lesson_prev"],
                          style = MaterialTheme.typography.labelMedium,
                          maxLines = 1,
                          softWrap = false,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                    if (stepIndex < locLesson.steps.lastIndex) {
                      OutlinedButton(
                        onClick = { updateStep(stepIndex + 1) },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("lesson_next_step_btn"),
                      ) {
                        Text(
                          text = strings["lesson_next_step"],
                          style = MaterialTheme.typography.labelMedium,
                          maxLines = 1,
                          softWrap = false,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                      }
                    } else if (locLesson.quizQuestions.isNotEmpty()) {
                      OutlinedButton(
                        onClick = { activeTab = LessonTab.QUIZ },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("lesson_goto_quiz_btn"),
                      ) {
                        Text(
                          text = strings["lesson_take_quiz"],
                          style = MaterialTheme.typography.labelMedium,
                          maxLines = 1,
                          softWrap = false,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                      }
                    }

                    Spacer(Modifier.weight(1f))

                    if (lesson.starterProject != null) {
                      OutlinedButton(
                        onClick = {
                          if (uiState.canUndo) pendingDiscardAction = "toggle_starter"
                          else runDiscardAction("toggle_starter")
                        },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                      ) {
                        Text(
                          text = if (usingStarter) strings["lesson_solution"] else strings["lesson_starter"],
                          style = MaterialTheme.typography.labelMedium,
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

            // Unified Simulation Transport Bar (always accessible even when guide is collapsed)
            val simStatus = uiState.simulation.status
            val isRunning = simStatus == SimulationStatus.RUNNING
            val isPaused = simStatus == SimulationStatus.PAUSED
            val statusColor =
              when (simStatus) {
                SimulationStatus.RUNNING -> SuccessGreenColor
                SimulationStatus.PAUSED -> WarningAmberColor
                SimulationStatus.ERROR -> ErrorRedColor
                SimulationStatus.STOPPED -> tokens.textSecondary
              }
            val telemetry =
              when (simStatus) {
                SimulationStatus.STOPPED -> strings["lesson_telemetry_stopped"]
                SimulationStatus.PAUSED -> strings.format("lesson_telemetry_paused", UnitFormatter.formatSI(uiState.simulation.totalPowerWatts, "W", 2))
                SimulationStatus.ERROR -> uiState.simulation.errorMessage ?: strings["lesson_telemetry_error_fallback"]
                SimulationStatus.RUNNING -> strings.format("lesson_telemetry_running", UnitFormatter.formatSI(uiState.simulation.totalPowerWatts, "W", 2))
              }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Button(
                onClick = {
                  haptic()
                  viewModel.togglePlayPauseSimulation()
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) WarningAmberColor else MaterialTheme.colorScheme.primary,
                    contentColor = if (isRunning) WarningAmberColor.contrastingContentColor() else MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier = Modifier.height(42.dp).testTag("lesson_simulate_btn"),
              ) {
                AnimatedContent(
                  targetState = isRunning,
                  transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
                  label = "lesson_sim_play_pause",
                ) { running ->
                  Icon(
                    imageVector = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (running) strings["lesson_btn_pause"] else if (isPaused) strings["lesson_btn_resume"] else strings["lesson_btn_simulate"],
                    modifier = Modifier.size(19.dp),
                  )
                }
                Spacer(Modifier.width(5.dp))
                Text(
                  text =
                    when {
                      isRunning -> strings["lesson_btn_pause"]
                      isPaused -> strings["lesson_btn_resume"]
                      else -> strings["lesson_btn_simulate"]
                    },
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              if (simStatus != SimulationStatus.STOPPED) {
                VoltLabToolbarIconButton(
                  icon = Icons.Rounded.Stop,
                  contentDescription = strings["lesson_cd_stop"],
                  onClick = { haptic(); viewModel.stopSimulation() },
                  tint = ErrorRedColor,
                  buttonSize = 42.dp,
                  iconSize = 21.dp,
                  modifier = Modifier.testTag("lesson_sim_stop_btn"),
                )
              }

              val simSnap = uiState.simulation
              val isAcWithData =
                uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP && simSnap.acSweepPoints.isNotEmpty()
              val isScopeWithData = simSnap.oscilloscopeHistory.isNotEmpty()
              val canOpenInstrument =
                simStatus != SimulationStatus.STOPPED ||
                  isAcWithData ||
                  isScopeWithData ||
                  simSnap.nodeVoltages.isNotEmpty()
              OutlinedButton(
                onClick = {
                  when {
                    isAcWithData -> viewModel.setAcPlotVisible(true)
                    isScopeWithData -> viewModel.setOscilloscopeVisible(true)
                    else -> viewModel.setMultimeterVisible(true)
                  }
                },
                enabled = canOpenInstrument,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                modifier = Modifier.height(42.dp),
              ) {
                Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                  text =
                    when {
                      isAcWithData -> strings["lesson_btn_bode"]
                      isScopeWithData -> strings["lesson_btn_scope"]
                      else -> strings["lesson_btn_meters"]
                    },
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              val selComp = uiState.selectedComponentIds.singleOrNull()?.let { id -> uiState.project.components.firstOrNull { it.id == id } }
              val selDef = selComp?.let { ComponentCatalog.find(it.typeId) }
              if (selComp != null && selDef != null && EngineeringValueHelper.primaryParamFor(selDef) != null) {
                OutlinedButton(
                  onClick = { viewModel.setQuickValueVisible(true) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                  modifier = Modifier.height(42.dp),
                ) {
                  Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(5.dp))
                  Text(strings["lesson_btn_value"], style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }

              VoltLabToolbarIconButton(
                icon = Icons.Rounded.RestartAlt,
                contentDescription = strings["lesson_cd_reset"],
                onClick = {
                  if (uiState.canUndo) pendingDiscardAction = "reset"
                  else runDiscardAction("reset")
                },
                buttonSize = 42.dp,
                iconSize = 21.dp,
                modifier = Modifier.testTag("lesson_reset_btn"),
              )

              VoltLabStatusPill(
                text = telemetry,
                color = statusColor,
                pulsing = simStatus == SimulationStatus.RUNNING,
              )
            }
          }
          HorizontalDivider(color = tokens.borderSubtle)

          // Live Interactive Circuit Canvas embedded right in the lesson (strictly clipped & auto-fitted)
          Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            CircuitCanvas(
              components = uiState.project.components,
              wires = uiState.project.wires,
              visualizationMode = uiState.visualizationMode,
              preferences = preferences,
              simulation = uiState.simulation,
              selectedComponentIds = uiState.selectedComponentIds,
              selectedWireId = uiState.selectedWireId,
              activeTool = uiState.activeTool,
              panOffsetPx = uiState.panOffsetPx,
              zoom = uiState.zoom,
              onPanZoomChange = { p, z -> viewModel.updatePanZoom(p, z) },
              onSelectComponents = { ids, wireId -> viewModel.selectComponents(ids, wireId) },
              onDoubleTapComponent = { comp -> haptic(); viewModel.toggleInteractiveComponent(comp) },
              onMoveComponentsLive = { map, push -> viewModel.moveComponentsLive(map, push) },
              onCommitComponentMove = { viewModel.commitComponentMove() },
              onCreateWire = { c1, p1, c2, p2 -> haptic(); viewModel.createWire(c1, p1, c2, p2) },
              onTapWireToBranch = { c1, p1, wire, pt -> haptic(); viewModel.branchWireAtPoint(c1, p1, wire, pt) },
              onBoxSelectComplete = { ids -> viewModel.selectComponents(ids, null) },
              wireConnectSource = uiState.wireConnectSource,
              highlightedComponentIds = highlightComps,
              highlightedPinPairs = highlightPins,
              onLongPressComponent = { comp -> haptic(); viewModel.showLongPressMenu(comp.id) },
              onTapPinForConnect = { wp -> haptic(); viewModel.completeWireConnect(wp.componentId, wp.pin.id) },
              autoFitKey = if (uiState.isLoaded) "${uiState.project.id}_${uiState.loadSequence}_$usingStarter" else null,
              onAutoFitViewport = { w, h, cell -> viewModel.fitToScreen(w, h, cell) },
              onStartWireBendEdit = { viewModel.startWireBendEdit() },
              onUpdateWireWaypointsLive = { wid, wps -> viewModel.updateWireWaypointsLive(wid, wps) },
              onCommitWireBendEdit = { viewModel.commitWireBendEdit() },
              onRemoveWireCorner = { wid, idx ->
                haptic()
                viewModel.removeWireBendCorner(wid, idx)
              },
              modifier = Modifier.fillMaxSize().testTag("lesson_canvas"),
            )
          }
        }
      }

      LessonTab.THEORY -> {
        Column(
          modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Editorial Lesson Metadata Strip
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(7.dp),
              color = tokens.accentSoftFill,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(strings.format("lesson_duration_min", locLesson.durationMinutes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              }
            }
            Surface(
              shape = RoundedCornerShape(7.dp),
              color = tokens.surfaceCard,
              border = BorderStroke(1.dp, tokens.borderSubtle),
            ) {
              val shownEqCount = if (preferences.showEquationsInLessons) locLesson.equations.size else 0
              Text(
                text = strings.format("lesson_theory_meta", locLesson.objectives.size, shownEqCount),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
              )
            }
          }

          Text(locLesson.summary, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)

          VoltLabSectionHeader(title = strings["lesson_theory_objectives"])
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              locLesson.objectives.forEach { obj ->
                VoltLabBulletRow(
                  text = obj,
                  style = MaterialTheme.typography.bodyMedium,
                  color = tokens.textPrimary,
                )
              }
            }
          }

          VoltLabSectionHeader(title = strings["lesson_theory_intro_header"])
          VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(strings["lesson_theory_concept"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
              VoltLabRichMathText(text = locLesson.introduction, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
              HorizontalDivider(color = tokens.borderSubtle)
              Text(strings["lesson_theory_electrical"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
              VoltLabRichMathText(text = locLesson.theory, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
            }
          }

          if (preferences.showEquationsInLessons && locLesson.equations.isNotEmpty()) {
            VoltLabSectionHeader(title = strings["lesson_theory_equations"])
            VoltLabPanelCard(cornerRadius = 12.dp, containerColor = tokens.surfaceMuted, modifier = Modifier.fillMaxWidth()) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                locLesson.equations.forEach { eq ->
                  VoltLabFormulaCard(entry = eq)
                }
              }
            }
          }

          if (locLesson.experimentPrompts.isNotEmpty()) {
            VoltLabSectionHeader(title = strings["lesson_theory_experiments"])
            VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
              Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                locLesson.experimentPrompts.forEachIndexed { idx, exp ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .padding(top = 1.dp)
                          .size(22.dp)
                          .clip(RoundedCornerShape(6.dp))
                          .background(tokens.accentSoftFill)
                          .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                    Text(exp, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                  }
                }
              }
            }
          }

          // Subtle Left-Accent Key Takeaway Callout (editorial textbook style)
          Surface(
            color = tokens.surfaceCard,
            border = BorderStroke(1.dp, tokens.borderSubtle),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
              Box(
                modifier =
                  Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
              )
              Column(
                modifier = Modifier.weight(1f).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(strings["lesson_theory_takeaway"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                VoltLabRichMathText(text = locLesson.conclusion, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
              }
            }
          }

          Button(
            onClick = { activeTab = LessonTab.GUIDE },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("theory_to_guide_btn"),
          ) {
            Text(strings["lesson_theory_apply_lab"])
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(17.dp))
          }

          Spacer(Modifier.height(12.dp))
        }
      }

      LessonTab.QUIZ -> {
        LessonQuizTabContent(
          lesson = locLesson,
          isCompleted = isCompleted,
          nextLesson = nextLesson?.let { catalog.lesson(it) },
          selectedQuizAnswers = selectedQuizAnswers,
          currentIndex = quizQuestionIndex,
          submitted = quizSubmitted,
          onSelectIndex = { quizQuestionIndex = it },
          onSelectOption = { qId, optIdx -> selectedQuizAnswers[qId] = optIdx },
          onSubmitQuiz = {
            quizSubmitted = true
            val totalQ = locLesson.quizQuestions.size
            val score = locLesson.quizQuestions.count { q -> selectedQuizAnswers[q.id] == q.correctIndex }
            val pct = if (totalQ > 0) (score * 100) / totalQ else 100
            val passed = totalQ == 0 || pct >= QUIZ_PASS_PERCENT
            scope.launch {
              preferencesRepository.updateLearningProgress { prog ->
                prog.copy(
                  completedLessonIds = if (passed) prog.completedLessonIds + lesson.id else prog.completedLessonIds,
                  quizScores = prog.quizScores + (lesson.id to score),
                  quizTotals = prog.quizTotals + (lesson.id to totalQ),
                  currentLessonId = if (passed) (nextLesson?.id ?: lesson.id) else prog.currentLessonId,
                )
              }
            }
          },
          onRetakeQuiz = {
            selectedQuizAnswers.clear()
            quizQuestionIndex = 0
            quizSubmitted = false
          },
          onCompleteLesson = {
            val totalQ = locLesson.quizQuestions.size
            val score = locLesson.quizQuestions.count { q -> selectedQuizAnswers[q.id] == q.correctIndex }
            val pct = if (totalQ > 0) (score * 100) / totalQ else 100
            val passed = totalQ == 0 || pct >= QUIZ_PASS_PERCENT
            if (passed || isCompleted) {
              scope.launch {
                preferencesRepository.updateLearningProgress { prog ->
                  prog.copy(
                    completedLessonIds = prog.completedLessonIds + lesson.id,
                    quizScores = if (totalQ > 0) prog.quizScores + (lesson.id to score) else prog.quizScores,
                    quizTotals = if (totalQ > 0) prog.quizTotals + (lesson.id to totalQ) else prog.quizTotals,
                    currentLessonId = nextLesson?.id ?: lesson.id,
                  )
                }
              }
            }
          },
          onOpenNextLesson = { nextId ->
            viewModel.stopSimulation()
            onOpenNextLesson(nextId)
          },
        )
      }

      LessonTab.FULL_CANVAS -> {}
    }
    }
  }

  // Sheets & Quick Dialogs while inside Embedded Guide Tab
  if (uiState.showOscilloscopeSheet) {
    OscilloscopeSheet(samples = uiState.simulation.oscilloscopeHistory, onDismiss = { viewModel.setOscilloscopeVisible(false) })
  }
  if (uiState.showAcPlotSheet) {
    com.example.ui.components.AcBodePlotSheet(points = uiState.simulation.acSweepPoints, onDismiss = { viewModel.setAcPlotVisible(false) })
  }
  if (uiState.showMultimeterSheet) {
    MultimeterDiagnosticsSheet(components = uiState.project.components, snapshot = uiState.simulation, onDismiss = { viewModel.setMultimeterVisible(false) })
  }
  if (uiState.showPaletteSheet) {
    ComponentPaletteSheet(
      visualizationMode = uiState.visualizationMode,
      onSelectComponent = { def -> viewModel.addComponentAtCenter(def, preferences) },
      onInspectInfo = { def -> viewModel.showInfoFor(def) },
      onDismiss = { viewModel.setPaletteVisible(false) },
    )
  }
  if (uiState.showInspectorSheet && uiState.selectedComponentIds.size == 1) {
    val comp = uiState.project.components.firstOrNull { it.id == uiState.selectedComponentIds.first() }
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      PropertyInspectorSheet(
        component = comp,
        definition = def,
        runtimeState = uiState.simulation.componentStates[comp.id],
        onSave = { lbl, ann, params -> viewModel.updateComponentProperties(comp.id, lbl, ann, params) },
        onOpenEducationalInfo = { viewModel.showInfoFor(def) },
        onDismiss = { viewModel.setInspectorVisible(false) },
        existingLabels = uiState.project.components.filterNot { it.id == comp.id }.map { it.label }.toSet(),
      )
    }
  }
  if (uiState.showQuickValueDialog && uiState.selectedComponentIds.size == 1) {
    val comp = uiState.project.components.firstOrNull { it.id == uiState.selectedComponentIds.first() }
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      QuickValueEditDialog(
        component = comp,
        definition = def,
        onApplyValue = { k, v -> viewModel.updateSingleParam(comp.id, k, v) },
        onApplyParams = { updates -> viewModel.updateComponentParams(comp.id, updates) },
        onOpenFullInspector = { viewModel.setInspectorVisible(true) },
        onDismiss = { viewModel.setQuickValueVisible(false) },
      )
    }
  }
  uiState.longPressMenuComponentId?.let { mid ->
    val comp = uiState.project.components.firstOrNull { it.id == mid }
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      ComponentContextMenuDialog(
        component = comp,
        definition = def,
        hasQuickValue = EngineeringValueHelper.primaryParamFor(def) != null,
        onQuickValue = { viewModel.selectComponents(setOf(comp.id), null); viewModel.setQuickValueVisible(true) },
        onProperties = { viewModel.selectComponents(setOf(comp.id), null); viewModel.setInspectorVisible(true) },
        onConnectPin = { pinId -> viewModel.beginWireConnect(comp.id, pinId) },
        onRotate = { viewModel.selectComponents(setOf(comp.id), null); viewModel.rotateSelected() },
        onMirror = { viewModel.selectComponents(setOf(comp.id), null); viewModel.mirrorSelected() },
        onDuplicate = { viewModel.selectComponents(setOf(comp.id), null); viewModel.duplicateSelected() },
        onInfo = { viewModel.showInfoFor(def) },
        onDelete = { viewModel.selectComponents(setOf(comp.id), null); viewModel.deleteSelected() },
        onDismiss = { viewModel.showLongPressMenu(null) },
      )
    }
  }
  uiState.infoComponentDef?.let { def ->
    ComponentInfoSheet(definition = def, onDismiss = { viewModel.showInfoFor(null) })
  }

  pendingDiscardAction?.let { pendingAction ->
    VoltLabDialog(
      onDismissRequest = { pendingDiscardAction = null },
      title = strings["lesson_reset_confirm_title"],
      subtitle = strings["lesson_reset_confirm_sub"],
      buttons = {
        TextButton(onClick = { pendingDiscardAction = null }) {
          Text(strings["common_cancel"])
        }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = {
            pendingDiscardAction = null
            runDiscardAction(pendingAction)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
          shape = RoundedCornerShape(9.dp),
          modifier = Modifier.testTag("lesson_confirm_discard_btn"),
        ) {
          Text(strings["common_reset"])
        }
      },
    ) {}
  }
}

@Composable
private fun LessonQuizTabContent(
  lesson: GuidedLesson,
  isCompleted: Boolean,
  nextLesson: GuidedLesson?,
  selectedQuizAnswers: Map<String, Int>,
  currentIndex: Int,
  submitted: Boolean,
  onSelectIndex: (Int) -> Unit,
  onSelectOption: (String, Int) -> Unit,
  onSubmitQuiz: () -> Unit,
  onRetakeQuiz: () -> Unit,
  onCompleteLesson: () -> Unit,
  onOpenNextLesson: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val questions = lesson.quizQuestions

  if (questions.isEmpty()) {
    Column(
      modifier = Modifier.fillMaxSize().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(strings["lesson_quiz_lab_verif"], style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
          Text(strings["lesson_quiz_lab_verif_sub"], style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
        }
      }
      Button(
        onClick = onCompleteLesson,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("complete_lesson_btn"),
      ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (isCompleted) strings["lesson_quiz_completed_btn"] else strings["lesson_quiz_complete_btn"])
      }
    }
    return
  }

  if (submitted) {
    // Dedicated Final Results Screen with Score Summary & Explanations
    val correctCount = questions.count { q -> selectedQuizAnswers[q.id] == q.correctIndex }
    val unansweredCount = questions.count { q -> q.id !in selectedQuizAnswers }
    val pct = (correctCount * 100 / questions.size.coerceAtLeast(1))
    val scoreColor =
      when {
        pct >= 80 -> SuccessGreenColor
        pct >= 50 -> WarningAmberColor
        else -> ErrorRedColor
      }

    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VoltLabPanelCard(
        cornerRadius = 14.dp,
        containerColor = scoreColor.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth().testTag("quiz_results_card"),
      ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(strings["lesson_quiz_results_header"], style = MaterialTheme.typography.labelSmall, color = scoreColor)
              Text(
                text =
                  when {
                    pct == 100 -> strings["lesson_quiz_res_perfect"]
                    pct >= 70 -> strings["lesson_quiz_res_good"]
                    else -> strings["lesson_quiz_res_review"]
                  },
                style = MaterialTheme.typography.titleLarge,
                color = tokens.textPrimary,
              )
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = scoreColor.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.45f)),
            ) {
              Text(
                text = "$correctCount/${questions.size} ($pct%)",
                style = TabularMonoMedium,
                color = scoreColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
          if (unansweredCount > 0) {
            Text(
              text = strings.format("lesson_quiz_unanswered_warn", unansweredCount),
              style = MaterialTheme.typography.bodySmall,
              color = WarningAmberColor,
            )
          }
          LinearProgressIndicator(
            progress = { (correctCount.toFloat() / questions.size).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = scoreColor,
            trackColor = tokens.surfaceMuted,
          )
          if (pct < QUIZ_PASS_PERCENT && !isCompleted) {
            Text(
              text = strings.format("lesson_quiz_min_score", QUIZ_PASS_PERCENT),
              style = MaterialTheme.typography.bodySmall,
              color = ErrorRedColor,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      val passedQuiz = pct >= QUIZ_PASS_PERCENT
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
          onClick = onRetakeQuiz,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quiz_retake_btn"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["lesson_quiz_retake"])
        }
        Button(
          onClick = onCompleteLesson,
          enabled = passedQuiz || isCompleted,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("complete_lesson_btn"),
        ) {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            if (isCompleted) strings["lesson_quiz_completed_short"]
            else if (passedQuiz) strings["lesson_quiz_complete_btn"]
            else strings.format("lesson_quiz_need_pct", QUIZ_PASS_PERCENT),
          )
        }
      }

      if (nextLesson != null) {
        OutlinedButton(
          onClick = { onOpenNextLesson(nextLesson.id) },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("next_lesson_btn"),
        ) {
          Text(strings.format("lesson_next_step_named", nextLesson.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Spacer(Modifier.width(6.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(17.dp))
        }
      }

      VoltLabSectionHeader(title = strings["lesson_quiz_breakdown"])

      questions.forEachIndexed { idx, q ->
        val pickedIdx = selectedQuizAnswers[q.id]
        val isCorrect = pickedIdx == q.correctIndex
        val badgeColor = if (isCorrect) SuccessGreenColor else ErrorRedColor

        VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
          Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(strings.format("lesson_quiz_question_num", idx + 1), style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                  imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                  contentDescription = null,
                  tint = badgeColor,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text =
                    when {
                      isCorrect -> strings["lesson_quiz_correct"]
                      pickedIdx == null -> strings["lesson_quiz_unanswered"]
                      else -> strings["lesson_quiz_incorrect"]
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = badgeColor,
                )
              }
            }
            Text(q.prompt, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            if (pickedIdx != null && !isCorrect) {
              Text(
                text = strings.format("lesson_quiz_your_answer", q.options.getOrNull(pickedIdx) ?: "—"),
                style = MaterialTheme.typography.bodySmall,
                color = ErrorRedColor,
              )
            }
            Text(
              text = strings.format("lesson_quiz_correct_answer", q.options.getOrNull(q.correctIndex) ?: "—"),
              style = MaterialTheme.typography.bodySmall,
              color = SuccessGreenColor,
              fontWeight = FontWeight.Medium,
            )
            HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
            Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
    return
  }

  // Interactive One-Question-at-a-Time Quiz View
  val safeIdx = currentIndex.coerceIn(0, questions.lastIndex)
  val q = questions[safeIdx]
  val answeredCount = questions.count { it.id in selectedQuizAnswers }
  val unansweredCount = questions.size - answeredCount

  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Quiz Progress Header
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
          Text(
            text = strings.format("lesson_quiz_question_of", safeIdx + 1, questions.size),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
            modifier = Modifier.testTag("quiz_question_counter"),
          )
        }
        Text(
          text = strings.format("lesson_quiz_answered_count", answeredCount, questions.size),
          style = MaterialTheme.typography.labelSmall,
          color = if (answeredCount == questions.size) SuccessGreenColor else tokens.textSecondary,
        )
      }

      val quizProgress by animateFloatAsState(
        targetValue = ((safeIdx + 1).toFloat() / questions.size.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 240),
        label = "lesson_quiz_progress",
      )
      LinearProgressIndicator(
        progress = { quizProgress },
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
        color = MaterialTheme.colorScheme.primary,
        trackColor = tokens.surfaceMuted,
      )

      // Quick Jump Question Indicator Pills
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        questions.forEachIndexed { idx, item ->
          val isCurrent = idx == safeIdx
          val isAnswered = item.id in selectedQuizAnswers
          Surface(
            onClick = { onSelectIndex(idx) },
            shape = RoundedCornerShape(10.dp),
            color =
              when {
                isCurrent -> MaterialTheme.colorScheme.primary
                isAnswered -> tokens.accentSoftFill
                else -> tokens.surfaceMuted
              },
            border =
              BorderStroke(
                width = if (isCurrent || isAnswered) 1.5.dp else 1.dp,
                color =
                  when {
                    isCurrent -> MaterialTheme.colorScheme.primary
                    isAnswered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else -> tokens.borderSubtle
                  },
              ),
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .widthIn(min = 42.dp)
                .height(42.dp)
                .testTag("quiz_pill_${idx + 1}"),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = strings.format("lesson_quiz_pill", idx + 1),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                  color =
                    when {
                      isCurrent -> MaterialTheme.colorScheme.onPrimary
                      isAnswered -> MaterialTheme.colorScheme.primary
                      else -> tokens.textSecondary
                    },
                  maxLines = 1,
                  softWrap = false,
                )
                if (isAnswered && !isCurrent) {
                  Box(
                    modifier =
                      Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Animated Single-Question Body
    AnimatedContent(
      targetState = safeIdx,
      transitionSpec = {
        val dir = if (targetState >= initialState) 1 else -1
        (slideInHorizontally { it / 5 * dir } + fadeIn()) togetherWith
          (slideOutHorizontally { -it / 5 * dir } + fadeOut())
      },
      label = "quiz_question_pager",
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) { pageIdx ->
      val activeQuestion = questions[pageIdx]
      val picked = selectedQuizAnswers[activeQuestion.id]

      Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
          Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = activeQuestion.prompt,
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
              activeQuestion.options.forEachIndexed { optIdx, optText ->
                val isSelected = picked == optIdx
                val letter = ('A' + optIdx).toString()
                Surface(
                  onClick = { onSelectOption(activeQuestion.id, optIdx) },
                  shape = RoundedCornerShape(10.dp),
                  color = if (isSelected) tokens.accentSoftFill else tokens.surfaceMuted,
                  border =
                    BorderStroke(
                      width = if (isSelected) 1.5.dp else 1.dp,
                      color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.borderSubtle,
                    ),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("quiz_option_${activeQuestion.id}_$optIdx"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .size(26.dp)
                          .clip(CircleShape)
                          .background(if (isSelected) MaterialTheme.colorScheme.primary else tokens.surfaceCard)
                          .border(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else tokens.borderStrong, CircleShape),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = letter,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                      )
                    }
                    Text(
                      text = optText,
                      style = MaterialTheme.typography.bodyMedium,
                      color = tokens.textPrimary,
                      modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                      Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = strings["common_selected"],
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }

            if (picked == null) {
              Text(
                text = strings["lesson_quiz_prompt_save"],
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
              )
            }
          }
        }

        if (pageIdx == questions.lastIndex && unansweredCount > 0) {
          Surface(
            shape = RoundedCornerShape(9.dp),
            color = WarningAmberColor.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = strings.format("lesson_quiz_unanswered_review", unansweredCount),
              style = MaterialTheme.typography.bodySmall,
              color = WarningAmberColor,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
      }
    }

    // Quiz Bottom Navigation (Back / Next / Finish)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { if (safeIdx > 0) onSelectIndex(safeIdx - 1) },
        enabled = safeIdx > 0,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quiz_prev_btn"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(strings["common_back"])
      }

      if (safeIdx < questions.lastIndex) {
        Button(
          onClick = { onSelectIndex(safeIdx + 1) },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("quiz_next_btn"),
        ) {
          Text(if (q.id in selectedQuizAnswers) strings["common_next"] else strings["lesson_quiz_skip_next"])
          Spacer(Modifier.width(6.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(17.dp))
        }
      } else {
        Button(
          onClick = onSubmitQuiz,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("quiz_submit_btn"),
        ) {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings["lesson_quiz_finish"])
        }
      }
    }
  }
}
