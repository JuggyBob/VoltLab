package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.catalog.ComponentCatalog
import com.example.data.CircuitExporter
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.CircuitProject
import com.example.model.ParamType
import com.example.model.ParameterSweepPoint
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.TheveninResult
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.Channel3Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.NegativeRailColor
import com.example.ui.theme.PositiveRailColor
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

private enum class AnalysisStudioTab(val uiKey: String) {
  DC_OP("studio_tab_dc"),
  TRANSIENT("studio_tab_transient"),
  AC_BODE("studio_tab_ac"),
  PARAM_SWEEP("studio_tab_sweep"),
  EQUIVALENT("studio_tab_equiv"),
}

@Composable
fun AnalysisStudioSheet(
  project: CircuitProject,
  snapshot: SimulationSnapshot,
  parameterSweepPoints: List<ParameterSweepPoint>,
  parameterSweepLabel: String,
  theveninResult: TheveninResult?,
  onRunDcOp: () -> Unit,
  onRunTransient: (durationSec: Double, dtSec: Double) -> Unit,
  onRunAcSweep: (startHz: Double, stopHz: Double, ptsPerDec: Int) -> Unit,
  onRunParamSweep: (compId: String, paramKey: String, startV: Double, stopV: Double, steps: Int, logScale: Boolean, probeNetId: Int?) -> Unit,
  onComputeThevenin: (netA: Int, netB: Int) -> Unit,
  onHighlightComponent: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val context = LocalContext.current
  var activeTab by remember { mutableStateOf(AnalysisStudioTab.DC_OP) }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column {
        Text(strings["studio_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
        Text(strings["studio_subtitle"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AnalysisStudioTab.entries.forEach { tab ->
          VoltLabFilterChip(
            selected = activeTab == tab,
            label = strings[tab.uiKey],
            onClick = { activeTab = tab },
            modifier = Modifier.testTag("studio_tab_${tab.name}"),
          )
        }
      }

      when (activeTab) {
        AnalysisStudioTab.DC_OP -> {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(strings["studio_dc_header"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            Button(onClick = onRunDcOp, shape = RoundedCornerShape(8.dp), modifier = Modifier.testTag("studio_run_dc_btn")) {
              Text(strings["studio_dc_btn"], style = MaterialTheme.typography.labelMedium)
            }
          }

          if (snapshot.nodeVoltages.isEmpty()) {
            Text(strings["studio_dc_empty"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          } else {
            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(strings.format("studio_node_voltages", snapshot.nodeVoltages.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                snapshot.nodeVoltages.entries.sortedBy { it.key }.forEachIndexed { idx, (netId, v) ->
                  if (idx > 0) HorizontalDivider(color = tokens.borderSubtle)
                  val lbl =
                    project.netLabels[netId.toString()]?.let { strings.format("studio_net_label_named", it, netId) }
                      ?: if (netId == 0) strings["studio_net_gnd"] else strings.format("studio_net_generic", netId)
                  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(lbl, style = MaterialTheme.typography.bodySmall, color = tokens.textPrimary)
                    Text(UnitFormatter.formatSI(v, "V", 3), style = TabularMonoMedium, color = if (v >= 0) PositiveRailColor else NegativeRailColor)
                  }
                }
              }
            }

            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(strings["studio_comp_op_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                project.components.filter { it.typeId !in setOf("ground", "junction") }.forEachIndexed { idx, comp ->
                  val st = snapshot.componentStates[comp.id]
                  val partTypeName = ComponentCatalog.find(comp.typeId)?.let { catalog.componentName(it) } ?: comp.typeId
                  if (idx > 0) HorizontalDivider(color = tokens.borderSubtle)
                  Column(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .clickable { onHighlightComponent(comp.id); onDismiss() }
                        .padding(vertical = 4.dp),
                  ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text("${comp.label} ($partTypeName)", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                      Text(
                        text = if ((st?.powerWatts ?: 0.0) < -1e-6) strings.format("studio_comp_sup", UnitFormatter.formatSI(abs(st?.powerWatts ?: 0.0), "W", 2)) else UnitFormatter.formatSI(st?.powerWatts ?: 0.0, "W", 2),
                        style = TabularMonoMedium,
                        color = if ((st?.powerWatts ?: 0.0) < -1e-6) SuccessGreenColor else WarningAmberColor,
                      )
                    }
                    val reg = st?.operatingRegion?.takeIf { it.isNotBlank() }?.let { strings.operatingRegionLabel(it) }
                    val metrics =
                      strings.format(
                        "studio_comp_metrics",
                        UnitFormatter.formatSI(st?.voltageDropVolts ?: 0.0, "V", 2),
                        UnitFormatter.formatSI(st?.branchCurrentAmps ?: 0.0, "A", 2),
                      )
                    Text(
                      text = if (reg != null) "$metrics  •  $reg" else metrics,
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                    )
                  }
                }
              }
            }
          }
        }

        AnalysisStudioTab.TRANSIENT -> {
          var durText by remember { mutableStateOf(project.simulationSettings.durationSec.toString()) }
          var dtText by remember { mutableStateOf(project.simulationSettings.timeStepSec.toString()) }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = durText, onValueChange = { durText = it }, label = { Text(strings["studio_trans_dur"]) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = dtText, onValueChange = { dtText = it }, label = { Text(strings["studio_trans_dt"]) }, singleLine = true, modifier = Modifier.weight(1f))
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { onRunTransient(durText.trim().replace(',', '.').toDoubleOrNull() ?: 0.05, dtText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0005) },
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.weight(1f).testTag("studio_run_transient_btn"),
            ) {
              Text(strings["studio_trans_run"])
            }
            if (snapshot.oscilloscopeHistory.isNotEmpty()) {
              OutlinedButton(
                onClick = {
                  val csv = CircuitExporter.exportCsvTransient(snapshot.oscilloscopeHistory)
                  val fileName = "${project.name.replace(" ", "_")}_transient.csv"
                  CircuitExporter.shareTextFile(context, fileName, "text/csv", csv, chooserTitle = strings.format("export_share_title", fileName))
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Text(strings["studio_export_csv"])
              }
            }
          }

          if (snapshot.oscilloscopeHistory.size >= 2) {
            val chKeys = snapshot.oscilloscopeHistory.flatMap { it.channelVoltages.keys }.distinct().take(4)
            val palette = listOf(Channel1Color, Channel2Color, Channel3Color, WarningAmberColor)
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(190.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(InstrumentScreenBg)
                  .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
            ) {
              Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                for (i in 1..4) drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.8f)
                val maxV = chKeys.flatMap { k -> snapshot.oscilloscopeHistory.map { abs(it.channelVoltages[k] ?: 0.0) } }.maxOrNull()?.coerceAtLeast(1.0) ?: 5.0
                chKeys.forEachIndexed { cIdx, ch ->
                  val path = Path()
                  snapshot.oscilloscopeHistory.forEachIndexed { i, s ->
                    val x = (i.toFloat() / (snapshot.oscilloscopeHistory.size - 1)) * w
                    val v = s.channelVoltages[ch] ?: 0.0
                    val y = (h * 0.5f - (v / maxV).toFloat() * (h * 0.42f)).coerceIn(3f, h - 3f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                  }
                  drawPath(path, palette[cIdx % palette.size], style = Stroke(2.4f, cap = StrokeCap.Round))
                }
              }
            }
            Text(strings.format("studio_channels_info", chKeys.joinToString(" • "), snapshot.oscilloscopeHistory.size), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          }
        }

        AnalysisStudioTab.AC_BODE -> {
          var fStartText by remember { mutableStateOf(project.simulationSettings.acStartHz.toString()) }
          var fStopText by remember { mutableStateOf(project.simulationSettings.acStopHz.toString()) }
          var ptsText by remember { mutableStateOf(project.simulationSettings.acPointsPerDecade.toString()) }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = fStartText, onValueChange = { fStartText = it }, label = { Text(strings["studio_ac_start"]) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = fStopText, onValueChange = { fStopText = it }, label = { Text(strings["studio_ac_stop"]) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = ptsText, onValueChange = { ptsText = it }, label = { Text(strings["studio_ac_ppd"]) }, singleLine = true, modifier = Modifier.weight(0.8f))
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { onRunAcSweep(fStartText.trim().replace(',', '.').toDoubleOrNull() ?: 1.0, fStopText.trim().replace(',', '.').toDoubleOrNull() ?: 1e6, ptsText.trim().toIntOrNull() ?: 12) },
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.weight(1f).testTag("studio_run_ac_btn"),
            ) {
              Text(strings["studio_ac_run"])
            }
            if (snapshot.acSweepPoints.isNotEmpty()) {
              OutlinedButton(
                onClick = {
                  val csv = CircuitExporter.exportCsvAcSweep(snapshot.acSweepPoints)
                  val fileName = "${project.name.replace(" ", "_")}_ac_bode.csv"
                  CircuitExporter.shareTextFile(context, fileName, "text/csv", csv, chooserTitle = strings.format("export_share_title", fileName))
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Text(strings["studio_export_csv"])
              }
            }
          }

          if (snapshot.acSweepPoints.isNotEmpty()) {
            val pts = snapshot.acSweepPoints
            val peak = pts.maxByOrNull { it.magnitudeDb }
            val cutoffPt = peak?.let { pk -> pts.firstOrNull { it.frequencyHz >= pk.frequencyHz && it.magnitudeDb <= pk.magnitudeDb - 3.0 } ?: pts.firstOrNull { it.magnitudeDb <= pk.magnitudeDb - 3.0 } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              VoltLabMetricTile(label = strings["studio_ac_peak"], value = "${String.format(strings.language.locale, "%.1f", peak?.magnitudeDb ?: 0.0)} dB", valueColor = Channel1Color, modifier = Modifier.weight(1f))
              VoltLabMetricTile(label = strings["studio_ac_cutoff"], value = cutoffPt?.let { UnitFormatter.formatSI(it.frequencyHz, "Hz", 2) } ?: strings["studio_na"], valueColor = WarningAmberColor, modifier = Modifier.weight(1f))
            }
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(190.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(InstrumentScreenBg)
                  .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
            ) {
              Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val fMin = pts.first().frequencyHz.coerceAtLeast(0.1)
                val fMax = pts.last().frequencyHz.coerceAtLeast(fMin * 2.0)
                val minDb = pts.minOf { it.magnitudeDb }.coerceAtLeast(-60.0)
                val maxDb = pts.maxOf { it.magnitudeDb }.coerceAtLeast(minDb + 6.0)
                val logMin = log10(fMin)
                val logSpan = (log10(fMax) - logMin).coerceAtLeast(1.0)
                val magPath = Path()
                val phPath = Path()
                pts.forEachIndexed { idx, p ->
                  val x = (((log10(p.frequencyHz) - logMin) / logSpan).toFloat() * w).coerceIn(0f, w)
                  val ym = (h - (((p.magnitudeDb - minDb) / (maxDb - minDb)).toFloat() * (h * 0.85f) + h * 0.08f)).coerceIn(2f, h - 2f)
                  val yp = (h * 0.5f - (p.phaseDeg.toFloat() / 180f) * (h * 0.42f)).coerceIn(2f, h - 2f)
                  if (idx == 0) { magPath.moveTo(x, ym); phPath.moveTo(x, yp) } else { magPath.lineTo(x, ym); phPath.lineTo(x, yp) }
                }
                drawPath(magPath, Channel1Color, style = Stroke(2.8f, cap = StrokeCap.Round))
                drawPath(phPath, Channel2Color.copy(alpha = 0.85f), style = Stroke(2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
              }
            }
          }
        }

        AnalysisStudioTab.PARAM_SWEEP -> {
          val sweepable =
            remember(project.components) {
              project.components.mapNotNull { c ->
                val def = ComponentCatalog.find(c.typeId) ?: return@mapNotNull null
                val firstNum = def.params.firstOrNull { it.type == ParamType.DOUBLE } ?: return@mapNotNull null
                Triple(c, def, firstNum)
              }
            }
          var selIdx by remember(sweepable) { mutableIntStateOf(0) }
          val target = sweepable.getOrNull(selIdx)
          var startText by remember(target) { mutableStateOf("100") }
          var stopText by remember(target) { mutableStateOf("10000") }
          var stepsText by remember { mutableStateOf("10") }
          var logScale by remember { mutableStateOf(false) }

          if (sweepable.isEmpty()) {
            Text(strings["studio_sweep_empty"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          } else {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              sweepable.forEachIndexed { i, (c, _, param) ->
                VoltLabFilterChip(selected = i == selIdx, label = "${c.label}.${param.key}", onClick = { selIdx = i })
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(value = startText, onValueChange = { startText = it }, label = { Text(strings["studio_sweep_start"]) }, singleLine = true, modifier = Modifier.weight(1f))
              OutlinedTextField(value = stopText, onValueChange = { stopText = it }, label = { Text(strings["studio_sweep_stop"]) }, singleLine = true, modifier = Modifier.weight(1f))
              OutlinedTextField(value = stepsText, onValueChange = { stepsText = it }, label = { Text(strings["studio_sweep_steps"]) }, singleLine = true, modifier = Modifier.weight(0.7f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              VoltLabFilterChip(selected = !logScale, label = strings["studio_sweep_linear"], onClick = { logScale = false })
              VoltLabFilterChip(selected = logScale, label = strings["studio_sweep_log"], onClick = { logScale = true })
              Spacer(Modifier.weight(1f))
              Button(
                onClick = {
                  target?.let { (c, _, param) ->
                    val probeNet = snapshot.nodeVoltages.keys.filter { it > 0 }.maxOrNull()
                    onRunParamSweep(
                      c.id,
                      param.key,
                      startText.trim().replace(',', '.').toDoubleOrNull() ?: 100.0,
                      stopText.trim().replace(',', '.').toDoubleOrNull() ?: 10000.0,
                      stepsText.trim().toIntOrNull() ?: 10,
                      logScale,
                      probeNet,
                    )
                  }
                },
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("studio_run_sweep_btn"),
              ) {
                Text(strings["studio_sweep_run"])
              }
            }

            if (parameterSweepPoints.isNotEmpty()) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(InstrumentScreenBg)
                    .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
              ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                  val w = size.width
                  val h = size.height
                  val minY = parameterSweepPoints.minOf { it.outputVoltage }
                  val maxY = max(minY + 0.1, parameterSweepPoints.maxOf { it.outputVoltage })
                  val path = Path()
                  parameterSweepPoints.forEachIndexed { i, pt ->
                    val x = (i.toFloat() / (parameterSweepPoints.size - 1).coerceAtLeast(1)) * w
                    val y = (h - (((pt.outputVoltage - minY) / (maxY - minY)).toFloat() * (h * 0.82f) + h * 0.09f)).coerceIn(3f, h - 3f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    drawCircle(Channel1Color, 4f, Offset(x, y))
                  }
                  drawPath(path, Channel1Color, style = Stroke(2.4f, cap = StrokeCap.Round))
                }
              }
              OutlinedButton(
                onClick = {
                  val csv = CircuitExporter.exportCsvParameterSweep(parameterSweepLabel.ifBlank { "param" }, parameterSweepPoints)
                  val fileName = "${project.name.replace(" ", "_")}_param_sweep.csv"
                  CircuitExporter.shareTextFile(context, fileName, "text/csv", csv, chooserTitle = strings.format("export_share_title", fileName))
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Text(strings["studio_sweep_export_csv"])
              }
              VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(strings.format("studio_sweep_table", parameterSweepLabel), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  parameterSweepPoints.take(15).forEach { pt ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text(UnitFormatter.formatSI(pt.paramValue, "", 2), style = TabularMonoMedium, color = tokens.textPrimary)
                      Text("Vout=${UnitFormatter.formatSI(pt.outputVoltage, "V", 2)}  I=${UnitFormatter.formatSI(pt.outputCurrent, "A", 2)}", style = MaterialTheme.typography.labelSmall, color = Channel1Color)
                    }
                  }
                }
              }
            }
          }
        }

        AnalysisStudioTab.EQUIVALENT -> {
          // Analytical R/C/L + Thevenin/Norton Port Extractor
          var seriesListText by remember { mutableStateOf("1000, 2200, 4700") }
          val parsedVals = remember(seriesListText) {
            seriesListText.split(",").mapNotNull { it.trim().toDoubleOrNull() }
          }
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(strings["studio_equiv_calc_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              OutlinedTextField(
                value = seriesListText,
                onValueChange = { seriesListText = it },
                label = { Text(strings["studio_equiv_vals_label"]) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoltLabMetricTile(label = strings["studio_equiv_r_series"], value = UnitFormatter.formatSI(EquivalentCircuitSolver.seriesResistors(parsedVals), "Ω", 2), valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
                VoltLabMetricTile(label = strings["studio_equiv_r_parallel"], value = UnitFormatter.formatSI(EquivalentCircuitSolver.parallelResistors(parsedVals), "Ω", 2), valueColor = Channel1Color, modifier = Modifier.weight(1f))
              }
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoltLabMetricTile(label = strings["studio_equiv_c_series"], value = UnitFormatter.formatSI(EquivalentCircuitSolver.seriesCapacitors(parsedVals), "F", 2), valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
                VoltLabMetricTile(label = strings["studio_equiv_c_parallel"], value = UnitFormatter.formatSI(EquivalentCircuitSolver.parallelCapacitors(parsedVals), "F", 2), valueColor = SuccessGreenColor, modifier = Modifier.weight(1f))
              }
            }
          }

          val nets = remember(snapshot.nodeVoltages) { snapshot.nodeVoltages.keys.sorted() }
          var netA by remember(nets) { mutableIntStateOf(nets.firstOrNull { it > 0 } ?: 1) }
          var netB by remember(nets) { mutableIntStateOf(0) }
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(strings["studio_th_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              if (nets.size < 2) {
                Text(strings["studio_th_empty"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
              } else {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(strings["studio_th_port_pos"], style = MaterialTheme.typography.labelSmall, color = PositiveRailColor)
                  nets.forEach { n -> VoltLabFilterChip(selected = netA == n, label = strings.format("studio_th_net", n), onClick = { netA = n }) }
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(strings["studio_th_port_neg"], style = MaterialTheme.typography.labelSmall, color = ErrorRedColor)
                  nets.forEach { n -> VoltLabFilterChip(selected = netB == n, label = strings.format("studio_th_net", n), onClick = { netB = n }) }
                }
                Button(onClick = { onComputeThevenin(netA, netB) }, shape = RoundedCornerShape(9.dp), modifier = Modifier.testTag("studio_thevenin_btn")) {
                  Text(strings["studio_th_extract"])
                }
                theveninResult?.let { res ->
                  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoltLabMetricTile(label = "V_TH", value = UnitFormatter.formatSI(res.vThVolts, "V", 3), valueColor = PositiveRailColor, modifier = Modifier.weight(1f))
                    VoltLabMetricTile(label = "R_TH", value = if (res.isOpenCircuit) strings["studio_th_open"] else UnitFormatter.formatSI(res.rThOhms, "Ω", 2), valueColor = Channel1Color, modifier = Modifier.weight(1f))
                    VoltLabMetricTile(label = "I_NORTON", value = UnitFormatter.formatSI(res.iNortonAmps, "A", 3), valueColor = SuccessGreenColor, modifier = Modifier.weight(1f))
                  }
                  Text(res.note, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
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
