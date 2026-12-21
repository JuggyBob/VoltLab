package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.ui.VoltLabMarkdown
import com.example.i18n.LocalStrings
import com.example.model.CustomLabRecord
import com.example.model.StudyFormula
import com.example.ui.components.VoltLabBulletRow
import com.example.ui.components.VoltLabDisplayFormula
import com.example.ui.components.VoltLabFilterChip
import com.example.ui.components.VoltLabMotion
import com.example.ui.components.VoltLabPanelCard
import com.example.ui.components.VoltLabRichMathText
import com.example.ui.components.VoltLabToolbarIconButton
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor

@Composable
fun CustomLabStudyScreen(
  record: CustomLabRecord,
  onMarkStudying: () -> Unit,
  onStartPracticalLab: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val spec = record.spec
  val sections = spec.studySections
  var activeIndex by rememberSaveable(spec.id) { mutableIntStateOf(0) }
  val safeIndex = if (sections.isEmpty()) 0 else activeIndex.coerceIn(0, sections.lastIndex)

  LaunchedEffect(spec.id) {
    onMarkStudying()
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding()
        .navigationBarsPadding(),
  ) {
    // Top Header
    Surface(color = tokens.surfaceCard, modifier = Modifier.fillMaxWidth()) {
      Column {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          VoltLabToolbarIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = strings["common_back"],
            onClick = onNavigateBack,
            buttonSize = 48.dp,
            modifier = Modifier.testTag("custom_lab_study_back_btn"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
              CompactBadge(strings.customLabDifficultyLabel(spec.difficulty), customLabDifficultyColor(spec.difficulty))
              CompactBadge(strings.knowledgeLevelLabel(spec.knowledgeLevel), knowledgeLevelColor(spec.knowledgeLevel))
            }
            Text(
              text = spec.title,
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          TextButton(
            onClick = onStartPracticalLab,
            modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_skip_to_lab_btn"),
          ) {
            Text(strings["custom_lab_skip_to_lab"], maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        if (sections.isNotEmpty()) {
          val studyProgress by animateFloatAsState(
            targetValue = (safeIndex + 1).toFloat() / sections.size.coerceAtLeast(1),
            animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 240),
            label = "custom_lab_study_progress",
          )
          LinearProgressIndicator(
            progress = { studyProgress },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = tokens.surfaceMuted,
          )
        }
        HorizontalDivider(color = tokens.borderSubtle)
      }
    }

    // Body
    Column(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Introductory header card with objectives & key terms
      VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = strings["custom_lab_study_badge"],
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          VoltLabMarkdown(
            markdown = spec.summary.ifBlank { spec.topicPrompt },
            textColor = tokens.textPrimary,
          )
          if (spec.objectives.isNotEmpty()) {
            HorizontalDivider(color = tokens.borderSubtle)
            Text(
              text = strings["custom_lab_objectives_header"],
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textPrimary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              spec.objectives.forEach { obj ->
                VoltLabBulletRow(text = obj)
              }
            }
          }
          if (spec.keyTerms.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              spec.keyTerms.forEach { term ->
                Surface(
                  shape = RoundedCornerShape(7.dp),
                  color = tokens.surfaceMuted,
                  border = BorderStroke(1.dp, tokens.borderSubtle),
                ) {
                  Text(
                    text = term,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }
        }
      }

      if (sections.isEmpty()) {
        VoltLabPanelCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = strings["trouble_expected_header"],
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            VoltLabMarkdown(
              markdown = spec.expectedBehavior,
              textColor = tokens.textPrimary,
            )
          }
        }
      } else {
        // Section stepper chips
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          sections.forEachIndexed { idx, sec ->
            VoltLabFilterChip(
              selected = idx == safeIndex,
              label = "${idx + 1}. ${sec.title}",
              onClick = { activeIndex = idx },
              modifier = Modifier.testTag("custom_lab_study_step_$idx"),
            )
          }
        }

        val studyAnimDur = if (tokens.animationsEnabled) 200 else 0
        AnimatedContent(
          targetState = safeIndex,
          transitionSpec = {
            val forward = targetState >= initialState
            (fadeIn(tween(studyAnimDur)) + slideInHorizontally(tween(studyAnimDur)) { if (forward) it / 14 else -it / 14 }) togetherWith
              (fadeOut(tween((studyAnimDur * 0.75f).toInt())) + slideOutHorizontally(tween((studyAnimDur * 0.75f).toInt())) { if (forward) -it / 16 else it / 16 })
          },
          label = "custom_lab_study_section_anim",
          modifier = Modifier.fillMaxWidth(),
        ) { targetIdx ->
          val current = sections[targetIdx.coerceIn(0, sections.lastIndex)]
          VoltLabPanelCard(
            cornerRadius = 12.dp,
            modifier = Modifier.fillMaxWidth().testTag("custom_lab_study_section_card"),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = strings.format("custom_lab_section_progress", targetIdx + 1, sections.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = current.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.textPrimary,
              )
              if (current.summary.isNotBlank()) {
                VoltLabRichMathText(
                  text = current.summary,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                  mathAccentColor = tokens.textPrimary,
                )
              }
            }

            HorizontalDivider(color = tokens.borderSubtle)

            VoltLabMarkdown(markdown = current.markdownBody)

            if (current.formulas.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                current.formulas.forEach { formula ->
                  StudyFormulaCard(formula = formula)
                }
              }
            }

            if (current.misconceptionNote.isNotBlank()) {
              Surface(
                color = WarningAmberColor.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = WarningAmberColor,
                    modifier = Modifier.size(18.dp).padding(top = 2.dp),
                  )
                  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                      text = strings["custom_lab_misconception_header"],
                      style = MaterialTheme.typography.labelLarge,
                      color = WarningAmberColor,
                    )
                    VoltLabMarkdown(markdown = current.misconceptionNote, textColor = tokens.textPrimary)
                  }
                }
              }
            }

            if (current.measurementLink.isNotBlank()) {
              Surface(
                color = InfoCyanColor.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, InfoCyanColor.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.Top,
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                    contentDescription = null,
                    tint = InfoCyanColor,
                    modifier = Modifier.size(18.dp).padding(top = 2.dp),
                  )
                  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                      text = strings["custom_lab_measurement_header"],
                      style = MaterialTheme.typography.labelLarge,
                      color = InfoCyanColor,
                    )
                    VoltLabMarkdown(markdown = current.measurementLink, textColor = tokens.textPrimary)
                  }
                }
              }
              }
            }
          }
        }
      }
    }

    // Bottom Navigation CTA Bar
    Surface(
      color = tokens.surfaceCard,
      border = BorderStroke(1.dp, tokens.borderSubtle),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (sections.isNotEmpty() && safeIndex > 0) {
          OutlinedButton(
            onClick = { activeIndex = (safeIndex - 1).coerceAtLeast(0) },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("custom_lab_study_prev_btn"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings["custom_lab_btn_prev"])
          }
        }
        if (sections.isNotEmpty() && safeIndex < sections.lastIndex) {
          Button(
            onClick = { activeIndex = (safeIndex + 1).coerceAtMost(sections.lastIndex) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_lab_study_next_btn"),
          ) {
            Text(strings["custom_lab_btn_next_section"])
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
          }
        } else {
          Button(
            onClick = onStartPracticalLab,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("custom_lab_start_bench_btn"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings["custom_lab_start_practical_lab"])
          }
        }
      }
    }
  }
}

@Composable
private fun StudyFormulaCard(formula: StudyFormula) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  Surface(
    color = tokens.canvasBg,
    border = BorderStroke(1.dp, tokens.borderSubtle),
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Rounded.Functions, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Text(
          text = formula.title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      VoltLabDisplayFormula(
        latex = formula.latex,
        color = tokens.textPrimary,
        fontSize = 17.sp,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).padding(vertical = 4.dp),
      )
      if (formula.variablesLegend.isNotBlank()) {
        VoltLabRichMathText(
          text = formula.variablesLegend,
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
          mathAccentColor = tokens.textPrimary,
        )
      }
      if (formula.workedExample.isNotBlank()) {
        HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.7f))
        Text(
          text = strings["custom_lab_worked_example"],
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        VoltLabMarkdown(markdown = formula.workedExample, textColor = tokens.textPrimary)
      }
    }
  }
}
