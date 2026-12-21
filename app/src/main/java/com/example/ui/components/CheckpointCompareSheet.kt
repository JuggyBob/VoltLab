package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CheckpointComparisonEngine
import com.example.data.CheckpointComparisonReport
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.SimulationSnapshotRecord
import com.example.model.UnitFormatter
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.log10

private enum class CompareTab(val uiKey: String) {
  DIFF("cmp_tab_diff"),
  DC("cmp_tab_dc"),
  AC("cmp_tab_ac"),
  TRANSIENT("cmp_tab_transient"),
}

@Composable
fun CheckpointCompareSheet(
  snapA: SimulationSnapshotRecord,
  snapB: SimulationSnapshotRecord,
  currentProject: CircuitProject? = null,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  var activeTab by rememberSaveable { mutableStateOf(CompareTab.DIFF) }
  var report by remember { mutableStateOf<CheckpointComparisonReport?>(null) }

  LaunchedEffect(snapA.id, snapB.id) {
    report =
      withContext(Dispatchers.Default) {
        CheckpointComparisonEngine.compare(
          snapA = snapA,
          snapB = snapB,
          fallbackProjectB = if (snapB.id == "__live__") currentProject else null,
          runAcAndTransient = true,
        )
      }
  }

  val haptic = rememberVoltLabHaptic()
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(strings["cmp_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
      Text(
        text = "A: ${snapA.name}  •  B: ${snapB.name}",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
      )

      VoltLabSegmentedControl(
        items = CompareTab.entries,
        selected = activeTab,
        labelProvider = { strings[it.uiKey] },
        onSelect = {
          haptic.tick()
          activeTab = it
        },
      )

      val r = report
      if (r == null) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else {
        r.statusMessage?.let { msg ->
          Text(msg, style = MaterialTheme.typography.bodySmall, color = WarningAmberColor)
        }

        val verdictColor =
          when {
            r.hasStructuralChanges && !r.hasElectricalDelta -> WarningAmberColor
            r.hasStructuralChanges || r.hasElectricalDelta -> MaterialTheme.colorScheme.primary
            else -> SuccessGreenColor
          }
        val verdictText =
          when {
            !r.hasStructuralChanges && !r.hasElectricalDelta -> strings["cmp_verdict_identical"]
            r.hasStructuralChanges && !r.hasElectricalDelta -> strings["cmp_verdict_struct_only"]
            !r.hasStructuralChanges && r.hasElectricalDelta -> strings["cmp_verdict_elec_only"]
            else -> strings["cmp_verdict_both"]
          }
        VoltLabPanelCard(
          cornerRadius = 10.dp,
          containerColor = verdictColor.copy(alpha = 0.12f),
          modifier = Modifier.fillMaxWidth().testTag("cmp_verdict_card"),
        ) {
          Text(
            text = verdictText,
            style = MaterialTheme.typography.labelLarge,
            color = verdictColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }

        AnimatedContent(
          targetState = activeTab,
          transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
          label = "compare_tab_transition",
        ) { tab ->
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (tab) {
          CompareTab.DIFF -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              VoltLabMetricTile(strings["cmp_added"], "+${r.addedComponents.size}", SuccessGreenColor, Modifier.weight(1f))
              VoltLabMetricTile(strings["cmp_removed"], "-${r.removedComponents.size}", ErrorRedColor, Modifier.weight(1f))
              VoltLabMetricTile(strings["cmp_changed"], "${r.changedComponents.size}", WarningAmberColor, Modifier.weight(1f))
            }
            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(strings.format("cmp_wire_delta", r.wiresAdded, r.wiresRemoved), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                if (r.addedWires.isNotEmpty()) {
                  r.addedWires.take(12).forEach { w ->
                    Text("  + $w", style = TabularMonoMedium, color = SuccessGreenColor)
                  }
                }
                if (r.removedWires.isNotEmpty()) {
                  r.removedWires.take(12).forEach { w ->
                    Text("  − $w", style = TabularMonoMedium, color = ErrorRedColor)
                  }
                }
                if (r.addedComponentDetails.isNotEmpty()) {
                  HorizontalDivider(color = tokens.borderSubtle)
                  Text(strings["cmp_added"], style = MaterialTheme.typography.labelLarge, color = SuccessGreenColor)
                  r.addedComponentDetails.forEach { detail ->
                    Text("  + $detail", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                  }
                }
                if (r.removedComponentDetails.isNotEmpty()) {
                  HorizontalDivider(color = tokens.borderSubtle)
                  Text(strings["cmp_removed"], style = MaterialTheme.typography.labelLarge, color = ErrorRedColor)
                  r.removedComponentDetails.forEach { detail ->
                    Text("  − $detail", style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                  }
                }
                r.changedComponents.forEach { item ->
                  HorizontalDivider(color = tokens.borderSubtle)
                  Text("${item.label} (${item.typeId})", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                  item.paramDiffs.forEach { d ->
                    Text("  ${d.paramKey}: ${d.valueA} → ${d.valueB}", style = TabularMonoMedium, color = WarningAmberColor)
                  }
                }
                if (r.settingsDiffs.isNotEmpty()) {
                  HorizontalDivider(color = tokens.borderSubtle)
                  Text(strings["cmp_settings_diff"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                  r.settingsDiffs.forEach { d ->
                    Text("  ${d.field}: ${d.valueA} → ${d.valueB}", style = TabularMonoMedium, color = tokens.textPrimary)
                  }
                }
                if (!r.hasStructuralChanges) {
                  Text(strings["cmp_no_structural_diff"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                }
              }
            }
          }

          CompareTab.DC -> {
            val pDiff = r.totalPowerB - r.totalPowerA
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              VoltLabMetricTile(strings["cmp_power_a"], UnitFormatter.formatSI(r.totalPowerA, "W", 2), Channel1Color, Modifier.weight(1f))
              VoltLabMetricTile(strings["cmp_power_b"], UnitFormatter.formatSI(r.totalPowerB, "W", 2), Channel2Color, Modifier.weight(1f))
              VoltLabMetricTile(
                strings["cmp_power_delta"],
                "${if (pDiff >= 0) "+" else ""}${UnitFormatter.formatSI(pDiff, "W", 2)}",
                if (pDiff > 0) WarningAmberColor else SuccessGreenColor,
                Modifier.weight(1f),
              )
            }
            if (r.unmatchedNodeCount > 0) {
              Text(
                text = strings.format("cmp_unmatched_nodes_note", r.unmatchedNodeCount),
                style = MaterialTheme.typography.labelSmall,
                color = WarningAmberColor,
              )
            }
            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(strings["cmp_node_voltages"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                r.nodeDiffs.take(24).forEach { nd ->
                  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = nd.label,
                      style = MaterialTheme.typography.bodySmall,
                      color = if (nd.matched) tokens.textPrimary else WarningAmberColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    val va = nd.voltageA
                    val vb = nd.voltageB
                    val txt =
                      if (nd.matched && va != null && vb != null) {
                        val d = nd.delta ?: (vb - va)
                        "${UnitFormatter.formatSI(va, "V", 2)} → ${UnitFormatter.formatSI(vb, "V", 2)} (${if (d >= 0) "+" else ""}${UnitFormatter.formatSI(d, "V", 2)})"
                      } else {
                        val side = if (va != null) "A: ${UnitFormatter.formatSI(va, "V", 2)}" else "B: ${UnitFormatter.formatSI(vb ?: 0.0, "V", 2)}"
                        "$side (${strings["cmp_unmatched_tag"]})"
                      }
                    Text(txt, style = TabularMonoMedium, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
            if (r.componentPowerDiffs.isNotEmpty()) {
              VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(strings["cmp_comp_power"], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                  r.componentPowerDiffs.forEach { cp ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = cp.componentLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Text(
                        "${UnitFormatter.formatSI(cp.powerA, "W", 2)} → ${UnitFormatter.formatSI(cp.powerB, "W", 2)}",
                        style = TabularMonoMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                      )
                    }
                  }
                }
              }
            }
          }

          CompareTab.AC -> {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("● A: ${r.nameA}", style = MaterialTheme.typography.labelSmall, color = Channel1Color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
              Text("● B: ${r.nameB}", style = MaterialTheme.typography.labelSmall, color = Channel2Color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            val pathA = remember { Path() }
            val pathB = remember { Path() }
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(210.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(InstrumentScreenBg)
                  .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
                  .testTag("cmp_ac_canvas"),
            ) {
              Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                for (i in 1..4) {
                  drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.8f)
                  drawLine(InstrumentGraticule, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 0.8f)
                }
                val finiteA = r.acPointsA.filter { it.frequencyHz.isFinite() && it.magnitudeDb.isFinite() }
                val finiteB = r.acPointsB.filter { it.frequencyHz.isFinite() && it.magnitudeDb.isFinite() }
                val combined = finiteA + finiteB
                if (combined.size >= 2) {
                  val minLogF = log10(combined.minOf { it.frequencyHz }.coerceAtLeast(1e-2))
                  val maxLogF = log10(combined.maxOf { it.frequencyHz }.coerceAtLeast(1.0)).coerceAtLeast(minLogF + 0.1)
                  val minDb = (combined.minOf { it.magnitudeDb } - 5.0).coerceAtLeast(-80.0)
                  val maxDb = (combined.maxOf { it.magnitudeDb } + 5.0).coerceAtLeast(minDb + 10.0)
                  fun drawCurve(pts: List<com.example.model.AcFrequencyPoint>, path: Path, color: androidx.compose.ui.graphics.Color) {
                    if (pts.size < 2) return
                    path.reset()
                    pts.forEachIndexed { idx, pt ->
                      val x = (((log10(pt.frequencyHz.coerceAtLeast(1e-2)) - minLogF) / (maxLogF - minLogF)).toFloat() * w).coerceIn(0f, w)
                      val y = (h - (((pt.magnitudeDb - minDb) / (maxDb - minDb)).toFloat() * h * 0.88f) - h * 0.06f).coerceIn(0f, h)
                      if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
                  }
                  drawCurve(finiteA, pathA, Channel1Color)
                  drawCurve(finiteB, pathB, Channel2Color)
                }
              }
              if (r.acPointsA.isEmpty() && r.acPointsB.isEmpty()) {
                Text(strings["cmp_no_ac_data"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, modifier = Modifier.align(Alignment.Center))
              }
            }
          }

          CompareTab.TRANSIENT -> {
            val ch = r.transientChannel
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("● A: ${r.nameA}", style = MaterialTheme.typography.labelSmall, color = Channel1Color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
              Text("● B: ${r.nameB}", style = MaterialTheme.typography.labelSmall, color = Channel2Color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
              if (ch != null) Text("($ch)", style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val pathA = remember { Path() }
            val pathB = remember { Path() }
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(210.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(InstrumentScreenBg)
                  .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
                  .testTag("cmp_transient_canvas"),
            ) {
              Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                for (i in 1..4) {
                  drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.8f)
                  drawLine(InstrumentGraticule, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 0.8f)
                }
                if (ch != null) {
                  val valsA = r.transientA.mapNotNull { it.channelVoltages[ch]?.takeIf { v -> v.isFinite() } }
                  val valsB = r.transientB.mapNotNull { it.channelVoltages[ch]?.takeIf { v -> v.isFinite() } }
                  val all = valsA + valsB
                  if (all.size >= 2) {
                    val minV = all.minOrNull() ?: -1.0
                    val maxV = (all.maxOrNull() ?: 1.0).coerceAtLeast(minV + 0.1)
                    fun drawTr(vals: List<Double>, path: Path, color: androidx.compose.ui.graphics.Color) {
                      if (vals.size < 2) return
                      path.reset()
                      vals.forEachIndexed { idx, v ->
                        val x = ((idx.toFloat() / (vals.size - 1)) * w).coerceIn(0f, w)
                        val y = (h - (((v - minV) / (maxV - minV)).toFloat() * h * 0.86f) - h * 0.07f).coerceIn(0f, h)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                      }
                      drawPath(path, color = color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
                    }
                    drawTr(valsA, pathA, Channel1Color)
                    drawTr(valsB, pathB, Channel2Color)
                  }
                }
              }
              if (ch == null) {
                Text(strings["cmp_no_transient_data"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary, modifier = Modifier.align(Alignment.Center))
              }
            }
          }
        }
        }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}
