package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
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
import kotlin.math.sqrt

private fun Double.finiteOr(fallback: Double): Double = if (isFinite()) this else fallback

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

private val floatMapSaver =
  listSaver<SnapshotStateMap<String, Float>, Any>(
    save = { m -> m.entries.flatMap { listOf(it.key, it.value) } },
    restore = { items ->
      SnapshotStateMap<String, Float>().apply {
        var i = 0
        while (i + 1 < items.size) {
          val k = items[i] as? String
          val v = (items[i + 1] as? Number)?.toFloat()
          if (k != null && v != null && v.isFinite()) put(k, v)
          i += 2
        }
      }
    },
  )

private val boolMapSaver =
  listSaver<SnapshotStateMap<String, Boolean>, Any>(
    save = { m -> m.entries.flatMap { listOf(it.key, it.value) } },
    restore = { items ->
      SnapshotStateMap<String, Boolean>().apply {
        var i = 0
        while (i + 1 < items.size) {
          val k = items[i] as? String
          val v = items[i + 1] as? Boolean
          if (k != null && v != null) put(k, v)
          i += 2
        }
      }
    },
  )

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

private enum class ScopeInputSource(val uiKey: String) {
  CIRCUIT("scope_source_circuit"),
  LIVE_AUDIO("scope_source_audio"),
}

@Composable
fun OscilloscopeSheet(
  samples: List<OscilloscopeSample>,
  onDismiss: () -> Unit,
  initialTabIndex: Int = 0,
) {
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    OscilloscopeContent(
      samples = samples,
      initialTabIndex = initialTabIndex,
    )
  }
}

