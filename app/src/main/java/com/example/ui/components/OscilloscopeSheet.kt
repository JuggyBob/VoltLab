package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.AcFrequencyPoint
import com.example.model.OscilloscopeSample
import com.example.model.UnitFormatter
import com.example.simulation.SignalProcessing
import com.example.ui.theme.Channel1Color
import com.example.ui.theme.Channel2Color
import com.example.ui.theme.Channel3Color
import com.example.ui.theme.Channel4Color
import com.example.ui.theme.ErrorRedColor
import com.example.ui.theme.InstrumentGraticule
import com.example.ui.theme.InstrumentGraticuleMajor
import com.example.ui.theme.InstrumentScreenBg
import com.example.ui.theme.SuccessGreenColor
import com.example.ui.theme.TabularMonoLarge
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.VoltLabThemeTokens
import com.example.ui.theme.WarningAmberColor
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

private enum class BenchInstrumentTab(val uiKey: String) {
  SCOPE("scope_tab_scope"),
  LOGIC("scope_tab_logic"),
  SPECTRUM("scope_tab_spectrum"),
  COUNTER("scope_tab_counter"),
}

private enum class TriggerEdge(val uiKey: String) {
  RISING("scope_trig_rising"),
  FALLING("scope_trig_falling"),
}

private enum class TriggerMode(val uiKey: String) {
  AUTO("scope_trig_auto"),
  NORMAL("scope_trig_normal"),
  SINGLE("scope_trig_single"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OscilloscopeSheet(
  samples: List<OscilloscopeSample>,
  onDismiss: () -> Unit,
  initialTabIndex: Int = 0,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  fun displayCh(ch: String): String =
    ch.removePrefix("Net ").toIntOrNull()?.let { strings.format("studio_net_generic", it) } ?: ch

  var activeTab by remember { mutableStateOf(BenchInstrumentTab.entries.getOrElse(initialTabIndex) { BenchInstrumentTab.SCOPE }) }
  var frozen by remember { mutableStateOf(false) }
  var frozenBuffer by remember { mutableStateOf<List<OscilloscopeSample>>(emptyList()) }
  val activeSamples = if (frozen && frozenBuffer.isNotEmpty()) frozenBuffer else samples

  var showCurrents by remember { mutableStateOf(false) }
  var includeAllNets by remember { mutableStateOf(false) }
  var timeZoom by remember { mutableFloatStateOf(1f) }
  var timePanFrac by remember { mutableFloatStateOf(0f) }

  var triggerEdge by remember { mutableStateOf(TriggerEdge.RISING) }
  var triggerMode by remember { mutableStateOf(TriggerMode.AUTO) }
  var triggerLevel by remember { mutableFloatStateOf(0f) }
  var selectedConfigChannel by remember { mutableStateOf<String?>(null) }

  var cursorAFrac by remember { mutableFloatStateOf(0.25f) }
  var cursorBFrac by remember { mutableFloatStateOf(0.75f) }
  var logicThreshold by remember { mutableFloatStateOf(2.2f) }

  val palette = listOf(Channel1Color, Channel2Color, Channel3Color, Channel4Color)
  val enabledChannels = remember { mutableStateMapOf<String, Boolean>() }
  val channelScale = remember { mutableStateMapOf<String, Float>() }
  val channelOffsetDiv = remember { mutableStateMapOf<String, Float>() }

  val channelNames =
    remember(activeSamples, showCurrents, includeAllNets) {
      val set = linkedSetOf<String>()
      activeSamples.forEach { s ->
        if (showCurrents) {
          set.addAll(s.channelCurrents.keys)
        } else {
          set.addAll(s.channelVoltages.keys)
          if (includeAllNets) {
            s.netVoltages.keys.filter { it > 0 }.sorted().forEach { set.add("Net $it") }
          }
        }
      }
      set.toList()
    }

  val trigSource =
    remember(selectedConfigChannel, channelNames) {
      selectedConfigChannel?.takeIf { it in channelNames } ?: channelNames.firstOrNull()
    }

  // Trigger-aligned and zoomed/panned sample window
  val displayedSamples =
    remember(activeSamples, trigSource, triggerEdge, triggerMode, triggerLevel, timeZoom, timePanFrac, showCurrents) {
      if (activeSamples.size < 2) activeSamples
      else {
        var base = activeSamples
        if (trigSource != null && activeSamples.size > 16) {
          val (ts, vs) = SignalProcessing.extractSeries(activeSamples, trigSource, showCurrents)
          var trigIdx = -1
          for (i in 1 until vs.size - 8) {
            val crossed =
              if (triggerEdge == TriggerEdge.RISING) vs[i - 1] < triggerLevel && vs[i] >= triggerLevel
              else vs[i - 1] > triggerLevel && vs[i] <= triggerLevel
            if (crossed) {
              trigIdx = i
              break
            }
          }
          if (trigIdx > 0) {
            base = activeSamples.subList(trigIdx, activeSamples.size)
          } else if (triggerMode == TriggerMode.NORMAL || triggerMode == TriggerMode.SINGLE) {
            base = emptyList()
          }
        }
        if (base.size < 2) base
        else {
          val winCount = (base.size / timeZoom).toInt().coerceIn(8, base.size)
          val maxStart = (base.size - winCount).coerceAtLeast(0)
          val start = (timePanFrac * maxStart).toInt().coerceIn(0, maxStart)
          base.subList(start, (start + winCount).coerceAtMost(base.size))
        }
      }
    }

  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Header + Run/Freeze
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(strings["scope_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
          val spanText =
            if (displayedSamples.size >= 2) {
              val span = displayedSamples.last().timeSec - displayedSamples.first().timeSec
              strings.format("scope_timebase", UnitFormatter.formatSI(span / 10.0, "s/div", 2), displayedSamples.size)
            } else {
              strings["scope_run_hint"]
            }
          Text(spanText, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          VoltLabFilterChip(
            selected = frozen,
            label = if (frozen) strings["scope_frozen"] else strings["scope_hold"],
            leadingColor = if (frozen) WarningAmberColor else SuccessGreenColor,
            onClick = {
              if (!frozen) frozenBuffer = samples
              frozen = !frozen
            },
            modifier = Modifier.testTag("scope_freeze_btn"),
          )
        }
      }

      // Bench Instrument Mode Switcher
      VoltLabSegmentedControl(
        items = BenchInstrumentTab.entries,
        selected = activeTab,
        labelProvider = { strings[it.uiKey] },
        onSelect = { activeTab = it },
      )

      when (activeTab) {
        BenchInstrumentTab.SCOPE -> {
          // Probe Mode + Auto-Scale + Net Filter
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            VoltLabFilterChip(
              selected = !showCurrents,
              label = strings["scope_voltage_v"],
              onClick = { showCurrents = false },
            )
            VoltLabFilterChip(
              selected = showCurrents,
              label = strings["scope_current_a"],
              onClick = { showCurrents = true },
            )
            if (!showCurrents) {
              VoltLabFilterChip(
                selected = includeAllNets,
                label = strings["scope_all_nets"],
                onClick = { includeAllNets = !includeAllNets },
              )
            }
            OutlinedButton(
              onClick = {
                channelNames.forEach { ch ->
                  val (_, vals) = SignalProcessing.extractSeries(displayedSamples, ch, showCurrents)
                  if (vals.isNotEmpty()) {
                    val minV = vals.minOrNull() ?: 0.0
                    val maxV = vals.maxOrNull() ?: 0.0
                    val span = max(maxV - minV, if (showCurrents) 0.01 else 0.5)
                    val perDiv = (span / 5.2).toFloat().coerceIn(if (showCurrents) 0.002f else 0.1f, 25f)
                    val mid = 0.5 * (minV + maxV)
                    channelScale[ch] = perDiv
                    channelOffsetDiv[ch] = (-mid / perDiv).toFloat().coerceIn(-3f, 3f)
                  }
                }
                trigSource?.let { ch ->
                  val (_, vals) = SignalProcessing.extractSeries(activeSamples, ch, showCurrents)
                  if (vals.isNotEmpty()) {
                    triggerLevel = (0.5 * ((vals.minOrNull() ?: 0.0) + (vals.maxOrNull() ?: 0.0))).toFloat()
                  }
                }
              },
              shape = RoundedCornerShape(8.dp),
              contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.testTag("scope_autoscale_btn"),
            ) {
              Text(strings["scope_autoscale"], style = MaterialTheme.typography.labelMedium)
            }
          }

          if (channelNames.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              channelNames.forEachIndexed { idx, ch ->
                val enabled = enabledChannels[ch] ?: true
                val color = palette[idx % palette.size]
                val isSelected = selectedConfigChannel == ch
                val chLabel = displayCh(ch)
                VoltLabFilterChip(
                  selected = enabled,
                  label = if (isSelected) "★ $chLabel" else chLabel,
                  leadingColor = color,
                  onClick = {
                    if (selectedConfigChannel == ch) {
                      enabledChannels[ch] = !enabled
                    } else {
                      enabledChannels[ch] = true
                      selectedConfigChannel = ch
                    }
                  },
                )
              }
            }
          }

          // Phosphor Graticule Scope Display
          val defaultScale = if (showCurrents) 0.05f else 2.5f
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(236.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(InstrumentScreenBg)
                .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                  detectHorizontalDragGestures { change, _ ->
                    val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                    if (abs(frac - cursorAFrac) < abs(frac - cursorBFrac)) cursorAFrac = frac
                    else cursorBFrac = frac
                  }
                },
          ) {
            Canvas(modifier = Modifier.matchParentSize()) {
              val w = size.width
              val h = size.height
              for (i in 1..9) {
                val x = w * i / 10f
                drawLine(
                  color = if (i == 5) InstrumentGraticuleMajor else InstrumentGraticule,
                  start = Offset(x, 0f),
                  end = Offset(x, h),
                  strokeWidth = if (i == 5) 1.5f else 0.8f,
                )
              }
              for (j in 1..7) {
                val y = h * j / 8f
                drawLine(
                  color = if (j == 4) InstrumentGraticuleMajor else InstrumentGraticule,
                  start = Offset(0f, y),
                  end = Offset(w, y),
                  strokeWidth = if (j == 4) 1.5f else 0.8f,
                )
              }

              val trigScale = trigSource?.let { channelScale[it] } ?: defaultScale
              val trigOff = trigSource?.let { channelOffsetDiv[it] } ?: 0f
              val trigY = h * 0.5f - (triggerLevel / trigScale + trigOff) * (h / 8f)
              if (trigY in 0f..h) {
                drawLine(
                  color = WarningAmberColor.copy(alpha = 0.72f),
                  start = Offset(0f, trigY),
                  end = Offset(w, trigY),
                  strokeWidth = 1.4f,
                  pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                )
              }

              if (displayedSamples.size >= 2) {
                channelNames.forEachIndexed { idx, ch ->
                  if (enabledChannels[ch] == false) return@forEachIndexed
                  val color = palette[idx % palette.size]
                  val sc = channelScale[ch] ?: defaultScale
                  val offDiv = channelOffsetDiv[ch] ?: 0f
                  val path = Path()
                  val netId = ch.removePrefix("Net ").toIntOrNull()
                  displayedSamples.forEachIndexed { i, sample ->
                    val x = (i.toFloat() / (displayedSamples.size - 1)) * w
                    val v =
                      when {
                        showCurrents -> sample.channelCurrents[ch] ?: 0.0
                        sample.channelVoltages.containsKey(ch) -> sample.channelVoltages[ch] ?: 0.0
                        netId != null -> sample.netVoltages[netId] ?: 0.0
                        else -> 0.0
                      }
                    val y = (h * 0.5f - ((v.toFloat() / sc) + offDiv) * (h / 8f)).coerceIn(2f, h - 2f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                  }
                  drawPath(path, color = color, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                }
              }

              val cx1 = cursorAFrac * w
              val cx2 = cursorBFrac * w
              drawLine(Color(0xFFE6EDF3).copy(alpha = 0.75f), Offset(cx1, 0f), Offset(cx1, h), strokeWidth = 1.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
              drawLine(Channel4Color.copy(alpha = 0.85f), Offset(cx2, 0f), Offset(cx2, h), strokeWidth = 1.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
            }

            if (displayedSamples.size < 2) {
              Text(
                text = if (activeSamples.size >= 2) strings.format("scope_waiting_trig", strings[triggerEdge.uiKey]) else strings["scope_awaiting"],
                color = Color(0xFF8B949E),
                style = TabularMonoMedium,
                modifier = Modifier.align(Alignment.Center),
              )
            }
          }

          // Per-channel Vertical Controls + Timebase Zoom/Pan + Trigger
          val cfgCh = trigSource
          VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (cfgCh != null) {
                val sc = channelScale[cfgCh] ?: defaultScale
                val off = channelOffsetDiv[cfgCh] ?: 0f
                Text(strings.format("scope_vertical", displayCh(cfgCh)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  Column(Modifier.weight(1f)) {
                    Text(strings.format("scope_scale", UnitFormatter.formatSI(sc.toDouble(), if (showCurrents) "A/div" else "V/div", 2)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                    Slider(
                      value = sc,
                      onValueChange = { channelScale[cfgCh] = it },
                      valueRange = if (showCurrents) 0.002f..1f else 0.1f..20f,
                    )
                  }
                  Column(Modifier.weight(1f)) {
                    Text(strings.format("scope_offset", String.format(strings.language.locale, "%.1f", off)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                    Slider(
                      value = off,
                      onValueChange = { channelOffsetDiv[cfgCh] = it },
                      valueRange = -3.5f..3.5f,
                    )
                  }
                }
              }

              HorizontalDivider(color = tokens.borderSubtle)
              Text(strings["scope_timebase_trig"], style = MaterialTheme.typography.labelSmall, color = WarningAmberColor)
              Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                  Text(strings.format("scope_time_zoom", String.format(strings.language.locale, "%.1f", timeZoom)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  Slider(value = timeZoom, onValueChange = { timeZoom = it }, valueRange = 1f..8f)
                }
                Column(Modifier.weight(1f)) {
                  Text(strings["scope_pan_window"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  Slider(value = timePanFrac, onValueChange = { timePanFrac = it }, valueRange = 0f..1f)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TriggerEdge.entries.forEach { e ->
                  VoltLabFilterChip(selected = triggerEdge == e, label = strings.format("scope_edge_label", strings[e.uiKey]), onClick = { triggerEdge = e })
                }
                TriggerMode.entries.forEach { m ->
                  VoltLabFilterChip(selected = triggerMode == m, label = strings[m.uiKey], onClick = { triggerMode = m })
                }
              }
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings["scope_trig_level"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                Text(UnitFormatter.formatSI(triggerLevel.toDouble(), if (showCurrents) "A" else "V", 2), style = MaterialTheme.typography.labelMedium, color = WarningAmberColor)
              }
              Slider(value = triggerLevel, onValueChange = { triggerLevel = it }, valueRange = -15f..15f)
            }
          }

          // Cursors & Full Automatic Measurements
          if (displayedSamples.size >= 2 && channelNames.isNotEmpty()) {
            val iA = (cursorAFrac * (displayedSamples.size - 1)).toInt().coerceIn(0, displayedSamples.lastIndex)
            val iB = (cursorBFrac * (displayedSamples.size - 1)).toInt().coerceIn(0, displayedSamples.lastIndex)
            val dt = abs(displayedSamples[iB].timeSec - displayedSamples[iA].timeSec)
            val fCursor = if (dt > 1e-9) 1.0 / dt else 0.0
            val primaryCh = cfgCh ?: channelNames.first()
            val vA = extractSingleSample(displayedSamples[iA], primaryCh, showCurrents)
            val vB = extractSingleSample(displayedSamples[iB], primaryCh, showCurrents)
            val dv = vB - vA
            val unit = if (showCurrents) "A" else "V"

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              VoltLabMetricTile(label = strings["scope_cursor_dt"], value = UnitFormatter.formatSI(dt, "s", 2), valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
              VoltLabMetricTile(label = strings["scope_cursor_freq"], value = UnitFormatter.formatSI(fCursor, "Hz", 2), valueColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
              VoltLabMetricTile(label = strings.format("scope_cursor_dv", unit), value = UnitFormatter.formatSI(dv, unit, 2), valueColor = Channel4Color, modifier = Modifier.weight(1f))
            }

            VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings["scope_auto_meas"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                channelNames.forEachIndexed { idx, ch ->
                  if (enabledChannels[ch] == false) return@forEachIndexed
                  val (ts, vs) = SignalProcessing.extractSeries(displayedSamples, ch, showCurrents)
                  val m = SignalProcessing.measureWaveform(ts, vs)
                  val chColor = palette[idx % palette.size]
                  if (idx > 0) HorizontalDivider(color = tokens.borderSubtle)
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text(displayCh(ch), style = MaterialTheme.typography.labelLarge, color = chColor)
                      Text(
                        text = if (m.frequencyHz > 0.0) "${UnitFormatter.formatSI(m.frequencyHz, "Hz", 2)} (${UnitFormatter.formatSI(m.periodSec, "s", 2)})" else strings["scope_no_cycle"],
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary,
                      )
                    }
                    Text(
                      text = strings.format(
                        "scope_meas_line1",
                        UnitFormatter.formatSI(m.max, unit, 2),
                        UnitFormatter.formatSI(m.min, unit, 2),
                        UnitFormatter.formatSI(m.peakToPeak, unit, 2),
                        UnitFormatter.formatSI(m.average, unit, 2),
                        UnitFormatter.formatSI(m.rms, unit, 2),
                      ),
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.textSecondary,
                    )
                    if (m.frequencyHz > 0.0) {
                      Text(
                        text = strings.format(
                          "scope_meas_line2",
                          String.format(strings.language.locale, "%.1f", m.dutyCyclePercent),
                          UnitFormatter.formatSI(m.riseTimeSec, "s", 2),
                          UnitFormatter.formatSI(m.fallTimeSec, "s", 2),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        BenchInstrumentTab.LOGIC -> {
          LogicAnalyzerPanel(
            samples = activeSamples,
            channelNames = channelNames,
            threshold = logicThreshold,
            onThresholdChange = { logicThreshold = it },
          )
        }

        BenchInstrumentTab.SPECTRUM -> {
          SpectrumAnalyzerPanel(
            samples = activeSamples,
            channelNames = channelNames,
            selectedChannel = trigSource,
            onSelectChannel = { selectedConfigChannel = it },
          )
        }

        BenchInstrumentTab.COUNTER -> {
          FrequencyCounterPanel(
            samples = activeSamples,
            channelNames = channelNames,
            selectedChannel = trigSource,
            onSelectChannel = { selectedConfigChannel = it },
          )
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun LogicAnalyzerPanel(
  samples: List<OscilloscopeSample>,
  channelNames: List<String>,
  threshold: Float,
  onThresholdChange: (Float) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val palette = listOf(Channel1Color, Channel2Color, Channel3Color, Channel4Color)
  var cursorFrac by remember { mutableFloatStateOf(0.5f) }
  val lanes = remember(channelNames, samples) {
    if (channelNames.isNotEmpty()) channelNames.take(4)
    else samples.firstOrNull()?.netVoltages?.keys?.filter { it > 0 }?.sorted()?.take(4)?.map { "Net $it" } ?: emptyList()
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text(strings["logic_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
      Text(strings.format("logic_vth", String.format(strings.language.locale, "%.2f", threshold)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    Slider(value = threshold, onValueChange = onThresholdChange, valueRange = 0.8f..4.0f)

    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(210.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(InstrumentScreenBg)
          .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
          .pointerInput(Unit) {
            detectHorizontalDragGestures { change, _ ->
              cursorFrac = (change.position.x / size.width).coerceIn(0f, 1f)
            }
          },
    ) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        val count = max(1, lanes.size)
        val laneH = h / count
        for (i in 1..9) {
          drawLine(InstrumentGraticule, Offset(w * i / 10f, 0f), Offset(w * i / 10f, h), 0.8f)
        }
        if (samples.size >= 2) {
          lanes.forEachIndexed { laneIdx, ch ->
            val color = palette[laneIdx % palette.size]
            val yHigh = laneIdx * laneH + laneH * 0.22f
            val yLow = laneIdx * laneH + laneH * 0.78f
            val path = Path()
            var prevHigh = false
            samples.forEachIndexed { sIdx, sample ->
              val v = extractSingleSample(sample, ch, false)
              val high = v >= threshold
              val x = (sIdx.toFloat() / (samples.size - 1)) * w
              val y = if (high) yHigh else yLow
              if (sIdx == 0) {
                path.moveTo(x, y)
              } else {
                if (high != prevHigh) path.lineTo(x, if (prevHigh) yLow else yHigh)
                path.lineTo(x, y)
              }
              prevHigh = high
            }
            drawPath(path, color = color, style = Stroke(width = 2.5f))
            drawLine(InstrumentGraticuleMajor, Offset(0f, (laneIdx + 1) * laneH), Offset(w, (laneIdx + 1) * laneH), 1f)
          }
        }
        val cx = cursorFrac * w
        drawLine(WarningAmberColor, Offset(cx, 0f), Offset(cx, h), strokeWidth = 1.6f)
      }
      if (samples.size < 2) {
        Text(strings["logic_empty"], color = Color(0xFF8B949E), style = TabularMonoMedium, modifier = Modifier.align(Alignment.Center))
      }
    }

    if (samples.size >= 2 && lanes.isNotEmpty()) {
      val idx = (cursorFrac * (samples.size - 1)).toInt().coerceIn(0, samples.lastIndex)
      val tCur = samples[idx].timeSec
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(strings.format("logic_state_at", UnitFormatter.formatSI(tCur, "s", 3)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          lanes.forEachIndexed { i, ch ->
            val v = extractSingleSample(samples[idx], ch, false)
            val isHigh = v >= threshold
            val chLabel = ch.removePrefix("Net ").toIntOrNull()?.let { strings.format("studio_net_generic", it) } ?: ch
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(chLabel, style = MaterialTheme.typography.labelLarge, color = palette[i % palette.size])
              Text(
                text = "${if (isHigh) strings["logic_high"] else strings["logic_low"]} • ${UnitFormatter.formatSI(v, "V", 2)}",
                style = TabularMonoMedium,
                color = if (isHigh) SuccessGreenColor else tokens.textSecondary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SpectrumAnalyzerPanel(
  samples: List<OscilloscopeSample>,
  channelNames: List<String>,
  selectedChannel: String?,
  onSelectChannel: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeCh = selectedChannel ?: channelNames.firstOrNull()
  val spectrum =
    remember(samples, activeCh) {
      if (samples.size >= 8 && activeCh != null) {
        val (ts, vs) = SignalProcessing.extractSeries(samples, activeCh, false)
        SignalProcessing.computeFftSpectrum(ts, vs)
      } else null
    }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (channelNames.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        channelNames.forEach { ch ->
          val chLabel = ch.removePrefix("Net ").toIntOrNull()?.let { strings.format("studio_net_generic", it) } ?: ch
          VoltLabFilterChip(selected = ch == activeCh, label = chLabel, onClick = { onSelectChannel(ch) })
        }
      }
    }

    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(210.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(InstrumentScreenBg)
          .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
    ) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        for (i in 1..4) {
          drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 0.8f)
          drawLine(InstrumentGraticule, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 0.8f)
        }
        val bins = spectrum?.bins ?: emptyList()
        if (bins.size >= 4) {
          val maxFreq = bins.last().frequencyHz.coerceAtLeast(1.0)
          val minDb = -90.0
          val maxDb = (bins.maxOf { it.magnitudeDb }).coerceAtLeast(-10.0) + 5.0
          val path = Path()
          bins.forEachIndexed { idx, bin ->
            val x = ((bin.frequencyHz / maxFreq).toFloat() * w).coerceIn(0f, w)
            val norm = ((bin.magnitudeDb - minDb) / (maxDb - minDb)).toFloat().coerceIn(0f, 1f)
            val y = h - norm * (h * 0.88f) - h * 0.05f
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
          }
          drawPath(path, color = Channel1Color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
          spectrum?.peaks?.forEach { pk ->
            val x = ((pk.frequencyHz / maxFreq).toFloat() * w).coerceIn(0f, w)
            val norm = ((pk.magnitudeDb - minDb) / (maxDb - minDb)).toFloat().coerceIn(0f, 1f)
            val y = h - norm * (h * 0.88f) - h * 0.05f
            drawCircle(WarningAmberColor, radius = 5f, center = Offset(x, y))
          }
        }
      }
      if (spectrum == null || spectrum.bins.isEmpty()) {
        Text(strings["spectrum_empty"], color = Color(0xFF8B949E), style = TabularMonoMedium, modifier = Modifier.align(Alignment.Center))
      }
    }

    if (spectrum != null && spectrum.bins.isNotEmpty()) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(label = strings["spectrum_fundamental"], value = UnitFormatter.formatSI(spectrum.fundamentalHz, "Hz", 2), valueColor = Channel1Color, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["spectrum_peak"], value = "${String.format(strings.language.locale, "%.1f", spectrum.fundamentalDb)} dBV", valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["spectrum_thd"], value = "${String.format(strings.language.locale, "%.1f", spectrum.thdPercent)}%", valueColor = WarningAmberColor, modifier = Modifier.weight(1f))
      }
      if (spectrum.peaks.isNotEmpty()) {
        VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(strings["spectrum_harmonics"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            spectrum.peaks.forEach { pk ->
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(UnitFormatter.formatSI(pk.frequencyHz, "Hz", 2), style = TabularMonoMedium, color = tokens.textPrimary)
                Text("${UnitFormatter.formatSI(pk.magnitudeVolts, "Vrms", 2)} (${String.format(strings.language.locale, "%.1f", pk.magnitudeDb)} dBV)", style = MaterialTheme.typography.labelSmall, color = Channel1Color)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FrequencyCounterPanel(
  samples: List<OscilloscopeSample>,
  channelNames: List<String>,
  selectedChannel: String?,
  onSelectChannel: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeCh = selectedChannel ?: channelNames.firstOrNull()
  val meas =
    remember(samples, activeCh) {
      if (samples.size >= 4 && activeCh != null) {
        val (ts, vs) = SignalProcessing.extractSeries(samples, activeCh, false)
        SignalProcessing.measureWaveform(ts, vs)
      } else null
    }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (channelNames.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        channelNames.forEach { ch ->
          val chLabel = ch.removePrefix("Net ").toIntOrNull()?.let { strings.format("studio_net_generic", it) } ?: ch
          VoltLabFilterChip(selected = ch == activeCh, label = chLabel, onClick = { onSelectChannel(ch) })
        }
      }
    }

    Surface(
      color = InstrumentScreenBg,
      border = BorderStroke(1.dp, tokens.borderStrong),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      val displayActiveCh = activeCh?.let { c -> c.removePrefix("Net ").toIntOrNull()?.let { strings.format("studio_net_generic", it) } ?: c } ?: strings["counter_no_sig"]
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(strings.format("counter_header", displayActiveCh), style = MaterialTheme.typography.labelSmall, color = Color(0xFF8B949E))
        Text(
          text = if (meas != null && meas.frequencyHz > 0.0) UnitFormatter.formatSI(meas.frequencyHz, "Hz", 3) else "0.000 Hz",
          style = TabularMonoLarge,
          color = Channel1Color,
        )
        Text(
          text =
            if (meas != null && meas.periodSec > 0.0) {
              strings.format("counter_period_duty", UnitFormatter.formatSI(meas.periodSec, "s", 3), String.format(strings.language.locale, "%.1f", meas.dutyCyclePercent))
            } else {
              strings["counter_no_edges"]
            },
          style = TabularMonoMedium,
          color = Color(0xFFE6EDF3),
        )
      }
    }

    if (meas != null) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(label = strings["counter_vpp"], value = UnitFormatter.formatSI(meas.peakToPeak, "V", 2), valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["counter_rise"], value = UnitFormatter.formatSI(meas.riseTimeSec, "s", 2), valueColor = SuccessGreenColor, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["counter_fall"], value = UnitFormatter.formatSI(meas.fallTimeSec, "s", 2), valueColor = WarningAmberColor, modifier = Modifier.weight(1f))
      }
    }
  }
}

private fun extractSingleSample(sample: OscilloscopeSample, ch: String, useCurrent: Boolean): Double {
  val netId = ch.removePrefix("Net ").toIntOrNull()
  return when {
    useCurrent -> sample.channelCurrents[ch] ?: 0.0
    sample.channelVoltages.containsKey(ch) -> sample.channelVoltages[ch] ?: 0.0
    netId != null -> sample.netVoltages[netId] ?: 0.0
    else -> 0.0
  }
}

@Composable
fun AcBodePlotSheet(
  points: List<AcFrequencyPoint>,
  onDismiss: () -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(strings["bode_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
      if (points.isEmpty()) {
        Text(
          strings["bode_empty"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      } else {
        val fMin = points.first().frequencyHz
        val fMax = points.last().frequencyHz
        val peak = points.maxByOrNull { it.magnitudeDb }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          VoltLabMetricTile(
            label = strings["bode_range"],
            value = "${UnitFormatter.formatSI(fMin, "Hz")} → ${UnitFormatter.formatSI(fMax, "Hz")}",
            valueColor = tokens.textPrimary,
            modifier = Modifier.weight(1f),
          )
          VoltLabMetricTile(
            label = strings["bode_peak"],
            value = strings.format(
              "bode_peak_val",
              String.format(strings.language.locale, "%.1f", peak?.magnitudeDb ?: 0.0),
              UnitFormatter.formatSI(peak?.frequencyHz ?: 0.0, "Hz"),
            ),
            valueColor = Channel1Color,
            modifier = Modifier.weight(1f),
          )
        }

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(220.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(InstrumentScreenBg)
              .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp)),
        ) {
          Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val minDb = (points.minOf { it.magnitudeDb }).coerceAtLeast(-60.0)
            val maxDb = (points.maxOf { it.magnitudeDb }).coerceAtLeast(minDb + 6.0)
            val logMin = log10(fMin.coerceAtLeast(0.1))
            val logSpan = (log10(fMax.coerceAtLeast(fMin * 2.0)) - logMin).coerceAtLeast(1.0)

            for (i in 1..4) {
              drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 1f)
              drawLine(InstrumentGraticule, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 1f)
            }

            val magPath = Path()
            val phasePath = Path()
            points.forEachIndexed { idx, pt ->
              val x = (((log10(pt.frequencyHz) - logMin) / logSpan).toFloat() * w).coerceIn(0f, w)
              val yMag = (h - (((pt.magnitudeDb - minDb) / (maxDb - minDb)).toFloat() * (h * 0.86f) + h * 0.07f)).coerceIn(2f, h - 2f)
              val yPh = (h * 0.5f - (pt.phaseDeg.toFloat() / 180f) * (h * 0.42f)).coerceIn(2f, h - 2f)
              if (idx == 0) {
                magPath.moveTo(x, yMag)
                phasePath.moveTo(x, yPh)
              } else {
                magPath.lineTo(x, yMag)
                phasePath.lineTo(x, yPh)
              }
            }
            drawPath(magPath, Channel1Color, style = Stroke(3.0f, cap = StrokeCap.Round))
            drawPath(phasePath, Channel2Color.copy(alpha = 0.85f), style = Stroke(2.0f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
          }
        }
        Text(
          text = strings["bode_legend"],
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}
