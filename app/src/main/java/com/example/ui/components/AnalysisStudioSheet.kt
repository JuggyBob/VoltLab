package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.catalog.ComponentCatalog
import com.example.data.CircuitExporter
import com.example.i18n.LocalLocalizedCatalog
import com.example.i18n.LocalStrings
import com.example.model.AnalysisMode
import com.example.model.CircuitProject
import com.example.model.ParamType
import com.example.model.ParameterSweepPoint
import com.example.model.SimulationSnapshot
import com.example.model.UnitFormatter
import com.example.simulation.CircuitOverstressSummary
import com.example.simulation.ComponentToleranceEngine
import com.example.simulation.EquivalentCircuitSolver
import com.example.simulation.MonteCarloConfig
import com.example.simulation.MonteCarloResult
import com.example.simulation.MonteCarloTarget
import com.example.simulation.OverstressAnalyzer
import com.example.simulation.StressLevel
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
  AC_PHASOR("studio_tab_phasor"),
  MATH_SOLVER("studio_tab_math"),
  PARAM_SWEEP("studio_tab_sweep"),
  MONTE_CARLO("studio_tab_monte_carlo"),
  OVERSTRESS("studio_tab_overstress"),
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
  overstressSummary: CircuitOverstressSummary? = null,
  monteCarloConfig: MonteCarloConfig = MonteCarloConfig(),
  monteCarloResult: MonteCarloResult? = null,
  monteCarloRunning: Boolean = false,
  monteCarloProgress: Pair<Int, Int>? = null,
  onUpdateMonteCarloConfig: ((MonteCarloConfig) -> MonteCarloConfig) -> Unit = {},
  onRunMonteCarlo: () -> Unit = {},
  onCancelMonteCarlo: () -> Unit = {},
  onHighlightComponents: ((Set<String>) -> Unit)? = null,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    AnalysisStudioContent(
      project = project,
      snapshot = snapshot,
      parameterSweepPoints = parameterSweepPoints,
      parameterSweepLabel = parameterSweepLabel,
      theveninResult = theveninResult,
      onRunDcOp = onRunDcOp,
      onRunTransient = onRunTransient,
      onRunAcSweep = onRunAcSweep,
      onRunParamSweep = onRunParamSweep,
      onComputeThevenin = onComputeThevenin,
      onHighlightComponent = { cid ->
        onHighlightComponent(cid)
        onDismiss()
      },
      onHighlightComponents = { ids ->
        onHighlightComponents?.invoke(ids) ?: ids.firstOrNull()?.let(onHighlightComponent)
        onDismiss()
      },
      overstressSummary = overstressSummary,
      monteCarloConfig = monteCarloConfig,
      monteCarloResult = monteCarloResult,
      monteCarloRunning = monteCarloRunning,
      monteCarloProgress = monteCarloProgress,
      onUpdateMonteCarloConfig = onUpdateMonteCarloConfig,
      onRunMonteCarlo = onRunMonteCarlo,
      onCancelMonteCarlo = onCancelMonteCarlo,
    )
  }
}

