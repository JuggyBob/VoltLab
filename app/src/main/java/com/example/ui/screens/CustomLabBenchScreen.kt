package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ui.VoltLabMarkdown
import com.example.ui.components.VoltLabRichMathText
import com.example.ai.model.AiSettings
import com.example.ai.model.AiTutorContext
import com.example.ai.ui.VoltLabAiOverlay
import com.example.ai.ui.VoltLabAiViewModel
import com.example.catalog.ComponentCatalog
import com.example.data.CustomLabRepository
import com.example.editor.EditorViewModel
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.lab.CustomLabEvaluationResult
import com.example.model.AnalysisMode
import com.example.model.CustomLabRecord
import com.example.model.CustomLabStatus
import com.example.model.EditorPreferences
import com.example.model.ElectricalOverlayMode
import com.example.model.EngineeringValueHelper
import com.example.model.SimulationStatus
import com.example.model.UnitFormatter
import com.example.model.VisualizationMode
import com.example.ui.components.AcBodePlotSheet
import com.example.ui.components.AnalysisStudioSheet
import com.example.ui.components.ComponentContextMenuDialog
import com.example.ui.components.ComponentInfoSheet
import com.example.ui.components.ComponentPaletteSheet
import com.example.ui.components.MultimeterDiagnosticsSheet
import androidx.compose.material.icons.rounded.Timer
import com.example.data.ReviewRepository
import com.example.exam.ExamResultSummary
import com.example.exam.ExamScoringEngine
import com.example.exam.ExamSessionState
import com.example.ui.components.ExamAbandonConfirmDialog
import com.example.ui.components.ExamHeaderTimerPill
import com.example.ui.components.ExamResultDialog
import com.example.ui.components.ExamSetupDialog
import com.example.ui.components.OscilloscopeSheet
import com.example.ui.components.PropertyInspectorSheet
import com.example.ui.components.QuickValueEditDialog
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabSegmentedControl
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.render.BreadboardCanvas
import com.example.ui.render.CircuitCanvas
import com.example.ui.theme.ActiveCurrentColor
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class CustomLabTab {
  BRIEF,
  BENCH,
}

