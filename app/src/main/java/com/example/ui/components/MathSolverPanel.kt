package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.math.CircuitMathSolver
import com.example.math.MathAnalysisTopic
import com.example.math.MathDerivationStep
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.ui.theme.InfoCyanColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import java.util.Locale

@Composable
fun MathSolverSheet(
  project: CircuitProject,
  snapshot: SimulationSnapshot,
  onHighlightComponents: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      MathSolverPanel(
        project = project,
        snapshot = snapshot,
        onHighlightComponents = { ids ->
          onHighlightComponents(ids)
          onDismiss()
        },
      )
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
fun MathSolverPanel(
  project: CircuitProject,
  snapshot: SimulationSnapshot,
  onHighlightComponents: (Set<String>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  var selectedTopic by rememberSaveable(project.id) { mutableStateOf(MathAnalysisTopic.AUTO_OVERVIEW) }

  val result =
    remember(project, snapshot, selectedTopic) {
      CircuitMathSolver.solve(project, snapshot, selectedTopic)
    }

  Column(
    modifier = modifier.fillMaxWidth().testTag("math_solver_panel"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
      Column {
        Text(s["math_solver_title"], style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
        Text(result.summary, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
      }
    }

    // Topic filter chips
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MathAnalysisTopic.entries.forEach { t ->
        val labelKey =
          when (t) {
            MathAnalysisTopic.AUTO_OVERVIEW -> "math_topic_auto"
            MathAnalysisTopic.OHMS_LAW -> "math_topic_ohms"
            MathAnalysisTopic.SERIES_PARALLEL -> "math_topic_sp"
            MathAnalysisTopic.VOLTAGE_DIVIDER -> "math_topic_divider"
            MathAnalysisTopic.KCL_NODAL -> "math_topic_kcl"
            MathAnalysisTopic.KVL_LOOPS -> "math_topic_kvl"
            MathAnalysisTopic.THEVENIN_NORTON -> "math_topic_thevenin"
            MathAnalysisTopic.RC_RL_FILTERS -> "math_topic_rc_rl"
          }
        VoltLabFilterChip(
          selected = selectedTopic == t,
          label = s[labelKey],
          onClick = { selectedTopic = t },
          modifier = Modifier.testTag("math_topic_${t.name}"),
        )
      }
    }

    // Limitations banner
    if (result.limitations.isNotEmpty()) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = WarningAmberColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, WarningAmberColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          result.limitations.forEach { lim ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
              Icon(Icons.Rounded.Info, contentDescription = null, tint = WarningAmberColor, modifier = Modifier.size(15.dp).padding(top = 2.dp))
              Text(lim, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
            }
          }
        }
      }
    }

    // Steps
    if (result.steps.isEmpty()) {
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Text(
          text = s["math_solver_empty"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
          modifier = Modifier.padding(12.dp),
        )
      }
    } else {
      result.steps.forEach { step ->
        MathDerivationStepCard(
          step = step,
          onHighlight = {
            if (step.relatedComponentIds.isNotEmpty()) {
              onHighlightComponents(step.relatedComponentIds.toSet())
            }
          },
        )
      }
    }

    // Theoretical vs Simulated Comparison Table
    if (result.comparisons.isNotEmpty()) {
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(s["math_comp_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          result.comparisons.forEachIndexed { idx, row ->
            if (idx > 0) HorizontalDivider(color = tokens.borderSubtle)
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable(enabled = row.targetComponentId != null) {
                    row.targetComponentId?.let { onHighlightComponents(setOf(it)) }
                  }
                  .padding(vertical = 3.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.quantityLabel, style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                val errText =
                  row.percentError?.let { pct ->
                    String.format(Locale.US, "%.2f%% err", pct)
                  } ?: "N/A (0 ref)"
                Text(
                  text =
                    "${s["math_theory_short"]}: ${UnitFormatter.formatSI(row.theoreticalValue, row.unit, 3)}  •  " +
                      "${s["math_sim_short"]}: ${UnitFormatter.formatSI(row.simulatedValue, row.unit, 3)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                )
                Text(
                  text = "Δ = ${UnitFormatter.formatSI(row.absoluteDifference, row.unit, 3)} ($errText)",
                  style = TabularMonoMedium,
                  color = if ((row.percentError ?: 0.0) <= 2.0) SuccessGreenColor else InfoCyanColor,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MathDerivationStepCard(
  step: MathDerivationStep,
  onHighlight: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val s = LocalStrings.current
  VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "${step.stepNumber}. ${step.title}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = tokens.textPrimary,
          modifier = Modifier.weight(1f),
        )
        if (step.relatedComponentIds.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = tokens.accentSoftFill,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clickable(onClick = onHighlight)
                .testTag("math_step_highlight_${step.stepNumber}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.Visibility, contentDescription = s["coach_highlight_btn"], tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(4.dp))
              Text(s["coach_highlight_btn"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
          }
        }
      }
      VoltLabRichMathText(
        text = "$$${step.equationLatex}$$",
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.textPrimary,
      )
      Text(step.substitutionText, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = SuccessGreenColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, SuccessGreenColor.copy(alpha = 0.35f)),
      ) {
        Text(
          text = step.resultSummary,
          style = TabularMonoMedium,
          color = SuccessGreenColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}