@Composable
fun AnalysisStudioContent(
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
  overstressSummary: CircuitOverstressSummary? = null,
  monteCarloConfig: MonteCarloConfig = MonteCarloConfig(),
  monteCarloResult: MonteCarloResult? = null,
  monteCarloRunning: Boolean = false,
  monteCarloProgress: Pair<Int, Int>? = null,
  onUpdateMonteCarloConfig: ((MonteCarloConfig) -> MonteCarloConfig) -> Unit = {},
  onRunMonteCarlo: () -> Unit = {},
  onCancelMonteCarlo: () -> Unit = {},
  modifier: Modifier = Modifier,
  onHighlightComponents: ((Set<String>) -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val catalog = LocalLocalizedCatalog.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var activeTab by rememberSaveable { mutableStateOf(AnalysisStudioTab.DC_OP) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180))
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

      AnimatedContent(
        targetState = activeTab,
        transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
        label = "analysis_studio_tab",
      ) { tab ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      when (tab) {
        AnalysisStudioTab.DC_OP -> {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = strings["studio_dc_header"],
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Button(
              onClick = onRunDcOp,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("studio_run_dc_btn"),
            ) {
              Text(strings["studio_dc_btn"], style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = lbl,
                      style = MaterialTheme.typography.bodySmall,
                      color = tokens.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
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
                  val partTypeName = ComponentCatalog.resolve(comp, project.subcircuitDefinitions)?.let { catalog.componentName(it) } ?: comp.typeId
                  if (idx > 0) HorizontalDivider(color = tokens.borderSubtle)
                  Column(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onHighlightComponent(comp.id) }
                        .padding(vertical = 4.dp),
                  ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      Text(
                        text = "${comp.label} ($partTypeName)",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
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
          var durText by remember(project.id, project.simulationSettings) {
            mutableStateOf(project.simulationSettings.durationSec.toString())
          }
          var dtText by remember(project.id, project.simulationSettings) {
            mutableStateOf(project.simulationSettings.timeStepSec.toString())
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = durText, onValueChange = { durText = it }, label = { Text(strings["studio_trans_dur"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = dtText, onValueChange = { dtText = it }, label = { Text(strings["studio_trans_dt"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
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
                  val fileName = CircuitExporter.sanitizeExportFileName("${project.name.replace(" ", "_")}_transient.csv")
                  scope.launch {
                    CircuitExporter.shareTextFileAsync(
                      context = context,
                      fileName = fileName,
                      mimeType = "text/csv",
                      contentProvider = { CircuitExporter.exportCsvTransient(snapshot.oscilloscopeHistory) },
                      chooserTitle = strings.format("export_share_title", fileName),
                    ).onFailure {
                      android.widget.Toast.makeText(context, strings["export_toast_failed"], android.widget.Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Text(strings["studio_export_csv"])
              }
            }
          }

          if (snapshot.oscilloscopeHistory.size >= 2) {
            val transPrepared =
              remember(snapshot.oscilloscopeHistory) {
                val history = snapshot.oscilloscopeHistory
                val chKeys = history.flatMap { it.channelVoltages.keys }.distinct().take(4)
                var minV = Double.POSITIVE_INFINITY
                var maxV = Double.NEGATIVE_INFINITY
                for (s in history) {
                  for (k in chKeys) {
                    val v = s.channelVoltages[k] ?: continue
                    if (v.isFinite()) {
                      if (v < minV) minV = v
                      if (v > maxV) maxV = v
                    }
                  }
                }
                if (!minV.isFinite() || !maxV.isFinite()) {
                  minV = -1.0
                  maxV = 1.0
                }
                val midV = 0.5 * (minV + maxV)
                val halfSpan = (0.5 * (maxV - minV)).coerceAtLeast(1e-4)
                val tMin = history.first().timeSec
                val tMax = history.last().timeSec
                val useTimeAxis = tMax > tMin && (tMax - tMin).isFinite()
                val tSpan = (tMax - tMin).coerceAtLeast(1e-12)
                val normalizedChannels =
                  chKeys.map { ch ->
                    List(history.size) { i ->
                      val s = history[i]
                      val nx = if (useTimeAxis) ((s.timeSec - tMin) / tSpan).toFloat().coerceIn(0f, 1f) else (i.toFloat() / (history.size - 1))
                      val v = s.channelVoltages[ch]?.takeIf { it.isFinite() } ?: midV
                      val nyNorm = ((v - midV) / halfSpan).toFloat().coerceIn(-1.2f, 1.2f)
                      nx to nyNorm
                    }
                  }
                Triple(chKeys, normalizedChannels, history.size)
              }
            val chKeys = transPrepared.first
            val normChannels = transPrepared.second
            val sampleTotal = transPrepared.third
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
                normChannels.forEachIndexed { cIdx, pts ->
                  val path = Path()
                  pts.forEachIndexed { i, (nx, nyNorm) ->
                    val x = nx * w
                    val y = (h * 0.5f - nyNorm * (h * 0.42f)).coerceIn(3f, h - 3f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                  }
                  drawPath(path, palette[cIdx % palette.size], style = Stroke(2.4f, cap = StrokeCap.Round))
                }
              }
            }
            Text(strings.format("studio_channels_info", chKeys.joinToString(" • "), sampleTotal), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          }
        }

        AnalysisStudioTab.AC_BODE -> {
          var fStartText by remember(project.id, project.simulationSettings) {
            mutableStateOf(project.simulationSettings.acStartHz.toString())
          }
          var fStopText by remember(project.id, project.simulationSettings) {
            mutableStateOf(project.simulationSettings.acStopHz.toString())
          }
          var ptsText by remember(project.id, project.simulationSettings) {
            mutableStateOf(project.simulationSettings.acPointsPerDecade.toString())
          }
          BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 370.dp) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = fStartText, onValueChange = { fStartText = it }, label = { Text(strings["studio_ac_start"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = fStopText, onValueChange = { fStopText = it }, label = { Text(strings["studio_ac_stop"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = ptsText, onValueChange = { ptsText = it }, label = { Text(strings["studio_ac_ppd"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
              }
            } else {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = fStartText, onValueChange = { fStartText = it }, label = { Text(strings["studio_ac_start"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = fStopText, onValueChange = { fStopText = it }, label = { Text(strings["studio_ac_stop"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = ptsText, onValueChange = { ptsText = it }, label = { Text(strings["studio_ac_ppd"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(0.85f))
              }
            }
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
                  val fileName = CircuitExporter.sanitizeExportFileName("${project.name.replace(" ", "_")}_ac_bode.csv")
                  scope.launch {
                    CircuitExporter.shareTextFileAsync(
                      context = context,
                      fileName = fileName,
                      mimeType = "text/csv",
                      contentProvider = { CircuitExporter.exportCsvAcSweep(snapshot.acSweepPoints) },
                      chooserTitle = strings.format("export_share_title", fileName),
                    ).onFailure {
                      android.widget.Toast.makeText(context, strings["export_toast_failed"], android.widget.Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Text(strings["studio_export_csv"])
              }
            }
          }

          if (snapshot.acSweepPoints.isNotEmpty()) {
            val acPrepared =
              remember(snapshot.acSweepPoints) {
                val pts = snapshot.acSweepPoints
                val peak = pts.maxByOrNull { it.magnitudeDb }
                val cutoffPt = peak?.let { pk -> pts.firstOrNull { it.frequencyHz >= pk.frequencyHz && it.magnitudeDb <= pk.magnitudeDb - 3.0 } ?: pts.firstOrNull { it.magnitudeDb <= pk.magnitudeDb - 3.0 } }
                val fMin = pts.minOf { it.frequencyHz }.coerceAtLeast(1e-6)
                val fMax = pts.maxOf { it.frequencyHz }.coerceAtLeast(fMin * 2.0)
                val maxDbRaw = peak?.magnitudeDb ?: 0.0
                val minDb = pts.minOf { it.magnitudeDb }.coerceAtMost(maxDbRaw - 6.0)
                val maxDb = maxDbRaw.coerceAtLeast(minDb + 6.0)
                val logMin = log10(fMin)
                val logSpan = (log10(fMax) - logMin).coerceAtLeast(1.0)
                val normPts =
                  pts.map { p ->
                    val nx = ((log10(p.frequencyHz.coerceAtLeast(1e-6)) - logMin) / logSpan).toFloat().coerceIn(0f, 1f)
                    val nm = ((p.magnitudeDb - minDb) / (maxDb - minDb)).toFloat().coerceIn(0f, 1f)
                    val np = (p.phaseDeg.toFloat() / 180f).coerceIn(-1f, 1f)
                    Triple(nx, nm, np)
                  }
                Triple(peak, cutoffPt, normPts)
              }
            val peak = acPrepared.first
            val cutoffPt = acPrepared.second
            val normAcPts = acPrepared.third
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
                val magPath = Path()
                val phPath = Path()
                normAcPts.forEachIndexed { idx, (nx, nm, np) ->
                  val x = nx * w
                  val ym = (h - (nm * (h * 0.85f) + h * 0.08f)).coerceIn(2f, h - 2f)
                  val yp = (h * 0.5f - np * (h * 0.42f)).coerceIn(2f, h - 2f)
                  if (idx == 0) { magPath.moveTo(x, ym); phPath.moveTo(x, yp) } else { magPath.lineTo(x, ym); phPath.lineTo(x, yp) }
                }
                drawPath(magPath, Channel1Color, style = Stroke(2.8f, cap = StrokeCap.Round))
                drawPath(phPath, Channel2Color.copy(alpha = 0.85f), style = Stroke(2.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
              }
            }
            OutlinedButton(
              onClick = { activeTab = AnalysisStudioTab.AC_PHASOR },
              shape = RoundedCornerShape(9.dp),
              modifier = Modifier.fillMaxWidth().testTag("studio_bode_to_phasor_btn"),
            ) {
              Text(strings["bode_open_phasor"])
            }
          }
        }

        AnalysisStudioTab.AC_PHASOR -> {
          AcPhasorPanel(
            project = project,
            acSweepPoints = snapshot.acSweepPoints,
            initialFrequencyHz = snapshot.acSweepPoints.maxByOrNull { it.magnitudeDb }?.frequencyHz,
            onHighlightComponent = onHighlightComponent,
          )
        }

        AnalysisStudioTab.MATH_SOLVER -> {
          MathSolverPanel(
            project = project,
            snapshot = snapshot,
            onHighlightComponents = { ids ->
              onHighlightComponents?.invoke(ids) ?: ids.firstOrNull()?.let(onHighlightComponent)
            },
          )
        }

        AnalysisStudioTab.PARAM_SWEEP -> {
          val sweepable =
            remember(project.components, project.subcircuitDefinitions) {
              project.components.mapNotNull { c ->
                val def = ComponentCatalog.resolve(c, project.subcircuitDefinitions) ?: return@mapNotNull null
                val firstNum = def.params.firstOrNull { it.type == ParamType.DOUBLE } ?: return@mapNotNull null
                Triple(c, def, firstNum)
              }
            }
          var selIdx by remember(sweepable) { mutableIntStateOf(0) }
          val target = sweepable.getOrNull(selIdx)
          val defaultBounds =
            remember(target) {
              if (target == null) {
                100.0 to 10000.0
              } else {
                val (c, _, param) = target
                val curVal = UnitFormatter.getDouble(target.second, c.params, param.key)
                val loBound = param.min ?: (curVal * 0.1)
                val hiBound = param.max ?: (curVal * 10.0)
                val lo =
                  when {
                    curVal > 0.0 -> (curVal * 0.1).coerceIn(loBound, hiBound)
                    curVal < 0.0 -> (curVal * 2.0).coerceIn(loBound, hiBound)
                    else -> loBound.coerceAtMost(0.0)
                  }
                val hi =
                  when {
                    curVal > 0.0 -> (curVal * 5.0).coerceIn(loBound, hiBound)
                    curVal < 0.0 -> (curVal * 0.5).coerceIn(loBound, hiBound)
                    else -> hiBound.coerceAtLeast(10.0)
                  }.let { if (it <= lo) (lo + (hiBound - lo).coerceAtLeast(1.0) * 0.5).coerceAtMost(hiBound) else it }
                lo to hi
              }
            }
          var startText by remember(target) { mutableStateOf(defaultBounds.first.toString()) }
          var stopText by remember(target) { mutableStateOf(defaultBounds.second.toString()) }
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
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              if (maxWidth < 370.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startText, onValueChange = { startText = it }, label = { Text(strings["studio_sweep_start"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = stopText, onValueChange = { stopText = it }, label = { Text(strings["studio_sweep_stop"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                  }
                  OutlinedTextField(value = stepsText, onValueChange = { stepsText = it }, label = { Text(strings["studio_sweep_steps"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
              } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedTextField(value = startText, onValueChange = { startText = it }, label = { Text(strings["studio_sweep_start"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = stopText, onValueChange = { stopText = it }, label = { Text(strings["studio_sweep_stop"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                  OutlinedTextField(value = stepsText, onValueChange = { stepsText = it }, label = { Text(strings["studio_sweep_steps"], maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
              }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              VoltLabFilterChip(selected = !logScale, label = strings["studio_sweep_linear"], onClick = { logScale = false })
              VoltLabFilterChip(selected = logScale, label = strings["studio_sweep_log"], onClick = { logScale = true })
              Spacer(Modifier.weight(1f))
              Button(
                onClick = {
                  target?.let { (c, _, param) ->
                    onRunParamSweep(
                      c.id,
                      param.key,
                      startText.trim().replace(',', '.').toDoubleOrNull() ?: defaultBounds.first,
                      stopText.trim().replace(',', '.').toDoubleOrNull() ?: defaultBounds.second,
                      stepsText.trim().toIntOrNull() ?: 10,
                      logScale,
                      null,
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
                  val fileName = CircuitExporter.sanitizeExportFileName("${project.name.replace(" ", "_")}_param_sweep.csv")
                  val label = parameterSweepLabel.ifBlank { "param" }
                  scope.launch {
                    CircuitExporter.shareTextFileAsync(
                      context = context,
                      fileName = fileName,
                      mimeType = "text/csv",
                      contentProvider = { CircuitExporter.exportCsvParameterSweep(label, parameterSweepPoints) },
                      chooserTitle = strings.format("export_share_title", fileName),
                    ).onFailure {
                      android.widget.Toast.makeText(context, strings["export_toast_failed"], android.widget.Toast.LENGTH_SHORT).show()
                    }
                  }
                },
                shape = RoundedCornerShape(9.dp),
              ) {
                Text(strings["studio_sweep_export_csv"])
              }
              VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(strings.format("studio_sweep_table", parameterSweepLabel), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  parameterSweepPoints.take(15).forEach { pt ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      Text(UnitFormatter.formatSI(pt.paramValue, "", 2), style = TabularMonoMedium, color = tokens.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("Vout=${UnitFormatter.formatSI(pt.outputVoltage, "V", 2)}  I=${UnitFormatter.formatSI(pt.outputCurrent, "A", 2)}", style = MaterialTheme.typography.labelSmall, color = Channel1Color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                }
              }
            }
          }
        }

        AnalysisStudioTab.MONTE_CARLO -> {
          var seedText by remember { mutableStateOf(monteCarloConfig.seed.toString()) }
          val tolerableComps = remember(project.components) {
            project.components.filter { ComponentToleranceEngine.tolerableParamFor(it) != null }
          }
          val nets = remember(snapshot.nodeVoltages) { snapshot.nodeVoltages.keys.filter { it > 0 }.sorted() }
          val targetComps = remember(project.components) {
            project.components.filter { it.typeId !in setOf("ground", "junction", "test_point") }
          }

          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(strings["mc_config_hdr"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(20, 50, 100, 200).forEach { cnt ->
                  VoltLabFilterChip(
                    selected = monteCarloConfig.trialCount == cnt,
                    label = strings.format("mc_trials_fmt", cnt),
                    onClick = { onUpdateMonteCarloConfig { it.copy(trialCount = cnt) } },
                  )
                }
              }
              Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnalysisMode.entries.forEach { mode ->
                  VoltLabFilterChip(
                    selected = monteCarloConfig.analysisMode == mode,
                    label = strings.analysisModeShortLabel(mode),
                    onClick = { onUpdateMonteCarloConfig { it.copy(analysisMode = mode) } },
                  )
                }
              }
              Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonteCarloTarget.entries.forEach { tgt ->
                  val tgtLbl = when (tgt) {
                    MonteCarloTarget.NODE_VOLTAGE -> strings["mc_target_node_v"]
                    MonteCarloTarget.COMPONENT_CURRENT -> strings["mc_target_comp_i"]
                    MonteCarloTarget.COMPONENT_POWER -> strings["mc_target_comp_p"]
                  }
                  VoltLabFilterChip(
                    selected = monteCarloConfig.target == tgt,
                    label = tgtLbl,
                    onClick = { onUpdateMonteCarloConfig { it.copy(target = tgt) } },
                  )
                }
              }
              if (monteCarloConfig.target == MonteCarloTarget.NODE_VOLTAGE && nets.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  VoltLabFilterChip(
                    selected = monteCarloConfig.targetNetId == null,
                    label = strings["mc_auto_net"],
                    onClick = { onUpdateMonteCarloConfig { it.copy(targetNetId = null) } },
                  )
                  nets.forEach { n ->
                    val lbl = project.netLabels[n.toString()] ?: strings.format("studio_net_generic", n)
                    VoltLabFilterChip(
                      selected = monteCarloConfig.targetNetId == n,
                      label = lbl,
                      onClick = { onUpdateMonteCarloConfig { it.copy(targetNetId = n) } },
                    )
                  }
                }
              } else if (monteCarloConfig.target != MonteCarloTarget.NODE_VOLTAGE && targetComps.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  targetComps.forEach { c ->
                    VoltLabFilterChip(
                      selected = monteCarloConfig.targetComponentId == c.id,
                      label = c.label,
                      onClick = { onUpdateMonteCarloConfig { it.copy(targetComponentId = c.id) } },
                    )
                  }
                }
              }
              OutlinedTextField(
                value = seedText,
                onValueChange = { txt ->
                  seedText = txt
                  txt.toLongOrNull()?.let { sd -> onUpdateMonteCarloConfig { it.copy(seed = sd) } }
                },
                label = { Text(strings["mc_seed_label"], maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf<Double?>(null, 1.0, 5.0, 10.0).forEach { pct ->
                  VoltLabFilterChip(
                    selected = monteCarloConfig.globalToleranceOverridePercent == pct,
                    label = if (pct == null) strings["mc_tol_part"] else "±${pct.toInt()}%",
                    onClick = { onUpdateMonteCarloConfig { it.copy(globalToleranceOverridePercent = pct) } },
                  )
                }
              }
              if (tolerableComps.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  VoltLabFilterChip(
                    selected = monteCarloConfig.activeComponentIds.isEmpty(),
                    label = strings["mc_all_parts"],
                    onClick = { onUpdateMonteCarloConfig { it.copy(activeComponentIds = emptySet()) } },
                  )
                  tolerableComps.forEach { c ->
                    val sel = c.id in monteCarloConfig.activeComponentIds
                    VoltLabFilterChip(
                      selected = sel,
                      label = c.label,
                      onClick = {
                        onUpdateMonteCarloConfig { cfg ->
                          val cur = cfg.activeComponentIds
                          val next = if (c.id in cur) cur - c.id else cur + c.id
                          cfg.copy(activeComponentIds = next)
                        }
                      },
                    )
                  }
                }
              }
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = onRunMonteCarlo,
                  enabled = !monteCarloRunning,
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.weight(1f).testTag("studio_run_mc_btn"),
                ) {
                  Text(if (monteCarloRunning) strings["mc_running_btn"] else strings["mc_run_btn"])
                }
                if (monteCarloRunning) {
                  OutlinedButton(
                    onClick = onCancelMonteCarlo,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.testTag("studio_cancel_mc_btn"),
                  ) {
                    Text(strings["common_cancel"])
                  }
                }
              }
              if (monteCarloRunning && monteCarloProgress != null) {
                val frac = (monteCarloProgress.first.toFloat() / monteCarloProgress.second.coerceAtLeast(1)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                Text(strings.format("mc_progress_fmt", monteCarloProgress.first, monteCarloProgress.second), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
              }
            }
          }

          if (monteCarloResult != null) {
            val res = monteCarloResult
            val u = res.unit
            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${res.targetDescription} (${res.succeededTrials}/${res.config.trialCount})", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  VoltLabMetricTile(strings["mc_stat_mean"], UnitFormatter.formatSI(res.meanValue, u, 3), Channel1Color, modifier = Modifier.weight(1f))
                  VoltLabMetricTile(strings["mc_stat_sigma"], UnitFormatter.formatSI(res.stdDevValue, u, 3), WarningAmberColor, modifier = Modifier.weight(1f))
                  VoltLabMetricTile(strings["mc_stat_p50"], UnitFormatter.formatSI(res.p50Value, u, 3), SuccessGreenColor, modifier = Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  VoltLabMetricTile(strings["mc_stat_min"], UnitFormatter.formatSI(res.minValue, u, 3), tokens.textPrimary, modifier = Modifier.weight(1f))
                  VoltLabMetricTile(strings["mc_stat_max"], UnitFormatter.formatSI(res.maxValue, u, 3), tokens.textPrimary, modifier = Modifier.weight(1f))
                  VoltLabMetricTile("P5 / P95", "${UnitFormatter.formatSI(res.p5Value, u, 2)} / ${UnitFormatter.formatSI(res.p95Value, u, 2)}", Channel2Color, modifier = Modifier.weight(1f))
                }
                Text(
                  text = strings.format("mc_worst_case_fmt", UnitFormatter.formatSI(res.worstCaseLow, u, 3), UnitFormatter.formatSI(res.worstCaseHigh, u, 3)),
                  style = TabularMonoMedium,
                  color = WarningAmberColor,
                )
              }
            }

            if (res.histogram.isNotEmpty()) {
              val maxCnt = res.histogram.maxOf { it.count }.coerceAtLeast(1)
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(InstrumentScreenBg)
                    .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
              ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                  val w = size.width
                  val h = size.height
                  val binW = w / res.histogram.size.toFloat()
                  res.histogram.forEachIndexed { i, bin ->
                    val frac = bin.count.toFloat() / maxCnt.toFloat()
                    val barH = frac * (h * 0.82f)
                    drawRect(
                      color = Channel1Color.copy(alpha = 0.78f),
                      topLeft = Offset(i * binW + 2f, h - barH - h * 0.08f),
                      size = Size((binW - 4f).coerceAtLeast(2f), barH),
                    )
                  }
                }
              }
            }

            if (res.envelopePoints.size >= 2) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(InstrumentScreenBg)
                    .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
              ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                  val w = size.width
                  val h = size.height
                  val pts = res.envelopePoints
                  val minY = pts.minOf { it.minY }
                  val maxY = max(minY + 1e-6, pts.maxOf { it.maxY })
                  val minPath = Path()
                  val medPath = Path()
                  val maxPath = Path()
                  pts.forEachIndexed { idx, p ->
                    val x = (idx.toFloat() / (pts.size - 1)) * w
                    fun mapY(v: Double) = (h - (((v - minY) / (maxY - minY)).toFloat() * (h * 0.82f) + h * 0.09f)).coerceIn(2f, h - 2f)
                    if (idx == 0) {
                      minPath.moveTo(x, mapY(p.minY)); medPath.moveTo(x, mapY(p.medianY)); maxPath.moveTo(x, mapY(p.maxY))
                    } else {
                      minPath.lineTo(x, mapY(p.minY)); medPath.lineTo(x, mapY(p.medianY)); maxPath.lineTo(x, mapY(p.maxY))
                    }
                  }
                  drawPath(minPath, Channel2Color.copy(alpha = 0.6f), style = Stroke(1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))))
                  drawPath(maxPath, WarningAmberColor.copy(alpha = 0.6f), style = Stroke(1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))))
                  drawPath(medPath, Channel1Color, style = Stroke(2.8f, cap = StrokeCap.Round))
                }
              }
            }

            if (res.note.isNotBlank()) {
              Text(res.note, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            }
          } else {
            Text(strings["mc_empty_hint"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
        }

        AnalysisStudioTab.OVERSTRESS -> {
          var computedSummary by remember(overstressSummary) { mutableStateOf(overstressSummary) }
          LaunchedEffect(overstressSummary, project, snapshot) {
            computedSummary =
              overstressSummary ?: withContext(Dispatchers.Default) {
                OverstressAnalyzer.analyze(project, snapshot)
              }
          }
          val summary = computedSummary
          if (summary == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              VoltLabMetricTile(strings["stress_exceeding"], "${summary.exceedingCount}", ErrorRedColor, modifier = Modifier.weight(1f))
              VoltLabMetricTile(strings["stress_approaching"], "${summary.approachingCount}", WarningAmberColor, modifier = Modifier.weight(1f))
              VoltLabMetricTile(strings["stress_safe"], "${summary.safeCount}", SuccessGreenColor, modifier = Modifier.weight(1f))
            }
            if (summary.reportsByComponentId.isEmpty()) {
              Text(strings["stress_no_reports"], style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            } else {
              summary.reportsByComponentId.values
                .sortedByDescending { it.maxUtilizationRatio ?: -1.0 }
                .forEach { rep ->
                  val accent = when (rep.overallStatus) {
                    StressLevel.EXCEEDING -> ErrorRedColor
                    StressLevel.APPROACHING -> WarningAmberColor
                    StressLevel.SAFE -> SuccessGreenColor
                    StressLevel.UNKNOWN -> tokens.textSecondary
                  }
                  VoltLabPanelCard(
                    onClick = { onHighlightComponent(rep.componentId) },
                    cornerRadius = 10.dp,
                    containerColor = tokens.surfaceMuted,
                  ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(rep.componentLabel, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                          text = when (rep.overallStatus) {
                            StressLevel.EXCEEDING -> "! ${strings["stress_exceeding"]}"
                            StressLevel.APPROACHING -> "▲ ${strings["stress_approaching"]}"
                            StressLevel.SAFE -> strings["stress_safe"]
                            StressLevel.UNKNOWN -> strings["stress_unknown"]
                          },
                          style = MaterialTheme.typography.labelMedium,
                          color = accent,
                          maxLines = 1,
                        )
                      }
                      rep.checks.forEach { chk ->
                        val lim = chk.ratedLimit?.let { UnitFormatter.formatSI(it, chk.unit, 2) } ?: "—"
                        Text(
                          text = "${chk.dimensionLabel}: ${UnitFormatter.formatSI(chk.measuredValue, chk.unit, 2)} / $lim",
                          style = MaterialTheme.typography.labelSmall,
                          color = tokens.textSecondary,
                        )
                        chk.ratio?.let { r ->
                          val animRatio by animateFloatAsState(
                            targetValue = r.toFloat().coerceIn(0f, 1f),
                            animationSpec = VoltLabMotion.spec(tokens.animationsEnabled, 260),
                            label = "overstress_ratio_${rep.componentId}_${chk.dimensionLabel}",
                          )
                          LinearProgressIndicator(
                            progress = { animRatio },
                            color = accent,
                            modifier = Modifier.fillMaxWidth(),
                          )
                        }
                      }
                    }
                  }
                }
            }
          }
        }

        AnalysisStudioTab.EQUIVALENT -> {
          // Analytical R/C/L + Thevenin/Norton Port Extractor
          var seriesListText by rememberSaveable { mutableStateOf("1000, 2200, 4700") }
          val (parsedVals, invalidTokens) =
            remember(seriesListText) {
              val valid = mutableListOf<Double>()
              val bad = mutableListOf<String>()
              for (tok in seriesListText.split(",")) {
                val trimmed = tok.trim()
                if (trimmed.isEmpty()) continue
                val parsed = UnitFormatter.parseSI(trimmed)?.takeIf { it.isFinite() && it > 0.0 }
                if (parsed != null) valid.add(parsed) else bad.add(trimmed)
              }
              valid to bad
            }
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(strings["studio_equiv_calc_header"], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              OutlinedTextField(
                value = seriesListText,
                onValueChange = { seriesListText = it },
                label = { Text(strings["studio_equiv_vals_label"]) },
                isError = invalidTokens.isNotEmpty(),
                supportingText =
                  if (invalidTokens.isNotEmpty()) {
                    { Text("${strings["photo_err_val_invalid"]}: ${invalidTokens.joinToString(", ")}") }
                  } else null,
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
          val samePortSelected = netA == netB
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
                if (samePortSelected) {
                  Text(strings["dmm_select_distinct"], style = MaterialTheme.typography.labelSmall, color = ErrorRedColor)
                }
                Button(
                  onClick = { onComputeThevenin(netA, netB) },
                  enabled = !samePortSelected,
                  shape = RoundedCornerShape(9.dp),
                  modifier = Modifier.testTag("studio_thevenin_btn"),
                ) {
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
        }
      }

      Spacer(Modifier.height(16.dp))
  }
}