@Composable
fun CustomLabBenchScreen(
  record: CustomLabRecord,
  viewModel: EditorViewModel,
  aiViewModel: VoltLabAiViewModel,
  aiSettings: AiSettings,
  customLabRepository: CustomLabRepository,
  preferences: EditorPreferences,
  onOpenStudy: () -> Unit,
  onOpenAiSettings: () -> Unit,
  onNavigateBack: () -> Unit,
  reviewRepository: ReviewRepository? = null,
  onOpenQuickDrills: (() -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val view = LocalView.current
  val scope = rememberCoroutineScope()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val spec = record.spec
  val sandboxKey = "custom_lab:${spec.id}"

  var activeTab by rememberSaveable(spec.id) { mutableStateOf(CustomLabTab.BENCH) }
  var hintsRevealed by rememberSaveable(spec.id) { mutableIntStateOf(record.hintsUsed) }
  var selectedOptionId by rememberSaveable(spec.id) { mutableStateOf<String?>(null) }
  var diagnosisChecked by rememberSaveable(spec.id) { mutableStateOf(false) }
  var lastEvalResult by remember(spec.id) { mutableStateOf<CustomLabEvaluationResult?>(null) }
  var verifyPassed by rememberSaveable(spec.id) { mutableStateOf(record.lastVerificationPassed) }
  var verifyMessage by rememberSaveable(spec.id) { mutableStateOf(record.lastVerificationMessage) }
  var isVerifying by remember(spec.id) { mutableStateOf(false) }
  var studiedSolution by rememberSaveable(spec.id) { mutableStateOf(false) }
  var showTutorOverlay by rememberSaveable(spec.id) { mutableStateOf(false) }
  var lastSavedRevision by remember(spec.id) { mutableLongStateOf(-1L) }
  var showExamSetup by rememberSaveable(spec.id) { mutableStateOf(false) }
  var showExamAbandon by rememberSaveable(spec.id) { mutableStateOf(false) }
  var examSession by remember(spec.id) { mutableStateOf(ExamSessionState()) }
  var examResult by remember(spec.id) { mutableStateOf<ExamResultSummary?>(null) }

  LaunchedEffect(examSession.active, examSession.submitted, examSession.abandoned, examSession.timedOut) {
    while (examSession.active && !examSession.submitted && !examSession.abandoned && !examSession.timedOut) {
      delay(1000L)
      examSession = ExamScoringEngine.tick(examSession, 1)
    }
  }

  LaunchedEffect(spec.id) {
    isVerifying = false
    viewModel.loadSandboxAndSimulateIfNeeded(record.currentProject, sandboxKey = sandboxKey)
  }

  // Track initial loaded revision so we only auto-save real student edits
  LaunchedEffect(uiState.isLoaded, uiState.loadedSandboxKey) {
    if (uiState.isLoaded && uiState.loadedSandboxKey == sandboxKey && lastSavedRevision < 0L) {
      lastSavedRevision = uiState.circuitRevision
    }
  }

  LaunchedEffect(uiState.circuitRevision, hintsRevealed, studiedSolution) {
    if (
      !studiedSolution &&
      uiState.isLoaded &&
      uiState.loadedSandboxKey == sandboxKey &&
      lastSavedRevision >= 0L &&
      uiState.circuitRevision > lastSavedRevision
    ) {
      val revToSave = uiState.circuitRevision
      val projToSave = uiState.project
      delay(350)
      customLabRepository.updateWorkbenchProject(
        labId = spec.id,
        currentProject = projToSave,
        hintsUsed = hintsRevealed,
      )
      lastSavedRevision = revToSave
    }
  }

  BackHandler {
    when {
      showTutorOverlay -> showTutorOverlay = false
      activeTab == CustomLabTab.BENCH -> activeTab = CustomLabTab.BRIEF
      else -> {
        viewModel.stopSimulation()
        onNavigateBack()
      }
    }
  }

  fun haptic() {
    if (preferences.hapticFeedbackEnabled) {
      view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
  }

  val isSolved = record.status == CustomLabStatus.SOLVED || (verifyPassed == true && !studiedSolution)

  val tutorContext =
    remember(spec, isSolved) {
      AiTutorContext(
        labId = spec.id,
        labTitle = spec.title,
        topicPrompt = spec.topicPrompt,
        difficulty = spec.difficulty,
        knowledgeLevel = spec.knowledgeLevel,
        symptomSummary = spec.symptomSummary,
        expectedBehavior = spec.expectedBehavior,
        studySummary = spec.studySections.joinToString("; ") { it.title },
        ruleSummaries = spec.verificationRules.map { it.description.ifBlank { it.javaClass.simpleName } },
        hints = spec.hints,
        isSolved = isSolved,
      )
    }

  Box(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .statusBarsPadding()
          .navigationBarsPadding(),
    ) {
      // Top Header Bar
      Surface(color = tokens.surfaceCard, modifier = Modifier.fillMaxWidth()) {
        Column {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            VoltLabToolbarIconButton(
              icon = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = strings["common_back"],
              buttonSize = 48.dp,
              onClick = { viewModel.stopSimulation(); onNavigateBack() },
              modifier = Modifier.testTag("custom_lab_bench_back_btn"),
            )
            Column(Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
              ) {
                Text(
                  text = "${strings.customLabDifficultyLabel(spec.difficulty)} • ${strings.knowledgeLevelLabel(spec.knowledgeLevel)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = customLabDifficultyColor(spec.difficulty),
                  maxLines = 1,
                )
                if (isSolved) {
                  Icon(Icons.Rounded.CheckCircle, contentDescription = strings["trouble_cd_repaired"], tint = SuccessGreenColor, modifier = Modifier.size(14.dp))
                }
              }
              Text(
                text = spec.title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (examSession.active) {
              ExamHeaderTimerPill(
                session = examSession,
                onRequestExit = { showExamAbandon = true },
              )
            } else {
              VoltLabToolbarIconButton(
                icon = Icons.Rounded.Timer,
                contentDescription = strings["exam_start_btn"],
                buttonSize = 44.dp,
                onClick = { showExamSetup = true },
                modifier = Modifier.testTag("custom_lab_start_exam_btn"),
              )
            }
            VoltLabToolbarIconButton(
              icon = Icons.AutoMirrored.Rounded.MenuBook,
              contentDescription = strings["custom_lab_btn_restudy"],
              buttonSize = 44.dp,
              onClick = onOpenStudy,
              modifier = Modifier.testTag("custom_lab_restudy_btn"),
            )
            VoltLabToolbarIconButton(
              icon = Icons.Rounded.RestartAlt,
              contentDescription = strings["trouble_cd_reset"],
              buttonSize = 44.dp,
              onClick = {
                haptic()
                isVerifying = false
                verifyPassed = null
                verifyMessage = null
                lastEvalResult = null
                studiedSolution = false
                lastSavedRevision = -1L
                scope.launch { customLabRepository.resetLabToFaulted(spec.id) }
                viewModel.loadSandboxAndSimulate(spec.faultedProject, sandboxKey = sandboxKey)
              },
              modifier = Modifier.testTag("custom_lab_reset_btn"),
            )
            Button(
              onClick = {
                if (!isVerifying) {
                  haptic()
                  isVerifying = true
                  if (examSession.active) {
                    examSession = ExamScoringEngine.recordAttempt(examSession)
                  }
                  viewModel.verifyCustomLab(spec) { eval, _ ->
                    isVerifying = false
                    lastEvalResult = eval
                    verifyPassed = eval.passed
                    verifyMessage = eval.summary
                    if (examSession.active) {
                      val res = ExamScoringEngine.evaluate(examSession, eval.passed, eval.summary, spec.title)
                      if (eval.passed || examSession.timedOut) {
                        examSession = examSession.copy(active = false, submitted = true)
                        examResult = res
                        if (!res.examPassed && reviewRepository != null) {
                          scope.launch { reviewRepository.addExamWeaknessCard(spec.title, spec.id, eval.summary, strings) }
                        }
                      }
                    } else if (!studiedSolution) {
                      scope.launch {
                        customLabRepository.recordVerificationResult(
                          labId = spec.id,
                          currentProject = uiState.project,
                          passed = eval.passed,
                          message = eval.summary,
                          hintsUsed = hintsRevealed,
                        )
                      }
                    }
                    if (eval.passed) {
                      activeTab = CustomLabTab.BRIEF
                    }
                  }
                }
              },
              enabled = !isVerifying,
              shape = RoundedCornerShape(9.dp),
              contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (verifyPassed == true) SuccessGreenColor else MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.heightIn(min = 42.dp).testTag("custom_lab_verify_btn"),
            ) {
              Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings["trouble_verify_btn"], style = MaterialTheme.typography.labelLarge)
            }
          }

          Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            VoltLabSegmentedControl(
              items = CustomLabTab.entries,
              selected = activeTab,
              labelProvider = { tab ->
                when (tab) {
                  CustomLabTab.BRIEF -> strings["trouble_tab_brief"]
                  CustomLabTab.BENCH -> strings["trouble_tab_lab"]
                }
              },
              tagProvider = { "custom_lab_tab_${it.name.lowercase(Locale.ROOT)}" },
              onSelect = { activeTab = it },
            )
          }
          HorizontalDivider(color = tokens.borderSubtle)
        }
      }

      val animDur = if (tokens.animationsEnabled) 220 else 0
      val expandSpec = tween<androidx.compose.ui.unit.IntSize>(durationMillis = animDur)
      AnimatedContent(
        targetState = activeTab,
        transitionSpec = {
          fadeIn(tween(animDur)) togetherWith fadeOut(tween((animDur * 0.72f).toInt()))
        },
        label = "custom_lab_tab_content",
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) { currentTab ->
        when (currentTab) {
          CustomLabTab.BRIEF -> {
            Column(
              modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).animateContentSize(expandSpec).padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              AnimatedVisibility(
                visible = studiedSolution,
                enter = fadeIn(tween(animDur)) + expandVertically(expandSpec),
                exit = fadeOut(tween((animDur * 0.7f).toInt())) + shrinkVertically(expandSpec),
              ) {
                VoltLabPanelCard(
                  cornerRadius = 12.dp,
                  containerColor = WarningAmberColor.copy(alpha = 0.12f),
                  modifier = Modifier.fillMaxWidth().testTag("custom_lab_study_mode_banner"),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
                    VoltLabRichMathText(
                      text = strings["trouble_study_mode_banner"],
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.textPrimary,
                      mathAccentColor = tokens.textPrimary,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }

              AnimatedVisibility(
                visible = verifyPassed != null && verifyMessage != null,
                enter = fadeIn(tween(animDur)) + expandVertically(expandSpec),
                exit = fadeOut(tween((animDur * 0.7f).toInt())) + shrinkVertically(expandSpec),
              ) {
                if (verifyPassed != null && verifyMessage != null) {
                  val passed = verifyPassed == true
                  VoltLabPanelCard(
                    cornerRadius = 12.dp,
                    containerColor = if (passed) SuccessGreenColor.copy(alpha = 0.12f) else ErrorRedColor.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth().testTag("custom_lab_verify_banner"),
                  ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                          imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                          contentDescription = null,
                          tint = if (passed) SuccessGreenColor else ErrorRedColor,
                          modifier = Modifier.size(22.dp),
                        )
                        Text(
                          text = if (passed) strings["trouble_repair_verified_title"] else strings["trouble_fault_present_title"],
                          style = MaterialTheme.typography.titleMedium,
                          color = if (passed) SuccessGreenColor else ErrorRedColor,
                        )
                      }
                      VoltLabMarkdown(markdown = verifyMessage!!, textColor = tokens.textPrimary)

                      lastEvalResult?.outcomes?.let { outcomes ->
                        HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
                        outcomes.forEachIndexed { idx, outcome ->
                          Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("custom_lab_rule_outcome_$idx"),
                          ) {
                            Icon(
                              imageVector = if (outcome.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                              contentDescription = null,
                              tint = if (outcome.passed) SuccessGreenColor else ErrorRedColor,
                              modifier = Modifier.size(16.dp).padding(top = 2.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                              VoltLabRichMathText(
                                text = outcome.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textPrimary,
                                mathAccentColor = tokens.textPrimary,
                              )
                              VoltLabRichMathText(
                                text = outcome.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                                mathAccentColor = tokens.textPrimary,
                              )
                            }
                          }
                        }
                      }

                      if (passed && spec.explanation.isNotBlank()) {
                        HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
                        VoltLabMarkdown(markdown = spec.explanation, textColor = tokens.textSecondary)
                      }
                    }
                  }
                }
              }

              // Brief Card
              VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                  Modifier.padding(14.dp).animateContentSize(expandSpec),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Icon(Icons.Rounded.Build, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
                      Text(strings["trouble_symptom_header"], style = MaterialTheme.typography.labelLarge, color = WarningAmberColor)
                    }
                    OutlinedButton(
                      onClick = onOpenStudy,
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_brief_restudy_btn"),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(5.dp))
                      Text(strings["custom_lab_btn_restudy"], style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  VoltLabMarkdown(markdown = spec.symptomSummary, textColor = tokens.textPrimary)
                  HorizontalDivider(color = tokens.borderSubtle)
                  Text(strings["trouble_expected_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                  VoltLabMarkdown(markdown = spec.expectedBehavior, textColor = tokens.textSecondary)
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Button(
                      onClick = { activeTab = CustomLabTab.BENCH },
                      shape = RoundedCornerShape(9.dp),
                      contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_open_bench_btn"),
                    ) {
                      Text(strings["trouble_open_lab_btn"], maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Spacer(Modifier.width(6.dp))
                      Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }

              // Diagnosis Quiz Card
              if (spec.diagnosisOptions.isNotEmpty()) {
                VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
                  Column(
                    Modifier.padding(14.dp).animateContentSize(expandSpec),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(strings["trouble_diag_header"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    VoltLabRichMathText(
                      text = strings["trouble_diag_prompt"],
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.textSecondary,
                      mathAccentColor = tokens.textPrimary,
                    )
                    spec.diagnosisOptions.forEach { opt ->
                      val selected = selectedOptionId == opt.id
                      val borderCol =
                        when {
                          diagnosisChecked && selected && opt.isCorrect -> SuccessGreenColor
                          diagnosisChecked && selected && !opt.isCorrect -> ErrorRedColor
                          selected -> MaterialTheme.colorScheme.primary
                          else -> tokens.borderSubtle
                        }
                      Surface(
                        onClick = {
                          selectedOptionId = opt.id
                          diagnosisChecked = false
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) tokens.accentSoftFill else tokens.surfaceMuted,
                        border = BorderStroke(1.dp, borderCol),
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          RadioButton(selected = selected, onClick = { selectedOptionId = opt.id; diagnosisChecked = false })
                          VoltLabRichMathText(
                            text = opt.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textPrimary,
                            mathAccentColor = tokens.textPrimary,
                            modifier = Modifier.weight(1f),
                          )
                        }
                      }
                    }
                    OutlinedButton(
                      onClick = { diagnosisChecked = true },
                      enabled = selectedOptionId != null,
                      shape = RoundedCornerShape(9.dp),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("custom_lab_check_diag_btn"),
                    ) {
                      Text(strings["trouble_check_diag"])
                    }
                    AnimatedVisibility(
                      visible = diagnosisChecked,
                      enter = fadeIn(tween(animDur)) + expandVertically(expandSpec),
                      exit = fadeOut(tween((animDur * 0.7f).toInt())) + shrinkVertically(expandSpec),
                    ) {
                      val chosen = spec.diagnosisOptions.firstOrNull { it.id == selectedOptionId }
                      val ok = chosen?.isCorrect == true
                      VoltLabRichMathText(
                        text = if (ok) strings["trouble_diag_correct"] else strings["trouble_diag_wrong"],
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ok) SuccessGreenColor else ErrorRedColor,
                        mathAccentColor = if (ok) SuccessGreenColor else ErrorRedColor,
                      )
                    }
                  }
                }
              }

              // Hints & Reference Solution
              VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                  Modifier.padding(14.dp).animateContentSize(expandSpec),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(18.dp))
                      Text(strings["trouble_hints_header"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                    }
                    Text("${hintsRevealed}/${spec.hints.size}", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  }

                  spec.hints.forEachIndexed { idx, hint ->
                    AnimatedVisibility(
                      visible = idx < hintsRevealed,
                      enter = fadeIn(tween(animDur)) + expandVertically(expandSpec),
                      exit = fadeOut(tween((animDur * 0.7f).toInt())) + shrinkVertically(expandSpec),
                    ) {
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WarningAmberColor.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Column(
                          modifier = Modifier.padding(10.dp),
                          verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                          Text(
                            text = strings.format("trouble_hint_item", idx + 1),
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningAmberColor,
                          )
                          VoltLabMarkdown(markdown = hint, textColor = tokens.textPrimary)
                        }
                      }
                    }
                  }

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val hintsLockedByExam = examSession.active && examSession.config.lockHints
                    OutlinedButton(
                      onClick = {
                        if (!hintsLockedByExam && hintsRevealed < spec.hints.size) {
                          hintsRevealed++
                          if (examSession.active) examSession = ExamScoringEngine.recordHintUsed(examSession)
                        }
                      },
                      enabled = !hintsLockedByExam && hintsRevealed < spec.hints.size,
                      shape = RoundedCornerShape(9.dp),
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_lab_reveal_hint_btn"),
                    ) {
                      Text(
                        when {
                          hintsLockedByExam -> strings["exam_hints_locked"]
                          hintsRevealed < spec.hints.size -> strings.format("trouble_reveal_hint", hintsRevealed + 1)
                          else -> strings["trouble_all_hints_shown"]
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    OutlinedButton(
                      onClick = {
                        haptic()
                        isVerifying = false
                        verifyPassed = null
                        verifyMessage = null
                        lastEvalResult = null
                        studiedSolution = true
                        viewModel.loadSandboxAndSimulate(spec.repairedProject, sandboxKey = "$sandboxKey:solution")
                        activeTab = CustomLabTab.BENCH
                      },
                      shape = RoundedCornerShape(9.dp),
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_lab_load_solution_btn"),
                    ) {
                      Text(strings["trouble_study_solution"], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                }
              }
            }
          }

          CustomLabTab.BENCH -> {
            Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            if (uiState.visualizationMode == VisualizationMode.BREADBOARD) {
              BreadboardCanvas(
                project = uiState.project,
                simulation = uiState.simulation,
                overlayMode = uiState.overlayMode,
                selectedComponentIds = uiState.selectedComponentIds,
                highlightedIds = uiState.highlightedAnalysisIds,
                onSelectComponent = { id -> viewModel.selectComponents(setOf(id), null) },
                onClearSelection = { viewModel.selectComponents(emptySet(), null) },
                onMoveBreadboardPin = { cid, pid, hole -> haptic(); viewModel.moveBreadboardPin(cid, pid, hole) },
                onAddBreadboardJumper = { f, t, col -> haptic(); viewModel.addBreadboardJumper(f, t, col) },
                onRemoveBreadboardJumper = { jid -> haptic(); viewModel.removeBreadboardJumper(jid) },
                onResetBreadboardLayout = { haptic(); viewModel.resetBreadboardLayout() },
                bottomOverlayInset = if (uiState.selectedComponentIds.isNotEmpty() || uiState.selectedWireId != null) 66.dp else 0.dp,
                overstressSummary = uiState.overstressSummary,
                modifier = Modifier.fillMaxSize().padding(top = 56.dp, bottom = 62.dp),
              )
            } else {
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
                onSelectComponents = { ids, wid -> viewModel.selectComponents(ids, wid) },
                onDoubleTapComponent = { comp -> viewModel.toggleInteractiveComponent(comp) },
                onMoveComponentsLive = { pos, push -> viewModel.moveComponentsLive(pos, push) },
                onCommitComponentMove = { viewModel.commitComponentMove() },
                onCreateWire = { fc, fp, tc, tp -> viewModel.createWire(fc, fp, tc, tp) },
                onTapWireToBranch = { fc, fp, w, pt -> viewModel.branchWireAtPoint(fc, fp, w, pt) },
                onBoxSelectComplete = { ids -> viewModel.selectComponents(ids, null) },
                wireConnectSource = uiState.wireConnectSource,
                highlightedComponentIds = uiState.highlightedAnalysisIds,
                onLongPressComponent = { comp -> viewModel.showLongPressMenu(comp.id) },
                onTapPinForConnect = { worldPin -> viewModel.completeWireConnect(worldPin.componentId, worldPin.pin.id) },
                overlayMode = uiState.overlayMode,
                annotations = uiState.project.annotations,
                netLabels = uiState.project.netLabels,
                autoFitKey = if (uiState.isLoaded) "${uiState.project.id}_${uiState.loadSequence}" else null,
                onAutoFitViewport = { w, h, cell -> viewModel.fitToScreen(w, h, cell) },
                onStartWireBendEdit = { viewModel.startWireBendEdit() },
                onUpdateWireWaypointsLive = { wid, wps -> viewModel.updateWireWaypointsLive(wid, wps) },
                onCommitWireBendEdit = { viewModel.commitWireBendEdit() },
                onRemoveWireCorner = { wid, idx -> haptic(); viewModel.removeWireBendCorner(wid, idx) },
                subcircuits = uiState.project.subcircuitDefinitions,
                overstressSummary = uiState.overstressSummary,
                modifier = Modifier.fillMaxSize(),
              )
            }

            // Overlay selector strip
            Row(
              modifier =
                Modifier
                  .align(Alignment.TopCenter)
                  .padding(horizontal = 10.dp, vertical = 8.dp)
                  .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              ElectricalOverlayMode.entries.forEach { mode ->
                val sel = uiState.overlayMode == mode
                Surface(
                  onClick = { viewModel.setOverlayMode(mode) },
                  shape = RoundedCornerShape(8.dp),
                  color = if (sel) MaterialTheme.colorScheme.primary else tokens.surfaceElevated,
                  border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else tokens.borderSubtle),
                ) {
                  Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(
                      text = strings.overlayLabel(mode),
                      style = MaterialTheme.typography.labelSmall,
                      color = if (sel) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary,
                      maxLines = 1,
                      softWrap = false,
                    )
                  }
                }
              }
            }

            val compMap = remember(uiState.project.components) { uiState.project.components.associateBy { it.id } }

            Column(
              modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              AnimatedVisibility(
                visible = verifyPassed == false && verifyMessage != null,
                enter = fadeIn(tween(animDur)) + expandVertically(expandSpec),
                exit = fadeOut(tween((animDur * 0.7f).toInt())) + shrinkVertically(expandSpec),
              ) {
                if (verifyPassed == false && verifyMessage != null) {
                  Surface(
                    color = tokens.surfaceElevated,
                    border = BorderStroke(1.dp, ErrorRedColor.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().testTag("custom_lab_verify_banner"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorRedColor, modifier = Modifier.size(18.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(strings["trouble_fault_present_title"], style = MaterialTheme.typography.labelMedium, color = ErrorRedColor)
                        VoltLabRichMathText(
                          text = verifyMessage!!,
                          style = MaterialTheme.typography.bodySmall,
                          color = tokens.textPrimary,
                          mathAccentColor = tokens.textPrimary,
                          maxLines = 3,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      VoltLabToolbarIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = strings["common_close"],
                        onClick = { verifyPassed = null; verifyMessage = null },
                        buttonSize = 48.dp,
                        iconSize = 16.dp,
                      )
                    }
                  }
                }
              }

              uiState.wireConnectSource?.let { src ->
                val srcComp = compMap[src.componentId]
                Surface(
                  color = tokens.accentSoftFill,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(Icons.Rounded.Cable, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                      strings.format("trouble_hint_wire_from", srcComp?.label ?: strings["editor_part_fallback"], src.pin.name),
                      style = MaterialTheme.typography.labelMedium,
                      color = tokens.textPrimary,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.cancelWireConnect() }) {
                      Icon(Icons.Rounded.Close, contentDescription = strings["common_cancel"], modifier = Modifier.size(15.dp))
                      Text(strings["common_cancel"])
                    }
                  }
                }
              }

              val benchHasSelection = uiState.selectedComponentIds.size == 1 || uiState.selectedWireId != null
              var cachedBenchSelIds by remember { mutableStateOf<Set<String>>(emptySet()) }
              var cachedBenchWireId by remember { mutableStateOf<String?>(null) }
              if (benchHasSelection) {
                cachedBenchSelIds = uiState.selectedComponentIds
                cachedBenchWireId = uiState.selectedWireId
              }
              val renderSelIds = if (benchHasSelection) uiState.selectedComponentIds else cachedBenchSelIds
              val renderWireId = if (benchHasSelection) uiState.selectedWireId else cachedBenchWireId

              AnimatedVisibility(
                visible = benchHasSelection,
                enter = fadeIn(tween(if (tokens.animationsEnabled) 160 else 0)) + expandVertically(tween(if (tokens.animationsEnabled) 160 else 0)),
                exit = fadeOut(tween(if (tokens.animationsEnabled) 120 else 0)) + shrinkVertically(tween(if (tokens.animationsEnabled) 120 else 0)),
              ) {
                Surface(
                  color = tokens.surfaceElevated,
                  border = BorderStroke(1.dp, tokens.borderStrong),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("custom_lab_selection_hud"),
                ) {
                  if (renderSelIds.size == 1) {
                    val comp = compMap[renderSelIds.first()]
                    val def = comp?.let { ComponentCatalog.find(it.typeId) }
                    val runtime = comp?.let { uiState.simulation.componentStates[it.id] }
                    if (comp != null && def != null) {
                      Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          Text("${comp.label} • ${catalog.componentName(def)}", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                          runtime?.let { rt ->
                            Text(
                              "V=${UnitFormatter.formatSI(rt.voltageDropVolts, "V", 2)} I=${UnitFormatter.formatSI(rt.branchCurrentAmps, "A", 2)}",
                              style = TabularMonoMedium,
                              color = ActiveCurrentColor,
                            )
                          }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                          if (EngineeringValueHelper.primaryParamFor(def) != null) {
                            LabBenchPill(Icons.Rounded.Edit, strings["editor_ctx_value"]) { viewModel.setQuickValueVisible(true) }
                          }
                          LabBenchPill(Icons.Rounded.Tune, strings["trouble_pill_props"]) { viewModel.setInspectorVisible(true) }
                          LabBenchPill(Icons.Rounded.Cable, strings["editor_ctx_connect"]) { viewModel.beginWireConnect(comp.id) }
                          LabBenchPill(Icons.AutoMirrored.Rounded.RotateRight, strings["editor_ctx_rotate"]) { haptic(); viewModel.rotateSelected() }
                          LabBenchPill(Icons.Rounded.Delete, strings["common_delete"], ErrorRedColor) { haptic(); viewModel.deleteSelected() }
                        }
                      }
                    }
                  } else if (renderWireId != null) {
                    val selectedWire = uiState.project.wires.firstOrNull { it.id == renderWireId }
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp).horizontalScroll(rememberScrollState()),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Text(strings["trouble_wire_selected"], style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                      LabBenchPill(Icons.Rounded.Timeline, strings["editor_wire_bend"]) { viewModel.addBendToSelectedWire() }
                      if (selectedWire?.waypoints?.isNotEmpty() == true) {
                        LabBenchPill(Icons.Rounded.RestartAlt, strings["common_reset"]) { viewModel.clearSelectedWireWaypoints() }
                      }
                      LabBenchPill(Icons.Rounded.Delete, strings["editor_cd_delete_wire"], ErrorRedColor) { haptic(); viewModel.deleteSelected() }
                    }
                  }
                }
              }

              // Bottom Bench Toolbar
              Surface(
                color = tokens.surfaceCard,
                border = BorderStroke(1.dp, tokens.borderSubtle),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  VoltLabToolbarIconButton(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = strings["editor_cd_undo"],
                    enabled = uiState.canUndo,
                    onClick = { viewModel.undo() },
                    buttonSize = 42.dp,
                    iconSize = 21.dp,
                  )
                  VoltLabToolbarIconButton(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = strings["editor_cd_redo"],
                    enabled = uiState.canRedo,
                    onClick = { viewModel.redo() },
                    buttonSize = 42.dp,
                    iconSize = 21.dp,
                  )
                  val simStatus = uiState.simulation.status
                  val isRunning = simStatus == SimulationStatus.RUNNING
                  val isPaused = simStatus == SimulationStatus.PAUSED
                  LabBenchPill(
                    icon = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    label =
                      when {
                        isRunning -> strings["editor_btn_pause"]
                        isPaused -> strings["editor_btn_resume"]
                        else -> strings["trouble_run_sim"]
                      },
                    tint = if (isRunning) WarningAmberColor else SuccessGreenColor,
                    pillHeight = 42.dp,
                    iconSize = 19.dp,
                    onClick = { haptic(); viewModel.togglePlayPauseSimulation() },
                  )
                  if (simStatus != SimulationStatus.STOPPED) {
                    VoltLabToolbarIconButton(
                      icon = Icons.Rounded.Stop,
                      contentDescription = strings["editor_cd_stop"],
                      onClick = { haptic(); viewModel.stopSimulation() },
                      tint = ErrorRedColor,
                      buttonSize = 42.dp,
                      iconSize = 21.dp,
                    )
                  }
                  LabBenchPill(
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    label = if (uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP) strings["trouble_pill_bode"] else strings["trouble_pill_scope"],
                    pillHeight = 42.dp,
                    iconSize = 18.dp,
                  ) {
                    if (uiState.project.simulationSettings.analysisMode == AnalysisMode.AC_SWEEP) viewModel.setAcPlotVisible(true)
                    else viewModel.setOscilloscopeVisible(true)
                  }
                  LabBenchPill(
                    icon = Icons.Rounded.ElectricMeter,
                    label = strings["trouble_pill_meters"],
                    pillHeight = 42.dp,
                    iconSize = 18.dp,
                  ) { viewModel.setMultimeterVisible(true) }
                  LabBenchPill(
                    icon = Icons.Rounded.Analytics,
                    label = strings["editor_pill_studio"],
                    pillHeight = 42.dp,
                    iconSize = 18.dp,
                  ) { viewModel.setAnalysisStudioVisible(true) }
                  LabBenchPill(
                    icon = Icons.Rounded.AutoAwesome,
                    label = strings["custom_lab_tutor_btn"],
                    tint = MaterialTheme.colorScheme.primary,
                    pillHeight = 42.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("custom_lab_tutor_btn"),
                  ) { showTutorOverlay = true }
                  Button(
                    onClick = { viewModel.setPaletteVisible(true) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 0.dp),
                    modifier = Modifier.height(42.dp),
                  ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(strings["editor_add_part"], style = MaterialTheme.typography.labelLarge, maxLines = 1)
                  }
                }
              }
            }
          }
        }
      }
      }
    }

    AnimatedVisibility(
      visible = showTutorOverlay,
      enter =
        fadeIn(tween(if (tokens.animationsEnabled) 200 else 0)) +
          slideInVertically(tween(if (tokens.animationsEnabled) 240 else 0)) { it / 6 },
      exit =
        fadeOut(tween(if (tokens.animationsEnabled) 160 else 0)) +
          slideOutVertically(tween(if (tokens.animationsEnabled) 190 else 0)) { it / 6 },
      modifier = Modifier.fillMaxSize(),
    ) {
      VoltLabAiOverlay(
        aiViewModel = aiViewModel,
        aiSettings = aiSettings,
        project = uiState.project,
        simulation = uiState.simulation,
        selectedComponentIds = uiState.selectedComponentIds,
        onClose = { showTutorOverlay = false },
        onOpenAiSettings = onOpenAiSettings,
        onSelectComponentFromAi = { ref ->
          viewModel.selectComponents(setOf(ref.componentId), null)
          showTutorOverlay = false
          activeTab = CustomLabTab.BENCH
        },
        tutorContext = tutorContext,
      )
    }
  }

  // Sheets & Dialogs
  if (uiState.showPaletteSheet) {
    ComponentPaletteSheet(
      visualizationMode = uiState.visualizationMode,
      onSelectComponent = { def -> haptic(); viewModel.addComponentAtCenter(def, preferences) },
      onInspectInfo = { def -> viewModel.showInfoFor(def) },
      onDismiss = { viewModel.setPaletteVisible(false) },
      favoriteIds = preferences.favoriteComponentIds,
      recentIds = preferences.recentComponentIds,
      customComponents = preferences.customComponents,
      onToggleFavorite = { viewModel.toggleFavoritePart(it) },
      onSelectCustomComponent = { custom -> haptic(); viewModel.addCustomComponentAtCenter(custom, preferences) },
    )
  }

  val sheetCompMap = remember(uiState.project.components) { uiState.project.components.associateBy { it.id } }

  if (uiState.showInspectorSheet && uiState.selectedComponentIds.size == 1) {
    val comp = sheetCompMap[uiState.selectedComponentIds.first()]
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
    val comp = sheetCompMap[uiState.selectedComponentIds.first()]
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      QuickValueEditDialog(
        component = comp,
        definition = def,
        onApplyValue = { key, rawVal -> viewModel.updateSingleParam(comp.id, key, rawVal) },
        onOpenFullInspector = { viewModel.setInspectorVisible(true) },
        onDismiss = { viewModel.setQuickValueVisible(false) },
        onApplyParams = { updates -> viewModel.updateComponentParams(comp.id, updates) },
      )
    }
  }

  if (uiState.showOscilloscopeSheet) {
    OscilloscopeSheet(samples = uiState.simulation.oscilloscopeHistory, onDismiss = { viewModel.setOscilloscopeVisible(false) })
  }

  if (showExamSetup) {
    ExamSetupDialog(
      title = spec.title,
      onStartExam = { cfg ->
        showExamSetup = false
        examSession = ExamScoringEngine.startSession("custom_lab", spec.id, spec.title, cfg)
        hintsRevealed = 0
        studiedSolution = false
        verifyPassed = null
        verifyMessage = null
        lastSavedRevision = Long.MAX_VALUE // Do not overwrite regular progress during exam sandbox!
        viewModel.loadSandboxAndSimulate(spec.faultedProject, sandboxKey = "$sandboxKey:exam")
        activeTab = CustomLabTab.BENCH
      },
      onDismiss = { showExamSetup = false },
    )
  }
  if (showExamAbandon) {
    ExamAbandonConfirmDialog(
      onConfirmAbandon = {
        showExamAbandon = false
        examSession = ExamSessionState()
        lastSavedRevision = -1L
        viewModel.loadSandboxAndSimulate(record.currentProject, sandboxKey = sandboxKey)
      },
      onDismiss = { showExamAbandon = false },
    )
  }
  examResult?.let { res ->
    ExamResultDialog(
      result = res,
      onOpenQuickDrill = onOpenQuickDrills,
      onDismiss = { examResult = null },
    )
  }
  if (uiState.showAcPlotSheet) {
    AcBodePlotSheet(points = uiState.simulation.acSweepPoints, onDismiss = { viewModel.setAcPlotVisible(false) })
  }
  if (uiState.showMultimeterSheet) {
    MultimeterDiagnosticsSheet(
      components = uiState.project.components,
      snapshot = uiState.simulation,
      onDismiss = { viewModel.setMultimeterVisible(false) },
      project = uiState.project,
      onRunDcSolve = { viewModel.runSingleDcOpNow() },
    )
  }
  if (uiState.showAnalysisStudioSheet) {
    AnalysisStudioSheet(
      project = uiState.project,
      snapshot = uiState.simulation,
      parameterSweepPoints = uiState.parameterSweepPoints,
      parameterSweepLabel = uiState.parameterSweepLabel,
      theveninResult = uiState.theveninResult,
      onRunDcOp = { viewModel.runSingleDcOpNow() },
      onRunTransient = { dur, dt -> viewModel.runTransientSnapshot(dur, dt) },
      onRunAcSweep = { f1, f2, ppd -> viewModel.runAcSweepCustom(f1, f2, ppd) },
      onRunParamSweep = { cid, pk, sv, ev, st, logS, pn -> viewModel.runParameterSweep(cid, pk, sv, ev, st, logS, pn) },
      onComputeThevenin = { a, b -> viewModel.computeTheveninForNets(a, b) },
      onHighlightComponent = { cid -> viewModel.highlightComponentFromAnalysis(cid) },
      onDismiss = { viewModel.setAnalysisStudioVisible(false) },
      overstressSummary = uiState.overstressSummary,
    )
  }

  uiState.infoComponentDef?.let { def ->
    ComponentInfoSheet(definition = def, onDismiss = { viewModel.showInfoFor(null) })
  }

  uiState.longPressMenuComponentId?.let { menuCompId ->
    val comp = sheetCompMap[menuCompId]
    val def = comp?.let { ComponentCatalog.find(it.typeId) }
    if (comp != null && def != null) {
      ComponentContextMenuDialog(
        component = comp,
        definition = def,
        hasQuickValue = EngineeringValueHelper.primaryParamFor(def) != null,
        onQuickValue = { viewModel.selectComponents(setOf(comp.id), null); viewModel.setQuickValueVisible(true) },
        onProperties = { viewModel.selectComponents(setOf(comp.id), null); viewModel.setInspectorVisible(true) },
        onConnectPin = { pinId -> viewModel.beginWireConnect(comp.id, pinId) },
        onRotate = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.rotateSelected() },
        onMirror = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.mirrorSelected() },
        onDuplicate = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.duplicateSelected() },
        onInfo = { viewModel.showInfoFor(def) },
        onDelete = { haptic(); viewModel.selectComponents(setOf(comp.id), null); viewModel.deleteSelected() },
        onDismiss = { viewModel.showLongPressMenu(null) },
      )
    }
  }
}

@Composable
private fun LabBenchPill(
  icon: ImageVector,
  label: String,
  tint: Color? = null,
  pillHeight: Dp = 38.dp,
  iconSize: Dp = 17.dp,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val fg = tint ?: tokens.textPrimary
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && tokens.animationsEnabled) 0.94f else 1f,
    animationSpec = tween(if (tokens.animationsEnabled) 90 else 0),
    label = "custom_lab_pill_scale",
  )
  Surface(
    onClick = onClick,
    interactionSource = interaction,
    shape = RoundedCornerShape(10.dp),
    color = tokens.surfaceCard,
    border = BorderStroke(1.dp, tokens.borderSubtle),
    modifier = modifier.height(pillHeight).scale(scale),
  ) {
    Row(
      modifier = Modifier.fillMaxHeight().padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
      Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(iconSize))
      Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1, softWrap = false)
    }
  }
}
