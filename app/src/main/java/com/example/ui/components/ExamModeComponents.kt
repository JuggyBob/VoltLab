package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CircuitExporter
import com.example.exam.ExamConfig
import com.example.exam.ExamResultSummary
import com.example.exam.ExamScoringEngine
import com.example.exam.ExamSessionState
import com.example.i18n.LocalStrings
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.launch

@Composable
fun ExamSetupDialog(
  title: String,
  onStartExam: (ExamConfig) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var minutes by rememberSaveable { mutableIntStateOf(10) }
  var lockHints by rememberSaveable { mutableStateOf(true) }

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = strings["exam_setup_title"],
    subtitle = title,
    buttons = {
      TextButton(onClick = onDismiss) { Text(strings["common_cancel"]) }
      Spacer(Modifier.width(6.dp))
      Button(
        onClick = { onStartExam(ExamConfig(durationMinutes = minutes, lockHints = lockHints)) },
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.testTag("exam_start_confirm_btn"),
      ) {
        Icon(Icons.Rounded.Timer, null, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(strings["exam_start_btn"])
      }
    },
  ) {
    Text(strings["exam_setup_desc"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
    Text(strings["exam_duration_label"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
    val haptic = rememberVoltLabHaptic()
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      listOf(5, 10, 15, 30).forEach { m ->
        VoltLabFilterChip(
          selected = minutes == m,
          label = "${m} min",
          onClick = {
            haptic.tick()
            minutes = m
          },
          modifier = Modifier.testTag("exam_dur_${m}"),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(Modifier.weight(1f)) {
        Text(strings["exam_lock_hints_label"], style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
        Text(strings["exam_lock_hints_sub"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
      }
      Switch(checked = lockHints, onCheckedChange = { lockHints = it })
    }
    Text(
      text = strings["exam_honesty_note"],
      style = MaterialTheme.typography.labelSmall,
      color = WarningAmberColor,
    )
  }
}

@Composable
fun ExamHeaderTimerPill(
  session: ExamSessionState,
  onRequestExit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val urgent = session.remainingSec <= 60 || session.timedOut
  val color by animateColorAsState(
    targetValue = if (urgent) ErrorRedColor else WarningAmberColor,
    animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 260),
    label = "exam_timer_color",
  )
  Surface(
    onClick = onRequestExit,
    shape = RoundedCornerShape(999.dp),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
    modifier = modifier.testTag("exam_timer_pill"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (urgent && !session.timedOut) {
        VoltLabPulseDot(color = color, active = true, size = 7.dp)
      } else {
        Icon(Icons.Rounded.Timer, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
      }
      Text(
        text = if (session.timedOut) strings["exam_time_up"] else ExamScoringEngine.formatClock(session.remainingSec),
        style = TabularMonoMedium,
        color = color,
      )
      if (session.config.lockHints) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
      }
      Icon(Icons.Rounded.Close, contentDescription = strings["exam_exit_btn"], tint = color, modifier = Modifier.size(13.dp))
    }
  }
}

@Composable
fun ExamAbandonConfirmDialog(
  onConfirmAbandon: () -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = strings["exam_abandon_title"],
    subtitle = strings["exam_abandon_sub"],
    buttons = {
      TextButton(onClick = onDismiss) { Text(strings["exam_keep_going"]) }
      Spacer(Modifier.width(6.dp))
      Button(
        onClick = onConfirmAbandon,
        colors = ButtonDefaults.buttonColors(containerColor = ErrorRedColor, contentColor = Color.White),
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier.testTag("exam_abandon_confirm_btn"),
      ) { Text(strings["exam_exit_btn"]) }
    },
  ) {}
}

@Composable
fun ExamResultDialog(
  result: ExamResultSummary,
  onOpenQuickDrill: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  VoltLabDialog(
    onDismissRequest = onDismiss,
    title = if (result.examPassed) strings["exam_result_pass"] else strings["exam_result_incomplete"],
    subtitle = result.title,
    buttons = {
      OutlinedButton(
        onClick = {
          scope.launch {
            val md = ExamScoringEngine.formatSummaryMarkdown(result)
            val safe = result.title.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "exam_summary" }
            CircuitExporter.shareTextFileAsync(
              context = context,
              fileName = "${safe}_exam_summary.md",
              mimeType = "text/markdown",
              contentProvider = { md },
              chooserTitle = strings.format("export_share_title", "${safe}_exam_summary.md"),
            )
          }
        },
        shape = RoundedCornerShape(9.dp),
      ) {
        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(strings["exam_export_summary"])
      }
      Spacer(Modifier.weight(1f))
      if (onOpenQuickDrill != null && !result.examPassed) {
        TextButton(
          onClick = {
            onDismiss()
            onOpenQuickDrill()
          },
        ) { Text(strings["drill_practice_now"]) }
      }
      Button(onClick = onDismiss, shape = RoundedCornerShape(9.dp), modifier = Modifier.testTag("exam_result_done_btn")) {
        Text(strings["common_done"])
      }
    },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      VoltLabMetricTile(
        label = strings["exam_metric_score"],
        value = "${result.examScore}/${result.maxScore}",
        valueColor = if (result.examPassed) SuccessGreenColor else ErrorRedColor,
        modifier = Modifier.weight(1f),
      )
      VoltLabMetricTile(
        label = strings["exam_metric_time"],
        value = ExamScoringEngine.formatClock(result.elapsedSec),
        valueColor = if (result.timedOut) ErrorRedColor else tokens.textPrimary,
        modifier = Modifier.weight(1f),
      )
    }

    Surface(
      shape = RoundedCornerShape(10.dp),
      color = (if (result.electricallyPassed) SuccessGreenColor else WarningAmberColor).copy(alpha = 0.12f),
      border = BorderStroke(1.dp, (if (result.electricallyPassed) SuccessGreenColor else WarningAmberColor).copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          if (result.electricallyPassed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = if (result.electricallyPassed) SuccessGreenColor else WarningAmberColor,
        )
        Text(
          text = if (result.electricallyPassed) strings["exam_elec_pass"] else strings["exam_elec_fail"],
          style = MaterialTheme.typography.labelLarge,
          color = tokens.textPrimary,
        )
      }
    }

    HorizontalDivider(color = tokens.borderSubtle)
    Text(
      text = strings.format("exam_breakdown", result.attempts, result.attemptPenalty, result.hintsUsed, result.hintPenalty),
      style = TabularMonoMedium,
      color = tokens.textSecondary,
    )
    Text(result.electricalMessage, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
    Spacer(Modifier.height(4.dp))
  }
}