@Composable
fun OscilloscopeContent(
  samples: List<OscilloscopeSample>,
  initialTabIndex: Int = 0,
  modifier: Modifier = Modifier,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  fun displayCh(ch: String): String =
    ch.removePrefix("Net ").toIntOrNull()?.let { strings.format("studio_net_generic", it) } ?: ch

  var activeTab by rememberSaveable { mutableStateOf(BenchInstrumentTab.entries.getOrElse(initialTabIndex) { BenchInstrumentTab.SCOPE }) }
  var inputSource by rememberSaveable { mutableStateOf(ScopeInputSource.CIRCUIT) }
  LaunchedEffect(initialTabIndex) {
    activeTab = BenchInstrumentTab.entries.getOrElse(initialTabIndex) { BenchInstrumentTab.SCOPE }
  }
  var frozen by rememberSaveable { mutableStateOf(false) }
  var frozenBuffer by remember { mutableStateOf<List<OscilloscopeSample>>(emptyList()) }
  val activeSamples = if (frozen && frozenBuffer.isNotEmpty()) frozenBuffer else samples

  var showCurrents by rememberSaveable { mutableStateOf(false) }
  var includeAllNets by rememberSaveable { mutableStateOf(false) }
  var timeZoom by rememberSaveable { mutableFloatStateOf(1f) }
  var timePanFrac by rememberSaveable { mutableFloatStateOf(0f) }

  var triggerEdge by rememberSaveable { mutableStateOf(TriggerEdge.RISING) }
  var triggerMode by rememberSaveable { mutableStateOf(TriggerMode.AUTO) }
  var triggerLevel by rememberSaveable { mutableFloatStateOf(0f) }
  var singleArmed by rememberSaveable { mutableStateOf(false) }
  var singleTriggered by rememberSaveable { mutableStateOf(false) }
  var selectedConfigChannel by rememberSaveable { mutableStateOf<String?>(null) }

  var cursorAFrac by rememberSaveable { mutableFloatStateOf(0.25f) }
  var cursorBFrac by rememberSaveable { mutableFloatStateOf(0.75f) }
  var logicThreshold by rememberSaveable { mutableFloatStateOf(2.2f) }

  val palette = listOf(Channel1Color, Channel2Color, Channel3Color, Channel4Color)
  val enabledChannels = rememberSaveable(saver = boolMapSaver) { mutableStateMapOf<String, Boolean>() }
  val channelScale = rememberSaveable(saver = floatMapSaver) { mutableStateMapOf<String, Float>() }
  val channelOffsetDiv = rememberSaveable(saver = floatMapSaver) { mutableStateMapOf<String, Float>() }

  val voltageChannelNames =
    remember(activeSamples, includeAllNets) {
      val set = linkedSetOf<String>()
      activeSamples.forEach { s ->
        set.addAll(s.channelVoltages.keys)
        if (includeAllNets) {
          s.netVoltages.keys.filter { it > 0 }.sorted().forEach { set.add("Net $it") }
        }
      }
      set.toList()
    }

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

  val allKnownChannels =
    remember(activeSamples) {
      val set = linkedSetOf<String>()
      activeSamples.forEach { s ->
        set.addAll(s.channelCurrents.keys)
        set.addAll(s.channelVoltages.keys)
        s.netVoltages.keys.filter { it > 0 }.forEach { set.add("Net $it") }
      }
      set.toSet()
    }

  LaunchedEffect(allKnownChannels) {
    if (allKnownChannels.isNotEmpty()) {
      enabledChannels.keys.toList().filter { it !in allKnownChannels }.forEach { enabledChannels.remove(it) }
      channelScale.keys.toList().filter { it !in allKnownChannels }.forEach { channelScale.remove(it) }
      channelOffsetDiv.keys.toList().filter { it !in allKnownChannels }.forEach { channelOffsetDiv.remove(it) }
    }
  }

  val trigSource =
    remember(selectedConfigChannel, channelNames) {
      selectedConfigChannel?.takeIf { it in channelNames } ?: channelNames.firstOrNull()
    }

  val safeTriggerLevel = triggerLevel.finiteOr(0f)

  LaunchedEffect(samples, triggerMode, triggerEdge, safeTriggerLevel, trigSource, showCurrents, singleArmed, frozen) {
    if (triggerMode == TriggerMode.SINGLE && singleArmed && !frozen && samples.size >= 2) {
      val srcCh = trigSource
      if (srcCh != null) {
        val (_, vs) = SignalProcessing.extractSeries(samples, srcCh, showCurrents)
        var crossedAt = -1
        for (i in 1 until vs.size) {
          val prev = vs[i - 1]
          val cur = vs[i]
          if (!prev.isFinite() || !cur.isFinite()) continue
          val crossed =
            if (triggerEdge == TriggerEdge.RISING) prev < safeTriggerLevel && cur >= safeTriggerLevel
            else prev > safeTriggerLevel && cur <= safeTriggerLevel
          if (crossed) {
            crossedAt = i
            break
          }
        }
        if (crossedAt > 0) {
          frozenBuffer = samples
          frozen = true
          singleArmed = false
          singleTriggered = true
        }
      }
    }
  }

  // Trigger-aligned and zoomed/panned sample window
  val safeTimeZoom = timeZoom.finiteOr(1f).coerceIn(1f, 8f)
  val safeTimePan = timePanFrac.finiteOr(0f).coerceIn(0f, 1f)
  val displayedSamples =
    remember(activeSamples, trigSource, triggerEdge, triggerMode, safeTriggerLevel, safeTimeZoom, safeTimePan, showCurrents, singleArmed, singleTriggered) {
      if (triggerMode == TriggerMode.SINGLE && singleArmed && !singleTriggered) {
        emptyList()
      } else if (activeSamples.size < 2) activeSamples
      else {
        var base = activeSamples
        if (trigSource != null) {
          val (_, vs) = SignalProcessing.extractSeries(activeSamples, trigSource, showCurrents)
          var trigIdx = -1
          for (i in 1 until vs.size) {
            val prev = vs[i - 1]
            val cur = vs[i]
            if (!prev.isFinite() || !cur.isFinite()) continue
            val crossed =
              if (triggerEdge == TriggerEdge.RISING) prev < safeTriggerLevel && cur >= safeTriggerLevel
              else prev > safeTriggerLevel && cur <= safeTriggerLevel
            if (crossed) {
              trigIdx = i
              break
            }
          }
          if (trigIdx > 0) {
            val anchor = if (trigIdx >= activeSamples.lastIndex) (trigIdx - 1).coerceAtLeast(0) else trigIdx
            base = activeSamples.subList(anchor, activeSamples.size)
          } else if (triggerMode == TriggerMode.NORMAL || (triggerMode == TriggerMode.SINGLE && !singleTriggered)) {
            base = emptyList()
          }
        }
        if (base.size < 2) base
        else {
          val winCount = (base.size / safeTimeZoom).toInt().coerceIn(minOf(2, base.size), base.size)
          val maxStart = (base.size - winCount).coerceAtLeast(0)
          val start = (safeTimePan * maxStart).toInt().coerceIn(0, maxStart)
          base.subList(start, (start + winCount).coerceAtMost(base.size))
        }
      }
    }

  Column(
    modifier =
      modifier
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
            selected = frozen || singleArmed,
            label =
              when {
                triggerMode == TriggerMode.SINGLE && singleArmed && !frozen -> strings["scope_single_armed"]
                triggerMode == TriggerMode.SINGLE && frozen -> strings["scope_single_triggered"]
                frozen -> strings["scope_frozen"]
                else -> strings["scope_hold"]
              },
            leadingColor =
              when {
                singleArmed && !frozen -> Channel1Color
                frozen -> WarningAmberColor
                else -> SuccessGreenColor
              },
            onClick = {
              if (triggerMode == TriggerMode.SINGLE && frozen) {
                frozen = false
                frozenBuffer = emptyList()
                singleTriggered = false
                singleArmed = true
              } else {
                if (!frozen) frozenBuffer = samples
                frozen = !frozen
                if (!frozen && triggerMode == TriggerMode.SINGLE) {
                  singleTriggered = false
                  singleArmed = true
                }
              }
            },
            modifier = Modifier.testTag("scope_freeze_btn"),
          )
        }
      }

      val scopeHaptic = rememberVoltLabHaptic()
      // Input Source Switcher (Circuit Simulation vs Live Audio/Mic)
      VoltLabSegmentedControl(
        items = ScopeInputSource.entries,
        selected = inputSource,
        labelProvider = { strings[it.uiKey] },
        onSelect = {
          scopeHaptic.tick()
          inputSource = it
        },
      )

      AnimatedContent(
        targetState = inputSource,
        transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled, forward = inputSource == ScopeInputSource.LIVE_AUDIO),
        label = "scope_input_source_transition",
      ) { src ->
        Column(
          modifier = Modifier.fillMaxWidth().animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (src == ScopeInputSource.LIVE_AUDIO) {
            LiveAudioOscilloscopePanel(
              initialSpectrumMode = activeTab == BenchInstrumentTab.SPECTRUM,
            )
            Spacer(Modifier.height(16.dp))
          } else {

      // Bench Instrument Mode Switcher
      VoltLabSegmentedControl(
        items = BenchInstrumentTab.entries,
        selected = activeTab,
        labelProvider = { strings[it.uiKey] },
        onSelect = {
          scopeHaptic.tick()
          activeTab = it
        },
      )

      AnimatedContent(
        targetState = activeTab,
        transitionSpec = VoltLabMotion.tabTransform(tokens.animationsEnabled),
        modifier = Modifier.fillMaxWidth().animateContentSize(VoltLabMotion.spec(tokens.animationsEnabled, 180)),
        label = "scope_tab_content",
      ) { tab ->
      when (tab) {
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
                val maxPerDiv = if (showCurrents) 1f else 20f
                val minPerDiv = if (showCurrents) 0.002f else 0.1f
                channelNames.forEach { ch ->
                  val (_, vals) = SignalProcessing.extractSeries(displayedSamples.ifEmpty { activeSamples }, ch, showCurrents)
                  val finiteVals = vals.filter { it.isFinite() }
                  if (finiteVals.isNotEmpty()) {
                    val minV = finiteVals.minOrNull() ?: 0.0
                    val maxV = finiteVals.maxOrNull() ?: 0.0
                    val span = max(maxV - minV, if (showCurrents) 0.01 else 0.5)
                    val perDiv = (span / 5.2).toFloat().finiteOr(minPerDiv).coerceIn(minPerDiv, maxPerDiv)
                    val mid = 0.5 * (minV + maxV)
                    channelScale[ch] = perDiv
                    channelOffsetDiv[ch] = (-mid / perDiv).toFloat().finiteOr(0f).coerceIn(-3f, 3f)
                  }
                }
                trigSource?.let { ch ->
                  val (_, vals) = SignalProcessing.extractSeries(activeSamples, ch, showCurrents)
                  val finiteVals = vals.filter { it.isFinite() }
                  if (finiteVals.isNotEmpty()) {
                    val rawTrig = (0.5 * ((finiteVals.minOrNull() ?: 0.0) + (finiteVals.maxOrNull() ?: 0.0))).toFloat()
                    val trigBound = if (showCurrents) 2f else 15f
                    triggerLevel = rawTrig.finiteOr(0f).coerceIn(-trigBound, trigBound)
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
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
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
          val minScale = if (showCurrents) 0.002f else 0.1f
          val maxScale = if (showCurrents) 1f else 20f
          var activeCursor by remember { mutableIntStateOf(-1) }
          val hasClipping =
            remember(displayedSamples, channelNames, enabledChannels.toMap(), channelScale.toMap(), channelOffsetDiv.toMap(), showCurrents, defaultScale) {
              if (displayedSamples.size < 2) false
              else {
                channelNames.any { ch ->
                  if (enabledChannels[ch] == false) false
                  else {
                    val sc = (channelScale[ch] ?: defaultScale).finiteOr(defaultScale).coerceIn(minScale, maxScale)
                    val offDiv = (channelOffsetDiv[ch] ?: 0f).finiteOr(0f).coerceIn(-3.5f, 3.5f)
                    displayedSamples.any { sample ->
                      val v = extractSingleSampleOrNull(sample, ch, showCurrents)
                      v != null && v.isFinite() && abs((v.toFloat() / sc) + offDiv) > 4f
                    }
                  }
                }
              }
            }
          val tracePaths = remember { Array(4) { Path() } }
          val trigDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) }
          val cursorDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) }

          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(236.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(InstrumentScreenBg)
                .border(1.dp, tokens.borderStrong, RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                  detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                      val frac = (startOffset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                      activeCursor = if (abs(frac - cursorAFrac) <= abs(frac - cursorBFrac)) 0 else 1
                      if (activeCursor == 0) cursorAFrac = frac else cursorBFrac = frac
                    },
                    onDragEnd = { activeCursor = -1 },
                    onDragCancel = { activeCursor = -1 },
                    onHorizontalDrag = { change, _ ->
                      val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                      if (activeCursor == 0) cursorAFrac = frac
                      else if (activeCursor == 1) cursorBFrac = frac
                    },
                  )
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

              val trigScale = (trigSource?.let { channelScale[it] } ?: defaultScale).finiteOr(defaultScale).coerceIn(minScale, maxScale)
              val trigOff = (trigSource?.let { channelOffsetDiv[it] } ?: 0f).finiteOr(0f).coerceIn(-3.5f, 3.5f)
              val trigY = h * 0.5f - (safeTriggerLevel / trigScale + trigOff) * (h / 8f)
              if (trigY in 0f..h) {
                drawLine(
                  color = WarningAmberColor.copy(alpha = 0.72f),
                  start = Offset(0f, trigY),
                  end = Offset(w, trigY),
                  strokeWidth = 1.4f,
                  pathEffect = trigDashEffect,
                )
              }

              var clippedHigh = false
              var clippedLow = false
              if (displayedSamples.size >= 2) {
                channelNames.forEachIndexed { idx, ch ->
                  if (enabledChannels[ch] == false) return@forEachIndexed
                  val color = palette[idx % palette.size]
                  val sc = (channelScale[ch] ?: defaultScale).finiteOr(defaultScale).coerceIn(minScale, maxScale)
                  val offDiv = (channelOffsetDiv[ch] ?: 0f).finiteOr(0f).coerceIn(-3.5f, 3.5f)
                  val path = tracePaths[idx % tracePaths.size]
                  path.reset()
                  var segmentActive = false
                  var anyPoint = false
                  displayedSamples.forEachIndexed { i, sample ->
                    val v = extractSingleSampleOrNull(sample, ch, showCurrents)
                    if (v == null || !v.isFinite()) {
                      segmentActive = false
                    } else {
                      val x = (i.toFloat() / (displayedSamples.size - 1)) * w
                      val rawY = h * 0.5f - ((v.toFloat() / sc) + offDiv) * (h / 8f)
                      if (rawY < 2f) clippedHigh = true
                      if (rawY > h - 2f) clippedLow = true
                      val y = rawY.coerceIn(2f, h - 2f)
                      if (!segmentActive) {
                        path.moveTo(x, y)
                        segmentActive = true
                      } else {
                        path.lineTo(x, y)
                      }
                      anyPoint = true
                    }
                  }
                  if (anyPoint) {
                    drawPath(path, color = color, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                  }
                }
              }

              if (clippedHigh) {
                drawLine(ErrorRedColor.copy(alpha = 0.85f), Offset(0f, 2f), Offset(w, 2f), strokeWidth = 3f)
              }
              if (clippedLow) {
                drawLine(ErrorRedColor.copy(alpha = 0.85f), Offset(0f, h - 2f), Offset(w, h - 2f), strokeWidth = 3f)
              }

              val cx1 = cursorAFrac * w
              val cx2 = cursorBFrac * w
              drawLine(Color(0xFFE6EDF3).copy(alpha = 0.75f), Offset(cx1, 0f), Offset(cx1, h), strokeWidth = 1.3f, pathEffect = cursorDashEffect)
              drawLine(Channel4Color.copy(alpha = 0.85f), Offset(cx2, 0f), Offset(cx2, h), strokeWidth = 1.3f, pathEffect = cursorDashEffect)
            }

            if (hasClipping) {
              Surface(
                color = ErrorRedColor.copy(alpha = 0.88f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
              ) {
                Text(
                  text = strings["scope_clipped"],
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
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
                val sc = (channelScale[cfgCh] ?: defaultScale).finiteOr(defaultScale).coerceIn(minScale, maxScale)
                val off = (channelOffsetDiv[cfgCh] ?: 0f).finiteOr(0f).coerceIn(-3.5f, 3.5f)
                Text(strings.format("scope_vertical", displayCh(cfgCh)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  Column(Modifier.weight(1f)) {
                    Text(strings.format("scope_scale", UnitFormatter.formatSI(sc.toDouble(), if (showCurrents) "A/div" else "V/div", 2)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                    Slider(
                      value = sc,
                      onValueChange = { channelScale[cfgCh] = it },
                      valueRange = minScale..maxScale,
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
                  Text(strings.format("scope_time_zoom", String.format(strings.language.locale, "%.1f", safeTimeZoom)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  Slider(value = safeTimeZoom, onValueChange = { timeZoom = it }, valueRange = 1f..8f)
                }
                Column(Modifier.weight(1f)) {
                  Text(strings["scope_pan_window"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                  Slider(value = safeTimePan, onValueChange = { timePanFrac = it }, valueRange = 0f..1f)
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
                  VoltLabFilterChip(
                    selected = triggerMode == m,
                    label = strings[m.uiKey],
                    onClick = {
                      triggerMode = m
                      if (m == TriggerMode.SINGLE) {
                        frozen = false
                        frozenBuffer = emptyList()
                        singleTriggered = false
                        singleArmed = true
                      } else {
                        singleArmed = false
                        singleTriggered = false
                      }
                    },
                  )
                }
              }
              val trigBound = if (showCurrents) 2f else 15f
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(strings["scope_trig_level"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                Text(UnitFormatter.formatSI(safeTriggerLevel.toDouble(), if (showCurrents) "A" else "V", 2), style = MaterialTheme.typography.labelMedium, color = WarningAmberColor)
              }
              Slider(value = safeTriggerLevel.coerceIn(-trigBound, trigBound), onValueChange = { triggerLevel = it }, valueRange = -trigBound..trigBound)
            }
          }

          // Cursors & Full Automatic Measurements
          if (displayedSamples.size >= 2 && channelNames.isNotEmpty()) {
            val iA = (cursorAFrac.finiteOr(0.25f) * (displayedSamples.size - 1)).toInt().coerceIn(0, displayedSamples.lastIndex)
            val iB = (cursorBFrac.finiteOr(0.75f) * (displayedSamples.size - 1)).toInt().coerceIn(0, displayedSamples.lastIndex)
            val dt = abs(displayedSamples[iB].timeSec - displayedSamples[iA].timeSec)
            val primaryCh = cfgCh ?: channelNames.first()
            val vA = extractSingleSample(displayedSamples[iA], primaryCh, showCurrents)
            val vB = extractSingleSample(displayedSamples[iB], primaryCh, showCurrents)
            val dv = vB - vA
            val unit = if (showCurrents) "A" else "V"

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              VoltLabMetricTile(label = strings["scope_cursor_dt"], value = UnitFormatter.formatSI(dt, "s", 2), valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
              VoltLabMetricTile(
                label = strings["scope_cursor_freq"],
                value = if (dt > 1e-9) UnitFormatter.formatSI(1.0 / dt, "Hz", 2) else "—",
                valueColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
              )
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
            samples = displayedSamples,
            channelNames = voltageChannelNames,
            threshold = logicThreshold.finiteOr(2.2f).coerceIn(0.5f, 5.0f),
            onThresholdChange = { logicThreshold = it },
          )
        }

        BenchInstrumentTab.SPECTRUM -> {
          SpectrumAnalyzerPanel(
            samples = activeSamples,
            channelNames = channelNames,
            selectedChannel = trigSource,
            showCurrents = showCurrents,
            onSelectChannel = { selectedConfigChannel = it },
          )
        }

        BenchInstrumentTab.COUNTER -> {
          FrequencyCounterPanel(
            samples = activeSamples,
            channelNames = channelNames,
            selectedChannel = trigSource,
            showCurrents = showCurrents,
            onSelectChannel = { selectedConfigChannel = it },
          )
        }
      }
      }
      Spacer(Modifier.height(16.dp))
          }
        }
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
  var cursorFrac by rememberSaveable { mutableFloatStateOf(0.5f) }
  val safeThreshold = threshold.finiteOr(2.2f).coerceIn(0.5f, 5.0f)
  val hysteresis = (safeThreshold * 0.08f).coerceAtLeast(0.05f)
  val lanes = remember(channelNames, samples) {
    if (channelNames.isNotEmpty()) channelNames.take(4)
    else samples.firstOrNull()?.netVoltages?.keys?.filter { it > 0 }?.sorted()?.take(4)?.map { "Net $it" } ?: emptyList()
  }
  val logicPaths = remember { Array(4) { Path() } }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text(strings["logic_title"], style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
      Text(strings.format("logic_vth", String.format(strings.language.locale, "%.2f", safeThreshold)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("1.8V" to 0.9f, "3.3V" to 1.65f, "5.0V" to 2.5f).forEach { (familyLabel, vth) ->
        VoltLabFilterChip(
          selected = abs(safeThreshold - vth) < 0.04f,
          label = familyLabel,
          onClick = { onThresholdChange(vth) },
        )
      }
    }
    Slider(value = safeThreshold, onValueChange = onThresholdChange, valueRange = 0.5f..5.0f)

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
              cursorFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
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
            val path = logicPaths[laneIdx % logicPaths.size]
            path.reset()
            var prevHigh = false
            samples.forEachIndexed { sIdx, sample ->
              val v = extractSingleSample(sample, ch, false)
              val high =
                if (sIdx == 0) v >= safeThreshold
                else if (prevHigh) v >= (safeThreshold - hysteresis)
                else v >= (safeThreshold + hysteresis)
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
        val cx = cursorFrac.finiteOr(0.5f).coerceIn(0f, 1f) * w
        drawLine(WarningAmberColor, Offset(cx, 0f), Offset(cx, h), strokeWidth = 1.6f)
      }
      if (samples.size < 2) {
        Text(strings["logic_empty"], color = Color(0xFF8B949E), style = TabularMonoMedium, modifier = Modifier.align(Alignment.Center))
      }
    }

    if (samples.size >= 2 && lanes.isNotEmpty()) {
      val idx = (cursorFrac.finiteOr(0.5f).coerceIn(0f, 1f) * (samples.size - 1)).toInt().coerceIn(0, samples.lastIndex)
      val tCur = samples[idx].timeSec
      VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(strings.format("logic_state_at", UnitFormatter.formatSI(tCur, "s", 3)), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          lanes.forEachIndexed { i, ch ->
            val v = extractSingleSample(samples[idx], ch, false)
            val isHigh = v >= safeThreshold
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
  showCurrents: Boolean,
  onSelectChannel: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeCh = selectedChannel?.takeIf { it in channelNames } ?: channelNames.firstOrNull()
  val rmsUnit = if (showCurrents) "Arms" else "Vrms"
  val dbUnit = if (showCurrents) "dBA" else "dBV"
  val spectrum =
    remember(samples, activeCh, showCurrents) {
      if (samples.size >= 8 && activeCh != null) {
        val (ts, vs) = SignalProcessing.extractSeries(samples, activeCh, showCurrents)
        SignalProcessing.computeFftSpectrum(ts, vs)
      } else null
    }
  val spectrumPath = remember { Path() }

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
          spectrumPath.reset()
          bins.forEachIndexed { idx, bin ->
            val x = ((bin.frequencyHz / maxFreq).toFloat() * w).coerceIn(0f, w)
            val norm = ((bin.magnitudeDb - minDb) / (maxDb - minDb)).toFloat().coerceIn(0f, 1f)
            val y = h - norm * (h * 0.88f) - h * 0.05f
            if (idx == 0) spectrumPath.moveTo(x, y) else spectrumPath.lineTo(x, y)
          }
          drawPath(spectrumPath, color = Channel1Color, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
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
      val strongestPeak = spectrum.peaks.maxByOrNull { it.magnitudeDb } ?: spectrum.bins.maxByOrNull { it.magnitudeDb }
      val peakDb = strongestPeak?.magnitudeDb ?: spectrum.fundamentalDb
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VoltLabMetricTile(label = strings["spectrum_fundamental"], value = UnitFormatter.formatSI(spectrum.fundamentalHz, "Hz", 2), valueColor = Channel1Color, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["spectrum_peak"], value = "${String.format(strings.language.locale, "%.1f", peakDb)} $dbUnit", valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["spectrum_thd"], value = "${String.format(strings.language.locale, "%.1f", spectrum.thdPercent)}%", valueColor = WarningAmberColor, modifier = Modifier.weight(1f))
      }
      if (spectrum.peaks.isNotEmpty()) {
        VoltLabPanelCard(cornerRadius = 10.dp, containerColor = tokens.surfaceMuted) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(strings["spectrum_harmonics"], style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            spectrum.peaks.forEach { pk ->
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(UnitFormatter.formatSI(pk.frequencyHz, "Hz", 2), style = TabularMonoMedium, color = tokens.textPrimary)
                Text("${UnitFormatter.formatSI(pk.magnitudeVolts, rmsUnit, 2)} (${String.format(strings.language.locale, "%.1f", pk.magnitudeDb)} $dbUnit)", style = MaterialTheme.typography.labelSmall, color = Channel1Color)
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
  showCurrents: Boolean,
  onSelectChannel: (String) -> Unit,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val activeCh = selectedChannel?.takeIf { it in channelNames } ?: channelNames.firstOrNull()
  val unit = if (showCurrents) "A" else "V"
  val meas =
    remember(samples, activeCh, showCurrents) {
      if (samples.size >= 4 && activeCh != null) {
        val (ts, vs) = SignalProcessing.extractSeries(samples, activeCh, showCurrents)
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
        VoltLabMetricTile(label = strings["counter_vpp"], value = UnitFormatter.formatSI(meas.peakToPeak, unit, 2), valueColor = tokens.textPrimary, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["counter_rise"], value = UnitFormatter.formatSI(meas.riseTimeSec, "s", 2), valueColor = SuccessGreenColor, modifier = Modifier.weight(1f))
        VoltLabMetricTile(label = strings["counter_fall"], value = UnitFormatter.formatSI(meas.fallTimeSec, "s", 2), valueColor = WarningAmberColor, modifier = Modifier.weight(1f))
      }
    }
  }
}

private fun extractSingleSampleOrNull(sample: OscilloscopeSample, ch: String, useCurrent: Boolean): Double? {
  val netId = ch.removePrefix("Net ").toIntOrNull()
  return when {
    useCurrent -> sample.channelCurrents[ch]
    sample.channelVoltages.containsKey(ch) -> sample.channelVoltages[ch]
    netId != null -> sample.netVoltages[netId]
    else -> null
  }
}

private fun extractSingleSample(sample: OscilloscopeSample, ch: String, useCurrent: Boolean): Double =
  extractSingleSampleOrNull(sample, ch, useCurrent)?.takeIf { it.isFinite() } ?: 0.0

@Composable
fun AcBodePlotSheet(
  points: List<AcFrequencyPoint>,
  onDismiss: () -> Unit,
  onOpenPhasor: ((Double) -> Unit)? = null,
) {
  val tokens = VoltLabThemeTokens.current
  val strings = LocalStrings.current
  val sortedPoints =
    remember(points) {
      points
        .filter { it.frequencyHz.isFinite() && it.magnitudeDb.isFinite() && it.phaseDeg.isFinite() }
        .sortedBy { it.frequencyHz }
    }
  VoltLabBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(strings["bode_title"], style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
      if (sortedPoints.isEmpty()) {
        Text(
          strings["bode_empty"],
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      } else {
        val fMin = sortedPoints.first().frequencyHz
        val fMax = sortedPoints.last().frequencyHz
        val peak = sortedPoints.maxByOrNull { it.magnitudeDb }
        val safeMinF = fMin.coerceAtLeast(1e-6)
        val safeMaxF = fMax.coerceAtLeast(safeMinF * 2.0)
        val fMid = sqrt(safeMinF * safeMaxF)
        val minDb = (sortedPoints.minOf { it.magnitudeDb }).coerceAtLeast(-120.0)
        val maxDb = (sortedPoints.maxOf { it.magnitudeDb }).coerceAtLeast(minDb + 6.0)
        val magPath = remember { Path() }
        val phasePath = remember { Path() }
        val phaseDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) }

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

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
              val logMin = log10(safeMinF)
              val logSpan = (log10(safeMaxF) - logMin).coerceAtLeast(1.0)

              for (i in 1..4) {
                drawLine(InstrumentGraticule, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), 1f)
                drawLine(InstrumentGraticule, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 1f)
              }

              magPath.reset()
              phasePath.reset()
              sortedPoints.forEachIndexed { idx, pt ->
                val x = (((log10(pt.frequencyHz.coerceAtLeast(1e-6)) - logMin) / logSpan).toFloat() * w).coerceIn(0f, w)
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
              drawPath(phasePath, Channel2Color.copy(alpha = 0.85f), style = Stroke(2.0f, cap = StrokeCap.Round, pathEffect = phaseDashEffect))
            }
            Column(
              modifier = Modifier.matchParentSize().padding(horizontal = 8.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${String.format(strings.language.locale, "%.0f", maxDb)} dB", style = TabularMonoMedium, color = Channel1Color.copy(alpha = 0.85f))
                Text("+180°", style = TabularMonoMedium, color = Channel2Color.copy(alpha = 0.85f))
              }
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${String.format(strings.language.locale, "%.0f", minDb)} dB", style = TabularMonoMedium, color = Channel1Color.copy(alpha = 0.85f))
                Text("-180°", style = TabularMonoMedium, color = Channel2Color.copy(alpha = 0.85f))
              }
            }
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(UnitFormatter.formatSI(safeMinF, "Hz", 1), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            Text(UnitFormatter.formatSI(fMid, "Hz", 1), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
            Text(UnitFormatter.formatSI(safeMaxF, "Hz", 1), style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
          }
        }
        Text(
          text = strings["bode_legend"],
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textSecondary,
        )
        if (onOpenPhasor != null) {
          OutlinedButton(
            onClick = {
              onDismiss()
              onOpenPhasor(peak?.frequencyHz ?: 1000.0)
            },
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier.fillMaxWidth().testTag("bode_open_phasor_btn"),
          ) {
            Text(strings["bode_open_phasor"])
          }
        }
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}
